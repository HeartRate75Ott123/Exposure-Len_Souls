package com.plumejade.lensouls.item;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.component.ModDataComponents;
import com.plumejade.lensouls.component.SoulCooldownData;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.SoulDotEffect;
import com.plumejade.lensouls.entity.BossPhantomManager;
import com.plumejade.lensouls.entity.BossPhantomType;
import com.plumejade.lensouls.timer.TimerService;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * 镜魂物品——可重复使用的元素附魔道具。
 * <p>
 * 右键激活：检测冷却 → 应用对应元素隐藏效果 → 启动冷却。
 * 冷却期间右键提示剩余时间。
 * <p>
 * <b>防火</b>：构造器里强制加 {@code FIRE_RESISTANT} 组件（见下面 super 处的注释）——
 * 镜魂是贵重消耗品，掉进岩浆/火里必须烧不掉。以后新增镜魂只要还走这个类，就自动带上。
 */
public class LensoulItem extends Item {

    private final ElementDamage element;
    private final float damageMultiplier;    // 物品自带倍率（BOSS镜魂 > 1.0）
    private final boolean applySlowness;     // 云筑魔像专属：攻击附带减速
    private final int cooldownSeconds;       // 冷却秒数（0 表示用配置默认值）
    private final boolean isBossSoul;        // 是否为 BOSS 镜魂（用于描边等标识）

    public LensoulItem(ElementDamage element, Properties properties) {
        this(element, 1.0f, false, 0, false, properties);
    }

    public LensoulItem(ElementDamage element, float damageMultiplier, boolean applySlowness, Properties properties) {
        this(element, damageMultiplier, applySlowness, 0, true, properties);
    }

    public LensoulItem(ElementDamage element, float damageMultiplier, boolean applySlowness, int cooldownSeconds, Properties properties) {
        this(element, damageMultiplier, applySlowness, cooldownSeconds, true, properties);
    }

    public LensoulItem(ElementDamage element, float damageMultiplier, boolean applySlowness, int cooldownSeconds, boolean isBossSoul, Properties properties) {
        // 镜魂一律**防火**（所有构造器最终都汇到这里，一处即全覆盖）：
        // 1.21.1 里防火不是 Item 的布尔字段而是数据组件 `DataComponents.FIRE_RESISTANT`
        // （`Item.Properties#fireResistant()` 就是 `component(FIRE_RESISTANT, Unit.INSTANCE)`），
        // 而掉落物是否免疫岩浆/火焰由 `ItemEntity#fireImmune()` 读这个组件、`Entity#lavaHurt()` 据此短路。
        super(properties.fireResistant());
        this.element = element;
        this.damageMultiplier = damageMultiplier;
        this.applySlowness = applySlowness;
        this.cooldownSeconds = cooldownSeconds;
        this.isBossSoul = isBossSoul;
    }

    @Override
    public ItemStack getDefaultInstance() {
        ItemStack stack = super.getDefaultInstance();
        // BOSS 镜魂初次设置显示名：末影守卫镜魂（末影）
        if (this.isBossSoul) {
            String elementShort = "element.lensouls." + element.getSerializedName() + ".short";
            stack.set(DataComponents.CUSTOM_NAME,
                    Component.translatable(this.getDescriptionId())
                            .append(Component.literal("（"))
                            .append(Component.translatable(elementShort))
                            .append(Component.literal("）")));
        }
        return stack;
    }

    /** 获取冷却刻数：BOSS 镜魂读自身定位原型基础冷却，其余走 Config 默认值 */
    public int getCooldownTicks() {
        BossPhantomType pt = BossPhantomType.fromDescriptionId(this.getDescriptionId());
        if (pt != null) {
            return pt.getBaseCooldownSeconds() * 20;
        }
        return (cooldownSeconds > 0 ? cooldownSeconds : Config.DEFAULT_COOLDOWN.get()) * 20;
    }

    /** 获取受玩家 {@link ModAttributes#PHANTOM_COOLDOWN} 缩放后的冷却刻数（保底 20 tick） */
    public int getCooldownTicks(Player player) {
        int base = getCooldownTicks();
        if (player == null) return base;
        double mult = player.getAttributeValue(ModAttributes.PHANTOM_COOLDOWN);
        return Math.max(20, (int) Math.round(base * mult));
    }

    public ElementDamage getElement() {
        return element;
    }

    public float getDamageMultiplier() {
        return damageMultiplier;
    }

    public boolean shouldApplySlowness() {
        return applySlowness;
    }

    /** 是否 BOSS 专属镜魂（到期提示与激活提示用它区分「具体镜魂名」与「元素通用名」） */
    public boolean isBossSoul() {
        return isBossSoul;
    }

    /**
     * 根据物品倍率返回对应 amplifier 等级。
     * 利用原版效果机制：高 amplifier 不会被低 amplifier 覆盖。
     * 升级后的镜魂从 CustomData 读取等级。
     */
    public int getAmplifier(ItemStack stack) {
        return com.plumejade.lensouls.handler.AnvilUpgradeHandler.getAmplifier(stack);
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, Player player, @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.consume(stack);
        }

        UUID playerId = player.getUUID();
        String soulId = element.getSerializedName();
        String itemUuid = getOrCreateItemId(stack);
        String cooldownId = "soul_item_" + itemUuid;
        TimerService timer = TimerService.getInstance();


        // ---- 冷却检测（TimerService 内存 + CustomData 持久化双源） ----
        boolean onCooldown = timer.isActive(playerId, cooldownId);
        if (!onCooldown) {
            // TimerService 无记录时，查物品 CustomData（跨重启持久化）
            CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
            if (cd != null) {
                CompoundTag cdTag = cd.copyTag();
                if (cdTag.contains("SoulCooldownEnd")) {
                    long end = cdTag.getLong("SoulCooldownEnd");
                    long remaining = end - level.getGameTime();
                    if (remaining > 0) {
                        timer.start(playerId, cooldownId, remaining);
                        onCooldown = true;
                    }
                }
            }
        }
        if (onCooldown) {
            long remainingSec = timer.getRemainingTicks(playerId, cooldownId) / 20;
            player.displayClientMessage(
                    Component.translatable("message.lensouls.soul_cooldown", remainingSec), true);
            return InteractionResultHolder.consume(stack);
        }

        // ---- BOSS 镜魂：先检查并发上限，达上限不进冷却 ----
        BossPhantomType phantomType = BossPhantomType.fromDescriptionId(stack.getDescriptionId());
        if (phantomType != null && phantomType.isModLoaded() && player instanceof ServerPlayer sp
                && !BossPhantomManager.getInstance().canSummonAnother(sp)) {
            int max = (int) Math.max(1, Math.floor(sp.getAttributeValue(ModAttributes.PHANTOM_MAX_ACTIVE)));
            sp.displayClientMessage(
                    Component.translatable("message.lensouls.phantom_limit_reached", max), true);
            return InteractionResultHolder.consume(stack);
        }

        // ---- 启动冷却（独立于效果，低级启用后也进入冷却） ----
        int cooldownTicks = getCooldownTicks(player);
        timer.start(playerId, cooldownId, cooldownTicks);
        long endTime = level.getGameTime() + cooldownTicks;
        // 写入 SoulCooldownData 组件（tooltip 显示用，不依赖持久化）
        stack.set(ModDataComponents.SOUL_COOLDOWN.get(),
                new SoulCooldownData(endTime, cooldownTicks));
        // 写入 CustomData（vanilla 组件，跨游戏重启持久化）
        CompoundTag cdTag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        cdTag.putLong("SoulCooldownEnd", endTime);
        cdTag.putInt("SoulCooldownDur", cooldownTicks);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(cdTag));

        // ---- BOSS 镜魂：走虚影幻灵序列 ----
        if (phantomType != null && phantomType.isModLoaded() && player instanceof ServerPlayer serverPlayer) {
            String descId = stack.getDescriptionId();
            int amplifier = getAmplifier(stack);
            BossPhantomManager.getInstance().startPhantom(serverPlayer, phantomType, descId, amplifier);

            // 反馈：虚影已降临
            Component soulDisplay = Component.translatable(descId);
            player.sendSystemMessage(
                    Component.translatable("message.lensouls.phantom_start", soulDisplay));
        } else {
            // ---- 基础镜魂 / BOSS 模组未加载：直接施加效果 ----
            applyElementEffect(player, stack);
        }
        return InteractionResultHolder.consume(stack);
    }

    // ========== 冷却视觉条（灰色耐久条，仅客户端渲染） ==========

    @Override
    public boolean isBarVisible(ItemStack stack) {
        SoulCooldownData cool = stack.get(ModDataComponents.SOUL_COOLDOWN.get());
        if (cool == null) return false;
        // 冷却结束后隐藏耐久条（避免显示满格黑条）
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc.level != null && cool.remainingTicks(mc.level.getGameTime()) > 0;
        } catch (NoClassDefFoundError ignored) {
            return true; // 服务端默认显示
        }
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        SoulCooldownData cool = stack.get(ModDataComponents.SOUL_COOLDOWN.get());
        if (cool == null) return 0;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null) return 13;
            long remaining = cool.remainingTicks(mc.level.getGameTime());
            if (remaining > 0) {
                return Math.round(13.0f * (cool.duration() - remaining) / cool.duration());
            }
        } catch (NoClassDefFoundError ignored) {}
        return 0;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x44CC44; // 绿色
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
            @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltipComponents, flag);

        // ---- 元素活性等级（绿字） ----
        int soulLevel = com.plumejade.lensouls.handler.AnvilUpgradeHandler.getSoulLevel(stack);
        String elementKey = "element.lensouls." + this.element.getSerializedName() + ".short";
        tooltipComponents.add(Component.translatable(elementKey)
                .append(Component.literal(" " + toRoman(soulLevel)))
                .copy().withStyle(net.minecraft.ChatFormatting.GREEN));

        // ---- 使用提示（始终显示） ----
        tooltipComponents.add(Component.translatable("item.lensouls.soul.use_hint"));

        // ---- BOSS 镜魂额外特效与定位原型提示 ----
        if (this.damageMultiplier > 1.0f || this.applySlowness || this.cooldownSeconds > 0) {
            tooltipComponents.add(Component.translatable("item.lensouls.soul.boss_hint")
                    .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        }
        BossPhantomType pt = BossPhantomType.fromDescriptionId(stack.getDescriptionId());
        if (pt != null) {
            tooltipComponents.add(Component.translatable(
                    "tooltip.lensouls.phantom.meta",
                    Component.translatable(pt.getRole().translationKey()),
                    pt.getTier().name(),
                    pt.getBaseDurationSeconds(),
                    pt.getBaseCooldownSeconds()));
        }

        // ---- 冷却提示（有冷却时显示） ----
        SoulCooldownData cool = stack.get(ModDataComponents.SOUL_COOLDOWN.get());
        if (cool != null) {
            Level level = context.level();
            if (level != null) {
                long remaining = cool.remainingTicks(level.getGameTime());
                if (remaining > 0) {
                    int seconds = (int) ((remaining + 19) / 20);
                    tooltipComponents.add(
                            Component.translatable("message.lensouls.soul_cooldown", seconds)
                                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
                }
            }
        }
    }

    /** 获取或生成该物品的唯一标识 UUID（存于 CustomData），用于独立冷却判断 */
    public static String getOrCreateItemId(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String id;
        if (tag.contains("SoulItemId")) {
            id = tag.getString("SoulItemId");
        } else {
            id = UUID.randomUUID().toString();
            tag.putString("SoulItemId", id);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        return id;
    }

    /** 读取物品 UUID（不存在返回 null，不写入） */
    public static String getItemId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        return tag.contains("SoulItemId") ? tag.getString("SoulItemId") : null;
    }

    /** 右键激活时施加的效果 Holder（镜魂 DoT 增益，与照片活性的灌注效果分离） */
    public Holder<MobEffect> getEffectHolder() {
        return SoulDotEffect.getEffectForElement(element);
    }

    /**
     * 直接施加镜魂 DoT 增益（基础镜魂 / BOSS 模组未加载时的降级路径）。
     * 替代原元素灌注效果：增益期间攻击命中附加 DoT（见 SoulDotHandler），
     * BOSS 镜魂激活同时是描边信号（见 BossOutlineColors）。
     */
    public void applyElementEffect(Player player, ItemStack stack) {
        int amplifier = getAmplifier(stack);
        Holder<MobEffect> effectHolder = getEffectHolder();
        int durationTicks = Config.DEFAULT_DURATION.get() * 20;
        // 记录镜魂数据（BOSS 镜魂存 descId，供描边判定、DoT ×2 与到期提示；减速标记供 DamageHandler）
        String descId = this.isBossSoul ? stack.getDescriptionId() : null;
        // 统一入口：低等级激活（原版不会覆盖现有效果）时不冲掉正在生效的高等级 BOSS 镜魂来源
        SoulDotEffect.applySoulEffect(player, effectHolder, this.element, amplifier, durationTicks,
                this.applySlowness, descId);

        Component soulDisplay = this.isBossSoul
                ? Component.translatable(stack.getDescriptionId())
                : Component.translatable("element.lensouls." + element.getSerializedName());
        player.sendSystemMessage(
                Component.translatable("message.lensouls.soul_activated", soulDisplay));
    }

    /** 1→I, 2→II, ..., 5→V */
    private static String toRoman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}
