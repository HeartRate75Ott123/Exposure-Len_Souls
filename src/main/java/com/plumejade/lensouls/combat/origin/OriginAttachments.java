package com.plumejade.lensouls.combat.origin;

import com.mojang.serialization.Codec;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.attribute.ModAttributes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.Holder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 玩家轻出身持久化附件与起步属性同步器。
 */
public final class OriginAttachments {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LenSouls.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<String>> PLAYER_ORIGIN =
            ATTACHMENTS.register("player_origin", () ->
                    AttachmentType.builder(() -> PlayerOrigin.NONE.id())
                            .serialize(Codec.STRING)
                            .copyOnDeath()
                            .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> ORIGIN_PROMPTED =
            ATTACHMENTS.register("origin_prompted", () ->
                    AttachmentType.builder(() -> false)
                            .serialize(Codec.BOOL)
                            .copyOnDeath()
                            .build());

    private static final ResourceLocation MOD_RONIN_ATK = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_ronin_atk");
    private static final ResourceLocation MOD_RONIN_SPD = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_ronin_spd");
    private static final ResourceLocation MOD_RONIN_DODGE = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_ronin_dodge");
    private static final ResourceLocation MOD_MECHA_ARMOR = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_mecha_armor");
    private static final ResourceLocation MOD_MECHA_TOUGHNESS = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_mecha_toughness");
    private static final ResourceLocation MOD_MECHA_ARMOR_PEN = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_mecha_armor_pen");
    private static final ResourceLocation MOD_MECHA_KB_RES = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_mecha_kb_res");
    // 旧版机兵修饰符 ID，仅用于在登录/重生/切出身时清理旧档残留
    private static final ResourceLocation MOD_MECHA_BARRAGE = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_mecha_barrage");

    public static final float MECHA_RANGED_DAMAGE_MULT = 1.15f;

    private OriginAttachments() {}

    public static void register(IEventBus modEventBus) {
        ATTACHMENTS.register(modEventBus);
    }

    public static PlayerOrigin get(Player player) {
        if (player == null) return PlayerOrigin.NONE;
        if (player.level().isClientSide()) {
            return ClientOriginCache.local();
        }
        return PlayerOrigin.byName(player.getData(PLAYER_ORIGIN.get()));
    }

    public static void set(ServerPlayer player, PlayerOrigin origin) {
        if (player == null) return;
        PlayerOrigin safe = origin == null ? PlayerOrigin.NONE : origin;
        player.setData(PLAYER_ORIGIN.get(), safe.id());
        applyBonuses(player, safe);
        sync(player);
    }

    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new OriginSyncPacket(player.getData(PLAYER_ORIGIN.get())));
    }

    public static void applyBonuses(ServerPlayer player, PlayerOrigin origin) {
        removeMod(player, Attributes.ATTACK_DAMAGE, MOD_RONIN_ATK);
        removeMod(player, Attributes.MOVEMENT_SPEED, MOD_RONIN_SPD);
        removeMod(player, ModAttributes.DODGE_CHANCE, MOD_RONIN_DODGE);
        removeMod(player, Attributes.ARMOR, MOD_MECHA_ARMOR);
        removeMod(player, Attributes.ARMOR_TOUGHNESS, MOD_MECHA_TOUGHNESS);
        removeMod(player, ModAttributes.ARMOR_PEN, MOD_MECHA_ARMOR_PEN);
        removeMod(player, Attributes.KNOCKBACK_RESISTANCE, MOD_MECHA_KB_RES);
        removeMod(player, ModAttributes.BARRAGE_DAMAGE, MOD_MECHA_BARRAGE);

        if (origin == PlayerOrigin.RONIN) {
            addMod(player, Attributes.ATTACK_DAMAGE, MOD_RONIN_ATK, 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            addMod(player, Attributes.MOVEMENT_SPEED, MOD_RONIN_SPD, 0.12, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            addMod(player, ModAttributes.DODGE_CHANCE, MOD_RONIN_DODGE, 0.05, AttributeModifier.Operation.ADD_VALUE);
        } else if (origin == PlayerOrigin.MECHA) {
            addMod(player, Attributes.ARMOR, MOD_MECHA_ARMOR, 6.0, AttributeModifier.Operation.ADD_VALUE);
            addMod(player, Attributes.ARMOR_TOUGHNESS, MOD_MECHA_TOUGHNESS, 4.0, AttributeModifier.Operation.ADD_VALUE);
            addMod(player, ModAttributes.ARMOR_PEN, MOD_MECHA_ARMOR_PEN, 0.15, AttributeModifier.Operation.ADD_VALUE);
            addMod(player, Attributes.KNOCKBACK_RESISTANCE, MOD_MECHA_KB_RES, 0.30, AttributeModifier.Operation.ADD_VALUE);
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (event.getEntity() == player) return;
        if (com.plumejade.lensouls.entity.PhantomDamageHandler.isPhantomSource(event.getSource().getDirectEntity())) return;
        if (com.plumejade.lensouls.util.PhotoProjMarker.isBarrageDamage(event.getSource())
                || com.plumejade.lensouls.barrage.BarrageArchetypeExecutor.isInBarrageDamage()) return;
        if (get(player) != PlayerOrigin.MECHA) return;
        if (!com.plumejade.lensouls.damage.RangedAttackHelper.isRanged(event.getSource())) return;
        float dmg = event.getNewDamage();
        if (dmg > 0f) {
            event.setNewDamage(dmg * MECHA_RANGED_DAMAGE_MULT);
        }
    }

    private static void removeMod(Player player, Holder<Attribute> attr, ResourceLocation id) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst != null && inst.getModifier(id) != null) inst.removeModifier(id);
    }

    private static void addMod(Player player, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) return;
        if (inst.getModifier(id) != null) inst.removeModifier(id);
        inst.addTransientModifier(new AttributeModifier(id, amount, op));
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerOrigin origin = PlayerOrigin.byName(sp.getData(PLAYER_ORIGIN.get()));
            applyBonuses(sp, origin);
            sync(sp);
            if (origin == PlayerOrigin.NONE && !sp.getData(ORIGIN_PROMPTED.get())) {
                sp.setData(ORIGIN_PROMPTED.get(), true);
                PacketDistributor.sendToPlayer(sp, new OriginOpenScreenPacket());
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerOrigin origin = PlayerOrigin.byName(sp.getData(PLAYER_ORIGIN.get()));
            applyBonuses(sp, origin);
            sync(sp);
        }
    }
}
