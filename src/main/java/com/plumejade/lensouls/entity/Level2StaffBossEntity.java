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
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * 重制版 N公司2级员工 Boss（1.5x 实战体型 · 零发呆高欲望连贯AI · 策略后撤接尖钉/拍摄 · 实时瞄准追踪 · 二阶段猩红分裂）。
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
    private String currentAction = "idle";
    private int actionTicks = 0;
    private int actionLen = 0;
    private int strafeDir = 1;
    private Vec3 launch = Vec3.ZERO;

    // 策略连招派生队列（如 slide_back 落地后 0 帧停顿直接接 spike / enframe / snapshot）
    @Nullable
    private String queuedFollowUp = null;

    // 技能状态标记与快节奏冷却
    private boolean hit1, hit2, hit3, charged, shotFired, spawnedClone;
    private int coinDingsLeft = 0;
    private int coinDingTimer = 0;
    private int enframeCooldown = 75;
    private int snapshotCooldown = 40;
    private int spikeCooldown = 14;
    private int teleportCooldown = 150;

    // 二阶段与假身
    @Nullable
    private UUID cloneUuid;
    private int cloneRespawnTimer = 0;
    private int vulnerableTicks = 0; // 击杀假身后真身获得 3s 易伤
    private int splitInvulnTicks = 0; // 转阶段 / 开战演出短无敌保护

    // 防连重音效索引（真假身共享：steel_slam_1~2、投掷 a/b、快拍 1/2）
    private int lastSteelSlamIdx = -1;
    private int lastNailThrowIdx = -1;
    private int lastQuickSnapIdx = -1;

    private static final class DelayedSound {
        int ticksLeft;
        final double x, y, z;
        final SoundEvent sound;
        final float vol, pitch;

        DelayedSound(int ticksLeft, double x, double y, double z, SoundEvent sound, float vol, float pitch) {
            this.ticksLeft = ticksLeft;
            this.x = x;
            this.y = y;
            this.z = z;
            this.sound = sound;
            this.vol = vol;
            this.pitch = pitch;
        }
    }

    private final List<DelayedSound> delayedSounds = new ArrayList<>();

    public Level2StaffBossEntity(EntityType<? extends Level2StaffBossEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    /** 镜像迷宫对话抽搐结束 → 切入实战：播放 0.70s 衔接动画 + 二阶段同款猩红血浆/黏液爆裂特效。 */
    public void beginLabyrinthCombatIntro(ServerLevel sl) {
        this.splitInvulnTicks = Level2StaffBossAnimations.TICKS_COMBAT_INTRO;
        this.queuedFollowUp = null;
        playAction("combat_intro", Level2StaffBossAnimations.TICKS_COMBAT_INTRO);
        broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SWAP_GLITCH,
                getX(), getY() + 1.50D, getZ(), getX(), getY() + 2.40D, getZ(), 1.15F, getId()));
        broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                getX(), getY() + 1.50D, getZ(), 0, 0, 0, 1.55F, getId()));
        playSoundAt(ModSounds.LEVEL2_STAFF_BLOOD_BOOM.get(), 1.55F, 0.94F + random.nextFloat() * 0.08F);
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
        return "phase2_split".equals(entityData.get(ACTION_ANIM));
    }

    public boolean isPhaseTransitionInvulnerable() {
        return isSplitting() || splitInvulnTicks > 0;
    }

    public boolean isEnframing() {
        return "enframe_subject".equals(currentAction);
    }

    public boolean isReadyForCoop() {
        return this.isAlive() && !isSplitting() && !"combat_intro".equals(currentAction)
                && ("idle".equals(currentAction)
                || "idle_twitch".equals(currentAction)
                || currentAction.startsWith("slide_")
                || currentAction.startsWith("flash_"));
    }

    public void triggerImmediateStrafeBack() {
        startStrategicSlideBack(null);
    }

    public void startCoopTremorFinisher(ServerPlayer target) {
        faceTarget(target);
        Vec3 behind = target.position().subtract(target.getLookAngle().multiply(1, 0, 1).normalize().scale(3.1D));
        performTeleport(behind.x, getY(), behind.z);
        queuedFollowUp = null;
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
        this.launch = Vec3.ZERO;
        this.actionTicks = 0;
        this.actionLen = lengthTicks;
        this.hit1 = this.hit2 = this.hit3 = this.charged = this.shotFired = this.spawnedClone = false;
        this.entityData.set(ACTION_ANIM, name);
        this.entityData.set(ACTION_SEQ, this.entityData.get(ACTION_SEQ) + 1);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // 客户端静止蓄焦/瞄准时，绕开原版 tickHeadTurn 的“静止锁死 yBodyRot”行为，让整个身体实时紧咬服务端同步朝向！
        if (this.level().isClientSide && this.isAlive()) {
            float targetYaw = this.getYHeadRot();
            this.yBodyRot = Mth.approachDegrees(this.yBodyRot, targetYaw, 48.0F);
            this.setYRot(this.yBodyRot);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !(level() instanceof ServerLevel sl)) return;

        tickDelayedSounds(sl);

        this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        this.bossEvent.setVisible(this.isAlive() && !this.isDeadOrDying());

        // 直接扣血也能到达锁血线，不能等待定身结束或重新索敌。
        if (isAlive() && getPhase() == 1 && getHealth() <= phase2FloorHp()) {
            triggerPhase2Transition(sl);
            return;
        }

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
            // 丢失目标不打断分裂。未生成的分身由重新索敌后的再生逻辑补齐。
            if (isSplitting() && ++actionTicks < actionLen) return;
            if (!"idle".equals(currentAction)) playAction("idle", 0);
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

        // 动作期间实时追踪目标（远程瞄准/蓄焦阶段高角速度紧咬，消除朝空气放炮的呆滞感）
        faceTarget(target);
        actionTicks++;

        double dist = horizontalDist(target);
        Vec3 fwd = Level2StaffBossAnimations.committed(currentAction, actionTicks) ? strikeDir() : horizontalDirTo(target);
        Vec3 rightVec = new Vec3(-fwd.z, 0, fwd.x);

        switch (currentAction) {
            case "combat_intro" -> {
                pushVel(Vec3.ZERO);
                if (actionTicks == 2 && !hit1) {
                    // 0.10s 剧烈抽搐定格帧：二阶段同款猩红黏液拉丝 + 血浆溅射 + 镜头重震
                    hit1 = true;
                    Vec3 c = new Vec3(getX(), getY() + 1.55D, getZ());
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.85F, 0));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLIME_TENDRIL,
                            c.x, c.y, c.z, c.x + rightVec.x * 2.4D, c.y - 0.35D, c.z + rightVec.z * 2.4D, 1.25F, getId()));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLIME_TENDRIL,
                            c.x, c.y, c.z, c.x - rightVec.x * 2.4D, c.y - 0.35D, c.z - rightVec.z * 2.4D, 1.25F, getId()));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                            c.x, c.y, c.z, 0, 0, 0, 1.65F, getId()));
                } else if (actionTicks == 6 && !hit2) {
                    hit2 = true;
                    broadcastAfterimage(sl, 0.38F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                            getX(), getY() + 1.25D, getZ(), 0, 0, 0, 1.05F, getId()));
                }
                if (actionTicks >= actionLen) {
                    // 甩包入战备完成，0 停顿直接发动首攻！
                    chooseNextCombatMove(sl, target, dist);
                }
            }
            case "phase2_split" -> {
                pushVel(Vec3.ZERO);
                if (actionTicks == 12) {
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.85F, 0));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SWAP_GLITCH,
                            getX(), getY() + 1.55D, getZ(), getX(), getY() + 2.45D, getZ(), 1.1F, getId()));
                }
                if (actionTicks == 18 && !spawnedClone) {
                    spawnedClone = true;
                    spawnCloneWithSlime(sl, target);
                }
                if (actionTicks >= actionLen) {
                    chooseNextCombatMove(sl, target, dist);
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
                    if (dash) {
                        playSoundAt(ModSounds.LEVEL2_STAFF_DASH.get(), 1.55F, 0.95F + random.nextFloat() * 0.12F);
                    } else if (currentAction.startsWith("flash_")) {
                        playSoundAt(ModSounds.LEVEL2_STAFF_JUMP.get(), 1.65F, 0.96F + random.nextFloat() * 0.12F);
                    } else {
                        playSoundAt(ModSounds.LEVEL2_STAFF_DODGE.get(), 1.50F, 0.95F + random.nextFloat() * 0.14F);
                    }
                }
                double speed = Level2StaffBossAnimations.speed(currentAction, actionTicks);
                if (dash) speed = Math.min(speed, Math.max(0, dist - 2.40D));
                pushVel(launch.scale(speed));
                if (speed > .45) broadcastAfterimage(sl, 0.34F);
                boolean landedInReach = dash && actionTicks >= 8 && dist <= 3.75D;
                if (landedInReach || (dash && actionTicks >= actionLen)) {
                    if (dist <= 3.95D && coopDirector.tryClaimToken(1)) {
                        if (random.nextFloat() < 0.52F) startCornerPoint();
                        else startWeightedBash(target);
                    } else {
                        chooseNextCombatMove(sl, target, dist);
                    }
                } else if (!dash && actionTicks >= actionLen) {
                    chooseAfterReposition(sl, target, dist, back);
                }
            }
            case "corner_point" -> {
                if (actionTicks == 7 && !hit1) {
                    hit1 = true;
                    pushVel(fwd.scale(0.72D));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.38D, getZ(), fwd.x, 0, fwd.z, 2.75F, (getId() << 2) | 0));
                    if (inArc(target, 3.70D)) {
                        playSoundAt(nextSteelSlamSound(), 0.85F, 1.08F + random.nextFloat() * 0.06F);
                        meleeStrike(target, 9.5F, 1, false);
                    } else {
                        playSoundAt(ModSounds.LEVEL2_STAFF_SWING_MISS.get(), 0.65F, 0.98F + random.nextFloat() * 0.06F);
                    }
                } else if (actionTicks == 16 && !hit2) {
                    hit2 = true;
                    pushVel(fwd.scale(0.68D));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.38D, getZ(), fwd.x, 0, fwd.z, 2.85F, (getId() << 2) | 1));
                    if (inArc(target, 3.90D)) {
                        playSoundAt(nextSteelSlamSound(), 0.88F, 1.08F + random.nextFloat() * 0.06F);
                        meleeStrike(target, 11.0F, 2, false);
                    } else {
                        playSoundAt(ModSounds.LEVEL2_STAFF_SWING_MISS.get(), 0.65F, 1.04F + random.nextFloat() * 0.06F);
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterPostAttack(sl, target, dist, true);
                }
            }
            case "weighted_bash" -> {
                if (actionTicks == 9 && !hit1) {
                    hit1 = true;
                    pushVel(fwd.scale(0.78D));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.45D, getZ(), fwd.x, 0, fwd.z, 2.95F, (getId() << 2) | 0));
                    if (inArc(target, 3.90D)) {
                        playSoundAt(nextSteelSlamSound(), 1.00F, 0.90F + random.nextFloat() * 0.05F);
                        meleeStrike(target, 11.5F, 2, false);
                    } else {
                        playSoundAt(ModSounds.LEVEL2_STAFF_SWING_MISS.get(), 0.70F, 0.90F + random.nextFloat() * 0.05F);
                    }
                } else if (actionTicks == 19 && !hit2) {
                    hit2 = true;
                    pushVel(fwd.scale(0.60D));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.45D, getZ(), fwd.x, 0, fwd.z, 2.95F, (getId() << 2) | 1));
                    if (inArc(target, 4.00D)) {
                        playSoundAt(nextSteelSlamSound(), 1.00F, 0.92F + random.nextFloat() * 0.05F);
                        meleeStrike(target, 10.5F, 2, false);
                    } else {
                        playSoundAt(ModSounds.LEVEL2_STAFF_SWING_MISS.get(), 0.70F, 0.96F + random.nextFloat() * 0.05F);
                    }
                } else if (actionTicks == 29 && !hit3) {
                    hit3 = true;
                    pushVel(fwd.scale(0.88D));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.38D, getZ(), fwd.x, 0, fwd.z, 3.85F, (getId() << 2) | 2));
                    if (inArc(target, 4.55D)) {
                        playSoundAt(nextSteelSlamSound(), 1.00F, 0.82F + random.nextFloat() * 0.04F);
                        meleeStrike(target, 15.0F, 1, true);
                        broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                                target.getX(), target.getY() + 1.1D, target.getZ(), 0, 0, 0, 1.55F, 1));
                    } else {
                        playSoundAt(ModSounds.LEVEL2_STAFF_SWING_MISS.get(), 0.72F, 0.82F + random.nextFloat() * 0.05F);
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterPostAttack(sl, target, dist, true);
                }
            }
            case "spike_hit" -> {
                if (actionTicks == 9 && !hit1) {
                    hit1 = true;
                    spikeCooldown = 28;
                    snapBodyToTarget(target);
                    fireSpikeRay(sl, target, rightVec, 14.0D, 9.5F, 2, 1.00F);
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterPostAttack(sl, target, dist, false);
                }
            }
            case "spike_hit2" -> {
                if (actionTicks == 7 && !hit1) {
                    hit1 = true;
                    spikeCooldown = 38;
                    snapBodyToTarget(target);
                    fireSpikeRay(sl, target, rightVec, 14.0D, 7.5F, 2, 0.96F);
                } else if (actionTicks == 14 && !hit2) {
                    hit2 = true;
                    snapBodyToTarget(target);
                    pushVel(horizontalDirTo(target).scale(-0.34D));
                    fireSpikeRay(sl, target, rightVec, 14.5D, 8.5F, 2, 1.12F);
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterPostAttack(sl, target, dist, false);
                }
            }
            case "enframe_subject" -> {
                if (actionTicks == 5 && !charged) {
                    // 压身举镜到位 → 触发 1.20s 战斗蓄焦链（精准对齐 tick 29 / 1.45s 快门释放）
                    charged = true;
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_CAMERA_CHAIN, 0, 0, 0, 0, 0, 0, 1.35F, this.getId()));
                } else if (actionTicks == 29 && !shotFired) {
                    // 快门强光锥爆发：释放瞬间先对齐实时目标方向（全程跟踪后在后坐 4 tick 锁定），绝不朝空气放炮！
                    shotFired = true;
                    enframeCooldown = 120;
                    snapBodyToTarget(target);
                    Vec3 liveFwd = horizontalDirTo(target);
                    pushVel(liveFwd.scale(-0.48D));
                    broadcastAfterimage(sl, 0.30F);
                    Vec3 eye = this.getEyePosition().subtract(0.0D, 0.14D, 0.0D);
                    Vec3 dir = target.getEyePosition().subtract(0.0D, 0.25D, 0.0D).subtract(eye).normalize();
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHUTTER_CONE,
                            eye.x, eye.y, eye.z, dir.x, dir.y, dir.z, 19.0F, this.getId()));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SHAKE, 0, 0, 0, 0, 0, 0, 0.9F, 0));
                    if (dist <= 19.0D) {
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
                    enterPostAttack(sl, target, dist, false);
                }
            }
            case "snapshot_counter" -> {
                if (actionTicks == 9 && !shotFired) {
                    shotFired = true;
                    snapshotCooldown = 60;
                    snapBodyToTarget(target);
                    Vec3 liveFwd = horizontalDirTo(target);
                    pushVel(liveFwd.scale(-0.55D));
                    broadcastAfterimage(sl, 0.32F);
                    playSoundAt(nextQuickSnapSound(), 0.92F, 0.98F + random.nextFloat() * 0.06F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                            target.getX(), target.getY() + 1.1D, target.getZ(), 0, 0, 0, 1.30F, 0));
                    if (dist <= 14.0D && hasLineOfSight(target)) {
                        target.hurt(this.damageSources().indirectMagic(this, this), 9.0F);
                        NCorpPinningNailState.add(target, 2);
                        PacketDistributor.sendToPlayer(target,
                                new NCorpVfxPacket(NCorpVfxPacket.KIND_PHOTO_SCREEN, 0, 0, 0, 0, 0, 0, 1.0F, 0));
                    }
                }
                if (actionTicks >= actionLen) {
                    coopDirector.releaseToken(1);
                    enterPostAttack(sl, target, dist, false);
                }
            }
            default -> {
                // 战斗中绝不长发呆：仅极短换气（2~4 tick）立即切招
                pushVel(Vec3.ZERO);
                if (actionTicks >= Math.min(actionLen, 4) || dist < 3.6D || dist > 9.5D) {
                    chooseNextCombatMove(sl, target, dist);
                }
            }
        }
    }

    /** 发射独立中远程猩红/黑铁尖钉射线（纯着色器弹道，命中附带钉刺叠层）。 */
    private void fireSpikeRay(ServerLevel sl, ServerPlayer target, Vec3 rightVec,
                              double maxRange, float damage, int nailStacks, float pitch) {
        Vec3 origin = this.getEyePosition().add(rightVec.scale(0.38D)).subtract(0.0D, 0.22D, 0.0D);
        Vec3 targetCenter = target.getEyePosition().subtract(0.0D, 0.30D, 0.0D);
        Vec3 delta = targetCenter.subtract(origin);
        double distToTarget = delta.length();
        Vec3 dir = distToTarget < 1.0E-4 ? strikeDir() : delta.normalize();
        float fxRange = (float) Mth.clamp(distToTarget + 1.8D, 5.0D, maxRange);

        playSoundAt(nextNailThrowSound(), 0.62F, pitch);
        Level2StaffSpikeFxPacket pkt = new Level2StaffSpikeFxPacket(
                origin.x, origin.y, origin.z, dir.x, dir.y, dir.z, fxRange);
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(64.0D))) {
            PacketDistributor.sendToPlayer(sp, pkt);
        }

        if (distToTarget <= maxRange && hasLineOfSight(target)) {
            Vec3 actualToPlayer = target.getEyePosition().subtract(0.0D, 0.30D, 0.0D).subtract(origin);
            double proj = actualToPlayer.dot(dir);
            if (proj > 0.0D && proj <= maxRange) {
                double perpSq = actualToPlayer.subtract(dir.scale(proj)).lengthSqr();
                if (perpSq <= 1.30D * 1.30D) {
                    scheduleDelayedSound(3, target.getX(), target.getEyeY(), target.getZ(),
                            nextSteelSlamSound(), 0.95F, 1.24F + random.nextFloat() * 0.08F);
                    target.hurt(this.damageSources().indirectMagic(this, this), damage);
                    if (nailStacks > 0) NCorpPinningNailState.add(target, nailStacks);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                            target.getX(), target.getY() + 1.05D, target.getZ(), 0, 0, 0, 1.0F, 0));
                }
            }
        }
    }

    /** 招式收尾无缝连段调度：近战后高概率策略性后撤接尖钉/拍摄，否则直接切位或连攻，零发呆！ */
    private void enterPostAttack(ServerLevel sl, ServerPlayer target, double dist, boolean wasMelee) {
        int nails = NCorpPinningNailState.get(target.getUUID());
        if (wasMelee && dist <= 5.2D) {
            float r = random.nextFloat();
            // 策略性后撤步接尖钉 / 拍摄（核心博弈连段）
            if (r < 0.58F) {
                String plan = pickRangedFollowUp(nails);
                startStrategicSlideBack(plan);
                return;
            }
            if (r < 0.82F) {
                triggerBurstSideMove();
                return;
            }
            chooseNextCombatMove(sl, target, dist);
            return;
        }
        // 远程或拉距后：直接连贯切入下一动（极少 2~3 tick 短停保持冷酷压迫节奏）
        if (random.nextFloat() < 0.88F) {
            chooseNextCombatMove(sl, target, dist);
        } else {
            playAction("idle", 2 + random.nextInt(3));
            pushVel(Vec3.ZERO);
        }
    }

    @Nullable
    private String pickRangedFollowUp(int nails) {
        if (enframeCooldown <= 0 && (nails >= 3 || random.nextFloat() < 0.38F)) return "enframe";
        if (spikeCooldown <= 0) return "spike";
        if (snapshotCooldown <= 0) return "snapshot";
        return "spike";
    }

    private void startStrategicSlideBack(@Nullable String followUp) {
        this.queuedFollowUp = followUp;
        playAction("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
    }

    /** 位移落地 0 停顿衔接：策略后撤直接打出预挂的尖钉/拍摄，侧闪/侧滑立刻出招。 */
    private void chooseAfterReposition(ServerLevel sl, ServerPlayer target, double dist, boolean wasSlideBack) {
        String follow = this.queuedFollowUp;
        this.queuedFollowUp = null;
        int nails = NCorpPinningNailState.get(target.getUUID());

        if (wasSlideBack && dist <= 13.0D && coopDirector.tryClaimToken(1)) {
            if ("enframe".equals(follow) && enframeCooldown <= 0) {
                startEnframe();
                return;
            }
            if ("snapshot".equals(follow) && snapshotCooldown <= 0) {
                playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                return;
            }
            if ("spike".equals(follow) && spikeCooldown <= 10) {
                startSpikeAttack();
                return;
            }
            // 兜底：只要拉出空间就立刻打出一发远程压制
            if (enframeCooldown <= 0 && nails >= 3) {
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
        // 绝不站桩发呆：立刻接下一轮进攻或位移
        chooseNextCombatMove(sl, target, dist);
    }

    private void chooseNextCombatMove(ServerLevel sl, ServerPlayer target, double dist) {
        int nails = NCorpPinningNailState.get(target.getUUID());

        if (dist > 13.0D && teleportCooldown <= 0) {
            teleportCooldown = 150;
            Vec3 back = target.position().add(horizontalDirTo(target).scale(-4.0D));
            performTeleport(back.x, target.getY(), back.z);
            startWeightedBash(target);
            return;
        }

        // 中远距离（5.2~13.0 格）：高频尖钉压制 + 钉满引爆拍摄 + 爆发冲追 / 大位移侧闪
        if (dist >= 5.2D) {
            if (enframeCooldown <= 0 && (nails >= 3 || random.nextFloat() < 0.36F) && coopDirector.tryClaimToken(1)) {
                startEnframe();
                return;
            }
            if (dist <= 12.5D && spikeCooldown <= 0 && random.nextFloat() < 0.72F && coopDirector.tryClaimToken(1)) {
                startSpikeAttack();
                return;
            }
            if (snapshotCooldown <= 0 && random.nextFloat() < 0.42F && coopDirector.tryClaimToken(1)) {
                playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                return;
            }
            if (random.nextFloat() < 0.62F) {
                playAction("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
            } else {
                triggerBurstSideMove();
            }
            return;
        }

        // 贴身近战（<= 4.1 格）：强攻连击 + 主动策略后撤接尖钉/拍摄
        if (dist <= 4.1D) {
            if (coopDirector.tryClaimToken(1)) {
                float r = random.nextFloat();
                if (r < 0.36F) startCornerPoint();
                else if (r < 0.68F) startWeightedBash(target);
                else if (r < 0.90F) startStrategicSlideBack(pickRangedFollowUp(nails));
                else triggerBurstSideMove();
            } else {
                if (random.nextFloat() < 0.62F) startStrategicSlideBack(pickRangedFollowUp(nails));
                else triggerBurstSideMove();
            }
            return;
        }

        // 中近距离（4.1~5.2 格）：高频尖钉 / 抓拍 / 突进 / 策略后撤 / 大位移闪切
        float r = random.nextFloat();
        if (r < 0.36F && spikeCooldown <= 0 && coopDirector.tryClaimToken(1)) {
            startSpikeAttack();
        } else if (r < 0.64F) {
            playAction("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
        } else if (r < 0.78F && snapshotCooldown <= 0 && coopDirector.tryClaimToken(1)) {
            playAction("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
        } else if (r < 0.90F) {
            startStrategicSlideBack(pickRangedFollowUp(nails));
        } else {
            triggerBurstSideMove();
        }
    }

    private void triggerBurstSideMove() {
        boolean flash = random.nextFloat() < 0.56F;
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
        if (random.nextFloat() < 0.52F) {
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

    private float phase2FloorHp() {
        return (float) (getMaxHealth() * PHASE2_HP_RATIO);
    }

    @Override
    public void setHealth(float health) {
        if (level() instanceof ServerLevel sl && health < getHealth()) {
            if (isPhaseTransitionInvulnerable()) {
                return;
            }
            if (getPhase() == 1) {
                float floorHp = phase2FloorHp();
                if (health <= floorHp && StunPauseHelper.isStunPaused(this)) {
                    super.setHealth(floorHp);
                    triggerPhase2Transition(sl);
                    return;
                }
                if (health < floorHp) {
                    super.setHealth(floorHp);
                    triggerPhase2Transition(sl);
                    return;
                }
            }
        }
        super.setHealth(health);
    }

    private void triggerPhase2Transition(ServerLevel sl) {
        if (getPhase() != 1) return;
        this.entityData.set(PHASE, 2);
        this.queuedFollowUp = null;
        this.splitInvulnTicks = Level2StaffBossAnimations.TICKS_SPLIT + 8;
        StunPauseHelper.clearStunOnPhaseTransition(this);
        float floorHp = phase2FloorHp();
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
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_TELEPORT_RING, getX(), getY(), getZ(), 0, 0, 0, 1.25F, 0));
            this.setDeltaMovement(Vec3.ZERO);
            this.teleportTo(clamped.x, clamped.y, clamped.z);
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_TELEPORT_RING, clamped.x, clamped.y, clamped.z, 0, 0, 0, 1.25F, 0));
            playSoundAt(ModSounds.LEVEL2_STAFF_JUMP.get(), 1.18F, 0.90F + random.nextFloat() * 0.10F);
            broadcastAfterimage(sl, 0.42F);
        }
    }

    private void spawnCloneWithSlime(ServerLevel sl, ServerPlayer target) {
        Level2StaffCloneEntity clone = ModEntities.LEVEL2_STAFF_CLONE.get().create(sl);
        if (clone == null) return;
        Vec3 side = new Vec3(-horizontalDirTo(target).z, 0, horizontalDirTo(target).x).scale(3.2D);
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
                    getX(), getY() + 1.55D, getZ(), cx, cy + 1.55D, cz, 1.55F, this.getId()));
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                    cx, cy + 1.50D, cz, 0, 0, 0, 1.55F, clone.getId()));
            playSoundAt(ModSounds.LEVEL2_STAFF_BLOOD_BOOM.get(), 1.55F, 0.90F + random.nextFloat() * 0.12F);
        }
    }

    @Nullable
    private Level2StaffCloneEntity resolveClone(ServerLevel sl) {
        if (cloneUuid == null) return null;
        if (sl.getEntity(cloneUuid) instanceof Level2StaffCloneEntity c && c.isAlive()) return c;
        return null;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (isPhaseTransitionInvulnerable()) return true;
        return super.isInvulnerableTo(source);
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
                && getPhase() == 1) {
            float threshold = phase2FloorHp();
            if (this.getHealth() - finalAmt <= threshold) {
                float capped = Math.max(0.0F, this.getHealth() - threshold);
                if (capped > 0.01F) {
                    super.hurt(source, capped);
                }
                super.setHealth(threshold);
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
                        clone.getX(), clone.getY() + 1.50D, clone.getZ(), 0, 0, 0, 2.2F, clone.getId()));
                clone.discard();
            }
            LabyrinthServer.defeated(this);
        }
    }

    private void pushVel(Vec3 horizontal) {
        this.setDeltaMovement(horizontal.x, this.getDeltaMovement().y, horizontal.z);
        this.hurtMarked = true;
    }

    private void snapBodyToTarget(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * (180F / Math.PI)) - 90F;
        this.yBodyRot = yaw;
        this.setYHeadRot(yaw);
        this.setYRot(yaw);
    }

    private void faceTarget(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * (180F / Math.PI)) - 90F;
        boolean aiming = Level2StaffBossAnimations.isAimTracking(currentAction, actionTicks + 1);
        float headStep = aiming ? 60F : 36F;
        float bodyStep = aiming ? 48F : 24F;
        float nextHead = Mth.approachDegrees(this.yHeadRot, yaw, headStep);
        this.setYHeadRot(nextHead);
        if (!Level2StaffBossAnimations.committed(currentAction, actionTicks + 1)) {
            this.yBodyRot = Mth.approachDegrees(this.yBodyRot, yaw, bodyStep);
            this.setYRot(this.yBodyRot);
        }
    }

    private Vec3 strikeDir() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    private boolean inArc(LivingEntity target, double range) {
        return horizontalDist(target) <= range && Math.abs(target.getY() - getY()) < 3.2D
                && strikeDir().dot(horizontalDirTo(target)) >= .48 && hasLineOfSight(target);
    }

    private double horizontalDist(LivingEntity target) {
        return Math.hypot(this.getX() - target.getX(), this.getZ() - target.getZ());
    }

    private Vec3 horizontalDirTo(LivingEntity target) {
        Vec3 v = new Vec3(target.getX() - this.getX(), 0, target.getZ() - this.getZ());
        return v.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : v.normalize();
    }

    public void scheduleDelayedSound(int delayTicks, double x, double y, double z,
                                     SoundEvent sound, float vol, float pitch) {
        delayedSounds.add(new DelayedSound(Math.max(1, delayTicks), x, y, z, sound, vol, pitch));
    }

    private void tickDelayedSounds(ServerLevel sl) {
        if (delayedSounds.isEmpty()) return;
        Iterator<DelayedSound> it = delayedSounds.iterator();
        while (it.hasNext()) {
            DelayedSound ds = it.next();
            if (--ds.ticksLeft <= 0) {
                sl.playSound(null, ds.x, ds.y, ds.z, ds.sound, SoundSource.HOSTILE, ds.vol, ds.pitch);
                it.remove();
            }
        }
    }

    public SoundEvent nextSteelSlamSound() {
        lastSteelSlamIdx = lastSteelSlamIdx < 0 ? random.nextInt(2) : (1 - lastSteelSlamIdx);
        return lastSteelSlamIdx == 0
                ? ModSounds.LEVEL2_STAFF_STEEL_SLAM_1.get()
                : ModSounds.LEVEL2_STAFF_STEEL_SLAM_2.get();
    }

    public SoundEvent nextNailThrowSound() {
        lastNailThrowIdx = lastNailThrowIdx < 0 ? random.nextInt(2) : (1 - lastNailThrowIdx);
        return lastNailThrowIdx == 0
                ? ModSounds.LEVEL2_STAFF_NAIL_THROW_A.get()
                : ModSounds.LEVEL2_STAFF_SWING_MISS.get();
    }

    public SoundEvent nextQuickSnapSound() {
        lastQuickSnapIdx = lastQuickSnapIdx < 0 ? random.nextInt(2) : (1 - lastQuickSnapIdx);
        return lastQuickSnapIdx == 0
                ? ModSounds.LEVEL2_STAFF_QUICK_SNAP_1.get()
                : ModSounds.LEVEL2_STAFF_QUICK_SNAP_2.get();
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
                state.getController().transitionLength(
                        (lastClientKey != null && lastClientKey.startsWith("weighted_bash"))
                                || "combat_intro".equals(next)
                                || next.startsWith("flash") ? 0
                                : next.startsWith("idle") ? 2 : 1);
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
