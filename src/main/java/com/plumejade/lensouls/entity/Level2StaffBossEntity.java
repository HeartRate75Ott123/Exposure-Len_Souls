package com.plumejade.lensouls.entity;

import com.plumejade.lensouls.animation.Level2StaffBossAnimations;
import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.ncorp.combat.NCorpCoopDirector;
import com.plumejade.lensouls.ncorp.combat.NCorpPinningNailState;
import com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthServer;
import com.plumejade.lensouls.ncorp.network.NCorpVfxPacket;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 重制版 N公司2级员工 Boss（双阶段 · 零走路 · 守门人式慢撤步+红残影 · 二阶段猩红分裂假身+故障盲打血条）。
 */
public class Level2StaffBossEntity extends Monster implements GeoEntity {

    private static final double PHASE2_HP_RATIO = 0.55D;
    private static final int CLONE_RESPAWN_TICKS = 180; // 9s

    private static final EntityDataAccessor<String> ACTION_ANIM =
            SynchedEntityData.defineId(Level2StaffBossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACTION_SEQ =
            SynchedEntityData.defineId(Level2StaffBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE =
            SynchedEntityData.defineId(Level2StaffBossEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS)
            .setDarkenScreen(false);
    private final NCorpCoopDirector coopDirector = new NCorpCoopDirector(this);

    private String lastClientKey = "";
    private String currentAction = "strafe_back";
    private int actionTicks = 0;
    private int actionLen = 30;
    private int strafeDir = 1;
    private int afterimageTick = 0;

    // 技能状态标记
    private boolean hit1, hit2, hit3, charged, shotFired, spawnedClone;
    private int coinDingsLeft = 0;
    private int coinDingTimer = 0;
    private int enframeCooldown = 140;
    private int snapshotCooldown = 80;
    private int teleportCooldown = 200;

    // 二阶段与假身
    @Nullable
    private UUID cloneUuid;
    private int cloneRespawnTimer = 0;
    private int vulnerableTicks = 0; // 击杀假身后真身获得 3s 易伤

    public Level2StaffBossEntity(EntityType<? extends Level2StaffBossEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public NCorpCoopDirector getCoopDirector() {
        return coopDirector;
    }

    public int getPhase() {
        return this.entityData.get(PHASE);
    }

    public UUID getBossBarId() {
        return this.bossEvent.getId();
    }

    public boolean isSplitting() {
        return "phase2_split".equals(currentAction);
    }

    public boolean isEnframing() {
        return "enframe_subject".equals(currentAction);
    }

    public boolean isReadyForCoop() {
        return this.isAlive() && !isSplitting() && currentAction.startsWith("strafe");
    }

    public void triggerImmediateStrafeBack() {
        playAction("strafe_back", 26);
    }

    public void startCoopTremorFinisher(ServerPlayer target) {
        faceTarget(target);
        // 瞬移到目标身侧直接砸沉重猛击
        Vec3 behind = target.position().subtract(target.getLookAngle().multiply(1, 0, 1).normalize().scale(2.8D));
        performTeleport(behind.x, getY(), behind.z);
        playAction("weighted_bash", Level2StaffBossAnimations.TICKS_WEIGHTED_BASH);
        coinDingsLeft = 2;
        coinDingTimer = 0;
    }

    public void onCloneDefeated() {
        this.cloneUuid = null;
        this.cloneRespawnTimer = CLONE_RESPAWN_TICKS;
        this.vulnerableTicks = 60; // 3s 战术奖励
        coopDirector.releaseToken(2);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION_ANIM, "idle");
        builder.define(ACTION_SEQ, 0);
        builder.define(PHASE, 1);
    }

    @Override
    public boolean removeWhenFarAway(double d) { return false; }

    @Override
    protected boolean shouldDespawnInPeaceful() { return false; }

    @Override
    public boolean isPersistenceRequired() { return true; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("lensouls:phase", getPhase());
        tag.putInt("lensouls:clone_respawn", cloneRespawnTimer);
        if (cloneUuid != null) tag.putUUID("lensouls:clone_uuid", cloneUuid);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("lensouls:phase")) this.entityData.set(PHASE, tag.getInt("lensouls:phase"));
        this.cloneRespawnTimer = tag.getInt("lensouls:clone_respawn");
        if (tag.hasUUID("lensouls:clone_uuid")) this.cloneUuid = tag.getUUID("lensouls:clone_uuid");
    }

    @Override
    protected void registerGoals() {
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (!level().isClientSide) {
            this.bossEvent.removeAllPlayers();
            if (level() instanceof ServerLevel sl) {
                broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CANCEL, 0, 0, 0, 0, 0, 0, 0, this.getId()));
            }
        }
        super.remove(reason);
    }

    private void playAction(String name, int lengthTicks) {
        this.currentAction = name;
        this.actionTicks = 0;
        this.actionLen = lengthTicks;
        this.hit1 = this.hit2 = this.hit3 = this.charged = this.shotFired = this.spawnedClone = false;
        this.entityData.set(ACTION_ANIM, name);
        this.entityData.set(ACTION_SEQ, this.entityData.get(ACTION_SEQ) + 1);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !(level() instanceof ServerLevel sl)) return;

        this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        this.bossEvent.setVisible(this.isAlive() && !this.isDeadOrDying());

        // 破刹 / 时间定格：彻底暂停 AI 与蓄焦链路
        if (StunPauseHelper.isStunPaused(this)) {
            this.getNavigation().stop();
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CANCEL, 0, 0, 0, 0, 0, 0, 0, this.getId()));
            return;
        }

        if (vulnerableTicks > 0) vulnerableTicks--;
        if (enframeCooldown > 0) enframeCooldown--;
        if (snapshotCooldown > 0) snapshotCooldown--;
        if (teleportCooldown > 0) teleportCooldown--;

        // 硬币正面叮声连发（提示强化技能）
        if (coinDingsLeft > 0) {
            if (--coinDingTimer <= 0) {
                coinDingsLeft--;
                coinDingTimer = 4;
                playSoundAt(ModSounds.LEVEL2_STAFF_COIN_HEADS.get(), 1.35F, 1.0F + random.nextFloat() * 0.08F);
            }
        }

        LivingEntity rawTarget = getTarget();
        if (!(rawTarget instanceof ServerPlayer target) || !target.isAlive() || target.isSpectator()) {
            if (!"idle".equals(currentAction)) playAction("idle", 40);
            return;
        }

        // 触发二阶段猩红分裂
        if (getPhase() == 1 && this.getHealth() <= this.getMaxHealth() * PHASE2_HP_RATIO && !isSplitting()) {
            this.entityData.set(PHASE, 2);
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CANCEL, 0, 0, 0, 0, 0, 0, 0, this.getId()));
            playAction("phase2_split", Level2StaffBossAnimations.TICKS_SPLIT);
            return;
        }

        // 二阶段假身再生倒计时（不杀死真身，假身无限重生！）
        Level2StaffCloneEntity liveClone = resolveClone(sl);
        if (getPhase() >= 2 && liveClone == null && !isSplitting()) {
            if (--cloneRespawnTimer <= 0) {
                spawnCloneWithSlime(sl, target);
                cloneRespawnTimer = CLONE_RESPAWN_TICKS;
            }
        }

        // 协同导演调度
        if (getPhase() >= 2 && liveClone != null) {
            coopDirector.tick(sl, target, liveClone);
        }

        // 动作期间始终冷漠锁定玩家方向
        faceTarget(target);
        actionTicks++;

        // 移动类动作持续生成猩红骨骼残影
        if (++afterimageTick % 3 == 0
                && (currentAction.startsWith("strafe") || currentAction.equals("dash_pursuit") || currentAction.equals("slide_step"))) {
            broadcastAfterimage(sl, 0.34F);
        }

        double dist = horizontalDist(target);
        Vec3 fwd = horizontalDirTo(target);

        switch (currentAction) {
            case "phase2_split" -> {
                if (actionTicks == 8) {
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.85F, 0));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SWAP_GLITCH,
                            getX(), getY() + 1.1, getZ(), getX(), getY() + 1.8, getZ(), 1.0F, getId()));
                }
                if (actionTicks == 20 && !spawnedClone) {
                    spawnedClone = true;
                    spawnCloneWithSlime(sl, target);
                }
                if (actionTicks >= actionLen) {
                    enterStrafe(target, false);
                }
            }
            case "dash_pursuit" -> {
                if (actionTicks == 1) {
                    pushVel(fwd.scale(1.08D));
                    broadcastAfterimage(sl, 0.38F);
                }
                if (dist <= 2.9D || actionTicks >= actionLen) {
                    if (random.nextFloat() < 0.55F) startCornerPoint();
                    else startWeightedBash(target);
                }
            }
            case "slide_step" -> {
                if (actionTicks >= actionLen) {
                    chooseNextCombatMove(sl, target, dist);
                }
            }
            case "corner_point" -> {
                if (actionTicks == 5 && !hit1) {
                    hit1 = true;
                    pushVel(fwd.scale(0.66D)); // 近战辅助前移
                    playSoundAt(ModSounds.LEVEL2_STAFF_STEEL_SLAM_1.get(), 1.4F, 1.0F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), fwd.x, 0, fwd.z, 2.5F, 0));
                    if (dist <= 3.4D) meleeStrike(target, 9.5F, 1, false);
                } else if (actionTicks == 13 && !hit2) {
                    hit2 = true;
                    pushVel(fwd.scale(0.62D)); // 近战辅助前移
                    playSoundAt(ModSounds.LEVEL2_STAFF_STEEL_SLAM_2.get(), 1.4F, 1.0F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), fwd.x, 0, fwd.z, 2.6F, 1));
                    if (dist <= 3.6D) meleeStrike(target, 11.0F, 2, false);
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterStrafe(target, true);
                }
            }
            case "weighted_bash" -> {
                if (actionTicks == 7 && !hit1) {
                    hit1 = true;
                    pushVel(fwd.scale(0.72D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_FOCUS_1.get(), 1.45F, 0.96F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.25, getZ(), fwd.x, 0, fwd.z, 2.7F, 0));
                    if (dist <= 3.6D) meleeStrike(target, 11.5F, 2, false);
                } else if (actionTicks == 12 && !hit2) {
                    hit2 = true;
                    pushVel(fwd.scale(0.55D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_FOCUS_1.get(), 1.4F, 1.08F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.25, getZ(), fwd.x, 0, fwd.z, 2.7F, 1));
                    if (dist <= 3.7D) meleeStrike(target, 10.5F, 2, false);
                } else if (actionTicks == 21 && !hit3) {
                    hit3 = true;
                    pushVel(fwd.scale(0.84D)); // 第 3 击大回旋突进
                    playSoundAt(ModSounds.LEVEL2_STAFF_FOCUS_3.get(), 1.6F, 1.0F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), fwd.x, 0, fwd.z, 3.6F, 2));
                    if (dist <= 4.3D) {
                        meleeStrike(target, 15.0F, 1, true);
                        broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                                target.getX(), target.getY() + 1.1, target.getZ(), 0, 0, 0, 1.45F, 1));
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterStrafe(target, dist < 3.5D);
                }
            }
            case "enframe_subject" -> {
                if (actionTicks == 7 && !hit1) {
                    hit1 = true;
                    pushVel(fwd.scale(0.70D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_FOCUS_1.get(), 1.4F, 1.0F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.2, getZ(), fwd.x, 0, fwd.z, 2.6F, 0));
                    if (dist <= 3.6D) meleeStrike(target, 10.0F, 2, false);
                } else if (actionTicks == 11 && !charged) {
                    // 撤步拉开 + 播放 1.82s 蓄焦 → 自动衔接快门释放！
                    charged = true;
                    pushVel(fwd.scale(-0.92D));
                    broadcastAfterimage(sl, 0.36F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CHAIN, 0, 0, 0, 0, 0, 0, 1.35F, this.getId()));
                } else if (actionTicks == 47 && !shotFired) {
                    // 快门强光锥爆发（11 + 36 tick = +1.80s，精准踩在 charge 尾部与 shot 起拍！）
                    shotFired = true;
                    enframeCooldown = 210;
                    Vec3 eye = this.getEyePosition();
                    Vec3 dir = target.getEyePosition().subtract(eye).normalize();
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHUTTER_CONE,
                            eye.x, eye.y, eye.z, dir.x, dir.y, dir.z, 18.0F, this.getId()));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.9F, 0));
                    if (dist <= 18.0D) {
                        Vec3 toT = target.getEyePosition().subtract(eye).normalize();
                        if (toT.dot(dir) > 0.72D) {
                            int burst = NCorpPinningNailState.detonate(target);
                            target.hurt(this.damageSources().indirectMagic(this, this), 16.0F + burst * 2.5F);
                            target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                    net.minecraft.world.effect.MobEffects.WEAKNESS, 80, 0, false, false, true));
                            PacketDistributor.sendToPlayer(target,
                                    new NCorpVfxPacket(NCorpVfxPacket.KIND_PHOTO_SCREEN, 0, 0, 0, 0, 0, 0, 1.0F, 0));
                        }
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterStrafe(target, false);
                }
            }
            case "snapshot_counter" -> {
                if (actionTicks == 9 && !shotFired) {
                    shotFired = true;
                    snapshotCooldown = 110;
                    pushVel(fwd.scale(-0.55D));
                    broadcastAfterimage(sl, 0.32F);
                    playSoundAt(ModSounds.LEVEL2_STAFF_CAMERA_SHOT.get(), 1.1F, 1.18F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                            target.getX(), target.getY() + 1.1, target.getZ(), 0, 0, 0, 1.25F, 0));
                    if (dist <= 13.0D) {
                        target.hurt(this.damageSources().indirectMagic(this, this), 9.0F);
                        NCorpPinningNailState.add(target, 2);
                        PacketDistributor.sendToPlayer(target,
                                new NCorpVfxPacket(NCorpVfxPacket.KIND_PHOTO_SCREEN, 0, 0, 0, 0, 0, 0, 1.0F, 0));
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterStrafe(target, false);
                }
            }
            default -> {
                // ── 守门人式慢撤步 / 侧撤步（绝不走路、绝不发呆） ──
                Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
                double moveBack = "strafe_back".equals(currentAction) ? -0.24D : (dist < 3.0D ? -0.14D : 0.08D);
                double moveSide = "strafe_right".equals(currentAction) ? 0.24D
                        : ("strafe_left".equals(currentAction) ? -0.24D : 0.14D * strafeDir);
                Vec3 v = fwd.scale(moveBack).add(right.scale(moveSide));
                this.setDeltaMovement(v.x, this.getDeltaMovement().y, v.z);
                this.hurtMarked = true;

                if (actionTicks >= actionLen || dist > 11.5D) {
                    chooseNextCombatMove(sl, target, dist);
                }
            }
        }
    }

    private void chooseNextCombatMove(ServerLevel sl, ServerPlayer target, double dist) {
        if (dist > 12.0D && teleportCooldown <= 0) {
            teleportCooldown = 190;
            Vec3 back = target.position().add(horizontalDirTo(target).scale(-3.8D));
            performTeleport(back.x, target.getY(), back.z);
            startWeightedBash(target);
            return;
        }
        if (dist > 6.5D) {
            if (enframeCooldown <= 0 && coopDirector.tryClaimToken(1)) {
                startEnframe();
                return;
            }
            if (snapshotCooldown <= 0 && random.nextFloat() < 0.38F && coopDirector.tryClaimToken(1)) {
                playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                return;
            }
            playAction("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
            return;
        }
        if (dist <= 3.6D) {
            if (coopDirector.tryClaimToken(1)) {
                float r = random.nextFloat();
                if (r < 0.45F) startCornerPoint();
                else if (r < 0.80F) startWeightedBash(target);
                else if (enframeCooldown <= 0) startEnframe();
                else startCornerPoint();
            } else {
                enterStrafe(target, true);
            }
            return;
        }
        // 中距离（3.6~6.5）
        float r = random.nextFloat();
        if (r < 0.48F) playAction("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
        else if (r < 0.72F && snapshotCooldown <= 0 && coopDirector.tryClaimToken(1)) {
            playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
        } else if (r < 0.88F) {
            Vec3 right = new Vec3(-horizontalDirTo(target).z * strafeDir, 0, horizontalDirTo(target).x * strafeDir);
            pushVel(right.scale(0.75D));
            strafeDir = -strafeDir;
            playAction("slide_step", Level2StaffBossAnimations.TICKS_SLIDE);
        } else {
            enterStrafe(target, false);
        }
    }

    private void startCornerPoint() {
        playAction("corner_point", Level2StaffBossAnimations.TICKS_CORNER_POINT);
    }

    private void startWeightedBash(ServerPlayer target) {
        int nails = NCorpPinningNailState.get(target.getUUID());
        coinDingsLeft = nails >= 4 ? 3 : 2;
        coinDingTimer = 0;
        playAction("weighted_bash", Level2StaffBossAnimations.TICKS_WEIGHTED_BASH);
    }

    private void startEnframe() {
        coinDingsLeft = 3;
        coinDingTimer = 0;
        playAction("enframe_subject", Level2StaffBossAnimations.TICKS_ENFRAME);
    }

    private void enterStrafe(ServerPlayer target, boolean preferBack) {
        strafeDir = random.nextBoolean() ? 1 : -1;
        String name = preferBack ? "strafe_back" : (strafeDir > 0 ? "strafe_right" : "strafe_left");
        playAction(name, 22 + random.nextInt(14));
    }

    private void meleeStrike(ServerPlayer target, float dmg, int nailStacks, boolean detonateTremor) {
        target.hurt(this.damageSources().mobAttack(this), dmg);
        if (nailStacks > 0) NCorpPinningNailState.add(target, nailStacks);
        if (detonateTremor) {
            int burst = NCorpPinningNailState.detonate(target);
            if (burst > 0) {
                target.hurt(this.damageSources().indirectMagic(this, this), burst * 2.5F);
                if (level() instanceof ServerLevel sl) {
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.75F, 0));
                }
            }
        }
    }

    private void performTeleport(double nx, double ny, double nz) {
        if (level() instanceof ServerLevel sl) {
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_TELEPORT_RING, getX(), getY(), getZ(), 0, 0, 0, 1.0F, 0));
            this.teleportTo(nx, ny, nz);
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_TELEPORT_RING, nx, ny, nz, 0, 0, 0, 1.0F, 0));
            broadcastAfterimage(sl, 0.42F);
        }
    }

    private void spawnCloneWithSlime(ServerLevel sl, ServerPlayer target) {
        Level2StaffCloneEntity clone = ModEntities.LEVEL2_STAFF_CLONE.get().create(sl);
        if (clone == null) return;
        Vec3 side = new Vec3(-horizontalDirTo(target).z, 0, horizontalDirTo(target).x).scale(2.8D);
        double cx = this.getX() + side.x;
        double cy = this.getY();
        double cz = this.getZ() + side.z;
        clone.moveTo(cx, cy, cz, this.getYRot(), 0.0F);
        clone.bindOwner(this.getUUID());
        clone.setTarget(target);
        if (sl.addFreshEntity(clone)) {
            this.cloneUuid = clone.getUUID();
            LabyrinthServer.registerChild(this, clone);
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLIME_TENDRIL,
                    getX(), getY() + 1.15D, getZ(), cx, cy + 1.15D, cz, 1.35F, this.getId()));
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                    cx, cy + 1.05D, cz, 0, 0, 0, 1.35F, clone.getId()));
            playSoundAt(ModSounds.LEVEL2_STAFF_PASSIVE.get(), 1.5F, 0.78F);
        }
    }

    @Nullable
    private Level2StaffCloneEntity resolveClone(ServerLevel sl) {
        if (cloneUuid == null) return null;
        if (sl.getEntity(cloneUuid) instanceof Level2StaffCloneEntity c && c.isAlive()) return c;
        return null;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isSplitting()) return false;
        float finalAmt = vulnerableTicks > 0 ? amount * 1.25F : amount;
        boolean ok = super.hurt(source, finalAmt);
        if (ok && !level().isClientSide && getPhase() >= 2) {
            coopDirector.onBossDamaged(finalAmt);
        }
        return ok;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CANCEL, 0, 0, 0, 0, 0, 0, 0, this.getId()));
            Level2StaffCloneEntity clone = resolveClone(sl);
            if (clone != null) {
                broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                        clone.getX(), clone.getY() + 1.0D, clone.getZ(), 0, 0, 0, 2.0F, clone.getId()));
                clone.discard();
            }
            LabyrinthServer.defeated(this);
        }
    }

    private void pushVel(Vec3 horizontal) {
        this.setDeltaMovement(horizontal.x, this.getDeltaMovement().y, horizontal.z);
        this.hurtMarked = true;
    }

    private void faceTarget(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * (180F / Math.PI)) - 90F;
        this.yBodyRotO = this.yRotO = this.yHeadRotO = yaw;
        this.yBodyRot = this.yHeadRot = yaw;
        this.setYRot(yaw);
    }

    private double horizontalDist(LivingEntity target) {
        return Math.hypot(this.getX() - target.getX(), this.getZ() - target.getZ());
    }

    private Vec3 horizontalDirTo(LivingEntity target) {
        Vec3 v = new Vec3(target.getX() - this.getX(), 0, target.getZ() - this.getZ());
        return v.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : v.normalize();
    }

    private void playSoundAt(SoundEvent sound, float vol, float pitch) {
        this.level().playSound(null, getX(), getEyeY(), getZ(), sound, SoundSource.HOSTILE, vol, pitch);
    }

    private void broadcastAfterimage(ServerLevel sl, float durSec) {
        broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_AFTERIMAGE, 0, 0, 0, 0, 0, 0, durSec, this.getId()));
    }

    private void broadcast(ServerLevel sl, NCorpVfxPacket pkt) {
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(64.0D))) {
            PacketDistributor.sendToPlayer(sp, pkt);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main_ctrl", 2, state -> {
            if (!this.isAlive() || this.isDeadOrDying()) {
                state.setAnimation(Level2StaffBossAnimations.DEATH);
                return PlayState.CONTINUE;
            }
            String key = this.entityData.get(ACTION_ANIM) + "#" + this.entityData.get(ACTION_SEQ);
            if (!key.equals(lastClientKey)) {
                lastClientKey = key;
                state.getController().forceAnimationReset();
            }
            state.setAnimation(Level2StaffBossAnimations.byName(this.entityData.get(ACTION_ANIM)));
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animCache;
    }
}
