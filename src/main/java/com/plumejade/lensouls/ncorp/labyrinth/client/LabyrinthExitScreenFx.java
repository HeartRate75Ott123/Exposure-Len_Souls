package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.client.fx.ScreenFxEffect;
import com.plumejade.lensouls.client.fx.ScreenFxManager;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;

/** 跨维后迷宫会话被清理，退场计时由屏幕特效自己持有。 */
final class LabyrinthExitScreenFx implements ScreenFxEffect {
    private float elapsed;
    private float opening;
    private float coverage;
    private boolean returned;

    @Override
    public boolean update(float dt) {
        var mc = LabyrinthClient.mc();
        if (mc.player == null || !mc.player.isAlive()) return false;
        elapsed += dt;
        if (!Labyrinth.in(mc.level)) returned = true;
        if (returned) {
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
