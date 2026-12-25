package com.plumejade.lensouls.ncorp.entity;

import com.plumejade.lensouls.animation.Level2StaffBossAnimations;
import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.entity.Level2StaffBossEntity;
import com.plumejade.lensouls.ncorp.combat.NCorpPinningNailState;
import com.plumejade.lensouls.ncorp.network.NCorpVfxPacket;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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
 * N公司2级员工二阶段分裂假身（{@code lensouls:level2_staff_clone}）。
 * <p>
 * <ul>
 *   <li>模型与贴图与真身 <b>100% 完全相同</b>（不做任何染色/着色器偏移）；</li>
 *   <li>唯一视觉破绽：每隔 2.2~3.8s（及受击/冲步时）体表突然迸发诡异黏稠的猩红血浆粒子；</li>
 *   <li>绝不走路、绝不发呆：全程以守门人式侧撤步 / 滑步 / 冲步配合真身绕背夹击；</li>
 *   <li>无独立血条；死亡后通知真身进入 9 秒再生倒计时并赋予真身 3 秒易伤。</li>
 * </ul>
 */
public class Level2StaffCloneEntity extends Monster implements GeoEntity {

    private static final EntityDataAccessor<String> ANIM =
            SynchedEntityData.defineId(Level2StaffCloneEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ANIM_SEQ =
            SynchedEntityData.defineId(Level2StaffCloneEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animCache = GeckoLibUtil.createInstanceCache(this);
    private String lastClientKey = "";

    @Nullable
    private UUID ownerUuid;
    private int actionTicks = 0;
    private int actionLen = 0;
    private String currentAction = "clone_emerge";
    private int strafeDir = 1;
    private int strafeSwitchTick = 40;
    private int plasmaCooldown = 50;
    private int afterimageTick = 0;
    private boolean hit1Done, hit2Done;

    public Level2StaffCloneEntity(EntityType<? extends Level2StaffCloneEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public void bindOwner(UUID ownerId) {
        this.ownerUuid = ownerId;
    }

    @Nullable
    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public boolean isReadyForCoop() {
        return this.isAlive() && actionTicks >= actionLen && !"clone_emerge".equals(currentAction);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANIM, "clone_emerge");
        builder.define(ANIM_SEQ, 0);
    }

    @Override
    public boolean removeWhenFarAway(double d) { return false; }

    @Override
    protected boolean shouldDespawnInPeaceful() { return false; }

    @Override
    public boolean isPersistenceRequired() { return true; }

    @Override
    protected void registerGoals() {}

    private void playAnim(String name, int lengthTicks) {
        this.currentAction = name;
        this.actionTicks = 0;
        this.actionLen = lengthTicks;
        this.hit1Done = this.hit2Done = false;
        this.entityData.set(ANIM, name);
        this.entityData.set(ANIM_SEQ, this.entityData.get(ANIM_SEQ) + 1);
    }

    public void triggerCrossShutterRush(ServerPlayer target) {
        if (!isAlive()) return;
        face(target);
        playAnim("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
        Vec3 dir = horizontalDirTo(target);
        pushVel(dir.scale(0.85D));
        broadcastAfterimage(0.32F);
    }

    public void triggerSnapshotPress() {
        if (!isAlive()) return;
        playAnim("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !(level() instanceof ServerLevel sl)) return;
        if (StunPauseHelper.isStunPaused(this)) return;

        // 假身专属破绽：每隔 2.2~3.8 秒爆出诡异血浆粒子
        if (--plasmaCooldown <= 0) {
            plasmaCooldown = 44 + this.random.nextInt(32);
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                    this.getX(), this.getY() + 1.05D, this.getZ(), 0, 0, 0, 1.0F, this.getId()));
        }

        // 若真身已不在，假身立刻爆散
        Level2StaffBossEntity owner = findOwner(sl);
        if (owner == null || !owner.isAlive()) {
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                    this.getX(), this.getY() + 1.0D, this.getZ(), 0, 0, 0, 1.6F, this.getId()));
            this.discard();
            return;
        }

        LivingEntity tgt = owner.getTarget();
        if (!(tgt instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) return;
        this.setTarget(player);
        face(player);

        double dist = horizontalDist(player);
        actionTicks++;

        // 持续红残影（撤步/滑步/冲步）
        if (++afterimageTick % 4 == 0 && (currentAction.startsWith("strafe") || currentAction.equals("dash_pursuit") || currentAction.equals("slide_step"))) {
            broadcastAfterimage(0.30F);
        }

        switch (currentAction) {
            case "clone_emerge" -> {
                if (actionTicks >= actionLen) startStrafe(player, owner);
            }
            case "dash_pursuit" -> {
                if (actionTicks == 1) {
                    pushVel(horizontalDirTo(player).scale(0.92D));
                    broadcastAfterimage(0.34F);
                }
                if (actionTicks >= actionLen || dist < 2.6D) {
                    playAnim("corner_point", Level2StaffBossAnimations.TICKS_CORNER_POINT);
                }
            }
            case "slide_step" -> {
                if (actionTicks >= actionLen) startStrafe(player, owner);
            }
            case "corner_point" -> {
                if (actionTicks == 5 && !hit1Done) {
                    hit1Done = true;
                    pushVel(horizontalDirTo(player).scale(0.58D));
                    sl.playSound(null, getX(), getEyeY(), getZ(), ModSounds.LEVEL2_STAFF_STEEL_SLAM_1.get(), SoundSource.HOSTILE, 1.25F, 1.05F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), horizontalDirTo(player).x, 0, horizontalDirTo(player).z, 2.2F, 0));
                    if (dist <= 3.1D) hitWithNail(player, 7.5F, 1);
                } else if (actionTicks == 13 && !hit2Done) {
                    hit2Done = true;
                    pushVel(horizontalDirTo(player).scale(0.55D));
                    sl.playSound(null, getX(), getEyeY(), getZ(), ModSounds.LEVEL2_STAFF_STEEL_SLAM_2.get(), SoundSource.HOSTILE, 1.25F, 1.02F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), horizontalDirTo(player).x, 0, horizontalDirTo(player).z, 2.3F, 1));
                    if (dist <= 3.2D) hitWithNail(player, 8.5F, 2);
                }
                if (actionTicks >= actionLen) {
                    startStrafe(player, owner);
                }
            }
            case "snapshot_counter" -> {
                if (actionTicks == 9 && !hit1Done) {
                    hit1Done = true;
                    pushVel(horizontalDirTo(player).scale(-0.48D));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                            player.getX(), player.getY() + 1.1D, player.getZ(), 0, 0, 0, 1.15F, 0));
                    if (dist <= 11.0D) {
                        hitWithNail(player, 6.5F, 2);
                        PacketDistributor.sendToPlayer(player, new NCorpVfxPacket(NCorpVfxPacket.KIND_PHOTO_SCREEN, 0, 0, 0, 0, 0, 0, 1.0F, 0));
                    }
                }
                if (actionTicks >= actionLen) startStrafe(player, owner);
            }
            default -> {
                // 守门人式动态绕背夹击：始终试图与真身形成 120°~180° 夹角，绝不站桩发呆
                if (--strafeSwitchTick <= 0) {
                    strafeSwitchTick = 32 + random.nextInt(26);
                    strafeDir = -strafeDir;
                }
                Vec3 toPlayer = horizontalDirTo(player);
                Vec3 bossFromPlayer = owner.position().subtract(player.position());
                Vec3 idealDir = bossFromPlayer.lengthSqr() > 0.25D
                        ? new Vec3(-bossFromPlayer.x, 0, -bossFromPlayer.z).normalize()
                        : new Vec3(-toPlayer.z * strafeDir, 0, toPlayer.x * strafeDir);
                Vec3 right = new Vec3(-toPlayer.z, 0, toPlayer.x);
                Vec3 moveDir;
                if (dist > 7.5D) {
                    playAnim("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
                    return;
                } else if (dist < 2.8D && owner.getCoopDirector().tryClaimToken(2)) {
                    playAnim("corner_point", Level2StaffBossAnimations.TICKS_CORNER_POINT);
                    return;
                } else {
                    double dotRight = idealDir.dot(right);
                    String animName = dotRight >= 0.0D ? "strafe_right" : "strafe_left";
                    if (dist < 3.6D) animName = "strafe_back";
                    if (!animName.equals(currentAction)) {
                        playAnim(animName, 40);
                    }
                    moveDir = right.scale(dotRight >= 0 ? 0.22D : -0.22D).add(toPlayer.scale(dist < 3.6D ? -0.18D : 0.14D));
                }
                this.setDeltaMovement(moveDir.x, this.getDeltaMovement().y, moveDir.z);
                this.hurtMarked = true;

                if (actionTicks >= 24 && random.nextFloat() < 0.08F && owner.getCoopDirector().tryClaimToken(2)) {
                    if (dist <= 4.5D) playAnim("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
                    else playAnim("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                }
            }
        }
    }

    private void startStrafe(ServerPlayer player, Level2StaffBossEntity owner) {
        owner.getCoopDirector().releaseToken(2);
        Vec3 toP = horizontalDirTo(player);
        String name = random.nextBoolean() ? "strafe_left" : "strafe_right";
        playAnim(name, 36);
        pushVel(new Vec3(-toP.z * (name.equals("strafe_right") ? 0.35D : -0.35D), 0, toP.x * (name.equals("strafe_right") ? 0.35D : -0.35D)));
    }

    private void hitWithNail(ServerPlayer player, float dmg, int stacks) {
        player.hurt(this.damageSources().mobAttack(this), dmg);
        NCorpPinningNailState.add(player, stacks);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && level() instanceof ServerLevel sl) {
            // 受击时额外爆出一次血浆破绽，给予眼尖的玩家反馈
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                    this.getX(), this.getY() + 1.05D, this.getZ(), 0, 0, 0, 0.85F, this.getId()));
        }
        return ok;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl) {
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_PLASMA_BURST,
                    this.getX(), this.getY() + 1.0D, this.getZ(), 0, 0, 0, 1.85F, this.getId()));
            Level2StaffBossEntity owner = findOwner(sl);
            if (owner != null) {
                owner.onCloneDefeated();
            }
        }
    }

    @Nullable
    private Level2StaffBossEntity findOwner(ServerLevel sl) {
        if (ownerUuid == null) return null;
        if (sl.getEntity(ownerUuid) instanceof Level2StaffBossEntity b) return b;
        return null;
    }

    private void pushVel(Vec3 horizontal) {
        this.setDeltaMovement(horizontal.x, this.getDeltaMovement().y, horizontal.z);
        this.hurtMarked = true;
    }

    private void face(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * (180F / Math.PI)) - 90F;
        this.yBodyRotO = this.yRotO = this.yHeadRotO = yaw;
        this.yBodyRot = this.yHeadRot = yaw;
        this.setYRot(yaw);
    }

    private double horizontalDist(LivingEntity t) {
        return Math.hypot(this.getX() - t.getX(), this.getZ() - t.getZ());
    }

    private Vec3 horizontalDirTo(LivingEntity t) {
        Vec3 v = new Vec3(t.getX() - this.getX(), 0, t.getZ() - this.getZ());
        return v.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : v.normalize();
    }

    private void broadcastAfterimage(float durSec) {
        if (level() instanceof ServerLevel sl) {
            broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_AFTERIMAGE, 0, 0, 0, 0, 0, 0, durSec, this.getId()));
        }
    }

    private void broadcast(ServerLevel sl, NCorpVfxPacket pkt) {
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(64.0D))) {
            PacketDistributor.sendToPlayer(sp, pkt);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "clone_ctrl", 2, state -> {
            String key = this.entityData.get(ANIM) + "#" + this.entityData.get(ANIM_SEQ);
            if (!key.equals(lastClientKey)) {
                lastClientKey = key;
                state.getController().forceAnimationReset();
            }
            state.setAnimation(Level2StaffBossAnimations.byName(this.entityData.get(ANIM)));
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animCache;
    }
}
