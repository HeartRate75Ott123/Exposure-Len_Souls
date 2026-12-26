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

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_HIT1 =
            SOUNDS.register("level2_staff.hit1", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.hit1")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_HIT2 =
            SOUNDS.register("level2_staff.hit2", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.hit2")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL2_STAFF_HIT3 =
            SOUNDS.register("level2_staff.hit3", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "level2_staff.hit3")));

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

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
