package com.plumejade.lensouls.combat.xuyushi;

import com.plumejade.lensouls.client.fx.ScreenFxEffect;
import com.plumejade.lensouls.client.fx.ScreenFxManager;
import com.plumejade.lensouls.client.fx.ScreenProjector;
import com.plumejade.lensouls.combat.vfx.CombatArtsWorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 「虚与实」蓝槽近战弹反 3D 气浪的空间折射与热浪扰动（第一/第三人称统一跟随 3D 投影点）。
 */
@OnlyIn(Dist.CLIENT)
public final class ParryDistortScreenFx implements ScreenFxEffect {

    private static final float SUCCESS_DURATION_SEC = 0.74f;
    private static ParryDistortScreenFx active;

    private int actorId;
    private boolean success;
    private float age;
    private Vec3 worldAnchor;

    private ParryDistortScreenFx(int actorId, boolean success, Vec3 worldAnchor) {
        this.actorId = actorId;
        this.success = success;
        this.worldAnchor = worldAnchor;
    }

    public static void triggerStance(int actorId, Vec3 anchor) {
        if (active != null && !active.success && active.actorId == actorId) {
            if (anchor != null) active.worldAnchor = anchor;
            return;
        }
        if (active != null && active.success && active.age < 0.16f) return;
        active = new ParryDistortScreenFx(actorId, false, anchor);
        ScreenFxManager.push(active);
    }

    public static void updateStanceAnchor(Vec3 anchor) {
        if (active != null && !active.success && anchor != null) {
            active.worldAnchor = anchor;
        }
    }

    public static void triggerSuccess(int actorId, Vec3 impactPos) {
        if (active != null) {
            active.actorId = actorId;
            active.success = true;
            active.age = 0f;
            active.worldAnchor = impactPos;
            return;
        }
        active = new ParryDistortScreenFx(actorId, true, impactPos);
        ScreenFxManager.push(active);
    }

    public static void clear() {
        active = null;
    }

    @Override
    public boolean update(float dt) {
        if (active != this) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            active = null;
            return false;
        }
        if (success) {
            age += dt;
            if (age >= SUCCESS_DURATION_SEC) {
                active = null;
                return false;
            }
            return true;
        }
        double tick = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (CombatArtsWorldRenderer.parryStanceRenderAlpha(actorId, tick) <= 0.005f) {
            active = null;
            return false;
        }
        return true;
    }

    @Override
    public void apply(ScreenFxManager.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        if (worldAnchor == null) return;

        float[] proj = ScreenProjector.project(worldAnchor);
        if (proj[2] < 0.5f) return;

        double dist = Math.max(0.75, mc.gameRenderer.getMainCamera().getPosition().distanceTo(worldAnchor));
        float projScale = (float) (0.72 / dist);

        if (success) {
            float k = Mth.clamp(age / SUCCESS_DURATION_SEC, 0f, 1f);
            float heavy = (float) Math.pow(Math.max(k, 0.0001f), 0.62) * 0.72f
                    + (1f - (1f - k) * (1f - k)) * 0.28f;
            float fade = (1f - k) * (1f - k * 0.35f);
            float r3d = Mth.lerp(heavy, 0.24f, 2.55f);
            state.parryCenterX = proj[0];
            state.parryCenterY = proj[1];
            state.parryRadius = Mth.clamp(r3d * projScale, 0.04f, 0.48f);
            state.parryRefract = Math.max(state.parryRefract, 1.0f * fade);
            state.parryHaze = Math.max(state.parryHaze, 1.0f * (1f - k * 0.85f));
            state.parryChroma = Math.max(state.parryChroma, 0.88f * fade);
            return;
        }

        double tick = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        float alpha = CombatArtsWorldRenderer.parryStanceRenderAlpha(actorId, tick);
        if (alpha <= 0.005f) return;
        float dep = CombatArtsWorldRenderer.parryDeployProgress(actorId, tick);
        float deployScale = CombatArtsWorldRenderer.parryDeployScale(dep);
        float exit = CombatArtsWorldRenderer.parryExitProgress(actorId, tick);
        float openPulse = (1f - dep) * (1f - dep) * 0.34f;
        float r3d = 0.48f * deployScale * (1f + 0.24f * exit);
        state.parryCenterX = proj[0];
        state.parryCenterY = proj[1];
        state.parryRadius = Mth.clamp(r3d * projScale, 0.045f, 0.26f);
        state.parryRefract = Math.max(state.parryRefract, (0.24f + openPulse) * alpha);
        state.parryHaze = Math.max(state.parryHaze, 0.58f * alpha);
        state.parryChroma = Math.max(state.parryChroma, (0.16f + openPulse * 0.5f) * alpha);
    }
}
