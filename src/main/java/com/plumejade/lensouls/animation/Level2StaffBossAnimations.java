package com.plumejade.lensouls.animation;

import software.bernie.geckolib.animation.RawAnimation;

/**
 * 重制版 N公司2级员工动画常量（对齐 {@code level2_staff_boss.animation.json}）。
 * <p>
 * 彻底弃用旧版 {@code walk}：移动仅采用守门人式慢撤步/侧撤步、滑步、冲步与瞬移。
 */
public final class Level2StaffBossAnimations {
    private Level2StaffBossAnimations() {}

    public static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    public static final RawAnimation IDLE_TWITCH = RawAnimation.begin().thenLoop("idle_twitch");
    public static final RawAnimation STRAFE_BACK = RawAnimation.begin().thenLoop("strafe_back");
    public static final RawAnimation STRAFE_LEFT = RawAnimation.begin().thenLoop("strafe_left");
    public static final RawAnimation STRAFE_RIGHT = RawAnimation.begin().thenLoop("strafe_right");
    public static final RawAnimation DASH_PURSUIT = RawAnimation.begin().thenPlayAndHold("dash_pursuit");
    public static final RawAnimation SLIDE_STEP = RawAnimation.begin().thenPlayAndHold("slide_step");
    public static final RawAnimation CORNER_POINT = RawAnimation.begin().thenPlayAndHold("corner_point");
    public static final RawAnimation WEIGHTED_BASH = RawAnimation.begin().thenPlayAndHold("weighted_bash");
    public static final RawAnimation ENFRAME_SUBJECT = RawAnimation.begin().thenPlayAndHold("enframe_subject");
    public static final RawAnimation SNAPSHOT_COUNTER = RawAnimation.begin().thenPlayAndHold("snapshot_counter");
    public static final RawAnimation PHASE2_SPLIT = RawAnimation.begin().thenPlayAndHold("phase2_split");
    public static final RawAnimation CLONE_EMERGE = RawAnimation.begin().thenPlayAndHold("clone_emerge");
    public static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");

    public static RawAnimation byName(String name) {
        if (name == null || name.isEmpty()) return IDLE;
        return switch (name) {
            case "idle_twitch" -> IDLE_TWITCH;
            case "strafe_back" -> STRAFE_BACK;
            case "strafe_left" -> STRAFE_LEFT;
            case "strafe_right" -> STRAFE_RIGHT;
            case "dash_pursuit" -> DASH_PURSUIT;
            case "slide_step" -> SLIDE_STEP;
            case "corner_point" -> CORNER_POINT;
            case "weighted_bash" -> WEIGHTED_BASH;
            case "enframe_subject" -> ENFRAME_SUBJECT;
            case "snapshot_counter" -> SNAPSHOT_COUNTER;
            case "phase2_split" -> PHASE2_SPLIT;
            case "clone_emerge" -> CLONE_EMERGE;
            case "death" -> DEATH;
            default -> IDLE;
        };
    }

    /** 时长（tick）常量，与 JSON 动画长度严格对齐。 */
    public static final int TICKS_DASH = 9;
    public static final int TICKS_SLIDE = 8;
    public static final int TICKS_CORNER_POINT = 21;
    public static final int TICKS_WEIGHTED_BASH = 29;
    public static final int TICKS_ENFRAME = 59;     // 0.50s 旋斩 -> 0.55s..2.37s 蓄焦(1.82s) -> 2.38s 快门爆发!
    public static final int TICKS_SNAPSHOT = 23;
    public static final int TICKS_SPLIT = 36;
    public static final int TICKS_EMERGE = 19;
}
