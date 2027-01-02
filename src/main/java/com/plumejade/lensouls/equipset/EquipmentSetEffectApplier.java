package com.plumejade.lensouls.equipset;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 装备套装效果执行器。
 * <p>
 * <ul>
 *   <li>属性修饰符使用固定前缀 {@code lensouls:equipset/}，每次同步前先全量按前缀清除旧修饰符，确保换装/重生/换维/reload 零残留、零叠加。</li>
 *   <li>药水效果仅对命中带药水套装阈值的在线玩家按 {@value EquipmentSetEffectSpec#EFFECT_RENEW_INTERVAL_TICKS} tick 周期续期，空集 O(1) 短路。</li>
 * </ul>
 */
public final class EquipmentSetEffectApplier implements EquipmentSetChangeListener {

    public static final EquipmentSetEffectApplier INSTANCE = new EquipmentSetEffectApplier();
    public static final String MODIFIER_PREFIX = "equipset/";

    private final Map<UUID, Set<ResourceLocation>> appliedAttributes = new ConcurrentHashMap<>();
    private final Map<UUID, Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus>> activeMobEffects = new ConcurrentHashMap<>();
    private final Set<UUID> activeMobEffectPlayers = ConcurrentHashMap.newKeySet();
    private final Set<String> warnedMissingIds = ConcurrentHashMap.newKeySet();

    private int tickCounter = 0;

    private EquipmentSetEffectApplier() {
    }

    @Override
    public void onMatchChanged(UUID playerId, EquipmentSetMatchResult current, EquipmentSetMatchDiff diff) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || playerId == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) return;
        syncPlayer(player, current, EquipmentSetManager.engine().registry());
    }

    /** 将玩家身上的套装属性修饰符与药水效果精确对齐到当前匹配结果。 */
    public void syncPlayer(ServerPlayer player, EquipmentSetMatchResult matchResult, EquipmentSetRegistrySnapshot registry) {
        if (player == null) return;
        UUID playerId = player.getUUID();

        // 1. 清除全部带有 lensouls:equipset/ 前缀的属性修饰符（含先前追踪集合与全属性兜底扫描）
        stripAllEquipSetModifiers(player);

        Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> prevEffects =
                activeMobEffects.getOrDefault(playerId, Map.of());

        if (matchResult == null || matchResult.isEmpty() || registry == null || registry.isEmpty()) {
            removeDeactivatedEffects(player, prevEffects, Map.of());
            appliedAttributes.remove(playerId);
            activeMobEffects.remove(playerId);
            activeMobEffectPlayers.remove(playerId);
            return;
        }

        // 2. 汇总所有已激活阈值的属性修饰符与药水效果
        Set<ResourceLocation> nextAttrs = new HashSet<>();
        Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> nextEffects = new LinkedHashMap<>();

        for (EquipmentSetMatch match : matchResult.matches().values()) {
            EquipmentSetDefinition def = registry.definitions().get(match.setId());
            if (def == null) continue;
            Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> fxMap = def.effectsByThreshold();
            if (fxMap.isEmpty()) continue;

            for (Integer th : match.activeThresholds()) {
                EquipmentSetEffectSpec.ThresholdEffects fx = fxMap.get(th);
                if (fx == null) continue;

                // 应用属性修饰符
                int idx = 0;
                for (EquipmentSetEffectSpec.AttributeBonus bonus : fx.attributes()) {
                    Holder<Attribute> holder = BuiltInRegistries.ATTRIBUTE.getHolder(bonus.attributeId()).orElse(null);
                    if (holder == null) {
                        warnOnce("attr:" + bonus.attributeId(), "[EquipSet] 未注册属性 ID: {} (套装 {})", bonus.attributeId(), def.id());
                        idx++;
                        continue;
                    }
                    AttributeInstance inst = player.getAttribute(holder);
                    if (inst != null) {
                        ResourceLocation modId = modifierId(def.id(), th, idx);
                        inst.addOrUpdateTransientModifier(new AttributeModifier(modId, bonus.amount(), bonus.operation()));
                        nextAttrs.add(bonus.attributeId());
                    }
                    idx++;
                }

                // 汇总药水效果（同 ID 取最大等级与最大时长）
                for (EquipmentSetEffectSpec.MobEffectBonus eff : fx.mobEffects()) {
                    nextEffects.merge(eff.effectId(), eff, (a, b) -> {
                        if (b.amplifier() > a.amplifier()) return b;
                        if (b.amplifier() == a.amplifier() && b.durationTicks() > a.durationTicks()) return b;
                        return a;
                    });
                }
            }
        }

        if (nextAttrs.isEmpty()) {
            appliedAttributes.remove(playerId);
        } else {
            appliedAttributes.put(playerId, nextAttrs);
        }

        // 3. 移除本次不再命中的套装药水（仅当剩余时长 <= 240 tick，避免误删长效手喝药水）
        removeDeactivatedEffects(player, prevEffects, nextEffects);

        // 4. 施加/刷新当前命中的套装药水
        if (nextEffects.isEmpty()) {
            activeMobEffects.remove(playerId);
            activeMobEffectPlayers.remove(playerId);
        } else {
            activeMobEffects.put(playerId, nextEffects);
            activeMobEffectPlayers.add(playerId);
            applyMobEffects(player, nextEffects);
        }
    }

    /** 仅当存在带药水效果的在线穿戴者时按 80 tick 周期续期，空集 O(1) 返回。 */
    public void onServerTick(MinecraftServer server) {
        if (activeMobEffectPlayers.isEmpty() || server == null) {
            return;
        }
        tickCounter++;
        if (tickCounter % EquipmentSetEffectSpec.EFFECT_RENEW_INTERVAL_TICKS != 0) {
            return;
        }
        for (UUID uuid : activeMobEffectPlayers) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                activeMobEffectPlayers.remove(uuid);
                activeMobEffects.remove(uuid);
                appliedAttributes.remove(uuid);
                continue;
            }
            Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> effects = activeMobEffects.get(uuid);
            if (effects == null || effects.isEmpty()) {
                activeMobEffectPlayers.remove(uuid);
                continue;
            }
            applyMobEffects(player, effects);
        }
    }

    public void onPlayerLoggedOut(ServerPlayer player) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        stripAllEquipSetModifiers(player);
        Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> prev = activeMobEffects.remove(uuid);
        if (prev != null) {
            removeDeactivatedEffects(player, prev, Map.of());
        }
        appliedAttributes.remove(uuid);
        activeMobEffectPlayers.remove(uuid);
    }

    public void clearAll(MinecraftServer server) {
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                stripAllEquipSetModifiers(player);
                Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> prev = activeMobEffects.get(player.getUUID());
                if (prev != null) {
                    removeDeactivatedEffects(player, prev, Map.of());
                }
            }
        }
        appliedAttributes.clear();
        activeMobEffects.clear();
        activeMobEffectPlayers.clear();
        tickCounter = 0;
    }

    private void stripAllEquipSetModifiers(ServerPlayer player) {
        // 先清追踪过的属性
        Set<ResourceLocation> tracked = appliedAttributes.get(player.getUUID());
        if (tracked != null) {
            for (ResourceLocation attrId : tracked) {
                BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
                    AttributeInstance inst = player.getAttribute(holder);
                    if (inst != null) {
                        removePrefixedModifiers(inst);
                    }
                });
            }
        }
        // 再遍历注册表内所有属性做兜底清理（仅当玩家持有对应 AttributeInstance 时），防止 /reload 改定义后残留
        for (AttributeInstance inst : player.getAttributes().getSyncableAttributes()) {
            removePrefixedModifiers(inst);
        }
        BuiltInRegistries.ATTRIBUTE.holders().forEach(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst != null) {
                removePrefixedModifiers(inst);
            }
        });
    }

    private static void removePrefixedModifiers(AttributeInstance inst) {
        var modifiers = inst.getModifiers();
        if (modifiers.isEmpty()) return;
        Set<ResourceLocation> toRemove = null;
        for (AttributeModifier mod : modifiers) {
            ResourceLocation id = mod.id();
            if (LenSouls.MODID.equals(id.getNamespace()) && id.getPath().startsWith(MODIFIER_PREFIX)) {
                if (toRemove == null) toRemove = new HashSet<>();
                toRemove.add(id);
            }
        }
        if (toRemove != null) {
            for (ResourceLocation id : toRemove) {
                inst.removeModifier(id);
            }
        }
    }

    private void removeDeactivatedEffects(
            ServerPlayer player,
            Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> prevEffects,
            Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> nextEffects
    ) {
        if (prevEffects.isEmpty()) return;
        for (ResourceLocation effId : prevEffects.keySet()) {
            if (nextEffects.containsKey(effId)) continue;
            Holder<MobEffect> holder = BuiltInRegistries.MOB_EFFECT.getHolder(effId).orElse(null);
            if (holder == null) continue;
            MobEffectInstance current = player.getEffect(holder);
            if (current != null && current.getDuration() <= 240) {
                player.removeEffect(holder);
            }
        }
    }

    private void applyMobEffects(ServerPlayer player, Map<ResourceLocation, EquipmentSetEffectSpec.MobEffectBonus> effects) {
        for (EquipmentSetEffectSpec.MobEffectBonus bonus : effects.values()) {
            Holder<MobEffect> holder = BuiltInRegistries.MOB_EFFECT.getHolder(bonus.effectId()).orElse(null);
            if (holder == null) {
                warnOnce("eff:" + bonus.effectId(), "[EquipSet] 未注册药水效果 ID: {}", bonus.effectId());
                continue;
            }
            player.addEffect(new MobEffectInstance(
                    holder,
                    bonus.durationTicks(),
                    bonus.amplifier(),
                    true,
                    false,
                    true
            ));
        }
    }

    private static ResourceLocation modifierId(String setId, int threshold, int index) {
        String safe = setId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, MODIFIER_PREFIX + safe + "/" + threshold + "/" + index);
    }

    private void warnOnce(String key, String message, Object... args) {
        if (warnedMissingIds.add(key)) {
            LenSouls.LOGGER.warn(message, args);
        }
    }
}
