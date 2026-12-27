package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.client.fx.ScreenFxEffect;
import com.plumejade.lensouls.client.fx.ScreenFxManager;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;

/** 跨维后迷宫会话被清理，退场计时由屏幕特效自己持有。 */
final class LabyrinthExitScreenFx implements ScreenFxEffect {
    private float elapsed;
    private float opening;
    private float coverage;
    private boolean returned;
    private boolean exitSounded;

    @Override
    public boolean update(float dt) {
        var mc = LabyrinthClient.mc();
        if (mc.player == null || !mc.player.isAlive()) return false;
        elapsed += dt;
        if (!Labyrinth.in(mc.level)) returned = true;
        if (returned) {
            if (!exitSounded) {
                exitSounded = true;
                // 回到原维度后再响一声血浆爆裂（事件内含 3 个变体，游戏随机取一个）
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        ModSounds.LEVEL2_STAFF_BLOOD_BOOM.get(), 1.0F, 0.90F + (float) Math.random() * 0.12F));
            }
            opening += dt;
            coverage = 1 - smooth((opening - 0.10F) / 0.85F);
            return opening < 0.95F;
        }
        if (LabyrinthClient.stage() != Labyrinth.LEAVE || elapsed > 5) return false;
        coverage = smooth((float) (LabyrinthClient.stageElapsed() / (Labyrinth.LEAVE_SECONDS - 0.12)));
        return true;
    }

    @Override
    public void apply(ScreenFxManager.State state) {
        state.plasmaCover = coverage;
        state.plasmaTime = elapsed;
    }

    private static float smooth(float t) {
        t = Math.clamp(t, 0F, 1F);
        return t * t * (3 - 2 * t);
    }
}
