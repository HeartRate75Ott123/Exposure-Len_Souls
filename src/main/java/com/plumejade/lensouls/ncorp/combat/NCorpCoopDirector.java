package com.plumejade.lensouls.ncorp.combat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.entity.Level2StaffBossEntity;
import com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity;
import com.plumejade.lensouls.ncorp.network.NCorpVfxPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 二阶段真假双体智能协同导演（挂在真身实例上）。
 * <p>
 * <ul>
 *   <li>攻击令牌控制：避免真假身同帧释放高伤终结技导致不公平秒杀；</li>
 *   <li>动态绕背夹击：玩家面向谁，另一方自动以慢撤步/滑步绕向 120°~180° 侧背；</li>
 *   <li>连携 1 · 交叉快门：真身架包蓄焦，假身冲步快攻封锁走位；</li>
 *   <li>连携 2 · 钉震接力：假身叠满 ≥4 层定格尖钉，真身闪步切入引爆震颤；</li>
 *   <li>连携 3 · 经验错位：真身短时间承伤超阈值时触发 Glitch + 猩红拉丝与假身瞬间互换位置。</li>
 * </ul>
 */
public final class NCorpCoopDirector {
    private final Level2StaffBossEntity boss;
    private int attackTokenOwner; // 0=自由, 1=真身, 2=假身
    private int tokenCooldown;
    private int comboCooldown = 140;
    private int swapCooldown = 180;
    private float recentDamageTaken;
    private int damageDecayTick;

    public NCorpCoopDirector(Level2StaffBossEntity boss) {
        this.boss = boss;
    }

    public boolean tryClaimToken(int who) {
        if (attackTokenOwner == 0 || attackTokenOwner == who) {
            attackTokenOwner = who;
            tokenCooldown = who == 1 ? 60 : 46;
            return true;
        }
        return false;
    }

    public void releaseToken(int who) {
        if (attackTokenOwner == who) {
            attackTokenOwner = 0;
            tokenCooldown = 0;
        }
    }

    public void onBossDamaged(float amount) {
        recentDamageTaken += amount;
        damageDecayTick = 50;
    }

    public void tick(ServerLevel level, ServerPlayer target, Level2StaffCloneEntity clone) {
        if (tokenCooldown > 0 && --tokenCooldown == 0) attackTokenOwner = 0;
        if (comboCooldown > 0) comboCooldown--;
        if (swapCooldown > 0) swapCooldown--;
        if (damageDecayTick > 0) {
            damageDecayTick--;
            if (damageDecayTick == 0) recentDamageTaken = 0.0F;
        }
        if (clone == null || !clone.isAlive()) return;

        // ── 连携 3：经验错位（真身 2.5s 内掉血 >= 11% 最大生命 → 瞬时互换位置 + Glitch） ──
        boolean clonePaused = StunPauseHelper.isStunPaused(clone);
        if (!clonePaused && swapCooldown <= 0 && recentDamageTaken >= boss.getMaxHealth() * 0.11F && !boss.isSplitting()) {
            swapCooldown = 260;
            recentDamageTaken = 0.0F;
            Vec3 bPos = boss.position();
            Vec3 cPos = clone.position();
            float bYaw = boss.getYRot();
            float cYaw = clone.getYRot();

            boss.teleportTo(cPos.x, cPos.y, cPos.z);
            boss.setYRot(cYaw);
            boss.yBodyRot = cYaw;
            boss.setYHeadRot(cYaw);

            clone.teleportTo(bPos.x, bPos.y, bPos.z);
            clone.setYRot(bYaw);
            clone.yBodyRot = bYaw;
            clone.setYHeadRot(bYaw);

            NCorpVfxPacket pkt = new NCorpVfxPacket(NCorpVfxPacket.KIND_SWAP_GLITCH,
                    bPos.x, bPos.y + 1.1, bPos.z,
                    cPos.x, cPos.y + 1.1, cPos.z,
                    1.2F, boss.getId());
            PacketDistributor.sendToPlayer(target, pkt);
            boss.triggerImmediateStrafeBack();
            clone.triggerSnapshotPress();
            return;
        }

        // ── 连携 2：钉震接力（假身把玩家定格尖钉叠到 >= 4 → 真身闪步切入重击引爆） ──
        if (comboCooldown <= 0 && NCorpPinningNailState.get(target.getUUID()) >= 4 && boss.isReadyForCoop()) {
            comboCooldown = 210;
            boss.startCoopTremorFinisher(target);
            return;
        }

        // ── 连携 1：交叉快门（真身开始蓄焦时，假身立刻冲步贴身逼走位） ──
        if (!clonePaused && boss.isEnframing() && clone.isReadyForCoop()) {
            clone.triggerCrossShutterRush(target);
        }
    }
}
