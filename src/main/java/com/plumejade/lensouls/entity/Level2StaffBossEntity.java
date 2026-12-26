package com.plumejade.lensouls.entity;

import com.plumejade.lensouls.animation.Level2StaffBossAnimations;
import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.ncorp.combat.NCorpCoopDirector;
import com.plumejade.lensouls.ncorp.combat.NCorpPinningNailState;
import com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthServer;
import com.plumejade.lensouls.ncorp.network.NCorpVfxPacket;
import com.plumejade.lensouls.network.Level2StaffSpikeFxPacket;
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
import java.util.Optional;
import java.util.UUID;

/**
 * 重制版 N公司2级员工 Boss（低频静立观察 + 瞬时爆发位移 + 独立尖钉射线 + 三段式动态聚焦拍摄 + 二阶段猩红分裂）。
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
    private static final EntityDataAccessor<Optional<UUID>> DATA_BOSS_BAR_ID =
            SynchedEntityData.defineId(Level2StaffBossEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS)
            .setDarkenScreen(false);
    private final NCorpCoopDirector coopDirector = new NCorpCoopDirector(this);

    private String lastClientKey = "";
    private String currentAction = "idle";
    private int actionTicks = 0;
    private int actionLen = 0;
    private int strafeDir = 1;
    private Vec3 launch = Vec3.ZERO;

    // 技能状态标记
    private boolean hit1, hit2, hit3, charged, shotFired, spawnedClone;
    private int coinDingsLeft = 0;
    private int coinDingTimer = 0;
    private int enframeCooldown = 140;
    private int snapshotCooldown = 80;
    private int spikeCooldown = 45;
    private int teleportCooldown = 200;

    // 二阶段与假身
    @Nullable
    private UUID cloneUuid;
    private int cloneRespawnTimer = 0;
    private int vulnerableTicks = 0; // 击杀假身后真身获得 3s 易伤
    private int splitInvulnTicks = 0; // 转阶段无敌帧（含演出全过程+收尾保护）

    public Level2StaffBossEntity(EntityType<? extends Level2StaffBossEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        if (!level.isClientSide) {
            this.entityData.set(DATA_BOSS_BAR_ID, Optional.of(this.bossEvent.getId()));
        }
    }

    public NCorpCoopDirector getCoopDirector() {
        return coopDirector;
    }

    public int getPhase() {
        return this.entityData.get(PHASE);
    }

    @Nullable
    public UUID getBossBarId() {
        return this.entityData.get(DATA_BOSS_BAR_ID).orElse(null);
    }

    public boolean isSplitting() {
        return "phase2_split".equals(currentAction);
    }

    public boolean isPhaseTransitionInvulnerable() {
        return isSplitting() || splitInvulnTicks > 0;
    }

    public boolean isEnframing() {
        return "enframe_subject".equals(currentAction);
    }

    public boolean isReadyForCoop() {
        return this.isAlive() && !isSplitting()
                && ("idle".equals(currentAction) || "idle_twitch".equals(currentAction));
    }

    public void triggerImmediateStrafeBack() {
        playAction("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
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
        builder.define(DATA_BOSS_BAR_ID, Optional.empty());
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
        this.launch = Vec3.ZERO;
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
        if (splitInvulnTicks > 0) splitInvulnTicks--;
        if (enframeCooldown > 0) enframeCooldown--;
        if (snapshotCooldown > 0) snapshotCooldown--;
        if (spikeCooldown > 0) spikeCooldown--;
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
            if (!"idle".equals(currentAction)) playAction("idle", 0);
            return;
        }

        // 触发二阶段猩红分裂（兜底：正常已在 hurt() 内锁血触发）
        if (getPhase() == 1 && this.getHealth() <= this.getMaxHealth() * PHASE2_HP_RATIO && !isSplitting()) {
            triggerPhase2Transition(sl);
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

        double dist = horizontalDist(target);
        Vec3 fwd = Level2StaffBossAnimations.committed(currentAction, actionTicks) ? strikeDir() : horizontalDirTo(target);
        Vec3 rightVec = new Vec3(-fwd.z, 0, fwd.x);

        switch (currentAction) {
            case "phase2_split" -> {
                if (actionTicks == 12) {
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.85F, 0));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SWAP_GLITCH,
                            getX(), getY() + 1.1, getZ(), getX(), getY() + 1.8, getZ(), 1.0F, getId()));
                }
                if (actionTicks == 18 && !spawnedClone) {
                    spawnedClone = true;
                    spawnCloneWithSlime(sl, target);
                }
                if (actionTicks >= actionLen) {
                    enterObserve(false);
                }
            }
            case "dash_pursuit", "flash_left", "flash_right", "slide_back", "slide_left", "slide_right" -> {
                boolean dash = currentAction.equals("dash_pursuit");
                boolean back = currentAction.equals("slide_back");
                if (actionTicks == 1) {
                    Vec3 forward = horizontalDirTo(target);
                    if (dash) launch = forward;
                    else if (back) launch = forward.scale(-1.0D);
                    else launch = new Vec3(-forward.z, 0, forward.x)
                            .scale(currentAction.endsWith("right") ? 1 : -1);
                }
                double speed = Level2StaffBossAnimations.speed(currentAction, actionTicks);
                if (dash) speed = Math.min(speed, Math.max(0, dist - 2.25));
                pushVel(launch.scale(speed));
                if (speed > .45) broadcastAfterimage(sl, 0.34F);
                boolean landedInReach = dash && actionTicks >= 9 && dist <= 3.4D;
                if (landedInReach || (dash && actionTicks >= actionLen)) {
                    if (dist > 3.6D || !coopDirector.tryClaimToken(1)) enterObserve(false);
                    else if (random.nextFloat() < 0.55F) startCornerPoint();
                    else startWeightedBash(target);
                } else if (!dash && actionTicks >= actionLen) {
                    chooseAfterReposition(sl, target, dist, back);
                }
            }
            case "corner_point" -> {
                if (actionTicks == 7 && !hit1) {
                    hit1 = true;
                    pushVel(fwd.scale(0.66D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_STEEL_SLAM_1.get(), 1.4F, 1.0F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), fwd.x, 0, fwd.z, 2.5F, (getId() << 2) | 0));
                    if (inArc(target, 3.4D)) meleeStrike(target, 9.5F, 1, false);
                } else if (actionTicks == 16 && !hit2) {
                    hit2 = true;
                    pushVel(fwd.scale(0.62D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_STEEL_SLAM_2.get(), 1.4F, 1.0F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), fwd.x, 0, fwd.z, 2.6F, (getId() << 2) | 1));
                    if (inArc(target, 3.6D)) meleeStrike(target, 11.0F, 2, false);
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterPostAttack(dist < 3.4D);
                }
            }
            case "weighted_bash" -> {
                if (actionTicks == 9 && !hit1) {
                    hit1 = true;
                    pushVel(fwd.scale(0.72D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_FOCUS_1.get(), 1.45F, 0.96F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.25, getZ(), fwd.x, 0, fwd.z, 2.7F, (getId() << 2) | 0));
                    if (inArc(target, 3.6D)) meleeStrike(target, 11.5F, 2, false);
                } else if (actionTicks == 19 && !hit2) {
                    hit2 = true;
                    pushVel(fwd.scale(0.55D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_FOCUS_1.get(), 1.4F, 1.08F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.25, getZ(), fwd.x, 0, fwd.z, 2.7F, (getId() << 2) | 1));
                    if (inArc(target, 3.7D)) meleeStrike(target, 10.5F, 2, false);
                } else if (actionTicks == 29 && !hit3) {
                    hit3 = true;
                    pushVel(fwd.scale(0.84D));
                    playSoundAt(ModSounds.LEVEL2_STAFF_FOCUS_3.get(), 1.6F, 1.0F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), fwd.x, 0, fwd.z, 3.6F, (getId() << 2) | 2));
                    if (inArc(target, 4.3D)) {
                        meleeStrike(target, 15.0F, 1, true);
                        broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                                target.getX(), target.getY() + 1.1, target.getZ(), 0, 0, 0, 1.45F, 1));
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterPostAttack(dist < 3.6D);
                }
            }
            case "spike_hit" -> {
                if (actionTicks == 9 && !hit1) {
                    hit1 = true;
                    spikeCooldown = 62;
                    fireSpikeRay(sl, target, rightVec, 12.5D, 9.5F, 2, 1.00F);
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterObserve(false);
                }
            }
            case "spike_hit2" -> {
                if (actionTicks == 7 && !hit1) {
                    hit1 = true;
                    spikeCooldown = 78;
                    fireSpikeRay(sl, target, rightVec, 12.5D, 7.5F, 2, 0.96F);
                } else if (actionTicks == 14 && !hit2) {
                    hit2 = true;
                    pushVel(fwd.scale(-0.34D));
                    fireSpikeRay(sl, target, rightVec, 13.0D, 8.5F, 2, 1.12F);
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterObserve(false);
                }
            }
            case "enframe_subject" -> {
                if (actionTicks == 5 && !charged) {
                    // 压身举镜到位 → 触发 1.20s 战斗蓄焦链（精准对齐 tick 29 / 1.45s 快门释放）
                    charged = true;
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CHAIN, 0, 0, 0, 0, 0, 0, 1.35F, this.getId()));
                } else if (actionTicks == 29 && !shotFired) {
                    // 快门强光锥爆发 + 轻微后坐退步 + 引爆玩家身上的定格尖钉
                    shotFired = true;
                    enframeCooldown = 200;
                    pushVel(fwd.scale(-0.45D));
                    broadcastAfterimage(sl, 0.30F);
                    Vec3 eye = this.getEyePosition();
                    Vec3 dir = target.getEyePosition().subtract(eye).normalize();
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHUTTER_CONE,
                            eye.x, eye.y, eye.z, dir.x, dir.y, dir.z, 18.0F, this.getId()));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.9F, 0));
                    if (dist <= 18.0D) {
                        Vec3 toT = target.getEyePosition().subtract(eye).normalize();
                        if (toT.dot(dir) > 0.72D && hasLineOfSight(target)) {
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
                    enterObserve(false);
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
                    if (dist <= 13.0D && hasLineOfSight(target)) {
                        target.hurt(this.damageSources().indirectMagic(this, this), 9.0F);
                        NCorpPinningNailState.add(target, 2);
                        PacketDistributor.sendToPlayer(target,
                                new NCorpVfxPacket(NCorpVfxPacket.KIND_PHOTO_SCREEN, 0, 0, 0, 0, 0, 0, 1.0F, 0));
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterObserve(false);
                }
            }
            default -> {
                // ── 冷静待机观察（idle / idle_twitch，零慢走碎步）→ 突发切位或出招 ──
                pushVel(Vec3.ZERO);
                boolean crowded = actionTicks >= 4 && dist < 2.5D;
                boolean far = dist > 11.0D;
                if (actionTicks >= actionLen || crowded || far) {
                    chooseNextCombatMove(sl, target, dist);
                }
            }
        }
    }

    /** 发射独立中远程猩红/黑铁尖钉射线（纯着色器弹道，命中附带钉刺叠层）。 */
    private void fireSpikeRay(ServerLevel sl, ServerPlayer target, Vec3 rightVec,
                              double maxRange, float damage, int nailStacks, float pitch) {
        Vec3 origin = this.getEyePosition().add(rightVec.scale(0.32D)).subtract(0.0D, 0.22D, 0.0D);
        Vec3 targetCenter = target.getEyePosition().subtract(0.0D, 0.30D, 0.0D);
        Vec3 delta = targetCenter.subtract(origin);
        double distToTarget = delta.length();
        Vec3 dir = distToTarget < 1.0E-4 ? strikeDir() : delta.normalize();
        float fxRange = (float) Mth.clamp(distToTarget + 1.6D, 4.5D, maxRange);

        playSoundAt(ModSounds.LEVEL2_STAFF_SPIKE_HIT.get(), 1.35F, pitch);
        Level2StaffSpikeFxPacket pkt = new Level2StaffSpikeFxPacket(
                origin.x, origin.y, origin.z, dir.x, dir.y, dir.z, fxRange);
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(64.0D))) {
            PacketDistributor.sendToPlayer(sp, pkt);
        }

        // 射线廊道判定：要求在射程、视线与窄锥体内，保证玩家侧闪可躲
        if (distToTarget <= maxRange && hasLineOfSight(target)) {
            Vec3 actualToPlayer = target.getEyePosition().subtract(0.0D, 0.30D, 0.0D).subtract(origin);
            double proj = actualToPlayer.dot(dir);
            if (proj > 0.0D && proj <= maxRange) {
                double perpSq = actualToPlayer.subtract(dir.scale(proj)).lengthSqr();
                if (perpSq <= 1.25D * 1.25D) {
                    target.hurt(this.damageSources().indirectMagic(this, this), damage);
                    if (nailStacks > 0) NCorpPinningNailState.add(target, nailStacks);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                            target.getX(), target.getY() + 1.05D, target.getZ(), 0, 0, 0, 0.95F, 0));
                }
            }
        }
    }

    /** 爆发滑步 / 侧闪落地后的直接衔接，保持“静立 → 瞬间切位 → 出招”利落节奏。 */
    private void chooseAfterReposition(ServerLevel sl, ServerPlayer target, double dist, boolean wasSlideBack) {
        int nails = NCorpPinningNailState.get(target.getUUID());
        if (wasSlideBack) {
            // 滑撤拉距后，优先接尖钉远程或聚焦拍摄！
            if (dist >= 4.2D && dist <= 11.5D && coopDirector.tryClaimToken(1)) {
                if (enframeCooldown <= 0 && (nails >= 2 || random.nextFloat() < 0.35F)) {
                    startEnframe();
                    return;
                }
                if (spikeCooldown <= 0) {
                    startSpikeAttack();
                    return;
                }
                if (snapshotCooldown <= 0) {
                    playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                    return;
                }
            }
            enterObserve(false);
            return;
        }
        // 侧闪 / 侧滑后大概率立刻出招，小概率短停再动
        if (random.nextFloat() < 0.72F) {
            chooseNextCombatMove(sl, target, dist);
        } else {
            enterObserve(false);
        }
    }

    private void chooseNextCombatMove(ServerLevel sl, ServerPlayer target, double dist) {
        int nails = NCorpPinningNailState.get(target.getUUID());

        if (dist > 12.0D && teleportCooldown <= 0) {
            teleportCooldown = 190;
            Vec3 back = target.position().add(horizontalDirTo(target).scale(-3.8D));
            performTeleport(back.x, target.getY(), back.z);
            startWeightedBash(target);
            return;
        }

        // 中远距离（5.0~12.0 格）：独立尖钉远程 + 三段式聚焦拍摄 + 抓拍 + 追击冲步
        if (dist >= 5.0D) {
            if (enframeCooldown <= 0 && (nails >= 2 || random.nextFloat() < 0.42F) && coopDirector.tryClaimToken(1)) {
                startEnframe();
                return;
            }
            if (dist <= 11.0D && spikeCooldown <= 0 && random.nextFloat() < 0.62F && coopDirector.tryClaimToken(1)) {
                startSpikeAttack();
                return;
            }
            if (snapshotCooldown <= 0 && random.nextFloat() < 0.36F && coopDirector.tryClaimToken(1)) {
                playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                return;
            }
            if (random.nextFloat() < 0.68F) {
                playAction("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
            } else {
                triggerBurstSideMove();
            }
            return;
        }

        // 贴身近战（<= 3.6 格）
        if (dist <= 3.6D) {
            if (coopDirector.tryClaimToken(1)) {
                float r = random.nextFloat();
                if (r < 0.42F) startCornerPoint();
                else if (r < 0.76F) startWeightedBash(target);
                else if (r < 0.90F) playAction("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
                else triggerBurstSideMove();
            } else {
                if (random.nextFloat() < 0.65F) playAction("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
                else triggerBurstSideMove();
            }
            return;
        }

        // 中近距离（3.6~5.0 格）
        float r = random.nextFloat();
        if (r < 0.36F) {
            playAction("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
        } else if (r < 0.62F && spikeCooldown <= 0 && coopDirector.tryClaimToken(1)) {
            startSpikeAttack();
        } else if (r < 0.76F && snapshotCooldown <= 0 && coopDirector.tryClaimToken(1)) {
            playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
        } else if (r < 0.92F) {
            triggerBurstSideMove();
        } else {
            playAction("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
        }
    }

    private void triggerBurstSideMove() {
        boolean flash = random.nextFloat() < 0.55F;
        String side = strafeDir > 0 ? "right" : "left";
        strafeDir = -strafeDir;
        playAction((flash ? "flash_" : "slide_") + side,
                flash ? Level2StaffBossAnimations.TICKS_FLASH : Level2StaffBossAnimations.TICKS_SLIDE);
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

    private void startSpikeAttack() {
        if (random.nextFloat() < 0.48F) {
            playAction("spike_hit2", Level2StaffBossAnimations.TICKS_SPIKE_HIT2);
        } else {
            playAction("spike_hit", Level2StaffBossAnimations.TICKS_SPIKE_HIT);
        }
    }

    private void startEnframe() {
        coinDingsLeft = 3;
        coinDingTimer = 0;
        playAction("enframe_subject", Level2StaffBossAnimations.TICKS_ENFRAME);
    }

    /** 攻击后节奏：被贴脸时干脆 slide_back / flash 撤离，否则短暂静立观察。 */
    private void enterPostAttack(boolean crowded) {
        if (crowded && random.nextFloat() < 0.62F) {
            if (random.nextFloat() < 0.68F) {
                playAction("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
            } else {
                triggerBurstSideMove();
            }
            return;
        }
        enterObserve(false);
    }

    /** 冷静静立观察（idle / 偶尔 idle_twitch，绝不循环碎步）。 */
    private void enterObserve(boolean longHold) {
        boolean twitch = random.nextFloat() < 0.24F;
        int ticks = (longHold ? 16 : 9) + random.nextInt(8);
        playAction(twitch ? "idle_twitch" : "idle", ticks);
        pushVel(Vec3.ZERO);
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

    private void triggerPhase2Transition(ServerLevel sl) {
        this.entityData.set(PHASE, 2);
        this.splitInvulnTicks = Level2StaffBossAnimations.TICKS_SPLIT + 8;
        float floorHp = (float) (this.getMaxHealth() * PHASE2_HP_RATIO);
        if (this.getHealth() < floorHp) {
            this.setHealth(floorHp);
        }
        this.setDeltaMovement(Vec3.ZERO);
        this.hurtMarked = true;
        broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CANCEL, 0, 0, 0, 0, 0, 0, 0, this.getId()));
        playAction("phase2_split", Level2StaffBossAnimations.TICKS_SPLIT);
    }

    private void performTeleport(double nx, double ny, double nz) {
        if (level() instanceof ServerLevel sl) {
            Vec3 clamped = LabyrinthServer.clampBossPosIfInLabyrinth(this, nx, ny, nz);
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_TELEPORT_RING, getX(), getY(), getZ(), 0, 0, 0, 1.0F, 0));
            this.setDeltaMovement(Vec3.ZERO);
            this.teleportTo(clamped.x, clamped.y, clamped.z);
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_TELEPORT_RING, clamped.x, clamped.y, clamped.z, 0, 0, 0, 1.0F, 0));
            broadcastAfterimage(sl, 0.42F);
        }
    }

    private void spawnCloneWithSlime(ServerLevel sl, ServerPlayer target) {
        Level2StaffCloneEntity clone = ModEntities.LEVEL2_STAFF_CLONE.get().create(sl);
        if (clone == null) return;
        Vec3 side = new Vec3(-horizontalDirTo(target).z, 0, horizontalDirTo(target).x).scale(2.8D);
        Vec3 clamped = LabyrinthServer.clampBossPosIfInLabyrinth(this, this.getX() + side.x, this.getY(), this.getZ() + side.z);
        double cx = clamped.x;
        double cy = clamped.y;
        double cz = clamped.z;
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
    public void knockback(double strength, double x, double z) {
        if (isPhaseTransitionInvulnerable()) return;
        super.knockback(strength, x, z);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isPhaseTransitionInvulnerable()) return false;
        float finalAmt = vulnerableTicks > 0 ? amount * 1.25F : amount;
        if (!level().isClientSide && level() instanceof ServerLevel sl
                && getPhase() == 1
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            float threshold = (float) (this.getMaxHealth() * PHASE2_HP_RATIO);
            if (this.getHealth() - finalAmt <= threshold) {
                float capped = Math.max(0.0F, this.getHealth() - threshold);
                if (capped > 0.01F) {
                    super.hurt(source, capped);
                }
                this.setHealth(threshold);
                triggerPhase2Transition(sl);
                return true;
            }
        }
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
        this.yHeadRot = Mth.approachDegrees(this.yHeadRot, yaw, 32F);
        if (!Level2StaffBossAnimations.committed(currentAction, actionTicks + 1)) {
            this.yBodyRot = Mth.approachDegrees(this.yBodyRot, yaw, 18F);
            this.setYRot(this.yBodyRot);
        }
    }

    private Vec3 strikeDir() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    private boolean inArc(LivingEntity target, double range) {
        return horizontalDist(target) <= range && Math.abs(target.getY() - getY()) < 2.5
                && strikeDir().dot(horizontalDirTo(target)) >= .52 && hasLineOfSight(target);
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
                String next = this.entityData.get(ACTION_ANIM);
                state.getController().transitionLength(lastClientKey != null && lastClientKey.startsWith("weighted_bash")
                        ? 0 : next.startsWith("flash") ? 0 : next.startsWith("idle") ? 2 : 1);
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
