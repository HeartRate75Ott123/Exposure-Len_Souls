package com.plumejade.lensouls.wenjing.registry;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 文镜·机誓·秘法·a面的残响 — 分层音效注册表。
 * <p>
 * 音轨按「机誓重工 / 秘仪联邦 / 高危交互提示」三轨拆分；
 * 前期在 sounds.json 中全部绑定原版过渡占位音，后续直接替换为筛选好的 .ogg 即可生效，无需改 Java 代码。
 */
public final class WenJingSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, LenSouls.MODID);

    // ---- 机誓重工轨（枪械 / 钩锁 / 构筑 / 轨道炮 / 推进器）----
    public static final DeferredHolder<SoundEvent, SoundEvent> PISTOL_BURST = reg("wen_jing.pistol_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> PISTOL_SHOT = reg("wen_jing.pistol_shot");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHARGED_EXECUTION = reg("wen_jing.charged_execution");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAPPLE_FIRE = reg("wen_jing.grapple_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAPPLE_HIT = reg("wen_jing.grapple_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> THRUSTER_SONIC = reg("wen_jing.thruster_sonic");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLO_CONSTRUCT = reg("wen_jing.holo_construct");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAILGUN_CHARGE = reg("wen_jing.railgun_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAILGUN_FIRE = reg("wen_jing.railgun_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> CONSTRUCT_ASSEMBLE = reg("wen_jing.construct_assemble");
    public static final DeferredHolder<SoundEvent, SoundEvent> MATRIX_CANNON_SWEEP = reg("wen_jing.matrix_cannon_sweep");
    public static final DeferredHolder<SoundEvent, SoundEvent> OVERLOAD_BREAK = reg("wen_jing.overload_break");

    // ---- 秘仪联邦轨（典籍 / 几何弹幕 / 光矢 / 流光狼 / 法阵）----
    public static final DeferredHolder<SoundEvent, SoundEvent> BOOK_FLIP = reg("wen_jing.book_flip");
    public static final DeferredHolder<SoundEvent, SoundEvent> PETAL_BARRAGE_CAST = reg("wen_jing.petal_barrage_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> LANCE_CHARGE = reg("wen_jing.lance_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> LANCE_REDIRECT = reg("wen_jing.lance_redirect");
    public static final DeferredHolder<SoundEvent, SoundEvent> WOLF_SUMMON = reg("wen_jing.wolf_summon");
    public static final DeferredHolder<SoundEvent, SoundEvent> WOLF_LUNGE = reg("wen_jing.wolf_lunge");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_TELEGRAPH = reg("wen_jing.rune_telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_ERUPT = reg("wen_jing.rune_erupt");

    // ---- 高危交互提示与阶段转场 ----
    public static final DeferredHolder<SoundEvent, SoundEvent> DANGER_LOCK_DING = reg("wen_jing.danger_lock_ding");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLINK_STEP = reg("wen_jing.blink_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> METEOR_DIVE = reg("wen_jing.meteor_dive");
    public static final DeferredHolder<SoundEvent, SoundEvent> METEOR_IMPACT = reg("wen_jing.meteor_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> PHASE_SHIFT = reg("wen_jing.phase_shift");

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, path)));
    }

    private WenJingSounds() {
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
