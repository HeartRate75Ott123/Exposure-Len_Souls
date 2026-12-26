package com.plumejade.lensouls.animation;

import software.bernie.geckolib.animation.RawAnimation;

/**
 * 重制版 N公司2级员工动画常量（对齐 {@code level2_staff_boss.animation.json}，共 18 条）。
 * <p>
 * 彻底移除慢速循环碎步 {@code strafe_*}；新增对话抽搐转战斗衔接 {@code combat_intro}，
 * {@code idle} 对齐战斗准备架势首尾，并独立拆分中远程尖钉甩射（{@code spike_hit} / {@code spike_hit2}）
 * 与三段式聚焦拍摄（{@code enframe_subject}）。
 */
public final class Level2StaffBossAnimations {
    private Level2StaffBossAnimations() {}

    public static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    public static final RawAnimation IDLE_TWITCH = RawAnimation.begin().thenLoop("idle_twitch");
    public static final RawAnimation COMBAT_INTRO = RawAnimation.begin().thenPlayAndHold("combat_intro");
    public static final RawAnimation SLIDE_BACK = RawAnimation.begin().thenPlayAndHold("slide_back");
    public static final RawAnimation SLIDE_LEFT = RawAnimation.begin().thenPlayAndHold("slide_left");
    public static final RawAnimation SLIDE_RIGHT = RawAnimation.begin().thenPlayAndHold("slide_right");
    public static final RawAnimation FLASH_LEFT = RawAnimation.begin().thenPlayAndHold("flash_left");
    public static final RawAnimation FLASH_RIGHT = RawAnimation.begin().thenPlayAndHold("flash_right");
    public static final RawAnimation DASH_PURSUIT = RawAnimation.begin().thenPlayAndHold("dash_pursuit");
    public static final RawAnimation CORNER_POINT = RawAnimation.begin().thenPlayAndHold("corner_point");
    public static final RawAnimation WEIGHTED_BASH = RawAnimation.begin().thenPlayAndHold("weighted_bash");
    public static final RawAnimation SPIKE_HIT = RawAnimation.begin().thenPlayAndHold("spike_hit");
    public static final RawAnimation SPIKE_HIT2 = RawAnimation.begin().thenPlayAndHold("spike_hit2");
    public static final RawAnimation ENFRAME_SUBJECT = RawAnimation.begin().thenPlayAndHold("enframe_subject");
    public static final RawAnimation SNAPSHOT_COUNTER = RawAnimation.begin().thenPlayAndHold("snapshot_counter");
    public static final RawAnimation PHASE2_SPLIT = RawAnimation.begin().thenPlayAndHold("phase2_split");
    public static final RawAnimation CLONE_EMERGE = RawAnimation.begin().thenPlayAndHold("clone_emerge");
    public static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");

    public static RawAnimation byName(String name) {
        if (name == null || name.isEmpty()) return IDLE;
        return switch (name) {
            case "idle_twitch" -> IDLE_TWITCH;
            case "combat_intro" -> COMBAT_INTRO;
            case "slide_back" -> SLIDE_BACK;
            case "slide_left" -> SLIDE_LEFT;
            case "slide_right" -> SLIDE_RIGHT;
            case "flash_left" -> FLASH_LEFT;
            case "flash_right" -> FLASH_RIGHT;
            case "dash_pursuit" -> DASH_PURSUIT;
            case "corner_point" -> CORNER_POINT;
            case "weighted_bash" -> WEIGHTED_BASH;
            case "spike_hit" -> SPIKE_HIT;
            case "spike_hit2" -> SPIKE_HIT2;
            case "enframe_subject" -> ENFRAME_SUBJECT;
            case "snapshot_counter" -> SNAPSHOT_COUNTER;
            case "phase2_split" -> PHASE2_SPLIT;
            case "clone_emerge" -> CLONE_EMERGE;
            case "death" -> DEATH;
            default -> IDLE;
        };
    }

    /** 时长（tick）常量，与 JSON 动画长度严格对齐（20 tick = 1.00s）。 */
    public static final int TICKS_COMBAT_INTRO = 14; // 0.70s (抽搐余颤 -> 血浆爆裂定格 -> 甩包入战备)
    public static final int TICKS_DASH = 14;         // 0.70s
    public static final int TICKS_FLASH = 25;        // 1.225s (原 0.70s × 1.75，长距离爆发侧闪大位移)
    public static final int TICKS_SLIDE = 12;        // 0.60s (slide_back / slide_left / slide_right)
    public static final int TICKS_CORNER_POINT = 24; // 1.20s
    public static final int TICKS_WEIGHTED_BASH = 38;// 1.90s
    public static final int TICKS_SPIKE_HIT = 18;    // 0.90s (正面快甩单发尖钉，tick 9 释放)
    public static final int TICKS_SPIKE_HIT2 = 21;   // 1.05s (旋身反手二连甩出，tick 7 / tick 14 释放)
    public static final int TICKS_ENFRAME = 40;      // 2.00s (0.00-0.35s 举镜 -> 0.35-1.45s 活体蓄焦 -> tick 29 快门爆发)
    public static final int TICKS_SNAPSHOT = 23;     // 1.15s
    public static final int TICKS_SPLIT = 32;        // 1.60s
    public static final int TICKS_EMERGE = 19;       // 0.95s

    // One impulse per planted step. The final zero is intentional braking.
    public static double speed(String name, int tick) {
        // flash_left / flash_right: 1.225s (25t) 舒展爆发大位移（tick 3 起蹬 -> tick 4..9 远距高速侧闪 -> tick 10..11 接地急刹）
        if (name.startsWith("flash_")) return switch (tick) {
            case 3 -> .45; case 4 -> 1.35; case 5 -> 1.85; case 6 -> 1.95;
            case 7 -> 1.75; case 8 -> 1.40; case 9 -> .95; case 10 -> .52; case 11 -> .22; default -> 0;
        };
        if (name.startsWith("slide_")) return switch (tick) {
            case 2 -> .24; case 3 -> .78; case 4 -> 1.05; case 5 -> .85; case 6 -> .48; case 7 -> .18; default -> 0;
        };
        if (name.equals("dash_pursuit")) return switch (tick) {
            case 2 -> .16; case 3 -> 1.28; case 4 -> 1.92; case 5 -> 1.76;
            case 6 -> 1.16; case 7 -> .54; case 8 -> .14; default -> 0;
        };
        return 0;
    }

    /** 身体朝向锁定区间：仅在近战挥击中段或远程爆发后坐瞬间锁定，避免瞄准/蓄焦阶段僵硬朝空气发射。 */
    public static boolean committed(String action, int t) {
        return switch (action) {
            case "weighted_bash" -> t >= 6 && t <= 11 || t >= 16 && t <= 21 || t >= 24 && t <= 32;
            case "corner_point" -> t >= 4 && t <= 9 || t >= 13 && t <= 18;
            case "spike_hit" -> t >= 9 && t <= 12;
            case "spike_hit2" -> t >= 7 && t <= 9 || t >= 14 && t <= 17;
            case "enframe_subject" -> t >= 29 && t <= 33;
            case "snapshot_counter" -> t >= 9 && t <= 13;
            default -> false;
        };
    }

    /** 远程瞄准/蓄焦高频追踪窗口：此区间身体与头部高角速度紧咬目标，彻底消除“朝空气放炮”的呆滞感。 */
    public static boolean isAimTracking(String action, int t) {
        return switch (action) {
            case "enframe_subject" -> t >= 0 && t <= 28;
            case "snapshot_counter" -> t >= 0 && t <= 8;
            case "spike_hit" -> t >= 0 && t <= 8;
            case "spike_hit2" -> (t >= 0 && t <= 6) || (t >= 10 && t <= 13);
            default -> false;
        };
    }
}
