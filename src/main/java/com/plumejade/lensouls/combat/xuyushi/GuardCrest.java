package com.plumejade.lensouls.combat.xuyushi;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket;
import com.plumejade.lensouls.combat.vfx.CombatArtsWorldRenderer;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import static com.plumejade.lensouls.combat.vfx.CombatMotion.*;

/** One SDF quad beside the hotbar. Retain velocity when reversing a transition. */
public final class GuardCrest {
    private static float reveal, parryMix, readyAge = 1f, reservePx;
    private static float visible, side, velocity, ready, previousCd;
    private static long lastFrame;

    private GuardCrest() {}

    public static void clear() {
        visible = side = velocity = ready = previousCd = 0;
        lastFrame = 0;
        reveal = parryMix = reservePx = 0;
        readyAge = 1;
    }

    public static void draw(GuiGraphics gui, Minecraft mc) {
        var player = mc.player;
        var held = player.getMainHandItem();
        boolean show = XuYuShiData.hasBundle(held);
        if (!show && reveal == 0) {
            clear();
            return;
        }
        var shader = XuYuShiShaders.crest();
        if (shader == null) return;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0.016f : Mth.clamp((now-lastFrame)*1e-9f,0,0.06f);
        lastFrame = now;
        reveal = approach(reveal, show, dt, 0.15f, 0.29f);
        visible = ease(reveal);
        if (show) {
            var tag = XuYuShiData.readRoot(held);
            float target = switch (XuYuShiData.getActiveSlot(held)) {
                case XuYuShiData.SLOT_RED -> 1;
                case XuYuShiData.SLOT_BLUE -> -1;
                default -> tag != null && tag.getBoolean(XuYuShiData.KEY_BLUE_BODY) ? -0.55f : 0;
            };
            float offset = side-target;
            float speed = velocity+offset*28;
            float decay = (float)Math.exp(-28*dt);
            side = target+(offset+speed*dt)*decay;
            velocity = (velocity-speed*28*dt)*decay;
        }
        int id = player.getId();
        double tick = mc.level.getGameTime()+mc.getTimer().getGameTimeDeltaPartialTick(false);
        float cd = CombatArtsWorldRenderer.remaining(id,GuardTimerPacket.COOLDOWN,tick);
        float guard = CombatArtsWorldRenderer.remaining(id, GuardTimerPacket.PARRY, tick);
        parryMix = approach(parryMix, guard > 0, dt, 0.055f, 0.17f);
        readyAge = previousCd > 0 && cd == 0 ? 0 : Math.min(1, readyAge + dt / 0.37f);
        ready = ease(readyAge * 7) * ease((1 - readyAge) * 1.2f);
        previousCd = cd;
        float parry = CombatArtsWorldRenderer.pulse(id,CombatArtsFxPacket.KIND_XYS_BLUE_PARRY_SUCCESS,tick);
        float swap = CombatArtsWorldRenderer.pulse(id,CombatArtsFxPacket.KIND_SWITCH,tick);
        float activation = CombatArtsWorldRenderer.pulse(id,CombatArtsFxPacket.KIND_XYS_RED_BUFF_ACTIVATE,tick);
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        int reserve = left ? (!player.getOffhandItem().isEmpty() ? 29 : 0)
                : mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR ? 24 : 0;
        reservePx += (reserve - reservePx) * (1 - (float)Math.exp(-dt * 24));
        float radius = 16*(0.78f+visible*0.22f+parry*0.08f);
        float cx = Math.min(gui.guiWidth()-radius,gui.guiWidth()/2f+110+reservePx);
        float cy = gui.guiHeight()-17+4*(1-visible);
        gui.flush();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("CrestState").set(side,visible,(float)(tick%1200)*0.05f,swap);
        shader.safeGetUniform("CrestTimers").set(cd,
                CombatArtsWorldRenderer.remaining(id,GuardTimerPacket.RED,tick),
                CombatArtsWorldRenderer.remaining(id,GuardTimerPacket.GUARD,tick),
                guard);
        shader.safeGetUniform("CrestPulse").set(ready,parry,activation,ease(parryMix));
        var pose = gui.pose().last().pose();
        var buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(pose,cx-radius,cy+radius,0).setUv(0,1).setColor(-1);
        buf.addVertex(pose,cx+radius,cy+radius,0).setUv(1,1).setColor(-1);
        buf.addVertex(pose,cx+radius,cy-radius,0).setUv(1,0).setColor(-1);
        buf.addVertex(pose,cx-radius,cy-radius,0).setUv(0,0).setColor(-1);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
