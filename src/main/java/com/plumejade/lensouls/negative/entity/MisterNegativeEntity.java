package com.plumejade.lensouls.negative.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 底片先生战斗本体，使用卷发版持剑模型。
 * <p>
 * 阶段与遭遇状态同步字段均为本实体自有 {@link SynchedEntityData} 槽位，不修改原版实体。
 */
public class MisterNegativeEntity extends Monster implements GeoEntity {

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);

    public enum Phase {
        PHASE_1_AFTERIMAGE,
        PHASE_2_DEVELOP;

        public static Phase fromOrdinal(int ordinal) {
            Phase[] vals = values();
            return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : PHASE_1_AFTERIMAGE;
        }
    }

    public enum EncounterState {
        IDLE,
        INTRO,
        FIGHT_P1,
        PHASE_TRANSITION,
        FIGHT_P2,
        FINALE,
        RETREAT;

        public static EncounterState fromOrdinal(int ordinal) {
            EncounterState[] vals = values();
            return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : IDLE;
        }

        public boolean isProtected() {
            return this == INTRO || this == PHASE_TRANSITION || this == FINALE || this == RETREAT;
        }
    }

    public enum MoveId {
        NONE,
        A1_FRACTURE,
        A2_WAIST_SWEEP,
        A3_THRUST,
        A4_BACKHAND,
        A5_REPULSE,
        A6_STAMP,
        B1_MISPRINT,
        B2_AFTERIMAGE,
        B3_INVOCATION,
        B4_BACKWASH,
        B5_TWIN_TRENCH,
        B6_FINAL_ROLL;

        public static MoveId fromOrdinal(int ordinal) {
            MoveId[] vals = values();
            return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : NONE;
        }
    }

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(MisterNegativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ENCOUNTER_STATE =
            SynchedEntityData.defineId(MisterNegativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MOVE_ID =
            SynchedEntityData.defineId(MisterNegativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MOVE_TICK =
            SynchedEntityData.defineId(MisterNegativeEntity.class, EntityDataSerializers.INT);

    private static final String TAG_HALF_HEALTH_CROSSED = "HalfHealthCrossed";
    private static final String TAG_PHASE = "NegativePhase";

    /** 单调阶段标记：一旦越过 50% 血线永不回退。 */
    private boolean halfHealthCrossed;

    public MisterNegativeEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 0;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 0, state -> state.setAndContinue(IDLE)));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 600.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.ATTACK_DAMAGE, 12.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.75D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE, Phase.PHASE_1_AFTERIMAGE.ordinal());
        builder.define(DATA_ENCOUNTER_STATE, EncounterState.IDLE.ordinal());
        builder.define(DATA_MOVE_ID, MoveId.NONE.ordinal());
        builder.define(DATA_MOVE_TICK, 0);
    }

    public Phase getPhase() {
        return Phase.fromOrdinal(this.entityData.get(DATA_PHASE));
    }

    public void setPhase(Phase phase) {
        this.entityData.set(DATA_PHASE, phase.ordinal());
        if (phase == Phase.PHASE_2_DEVELOP) {
            this.halfHealthCrossed = true;
        }
    }

    public EncounterState getEncounterState() {
        return EncounterState.fromOrdinal(this.entityData.get(DATA_ENCOUNTER_STATE));
    }

    public void setEncounterState(EncounterState state) {
        this.entityData.set(DATA_ENCOUNTER_STATE, state.ordinal());
    }

    public MoveId getMoveId() {
        return MoveId.fromOrdinal(this.entityData.get(DATA_MOVE_ID));
    }

    public void setMoveId(MoveId moveId) {
        this.entityData.set(DATA_MOVE_ID, moveId.ordinal());
    }

    public int getMoveTick() {
        return this.entityData.get(DATA_MOVE_TICK);
    }

    public void setMoveTick(int tick) {
        this.entityData.set(DATA_MOVE_TICK, Math.max(0, tick));
    }

    public boolean isHalfHealthCrossed() {
        return this.halfHealthCrossed;
    }

    public boolean isTransitionProtected() {
        return getEncounterState().isProtected();
    }

    /** 供破刹与时停系统查询：转接保护期免疫定身。 */
    public boolean isExemptFromStun() {
        return isTransitionProtected();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isTransitionProtected()) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void kill() {
        if (isTransitionProtected()) {
            return;
        }
        super.kill();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(TAG_HALF_HEALTH_CROSSED, this.halfHealthCrossed);
        tag.putInt(TAG_PHASE, getPhase().ordinal());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.halfHealthCrossed = tag.getBoolean(TAG_HALF_HEALTH_CROSSED);
        Phase saved = Phase.fromOrdinal(tag.getInt(TAG_PHASE));
        if (this.halfHealthCrossed) {
            saved = Phase.PHASE_2_DEVELOP;
        }
        setPhase(saved);
    }
}
