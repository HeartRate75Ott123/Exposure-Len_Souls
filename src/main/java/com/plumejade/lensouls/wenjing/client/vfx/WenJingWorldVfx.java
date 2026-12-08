package com.plumejade.lensouls.wenjing.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.wenjing.entity.WenJingBarrageEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.network.WenJingVfxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 文镜世界空间高饱和卡通体素特效总渲染器（{@code RenderLevelStageEvent.AFTER_LEVEL}，100% 兼容 Iris 光影）。
 * <p>
 * <ul>
 *   <li>单次 {@code POSITION_COLOR} 批处理绘制全部 {@link WenJingBarrageEntity} 几何弹幕（500+ 双层套壳体素光弹零掉帧）；</li>
 *   <li>实时绘制钩锁高频锯齿能量索（{@code loc_grapple_hand} → 玩家躯干）；</li>
 *   <li>实时绘制三阶段磁浮双臂与本体肩部之间的青蓝流光方块能量链；</li>
 *   <li>实时绘制护盾发生器能量连线；</li>
 *   <li>绘制 C1 真实骨骼快照残影 {@link WenJingAfterimageManager}；</li>
 *   <li>绘制瞬时方块截面轨道炮光束（带旋转空心青蓝方环）、折点空心菱环、猩红十字危险闪光、符文能量柱、全息金色拼装线框、纯地面坠星冲击波环！</li>
 * </ul>
 */
public final class WenJingWorldVfx {

    private static final class TransientFx {
        final WenJingVfxKind kind;
        final Vec3 pos;
        final Vec3 endPos;
        final float scale;
        final int color;
        final float durationSec;
        final long bornNanos;

        TransientFx(WenJingVfxPayload p) {
            this.kind = p.kind();
            this.pos = p.pos();
            this.endPos = p.endPos();
            this.scale = p.scale();
            this.color = p.color() != 0 ? p.color() : 0x00F0FF;
            this.durationSec = Math.max(0.15F, p.durationTicks() / 20.0F);
            this.bornNanos = System.nanoTime();
        }
    }

    private static final Map<Integer, Map<String, Vec3>> LOCATOR_CACHE = new HashMap<>();
    private static final List<TransientFx> TRANSIENT = new ArrayList<>();

    private static long shakeStartNanos;
    private static float shakeDurationSec;
    private static float shakeStrength;

    private WenJingWorldVfx() {
    }

    public static void updateEntityLocators(int entityId, Map<String, Vec3> locMap) {
        LOCATOR_CACHE.put(entityId, locMap);
    }

    public static Vec3 getLocator(int entityId, String name, Vec3 fallback) {
        Map<String, Vec3> m = LOCATOR_CACHE.get(entityId);
        if (m == null) return fallback;
        Vec3 v = m.get(name);
        return v != null ? v : fallback;
    }

    public static void addTransient(WenJingVfxPayload payload) {
        if (payload.kind() == WenJingVfxKind.CAMERA_SHAKE) {
            triggerShake(payload.pos(), payload.scale(), payload.durationTicks());
            return;
        }
        if (TRANSIENT.size() > 64) TRANSIENT.remove(0);
        TRANSIENT.add(new TransientFx(payload));
    }

    public static void clear() {
        LOCATOR_CACHE.clear();
        TRANSIENT.clear();
        WenJingAfterimageManager.clear();
        shakeStrength = 0.0F;
        shakeDurationSec = 0.0F;
    }

    private static void triggerShake(Vec3 src, float strength, int durTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        double d = mc.player.position().distanceTo(src);
        if (d > 40.0D) return;
        float eff = strength * (float) Math.max(0.15D, 1.0D - d / 40.0D);
        if (eff >= shakeStrength * 0.5F || (System.nanoTime() - shakeStartNanos) / 1.0E9F > shakeDurationSec) {
            shakeStartNanos = System.nanoTime();
            shakeDurationSec = Math.max(0.2F, durTicks / 20.0F);
            shakeStrength = Math.min(2.0F, eff);
        }
    }

    public static float[] sampleCameraShake() {
        if (shakeStrength <= 0.001F || shakeDurationSec <= 0.0F) return null;
        float elapsed = (System.nanoTime() - shakeStartNanos) / 1.0E9F;
        if (elapsed >= shakeDurationSec) {
            shakeStrength = 0.0F;
            return null;
        }
        float env = 1.0F - elapsed / shakeDurationSec;
        float amp = shakeStrength * env * env * 2.5F;
        return new float[]{
                (float) (Math.sin(elapsed * 56.0D) * amp),
                (float) (Math.cos(elapsed * 48.0D) * amp * 0.85F),
                (float) (Math.sin(elapsed * 64.0D + 1.0D) * amp)
        };
    }

    public static boolean wantsRender(ClientLevel level) {
        if (!TRANSIENT.isEmpty() || WenJingAfterimageManager.hasSnapshots()) return true;
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof WenJingBarrageEntity || e instanceof WenJingEntity || e instanceof WenJingDroneEntity) {
                return true;
            }
        }
        return false;
    }

    public static void renderAll(ClientLevel level, Vec3 cam, float partialTick) {
        long now = System.nanoTime();
        float timeSec = (now % 1_000_000_000_000L) / 1.0E9F;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        // 1. 真实骨骼快照残影（选型 C1，高饱和青蓝半透明）
        WenJingAfterimageManager.render(cam, now);

        // 2. 单次批处理提交：全部数学弹幕 + 钩锁锯齿索 + 三阶段磁浮能量链 + 护盾连线 + 瞬时体素爆发特效
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        // 2a. 全部活跃弹幕控制器（花瓣双螺旋八面体 / 正弦双链嵌套立方体 / 折线追踪三段式光矢）
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof WenJingBarrageEntity barrage) {
                int mode = barrage.getMode();
                for (WenJingBarrageEntity.Bullet b : barrage.getBullets()) {
                    if (!b.alive) continue;
                    any = true;
                    float bx = (float) (Mth.lerp(partialTick, b.prevX, b.x) - cam.x);
                    float by = (float) (Mth.lerp(partialTick, b.prevY, b.y) - cam.y);
                    float bz = (float) (Mth.lerp(partialTick, b.prevZ, b.z) - cam.z);
                    float r = ((b.color >> 16) & 0xFF) / 255.0F;
                    float g = ((b.color >> 8) & 0xFF) / 255.0F;
                    float bl = (b.color & 0xFF) / 255.0F;
                    float rad = b.visualRadius;

                    if (mode == WenJingBarrageEntity.MODE_DUAL_HELIX_PETAL) {
                        // 旋转正八面体双层套壳（纯白内芯 + 1.35x 高饱和青/金外壳）
                        float spin = timeSec * 5.0F + b.age * 0.2F;
                        drawOctahedron(buf, bx, by, bz, rad * 0.72F, spin, 0.94F, 1.0F, 1.0F, 0.95F);
                        drawOctahedron(buf, bx, by, bz, rad * 1.28F, -spin * 0.7F, r, g, bl, 0.62F);
                    } else if (mode == WenJingBarrageEntity.MODE_SINUSOIDAL_CURTAIN) {
                        // 嵌套双层旋转立方体等离子球
                        drawCenteredBox(buf, bx, by, bz, rad * 0.62F, 0.94F, 1.0F, 1.0F, 0.95F);
                        drawCenteredBox(buf, bx, by, bz, rad * 1.25F, r, g, bl, 0.58F);
                    } else {
                        // 折线追踪光矢：三段式细长方柱 + 拖尾条
                        Vec3 v = new Vec3(b.vx, b.vy, b.vz);
                        Vec3 dir = v.lengthSqr() > 1e-6 ? v.normalize() : new Vec3(0, 0, 1);
                        Vec3 pHead = new Vec3(bx, by, bz).add(dir.scale(0.65D));
                        Vec3 pTail = new Vec3(bx, by, bz).subtract(dir.scale(0.95D));
                        drawSegmentPrism(buf, pTail, pHead, 0.06F, 0.95F, 1.0F, 1.0F, 0.98F);
                        drawSegmentPrism(buf, pTail.subtract(dir.scale(0.6D)), pHead.add(dir.scale(0.15D)), 0.13F, 0.0F, 0.94F, 1.0F, 0.62F);
                    }
                }
            } else if (e instanceof WenJingEntity boss && boss.isAlive()) {
                Vec3 bossPos = boss.getPosition(partialTick);
                // 2b. 实时钩锁锯齿青蓝能量索（loc_grapple_hand -> 玩家躯干）
                int grapId = boss.getGrappleTargetId();
                if (grapId >= 0) {
                    Entity tgt = level.getEntity(grapId);
                    if (tgt != null && tgt.isAlive()) {
                        any = true;
                        Vec3 from = getLocator(boss.getId(), "loc_grapple_hand", bossPos.add(0, 1.4, 0)).subtract(cam);
                        Vec3 to = tgt.getPosition(partialTick).add(0, tgt.getBbHeight() * 0.55, 0).subtract(cam);
                        drawZigzagBeam(buf, from, to, 10, 0.16F, 0.065F, timeSec * 18.0F, 0.0F, 0.94F, 1.0F, 0.92F);
                        drawZigzagBeam(buf, from, to, 10, 0.07F, 0.032F, timeSec * 18.0F, 0.94F, 1.0F, 1.0F, 0.98F);
                    }
                }
                // 2c. 三阶段磁浮巨臂肩部能量虚接链（沿贝塞尔曲线流动的等距青蓝小方块串！）
                if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                    any = true;
                    Vec3 shR = getLocator(boss.getId(), "Right Arm", bossPos.add(0.4, 1.7, 0)).subtract(cam);
                    Vec3 armR = getLocator(boss.getId(), "arm_cannon_r", bossPos.add(1.5, 1.8, 0)).subtract(cam);
                    drawMagneticCubeChain(buf, shR, armR, 6, timeSec, 0.0F, 0.94F, 1.0F);

                    Vec3 shL = getLocator(boss.getId(), "Left Arm", bossPos.add(-0.4, 1.7, 0)).subtract(cam);
                    Vec3 armL = getLocator(boss.getId(), "arm_astrolabe_l", bossPos.add(-1.5, 1.8, 0)).subtract(cam);
                    drawMagneticCubeChain(buf, shL, armL, 6, timeSec + 0.5F, 0.0F, 0.94F, 1.0F);
                }
            } else if (e instanceof WenJingDroneEntity drone && drone.isAlive()
                    && drone.getVariant() == WenJingDroneEntity.VARIANT_SHIELD) {
                Entity owner = level.getEntity(drone.getOwnerEntityId());
                if (owner != null && owner.isAlive()) {
                    any = true;
                    Vec3 a = drone.getPosition(partialTick).add(0, 0.45, 0).subtract(cam);
                    Vec3 b = owner.getPosition(partialTick).add(0, 1.4, 0).subtract(cam);
                    drawMagneticCubeChain(buf, a, b, 8, timeSec * 1.4F, 1.0F, 0.83F, 0.15F);
                }
            }
        }

        // 2d. 瞬时体素爆发特效
        Iterator<TransientFx> it = TRANSIENT.iterator();
        while (it.hasNext()) {
            TransientFx fx = it.next();
            float t = (now - fx.bornNanos) / 1.0E9F / fx.durationSec;
            if (t >= 1.0F) {
                it.remove();
                continue;
            }
            any = true;
            float fade = t > 0.78F ? (1.0F - (t - 0.78F) / 0.22F) : 1.0F; // 卡通阶梯收尾
            Vec3 p0 = fx.pos.subtract(cam);
            Vec3 p1 = fx.endPos.subtract(cam);

            switch (fx.kind) {
                case GUN_MUZZLE_TRACER, EXECUTION_BEAM_RIPPLE -> {
                    float w = (fx.kind == WenJingVfxKind.EXECUTION_BEAM_RIPPLE ? 0.14F : 0.055F) * fade;
                    drawSegmentPrism(buf, p0, p1, w * 0.55F, 0.95F, 1.0F, 1.0F, fade);
                    drawSegmentPrism(buf, p0, p1, w * 1.35F, 0.0F, 0.94F, 1.0F, fade * 0.65F);
                }
                case RED_DANGER_FLASH -> {
                    // 高饱和猩红十字危险星芒（背身处决防偷袭强提示！）
                    float sz = (0.45F + 1.15F * (1.0F - t)) * fx.scale;
                    drawSegmentPrism(buf, p0.add(-sz, 0, 0), p0.add(sz, 0, 0), 0.09F * fade, 1.0F, 0.12F, 0.26F, fade);
                    drawSegmentPrism(buf, p0.add(0, -sz, 0), p0.add(0, sz, 0), 0.09F * fade, 1.0F, 0.12F, 0.26F, fade);
                    drawSegmentPrism(buf, p0.add(0, 0, -sz), p0.add(0, 0, sz), 0.09F * fade, 1.0F, 0.12F, 0.26F, fade);
                    drawCenteredBox(buf, (float) p0.x, (float) p0.y, (float) p0.z, 0.22F * fade, 1.0F, 0.96F, 0.96F, fade);
                }
                case LANCE_REDIRECT_RING -> {
                    // 折点急停空心青蓝方块菱环
                    float rad = 0.25F + t * 1.15F;
                    drawHollowSquareRing(buf, p0, rad, 0.08F * fade, timeSec * 4.0F, 0.0F, 0.94F, 1.0F, fade);
                }
                case RAILGUN_BEAM -> {
                    // 方块截面双层套壳轨道炮光束 + 沿轴旋转空心青蓝方环！
                    float rad = Math.max(0.22F, fx.scale * 0.42F) * fade;
                    drawSegmentPrism(buf, p0, p1, rad * 0.62F, 0.95F, 1.0F, 1.0F, 0.96F * fade);
                    drawSegmentPrism(buf, p0, p1, rad * 1.35F, 0.0F, 0.94F, 1.0F, 0.58F * fade);
                    int rings = 5;
                    for (int r = 1; r <= rings; r++) {
                        Vec3 rp = p0.lerp(p1, r / (float) (rings + 1));
                        drawHollowSquareRing(buf, rp, rad * 1.9F, 0.09F * fade, timeSec * 7.0F + r, 0.0F, 0.94F, 1.0F, 0.85F * fade);
                    }
                }
                case RUNE_PILLAR_ERUPT -> {
                    float rad = Math.max(0.5F, fx.scale * 0.72F) * fade;
                    drawSegmentPrism(buf, p0, p1, rad * 0.55F, 0.95F, 1.0F, 1.0F, 0.92F * fade);
                    drawSegmentPrism(buf, p0, p1, rad * 1.15F, 0.0F, 0.94F, 1.0F, 0.52F * fade);
                    for (int k = 0; k < 4; k++) {
                        float yOff = ((t * 7.5F + k * 2.0F) % 8.0F);
                        drawHorizontalSquareRing(buf, p0.add(0, yOff, 0), rad * 1.35F, 0.11F * fade, timeSec * 5.0F + k, 1.0F, 0.83F, 0.15F, 0.88F * fade);
                    }
                }
                case METEOR_SHOCKWAVE -> {
                    // 纯地面扩散的青蓝-纯白高饱和冲击波方块环
                    float rad = Math.max(1.0F, t * fx.scale);
                    drawHorizontalSquareRing(buf, p0, rad, 0.32F * fade, 0.0F, 0.0F, 0.94F, 1.0F, 0.85F * fade);
                    drawHorizontalSquareRing(buf, p0.add(0, 0.12, 0), rad * 0.92F, 0.18F * fade, 0.785F, 0.94F, 1.0F, 1.0F, 0.92F * fade);
                }
                case HOLO_WIREFRAME_BUILD -> {
                    // 金色几何线条拼装框（1 秒坍缩成实体轮廓）
                    float sz = (1.15F - 0.55F * t) * fx.scale;
                    drawHorizontalSquareRing(buf, p0.add(0, sz, 0), sz, 0.05F, timeSec * 6.0F, 1.0F, 0.83F, 0.15F, fade);
                    drawHorizontalSquareRing(buf, p0.add(0, -sz, 0), sz, 0.05F, -timeSec * 6.0F, 1.0F, 0.83F, 0.15F, fade);
                }
                case PHASE_BURST -> {
                    float rad = 0.6F + t * fx.scale * 2.4F;
                    drawHorizontalSquareRing(buf, p0, rad, 0.20F * fade, timeSec * 3.0F, 0.0F, 0.94F, 1.0F, 0.85F * fade);
                    drawHorizontalSquareRing(buf, p0.add(0, 0.35, 0), rad * 0.75F, 0.16F * fade, -timeSec * 4.0F, 1.0F, 0.83F, 0.15F, 0.90F * fade);
                }
                case BLINK_BURST, WOLF_DASH_BURST -> {
                    if (fx.endPos.lengthSqr() > 1e-4) {
                        drawSegmentPrism(buf, p0, p1, 0.10F * fade, 0.0F, 0.94F, 1.0F, 0.68F * fade);
                    }
                    drawHorizontalSquareRing(buf, p0, 0.45F + t * 1.1F, 0.08F * fade, timeSec * 5.0F, 0.0F, 0.94F, 1.0F, 0.85F * fade);
                }
                default -> {
                }
            }
        }

        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    // ------------------------------------------------------------------
    //  纯几何体素图元绘制函数库（零贴图、满亮度、高饱和）
    // ------------------------------------------------------------------

    private static final Matrix4f ID = new Matrix4f();

    private static void drawCenteredBox(BufferBuilder buf, float x, float y, float z, float h,
                                        float r, float g, float b, float a) {
        drawBox(buf, x - h, y - h, z - h, x + h, y + h, z + h, r, g, b, a);
    }

    private static void drawBox(BufferBuilder buf, float x0, float y0, float z0, float x1, float y1, float z1,
                                float r, float g, float b, float a) {
        quad(buf, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        quad(buf, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a);
        quad(buf, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
        quad(buf, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a);
        quad(buf, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a);
        quad(buf, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
    }

    private static void drawOctahedron(BufferBuilder buf, float cx, float cy, float cz, float rad, float spin,
                                       float r, float g, float b, float a) {
        float c = Mth.cos(spin) * rad;
        float s = Mth.sin(spin) * rad;
        float[] px = {cx + c, cx - s, cx - c, cx + s};
        float[] pz = {cz + s, cz + c, cz - s, cz - c};
        float topY = cy + rad * 1.15F;
        float botY = cy - rad * 1.15F;
        for (int i = 0; i < 4; i++) {
            int n = (i + 1) & 3;
            tri(buf, cx, topY, cz, px[i], cy, pz[i], px[n], cy, pz[n], r, g, b, a);
            tri(buf, cx, botY, cz, px[n], cy, pz[n], px[i], cy, pz[i], r, g, b, a);
        }
    }

    private static void drawSegmentPrism(BufferBuilder buf, Vec3 a, Vec3 b, float halfW,
                                         float r, float g, float bl, float al) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 n = dir.normalize();
        Vec3 up = Math.abs(n.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = n.cross(up).normalize().scale(halfW);
        Vec3 v = n.cross(u).normalize().scale(halfW);

        Vec3 a0 = a.add(u).add(v), a1 = a.subtract(u).add(v), a2 = a.subtract(u).subtract(v), a3 = a.add(u).subtract(v);
        Vec3 b0 = b.add(u).add(v), b1 = b.subtract(u).add(v), b2 = b.subtract(u).subtract(v), b3 = b.add(u).subtract(v);

        quadV(buf, a0, a1, b1, b0, r, g, bl, al);
        quadV(buf, a1, a2, b2, b1, r, g, bl, al);
        quadV(buf, a2, a3, b3, b2, r, g, bl, al);
        quadV(buf, a3, a0, b0, b3, r, g, bl, al);
    }

    private static void drawZigzagBeam(BufferBuilder buf, Vec3 from, Vec3 to, int segs,
                                       float jitterAmp, float halfW, float phase,
                                       float r, float g, float b, float a) {
        Vec3 dir = to.subtract(from);
        if (dir.lengthSqr() < 1e-5) return;
        Vec3 n = dir.normalize();
        Vec3 perp1 = n.cross(Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 perp2 = n.cross(perp1).normalize();

        Vec3 prev = from;
        for (int i = 1; i <= segs; i++) {
            float u = i / (float) segs;
            Vec3 pt = from.lerp(to, u);
            if (i < segs) {
                float env = Mth.sin(u * Mth.PI);
                float j1 = Mth.sin(phase + i * 2.3F) * jitterAmp * env;
                float j2 = Mth.cos(phase * 1.3F + i * 3.1F) * jitterAmp * env;
                pt = pt.add(perp1.scale(j1)).add(perp2.scale(j2));
            }
            drawSegmentPrism(buf, prev, pt, halfW, r, g, b, a);
            prev = pt;
        }
    }

    /** 沿贝塞尔弧线流动的等距青蓝小方块串（表现三阶段磁浮巨臂虚接） */
    private static void drawMagneticCubeChain(BufferBuilder buf, Vec3 from, Vec3 to, int count, float timeSec,
                                              float r, float g, float b) {
        Vec3 mid = from.lerp(to, 0.5D).add(0, 0.35D, 0);
        float shift = (timeSec * 1.8F) % 1.0F;
        for (int i = 0; i < count; i++) {
            float u = ((i + shift) / count);
            float omt = 1.0F - u;
            Vec3 p = from.scale(omt * omt).add(mid.scale(2.0F * omt * u)).add(to.scale(u * u));
            float sz = 0.075F * (0.65F + 0.55F * Mth.sin(u * Mth.PI));
            drawCenteredBox(buf, (float) p.x, (float) p.y, (float) p.z, sz * 0.65F, 0.95F, 1.0F, 1.0F, 0.95F);
            drawCenteredBox(buf, (float) p.x, (float) p.y, (float) p.z, sz * 1.35F, r, g, b, 0.68F);
        }
    }

    private static void drawHollowSquareRing(BufferBuilder buf, Vec3 center, float rad, float thick, float spin,
                                             float r, float g, float b, float a) {
        Vec3[] c = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            float ang = spin + i * (Mth.HALF_PI);
            c[i] = center.add(Mth.cos(ang) * rad, Mth.sin(ang) * rad, 0);
        }
        for (int i = 0; i < 4; i++) {
            drawSegmentPrism(buf, c[i], c[(i + 1) & 3], thick, r, g, b, a);
        }
    }

    private static void drawHorizontalSquareRing(BufferBuilder buf, Vec3 center, float rad, float thick, float spin,
                                                 float r, float g, float b, float a) {
        Vec3[] c = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            float ang = spin + i * (Mth.TWO_PI / 8.0F);
            c[i] = center.add(Mth.cos(ang) * rad, 0, Mth.sin(ang) * rad);
        }
        for (int i = 0; i < 8; i++) {
            drawSegmentPrism(buf, c[i], c[(i + 1) & 7], thick, r, g, b, a);
        }
    }

    private static void quadV(BufferBuilder buf, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                              float r, float g, float b, float a) {
        quad(buf, (float) p0.x, (float) p0.y, (float) p0.z,
                (float) p1.x, (float) p1.y, (float) p1.z,
                (float) p2.x, (float) p2.y, (float) p2.z,
                (float) p3.x, (float) p3.y, (float) p3.z, r, g, b, a);
    }

    private static void quad(BufferBuilder buf, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        tri(buf, x0, y0, z0, x1, y1, z1, x2, y2, z2, r, g, b, a);
        tri(buf, x0, y0, z0, x2, y2, z2, x3, y3, z3, r, g, b, a);
    }

    private static void tri(BufferBuilder buf, float x0, float y0, float z0, float x1, float y1, float z1,
                            float x2, float y2, float z2, float r, float g, float b, float a) {
        buf.addVertex(ID, x0, y0, z0).setColor(r, g, b, a);
        buf.addVertex(ID, x1, y1, z1).setColor(r, g, b, a);
        buf.addVertex(ID, x2, y2, z2).setColor(r, g, b, a);
    }
}
