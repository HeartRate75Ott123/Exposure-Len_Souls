package com.plumejade.lensouls.sound;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, LenSouls.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_SHOOT =
            SOUNDS.register("gun.shoot", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "gun.shoot")));

    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_MODE_CHANGE =
            SOUNDS.register("gun.mode_change", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "gun.mode_change")));

    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_BULLET_CHANGE =
            SOUNDS.register("gun.bullet_change", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "gun.bullet_change")));

    public static final DeferredHolder<SoundEvent, SoundEvent> GRAVITY_SHOOT =
            SOUNDS.register("gravity.shoot", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "gravity.shoot")));

    public static final DeferredHolder<SoundEvent, SoundEvent> TOUGHNESS_CHANGE =
            SOUNDS.register("boss.toughness_change", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "boss.toughness_change")));

    public static final DeferredHolder<SoundEvent, SoundEvent> TOUGHNESS_GOLD =
            SOUNDS.register("boss.toughness_gold", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "boss.toughness_gold")));

    public static final DeferredHolder<SoundEvent, SoundEvent> TOUGHNESS_BREAK =
            SOUNDS.register("boss.toughness_break", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "boss.toughness_break")));

    public static final DeferredHolder<SoundEvent, SoundEvent> TOUGHNESS_FAIL =
            SOUNDS.register("boss.toughness_fail", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "boss.toughness_fail")));

    public static final DeferredHolder<SoundEvent, SoundEvent> HEAL_USE =
            SOUNDS.register("heal.use", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "heal.use")));

    /** 经验罐头开罐音（素材：用户裁好的开罐片段，1.59s） */
    public static final DeferredHolder<SoundEvent, SoundEvent> EXPERIENCE_CAN_OPEN =
            SOUNDS.register("experience_can.open", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "experience_can.open")));

    /** 时空回溯音效（前摇开始时在触发者客户端本地播，1.65s） */
    public static final DeferredHolder<SoundEvent, SoundEvent> TEMPORAL_RECALL =
            SOUNDS.register("temporal_recall", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "temporal_recall")));

    /** 时间定格成功冻住目标时的音效（只给触发者本地播，3.45s） */
    public static final DeferredHolder<SoundEvent, SoundEvent> TIME_FREEZE =
            SOUNDS.register("time_freeze", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "time_freeze")));

    // ========== N公司2级员工 Boss 音效 ==========

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_CAMERA_SHOOT =
            SOUNDS.register("level2_staff.camera_shoot", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.camera_shoot")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_BGM =
            SOUNDS.register("level2_staff.bgm", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.bgm")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_LABYRINTH_BGM =
            SOUNDS.register("level2_staff.labyrinth_bgm", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.labyrinth_bgm")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_CAMERA_CHARGE =
            SOUNDS.register("level2_staff.camera_charge", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.camera_charge")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_CAMERA_SHOT =
            SOUNDS.register("level2_staff.camera_shot", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.camera_shot")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_COIN_HEADS =
            SOUNDS.register("level2_staff.coin_heads", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.coin_heads")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_STEEL_SLAM_1 =
            SOUNDS.register("level2_staff.steel_slam_1", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.steel_slam_1")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_STEEL_SLAM_2 =
            SOUNDS.register("level2_staff.steel_slam_2", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.steel_slam_2")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_NAIL_THROW_A =
            SOUNDS.register("level2_staff.nail_throw_a", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.nail_throw_a")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_SWING_MISS =
            SOUNDS.register("level2_staff.swing_miss", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.swing_miss")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_QUICK_SNAP_1 =
            SOUNDS.register("level2_staff.quick_snap_1", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.quick_snap_1")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_QUICK_SNAP_2 =
            SOUNDS.register("level2_staff.quick_snap_2", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.quick_snap_2")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_PASSIVE =
            SOUNDS.register("level2_staff.passive", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.passive")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_BLOOD_BOOM =
            SOUNDS.register("level2_staff.blood_boom", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.blood_boom")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_DODGE =
            SOUNDS.register("level2_staff.dodge", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.dodge")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_DASH =
            SOUNDS.register("level2_staff.dash", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.dash")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_JUMP =
            SOUNDS.register("level2_staff.jump", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.jump")));

    // ========== 白雾测绘 UI 交互微音效（Wyzowl SFX Kit） ==========

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_HOVER =
            SOUNDS.register("ui.survey.hover", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.hover")));

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_TAP =
            SOUNDS.register("ui.survey.tap", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.tap")));

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_CONFIRM =
            SOUNDS.register("ui.survey.confirm", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.confirm")));

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_TOGGLE_ON =
            SOUNDS.register("ui.survey.toggle_on", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.toggle_on")));

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_TOGGLE_OFF =
            SOUNDS.register("ui.survey.toggle_off", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.toggle_off")));

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_SWITCH =
            SOUNDS.register("ui.survey.switch", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.switch")));

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_OPEN =
            SOUNDS.register("ui.survey.open", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.open")));

    public static final DeferredHolder<SoundEvent, SoundEvent> UI_SURVEY_CLOSE =
            SOUNDS.register("ui.survey.close", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ui.survey.close")));

    // 虚与实与浪人剑技
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_SWITCH = registerSound("xuyushi.switch");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_SWITCH_RED_MELEE = registerSound("xuyushi.switch_red_melee");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_SWITCH_RED_BOW = registerSound("xuyushi.switch_red_bow");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_SWITCH_RED_GUN = registerSound("xuyushi.switch_red_gun");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_SWITCH_BLUE_MELEE = registerSound("xuyushi.switch_blue_melee");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_SHIELD_OPEN = registerSound("xuyushi.shield_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_PERFECT_PARRY = registerSound("xuyushi.perfect_parry");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_SHIELD_HIT = registerSound("xuyushi.shield_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_BUFF_GAIN = registerSound("xuyushi.buff_gain");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_BUFF_HIT = registerSound("xuyushi.buff_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> XYS_GUN_IMPACT = registerSound("xuyushi.gun_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_POWER_CHARGE = registerSound("ronin.power_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_PERFECT_WINDOW = registerSound("ronin.perfect_window");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_POWER_MISS = registerSound("ronin.power_miss");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_POWER_HIT = registerSound("ronin.power_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_POWER_PERFECT_HIT = registerSound("ronin.power_perfect_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_SWIFT_WIND = registerSound("ronin.swift_wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_SWIFT_HIT = registerSound("ronin.swift_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> RONIN_STANCE_BREAK = registerSound("ronin.stance_break");

    private static DeferredHolder<SoundEvent, SoundEvent> registerSound(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, path)));
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
