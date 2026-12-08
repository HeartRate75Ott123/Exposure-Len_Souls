package com.plumejade.lensouls.jicanggui.registry;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 季沧癸重制版音效注册表。
 * <ul>
 *   <li>全部 30 个独立战斗音效已转码为标准单声道 Ogg Vorbis 放于 {@code sounds/jicanggui/}；</li>
 *   <li>统一战斗曲 {@code bgm_boss}（两阶段贯通不切曲）与结构靠近曲 {@code bgm_structure} 为立体声 Ogg；</li>
 *   <li>受击与击败音效在实体中直接调用原版 {@code SoundEvents.WITHER_HURT} 与 {@code SoundEvents.ENDER_DRAGON_DEATH}。</li>
 * </ul>
 */
public final class JicangguiSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, LenSouls.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> SWING_GREEN = reg("jicanggui.swing_green");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWING_FLAME = reg("jicanggui.swing_flame");
    public static final DeferredHolder<SoundEvent, SoundEvent> THRUST = reg("jicanggui.thrust");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARM_SWING = reg("jicanggui.arm_swing");
    public static final DeferredHolder<SoundEvent, SoundEvent> DASH = reg("jicanggui.dash");
    public static final DeferredHolder<SoundEvent, SoundEvent> LEAP = reg("jicanggui.leap");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLAM = reg("jicanggui.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLAME_JET = reg("jicanggui.flame_jet");
    public static final DeferredHolder<SoundEvent, SoundEvent> THROW_DART = reg("jicanggui.throw_dart");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAB_WARN = reg("jicanggui.grab_warn");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAB_HIT = reg("jicanggui.grab_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRAB_MISS = reg("jicanggui.grab_miss");
    public static final DeferredHolder<SoundEvent, SoundEvent> PARRY_STANCE = reg("jicanggui.parry_stance");
    public static final DeferredHolder<SoundEvent, SoundEvent> PARRY_SUCCESS = reg("jicanggui.parry_success");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZONE_TELEGRAPH = reg("jicanggui.zone_telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> ICE_SPIKE_SINGLE = reg("jicanggui.ice_spike_single");
    public static final DeferredHolder<SoundEvent, SoundEvent> ICE_SPIKE_WAVE = reg("jicanggui.ice_spike_wave");
    public static final DeferredHolder<SoundEvent, SoundEvent> ICE_FREEZE = reg("jicanggui.ice_freeze");
    public static final DeferredHolder<SoundEvent, SoundEvent> ICE_SHATTER = reg("jicanggui.ice_shatter");

    public static final DeferredHolder<SoundEvent, SoundEvent> BGM_BOSS = reg("jicanggui.bgm_boss");
    public static final DeferredHolder<SoundEvent, SoundEvent> BGM_STRUCTURE = reg("jicanggui.bgm_structure");

    private JicangguiSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, path)));
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
