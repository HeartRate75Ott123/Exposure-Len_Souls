package com.plumejade.lensouls.ncorp.entity;

import com.plumejade.lensouls.animation.Level2StaffBossAnimations;
import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.entity.Level2StaffBossEntity;
import com.plumejade.lensouls.ncorp.combat.NCorpPinningNailState;
import com.plumejade.lensouls.ncorp.network.NCorpVfxPacket;
import com.plumejade.lensouls.network.Level2StaffSpikeFxPacket;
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
 *   <li>模型与贴图与真身 <b>100% 完全相同</b>；</li>
 *   <li>唯一视觉破绽：每隔 2.2~3.8s（及受击时）体表突然迸发诡异黏稠的猩红血浆；</li>
 *   <li>与真身一致采用「静立观察（idle / idle_twitch）→ 瞬时滑撤/侧闪/冲步绕背切位 → 出招」节奏，不再循环碎步。</li>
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
    private int actionLen = Level2StaffBossAnimations.TICKS_EMERGE;
    private String currentAction = "clone_emerge";
    private Vec3 launch = Vec3.ZERO;
    private int plasmaCooldown = 50;
    private int spikeCooldown = 70;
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
        return this.isAlive()
                && ("idle".equals(currentAction) || "idle_twitch".equals(currentAction))
                && actionTicks >= 4;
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
        this.launch = Vec3.ZERO;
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
        pushVel(Vec3.ZERO);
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

        if (spikeCooldown > 0) spikeCooldown--;

        // 假身专属破绽：每隔 2.2~3.8 秒爆出诡异血浆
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

        Vec3 toPlayerNow = horizontalDirTo(player);
        Vec3 rightNow = new Vec3(-toPlayerNow.z, 0, toPlayerNow.x);

        switch (currentAction) {
            case "clone_emerge" -> {
                if (actionTicks >= actionLen) enterObserve(owner);
            }
            case "dash_pursuit", "flash_left", "flash_right", "slide_back", "slide_left", "slide_right" -> {
                boolean dash = currentAction.equals("dash_pursuit");
                boolean back = currentAction.equals("slide_back");
                if (actionTicks == 1) {
                    Vec3 forward = horizontalDirTo(player);
                    if (dash) launch = forward;
                    else if (back) launch = forward.scale(-1.0D);
                    else launch = new Vec3(-forward.z, 0, forward.x)
                            .scale(currentAction.endsWith("right") ? 1 : -1);
                }
                double speed = Level2StaffBossAnimations.speed(currentAction, actionTicks);
                if (dash) speed = Math.min(speed, Math.max(0, dist - 2.25));
                pushVel(launch.scale(speed));
                if (speed > .45) broadcastAfterimage(0.34F);
                boolean landedInReach = dash && actionTicks >= 9 && dist <= 3.4D;
                if (landedInReach || (dash && actionTicks >= actionLen)) {
                    if (dist <= 3.6D && (owner.isEnframing() || owner.getCoopDirector().tryClaimToken(2))) {
                        playAnim("corner_point", Level2StaffBossAnimations.TICKS_CORNER_POINT);
                    } else {
                        enterObserve(owner);
                    }
                } else if (!dash && actionTicks >= actionLen) {
                    // 滑撤或侧闪落地后，有机会立刻接远程尖钉或抓拍压制，否则短暂静立观察
                    if (dist >= 4.2D && dist <= 10.5D && random.nextFloat() < 0.45F && owner.getCoopDirector().tryClaimToken(2)) {
                        if (spikeCooldown <= 0 && random.nextFloat() < 0.65F) {
                            playAnim("spike_hit", Level2StaffBossAnimations.TICKS_SPIKE_HIT);
                        } else {
                            playAnim("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                        }
                    } else {
                        enterObserve(owner);
                    }
                }
            }
            case "corner_point" -> {
                if (actionTicks == 7 && !hit1Done) {
                    hit1Done = true;
                    pushVel(strikeDir().scale(0.58D));
                    sl.playSound(null, getX(), getEyeY(), getZ(), ModSounds.LEVEL2_STAFF_STEEL_SLAM_1.get(), SoundSource.HOSTILE, 1.25F, 1.05F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), strikeDir().x, 0, strikeDir().z, 2.2F, (getId() << 2) | 0));
                    if (inArc(player, 3.1D)) hitWithNail(player, 7.5F, 1);
                } else if (actionTicks == 16 && !hit2Done) {
                    hit2Done = true;
                    pushVel(strikeDir().scale(0.55D));
                    sl.playSound(null, getX(), getEyeY(), getZ(), ModSounds.LEVEL2_STAFF_STEEL_SLAM_2.get(), SoundSource.HOSTILE, 1.25F, 1.02F);
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_SLASH_ARC,
                            getX(), getY() + 1.15, getZ(), strikeDir().x, 0, strikeDir().z, 2.3F, (getId() << 2) | 1));
                    if (inArc(player, 3.2D)) hitWithNail(player, 8.5F, 2);
                }
                if (actionTicks >= actionLen) {
                    if (dist < 3.4D && random.nextFloat() < 0.60F) {
                        owner.getCoopDirector().releaseToken(2);
                        playAnim("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
                    } else {
                        enterObserve(owner);
                    }
                }
            }
            case "spike_hit" -> {
                if (actionTicks == 9 && !hit1Done) {
                    hit1Done = true;
                    spikeCooldown = 85;
                    fireCloneSpike(sl, player, rightNow);
                }
                if (actionTicks >= actionLen) enterObserve(owner);
            }
            case "snapshot_counter" -> {
                if (actionTicks == 9 && !hit1Done) {
                    hit1Done = true;
                    pushVel(horizontalDirTo(player).scale(-0.48D));
                    broadcast(sl, new NCorpVfxPacket(NCorpVfxPacket.KIND_VIEWFINDER_3D,
                            player.getX(), player.getY() + 1.1D, player.getZ(), 0, 0, 0, 1.15F, 0));
                    if (dist <= 11.0D && hasLineOfSight(player)) {
                        hitWithNail(player, 6.5F, 2);
                        PacketDistributor.sendToPlayer(player, new NCorpVfxPacket(NCorpVfxPacket.KIND_PHOTO_SCREEN, 0, 0, 0, 0, 0, 0, 1.0F, 0));
                    }
                }
                if (actionTicks >= actionLen) enterObserve(owner);
            }
            default -> {
                // 静立观察（idle / idle_twitch）→ 瞬间爆发切向真身对侧绕背夹击或直接出招
                pushVel(Vec3.ZERO);
                boolean crowded = actionTicks >= 4 && dist < 2.6D;
                if (actionTicks < actionLen && !crowded && dist <= 8.5D) {
                    return;
                }

                if (dist > 7.5D) {
                    playAnim("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
                    return;
                }
                if (dist < 2.9D) {
                    if (owner.getCoopDirector().tryClaimToken(2)) {
                        playAnim("corner_point", Level2StaffBossAnimations.TICKS_CORNER_POINT);
                    } else {
                        playAnim("slide_back", Level2StaffBossAnimations.TICKS_SLIDE);
                    }
                    return;
                }

                // 中距离：优先夺取夹角切位或释放远程尖钉/抓拍协同叠钉
                if (random.nextFloat() < 0.44F && owner.getCoopDirector().tryClaimToken(2)) {
                    if (dist <= 4.3D) {
                        playAnim("dash_pursuit", Level2StaffBossAnimations.TICKS_DASH);
                    } else if (spikeCooldown <= 0 && random.nextFloat() < 0.60F) {
                        playAnim("spike_hit", Level2StaffBossAnimations.TICKS_SPIKE_HIT);
                    } else {
                        playAnim("snapshot_counter", Level2StaffBossAnimations.TICKS_SNAPSHOT);
                    }
                    return;
                }

                // 朝与真身形成 120°~180° 对角夹击方向爆发侧闪 / 侧滑
                Vec3 bossFromPlayer = owner.position().subtract(player.position());
                Vec3 idealDir = bossFromPlayer.lengthSqr() > 0.25D
                        ? new Vec3(-bossFromPlayer.x, 0, -bossFromPlayer.z).normalize()
                        : rightNow.scale(random.nextBoolean() ? 1.0D : -1.0D);
                double dotRight = idealDir.dot(rightNow);
                boolean flash = random.nextFloat() < 0.55F;
                String side = dotRight >= 0.0D ? "right" : "left";
                playAnim((flash ? "flash_" : "slide_") + side,
                        flash ? Level2StaffBossAnimations.TICKS_FLASH : Level2StaffBossAnimations.TICKS_SLIDE);
            }
        }
    }

    private void fireCloneSpike(ServerLevel sl, ServerPlayer player, Vec3 rightVec) {
        Vec3 origin = this.getEyePosition().add(rightVec.scale(0.30D)).subtract(0.0D, 0.22D, 0.0D);
        Vec3 targetCenter = player.getEyePosition().subtract(0.0D, 0.30D, 0.0D);
        Vec3 delta = targetCenter.subtract(origin);
        double d = delta.length();
        Vec3 dir = d < 1.0E-4 ? strikeDir() : delta.normalize();
        float fxRange = (float) Mth.clamp(d + 1.5D, 4.5D, 11.5D);

        sl.playSound(null, getX(), getEyeY(), getZ(), ModSounds.LEVEL2_STAFF_SPIKE_HIT.get(), SoundSource.HOSTILE, 1.15F, 1.06F);
        Level2StaffSpikeFxPacket pkt = new Level2StaffSpikeFxPacket(
                origin.x, origin.y, origin.z, dir.x, dir.y, dir.z, fxRange);
        for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(64.0D))) {
            PacketDistributor.sendToPlayer(sp, pkt);
        }

        if (d <= 11.5D && hasLineOfSight(player)) {
            Vec3 actual = player.getEyePosition().subtract(0.0D, 0.30D, 0.0D).subtract(origin);
            double proj = actual.dot(dir);
            if (proj > 0.0D && proj <= 11.5D && actual.subtract(dir.scale(proj)).lengthSqr() <= 1.2D * 1.2D) {
                hitWithNail(player, 6.5F, 2);
            }
        }
    }

    private void enterObserve(Level2StaffBossEntity owner) {
        owner.getCoopDirector().releaseToken(2);
        boolean twitch = random.nextFloat() < 0.28F;
        playAnim(twitch ? "idle_twitch" : "idle", 10 + random.nextInt(9));
        pushVel(Vec3.ZERO);
    }

    private void hitWithNail(ServerPlayer player, float dmg, int stacks) {
        player.hurt(this.damageSources().mobAttack(this), dmg);
        NCorpPinningNailState.add(player, stacks);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && level() instanceof ServerLevel sl) {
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
                String next = this.entityData.get(ANIM);
                state.getController().transitionLength(lastClientKey != null && lastClientKey.startsWith("weighted_bash")
                        ? 0 : next.startsWith("flash") ? 0 : next.startsWith("idle") ? 2 : 1);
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
