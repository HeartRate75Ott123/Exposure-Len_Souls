package com.plumejade.lensouls.wenjing.mirage;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import java.util.function.Function;

public final class MirageGuide extends PathfinderMob implements GeoEntity {
    public static final RawAnimation MIRAGE_IDLE = RawAnimation.begin().thenLoop("mirage_idle");
    public static final RawAnimation BACKPACK_EQUIP = RawAnimation.begin().thenPlayAndHold("mirage_backpack_equip");
    public static final RawAnimation CUTSCENE_PACE = RawAnimation.begin().thenLoop("mirage_cutscene_pace");
    public static final RawAnimation CUTSCENE_CQC = RawAnimation.begin().thenPlayAndHold("mirage_cutscene_cqc");
    public static final RawAnimation MARTIAL_COMBO_A = RawAnimation.begin().thenPlayAndHold("mirage_martial_combo_a");
    public static final RawAnimation MARTIAL_ROUNDHOUSE = RawAnimation.begin().thenPlayAndHold("mirage_martial_roundhouse");
    public static final RawAnimation MARTIAL_SWEEP = RawAnimation.begin().thenPlayAndHold("mirage_martial_sweep");
    public static final RawAnimation MARTIAL_KNEE_PALM = RawAnimation.begin().thenPlayAndHold("mirage_martial_knee_palm");
    public static final RawAnimation MARTIAL_PARRY_COUNTER = RawAnimation.begin().thenPlayAndHold("mirage_martial_parry_counter");
    public static final RawAnimation CUTSCENE_DRAW = RawAnimation.begin().thenPlayAndHold("mirage_cutscene_draw");
    public static final RawAnimation CUTSCENE_KICK = RawAnimation.begin().thenPlayAndHold("mirage_cutscene_kick");
    public static final RawAnimation CUTSCENE_TO_COMBAT = RawAnimation.begin().thenPlayAndHold("mirage_cutscene_to_combat");
    public static final RawAnimation BLINK_Z = RawAnimation.begin().thenPlayAndHold("blink_z");
    public static final RawAnimation MOVE_HOVER = RawAnimation.begin().thenLoop("move_hover");
    public static final RawAnimation GUN_BURST = RawAnimation.begin().thenPlayAndHold("gun_burst");
    public static final RawAnimation CAST_BARRAGE = RawAnimation.begin().thenLoop("cast_barrage");
    public static final RawAnimation GRAPPLE_VAULT = RawAnimation.begin().thenPlayAndHold("grapple_vault");

    public record AnimCue(int cueId, RawAnimation anim, float speed) {
        public AnimCue(int cueId, RawAnimation anim) { this(cueId, anim, 1.0f); }
    }

    /** Client-side hook supplied by MirageClient so MirageGuide remains server-safe. */
    public static Function<MirageGuide, AnimCue> clientCueResolver = e -> new AnimCue(0, MIRAGE_IDLE);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int lastCueId = -1;

    public MirageGuide(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
        setInvulnerable(true);
        setSilent(true);
    }

    @Override public boolean hurt(DamageSource source, float n) { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public void push(Entity other) {}
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeLeashed() { return false; }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) MirageServer.open(p, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "mirage_ctrl", 4, state -> {
            AnimCue cue = level().isClientSide ? clientCueResolver.apply(this) : new AnimCue(0, MIRAGE_IDLE);
            if (cue.cueId() != lastCueId) {
                lastCueId = cue.cueId();
                // Smooth 0.35s blend when raising/opening the floating grimoire (cueId 18) or settling into combat (22),
                // snappy 0.10s blend on gun_burst / grapple_vault so first shot aligns strictly to raised pistol muzzle,
                // crisp 0.20s blend on martial moves, and ultra-snappy 0.05s snap on blink/kick!
                int blendTicks = (cue.anim() == CAST_BARRAGE || cue.anim() == CUTSCENE_TO_COMBAT) ? 7
                        : (cue.anim() == GUN_BURST || cue.anim() == GRAPPLE_VAULT) ? 2
                        : (cue.anim() == BLINK_Z || cue.anim() == CUTSCENE_KICK) ? 1 : 4;
                state.getController().transitionLength(blendTicks);
                state.getController().forceAnimationReset();
            }
            state.setControllerSpeed(cue.speed());
            state.setAnimation(cue.anim());
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
