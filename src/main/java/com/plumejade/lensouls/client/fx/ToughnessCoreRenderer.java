package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.boss.BossToughnessClientCache;
import com.plumejade.lensouls.boss.ToughnessEntry;
import com.plumejade.lensouls.boss.ToughnessFeedbackPacket;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.Iterator;
import java.util.List;
import java.util.Random;

@OnlyIn(Dist.CLIENT)
public final class ToughnessCoreRenderer {

    public static ShaderInstance shader;

    private static final float HUMANOID_SPAN = 1.90F;
    private static final double MAX_RANGE_SQR = 64.0 * 64.0;
    private static final Random RNG = new Random();

    private static final float SIZE_NORMAL = 0.75F;
    private static final float SIZE_IMMUNE = 0.75F;
    private static final float SIZE_GOLD = 0.83F;
    private static final float SIZE_BREAK_COMPRESS = 0.49F;
    private static final float SIZE_BREAK_PEAK = 1.05F;
    private static final float SIZE_BROKEN_HOLD = 0.72F;

    private static final class CoreAnim {
        float alpha;
        float progress;
        float stateVal;
        float blueVal;
        float gold;
        float align;
        float flareOpen;
        float pulse;
        float sizeScale = SIZE_NORMAL;
        float breakStartSize = SIZE_NORMAL;
        float hitAge = 99.0F;
        byte lastHitKind = -1;
        float breakAge = 99.0F;
        float freezeAge = 99.0F;
        float arcTimer;
        float moteTimer;
        boolean seenThisFrame;
    }

    private static final Int2ObjectOpenHashMap<CoreAnim> ANIMS = new Int2ObjectOpenHashMap<>();

    private ToughnessCoreRenderer() {
    }

    public static void clear() {
        ANIMS.clear();
    }

    public static void notifyHit(int entityId, byte hitKind, float power) {
        CoreAnim anim = ANIMS.get(entityId);
        if (anim == null) return;
        anim.lastHitKind = hitKind;
        anim.hitAge = 0.0F;
        if (hitKind == ToughnessFeedbackPacket.KIND_BREAK) {
            anim.breakStartSize = anim.sizeScale;
            anim.breakAge = 0.0F;
            anim.gold = 0.0F;
            anim.align = 0.0F;
            anim.flareOpen = 0.0F;
            anim.stateVal = 2.0F;
        }
        float boost = switch (hitKind) {
            case ToughnessFeedbackPacket.KIND_BREAK -> 1.0F;
            case ToughnessFeedbackPacket.KIND_GOLD, ToughnessFeedbackPacket.KIND_VITAL -> 0.82F;
            case ToughnessFeedbackPacket.KIND_IMMUNE -> 0.92F;
            case ToughnessFeedbackPacket.KIND_GRAY -> 0.42F;
            default -> 0.22F;
        };
        anim.pulse = Math.max(anim.pulse, boost);
    }

    /** 时停成功入场：驱动胸口菱形核心压缩→爆发→蓝态回稳，优先级高于红破定。 */
    public static void notifyTimeFreeze(int entityId) {
        CoreAnim anim = ANIMS.get(entityId);
        if (anim == null) return;
        anim.freezeAge = 0.0F;
        anim.gold = 0.0F;
        anim.align = 0.0F;
        anim.flareOpen = 0.0F;
        anim.pulse = Math.max(anim.pulse, 1.0F);
    }

    public static boolean wantsRender() {
        return !BossToughnessClientCache.getEntries().isEmpty() || !ANIMS.isEmpty();
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        if (shader == null || mc.level == null) return;
        ClientLevel level = mc.level;
        List<ToughnessEntry> entries = BossToughnessClientCache.getEntries();

        for (CoreAnim a : ANIMS.values()) {
            a.seenThisFrame = false;
        }

        for (ToughnessEntry entry : entries) {
            Entity e = level.getEntity(entry.entityId());
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;
            float targetBlue = TimeStopEntityRenderer.getVisualWeight(entry.entityId());
            CoreAnim anim = ANIMS.computeIfAbsent(entry.entityId(), k -> {
                CoreAnim ca = new CoreAnim();
                ca.progress = entry.progress();
                ca.stateVal = targetState(entry);
                ca.blueVal = targetBlue;
                ca.gold = (entry.broken() || entry.invincible() || targetBlue > 0.05F) ? 0.0F : entry.goldWindow();
                ca.sizeScale = targetBaseSize(entry, targetBlue);
                return ca;
            });
            anim.seenThisFrame = true;

            float k = dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-10.0F * dt);
            float kAlpha = dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-8.5F * dt);
            // 蓝态入场明快、褪去/交接缓慢顺滑，让蓝<->红/银/紫过渡动画肉眼清晰舒适
            float blueRate = targetBlue > anim.blueVal ? 10.5F : 5.2F;
            float kBlue = dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-blueRate * dt);
            anim.alpha += (1.0F - anim.alpha) * kAlpha;
            anim.progress += (entry.progress() - anim.progress) * k;
            anim.stateVal += (targetState(entry) - anim.stateVal) * k;
            anim.blueVal += (targetBlue - anim.blueVal) * kBlue;

            float targetGold = (entry.broken() || entry.invincible() || targetBlue > 0.05F) ? 0.0F : entry.goldWindow();
            if (anim.gold <= 0.02F && targetGold > 0.05F) {
                anim.align = 1.0F;
                anim.flareOpen = 0.0F;
            } else {
                anim.align = Math.max(0.0F, anim.align - dt * 5.0F);
            }
            if (targetGold <= 0.05F) {
                anim.gold = 0.0F;
                anim.flareOpen = 0.0F;
            } else {
                anim.gold += (targetGold - anim.gold) * (dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-26.0F * dt));
                anim.flareOpen = Math.min(1.0F, anim.flareOpen + dt * 7.2F);
            }

            float targetSize = targetBaseSize(entry, targetBlue);
            anim.sizeScale += (targetSize - anim.sizeScale) * (dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-14.0F * dt));
            anim.hitAge = Math.min(99.0F, anim.hitAge + dt);
            anim.breakAge = Math.min(99.0F, anim.breakAge + dt);
            anim.freezeAge = Math.min(99.0F, anim.freezeAge + dt);
            anim.pulse = Math.max(0.0F, anim.pulse - dt * 4.2F);
        }

        Iterator<it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry<CoreAnim>> it = ANIMS.int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            var mapEntry = it.next();
            CoreAnim anim = mapEntry.getValue();
            if (!anim.seenThisFrame) {
                anim.alpha -= dt * 3.8F;
                if (anim.alpha <= 0.01F) {
                    it.remove();
                    continue;
                }
            }
        }

        if (ANIMS.isEmpty()) return;

        var camVec = mc.gameRenderer.getMainCamera().getLookVector();
        Vec3 camLook = camVec != null ? new Vec3(camVec.x(), camVec.y(), camVec.z()) : Vec3.ZERO;

        RenderSystem.disableDepthTest();
        RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        for (var mapEntry : ANIMS.int2ObjectEntrySet()) {
            int entityId = mapEntry.getIntKey();
            CoreAnim anim = mapEntry.getValue();
            Entity e = level.getEntity(entityId);
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;

            Vec3 worldCenter = WorldFx.position(le).add(0, le.getBbHeight() * 0.50, 0);
            double distSqr = worldCenter.distanceToSqr(camera);
            if (distSqr > MAX_RANGE_SQR) continue;
            if (!hasLineOfSight(level, camera, worldCenter)) continue;

            float dist = (float) Math.sqrt(distSqr);
            float span = (float) Math.sqrt(le.getBbWidth() * le.getBbWidth() + le.getBbHeight() * le.getBbHeight());
            float bodyScale = Math.max(0.62F, Math.min(3.60F, span / HUMANOID_SPAN));
            float distScale = Math.max(1.0F, Math.min(1.70F, dist / 14.0F));

            float dynamicSize = computeDynamicSize(anim);
            float crackStrength = computeCrackStrength(anim);
            float blueCrack = computeBlueCrack(anim);
            float halfH = 0.47F * bodyScale * distScale * dynamicSize;
            float halfW = halfH * 4.80F;

            Vector3f center = new Vector3f(
                    (float) (worldCenter.x - camera.x),
                    (float) (worldCenter.y - camera.y),
                    (float) (worldCenter.z - camera.z));
            Vector3f[] axes = facingAxes(center);
            if (axes == null) continue;
            Vector3f right = axes[0];
            Vector3f up = axes[1];

            float flareShift = 0.0F;
            if (camLook.lengthSqr() > 1.0E-5 && anim.gold > 0.04F) {
                Vector3f toTarget = new Vector3f(center).normalize();
                float dotRight = (float) (camLook.x * right.x + camLook.y * right.y + camLook.z * right.z);
                float dotFwd = (float) (camLook.x * toTarget.x + camLook.y * toTarget.y + camLook.z * toTarget.z);
                flareShift = Mth.clamp(dotRight * (1.2F - 0.4F * Math.max(0F, dotFwd)), -0.35F, 0.35F);
            }

            float flareOpenEased = 1.0F - (float) Math.pow(1.0F - Mth.clamp(anim.flareOpen, 0.0F, 1.0F), 3.0);
            drawCoreQuad(pose, center, right, up, halfW, halfH, anim, time, flareShift, flareOpenEased, crackStrength, blueCrack);

            float redStrength = (anim.stateVal > 1.35F && anim.breakAge >= 0.24F)
                    ? Math.min(1.0F, (anim.stateVal - 1.35F) / 0.55F) * anim.alpha
                    : 0.0F;
            float blueStrength = (anim.blueVal > 0.04F && anim.freezeAge >= 0.20F)
                    ? Mth.clamp(anim.blueVal, 0.0F, 1.0F) * anim.alpha
                    : 0.0F;
            float crawlStrength = Math.max(redStrength, blueStrength);
            if (crawlStrength > 0.03F) {
                float blueMix = blueStrength / Math.max(1.0E-4F, blueStrength + redStrength * (1.0F - anim.blueVal));
                drawCrawlingDiamondArcs(pose, center, right, up, halfH * 0.54F, crawlStrength, Mth.clamp(blueMix, 0.0F, 1.0F), time);
            }

            // 仅在蓝态交接退出后，由红破定驱动红色体表细电与上升微尘（蓝态期间由 TimeStopEntityRenderer 驱动蓝色版）
            if (redStrength > 0.03F && anim.blueVal < 0.35F) {
                anim.arcTimer -= dt;
                if (anim.arcTimer <= 0.0F) {
                    anim.arcTimer = 0.22F + RNG.nextFloat() * 0.26F;
                    WorldFxBursts.redOverloadArc(le, bodyScale);
                }
                anim.moteTimer -= dt;
                if (anim.moteTimer <= 0.0F) {
                    anim.moteTimer = 0.34F + RNG.nextFloat() * 0.24F;
                    CameraPhotonBridge.playRedOverloadMotes(level, worldCenter, bodyScale);
                }
            }
        }

        RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
    }

    private static float targetState(ToughnessEntry entry) {
        if (entry.broken()) return 2.0F;
        if (entry.invincible()) return 1.0F;
        return 0.0F;
    }

    private static float targetBaseSize(ToughnessEntry entry, float targetBlue) {
        if (targetBlue > 0.05F) return SIZE_BROKEN_HOLD;
        if (entry.broken()) return SIZE_BROKEN_HOLD;
        if (entry.invincible()) return SIZE_IMMUNE;
        if (entry.goldWindow() > 0.05F) return SIZE_GOLD;
        return SIZE_NORMAL;
    }

    private static float computeDynamicSize(CoreAnim anim) {
        float burstAge = anim.freezeAge < 0.55F ? anim.freezeAge : anim.breakAge;
        if (burstAge < 0.55F) {
            float t = burstAge;
            if (t < 0.10F) {
                float u = t / 0.10F;
                return Mth.lerp(u * u, anim.breakStartSize, SIZE_BREAK_COMPRESS);
            } else if (t < 0.24F) {
                float u = (t - 0.10F) / 0.14F;
                float ease = 1.0F - (1.0F - u) * (1.0F - u);
                return Mth.lerp(ease, SIZE_BREAK_COMPRESS, SIZE_BREAK_PEAK);
            } else {
                float u = (t - 0.24F) / 0.31F;
                float ease = 1.0F - (1.0F - u) * (1.0F - u);
                return Mth.lerp(ease, SIZE_BREAK_PEAK, SIZE_BROKEN_HOLD);
            }
        }

        float base = anim.sizeScale;
        if (anim.hitAge < 0.22F) {
            float t = anim.hitAge;
            if (anim.lastHitKind == ToughnessFeedbackPacket.KIND_IMMUNE) {
                float dip = t < 0.06F ? (t / 0.06F) : Math.max(0.0F, 1.0F - (t - 0.06F) / 0.14F);
                return base * (1.0F - 0.085F * dip);
            } else if (anim.lastHitKind == ToughnessFeedbackPacket.KIND_GRAY) {
                float dip = t < 0.06F ? (t / 0.06F) : Math.max(0.0F, 1.0F - (t - 0.06F) / 0.12F);
                return base * (1.0F - 0.075F * dip);
            } else if (anim.lastHitKind == ToughnessFeedbackPacket.KIND_GOLD) {
                if (t < 0.07F) {
                    return base * (1.0F - 0.11F * (t / 0.07F));
                } else {
                    float u = (t - 0.07F) / 0.15F;
                    return base * (1.0F + 0.08F * (float) Math.sin(Math.PI * u));
                }
            }
        }
        return base;
    }

    private static float computeCrackStrength(CoreAnim anim) {
        if (anim.breakAge < 0.65F) {
            if (anim.breakAge < 0.24F) return 1.0F;
            return Math.max(0.0F, 1.0F - (anim.breakAge - 0.24F) / 0.41F);
        }
        return 0.0F;
    }

    private static float computeBlueCrack(CoreAnim anim) {
        if (anim.freezeAge < 0.65F) {
            if (anim.freezeAge < 0.24F) return 1.0F;
            return Math.max(0.0F, 1.0F - (anim.freezeAge - 0.24F) / 0.41F);
        }
        return 0.0F;
    }

    private static void drawCoreQuad(Matrix4f pose, Vector3f center, Vector3f right, Vector3f up,
                                     float halfW, float halfH, CoreAnim anim, float time,
                                     float flareShift, float flareOpen, float crackStrength, float blueCrack) {
        set("TcTime", time);
        set("TcProgress", anim.progress);
        set("TcState", anim.stateVal);
        set("TcGold", anim.gold);
        set("TcAlign", anim.align);
        set("TcAlpha", anim.alpha);
        set("TcPulse", anim.pulse);
        set("TcFlareShift", flareShift);
        set("TcFlareOpen", flareOpen);
        set("TcCrack", crackStrength);
        set("TcBlue", anim.blueVal);
        set("TcBlueCrack", blueCrack);

        Vector3f rVec = new Vector3f(right).mul(halfW);
        Vector3f uVec = new Vector3f(up).mul(halfH);
        Vector3f p0 = new Vector3f(center).sub(rVec).sub(uVec);
        Vector3f p1 = new Vector3f(center).add(rVec).sub(uVec);
        Vector3f p2 = new Vector3f(center).add(rVec).add(uVec);
        Vector3f p3 = new Vector3f(center).sub(rVec).add(uVec);

        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(pose, p0.x, p0.y, p0.z).setUv(0F, 0F);
        b.addVertex(pose, p1.x, p1.y, p1.z).setUv(1F, 0F);
        b.addVertex(pose, p2.x, p2.y, p2.z).setUv(1F, 1F);
        b.addVertex(pose, p0.x, p0.y, p0.z).setUv(0F, 0F);
        b.addVertex(pose, p2.x, p2.y, p2.z).setUv(1F, 1F);
        b.addVertex(pose, p3.x, p3.y, p3.z).setUv(0F, 1F);
        MeshData mesh = b.build();
        if (mesh != null) {
            RenderSystem.setShader(() -> shader);
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void drawCrawlingDiamondArcs(Matrix4f pose, Vector3f center, Vector3f right, Vector3f up,
                                                float r, float strength, float blueMix, float time) {
        if (strength <= 0.03F) return;
        WorldFx.Params p = WorldFx.params();
        p.time = time;
        p.pulseSpeed = 3.0F;
        p.pulseSharp = 0.06F;
        p.edgeSoft = 1.25F;
        p.coreBoost = 1.15F;
        p.flicker = 0.42F;
        p.grow = 1.0F;
        p.taper = 0.0F;
        p.alpha = strength;

        int cr = Math.round(Mth.lerp(blueMix, 220.0F, 44.0F));
        int cg = Math.round(Mth.lerp(blueMix, 38.0F, 182.0F));
        int cb = Math.round(Mth.lerp(blueMix, 52.0F, 255.0F));

        BufferBuilder buf = WorldFx.begin(p);
        Vector3f[] corners = new Vector3f[]{
                new Vector3f(center).add(new Vector3f(up).mul(r)),
                new Vector3f(center).add(new Vector3f(right).mul(r)),
                new Vector3f(center).sub(new Vector3f(up).mul(r)),
                new Vector3f(center).sub(new Vector3f(right).mul(r)),
        };

        for (int e = 0; e < 4; e++) {
            Vector3f a = corners[e];
            Vector3f b = corners[(e + 1) & 3];
            Vector3f edge = new Vector3f(b).sub(a);
            Vector3f perp = new Vector3f(edge).cross(new Vector3f(center).normalize());
            if (perp.lengthSquared() < 1.0E-6F) perp.set(up);
            else perp.normalize();

            int segs = 6;
            Vector3f[] pts = new Vector3f[segs];
            for (int i = 0; i < segs; i++) {
                float q = (float) i / (segs - 1);
                float jitter = (float) Math.sin(time * 24.0 + e * 3.1 + q * 11.0)
                        * (float) Math.sin(Math.PI * q) * (r * 0.15F);
                pts[i] = new Vector3f(a).lerp(b, q).add(new Vector3f(perp).mul(jitter));
            }
            WorldFx.polyline(buf, pose, pts, null, r * 0.052F, cr, cg, cb, Math.round(215 * strength));
        }
        WorldFx.flush(buf);
    }

    private static boolean hasLineOfSight(ClientLevel level, Vec3 cam, Vec3 target) {
        if (cam.distanceToSqr(target) < 4.0) return true;
        ClipContext ctx = new ClipContext(cam, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                Minecraft.getInstance().player);
        return level.clip(ctx).getType() == HitResult.Type.MISS;
    }

    private static Vector3f[] facingAxes(Vector3f center) {
        Vector3f view = new Vector3f(-center.x, -center.y, -center.z);
        if (view.lengthSquared() < 1.0E-6F) return null;
        view.normalize();
        Vector3f right = new Vector3f(0F, 1F, 0F).cross(view);
        if (right.lengthSquared() < 1.0E-5F) right.set(1F, 0F, 0F);
        right.normalize();
        Vector3f up = new Vector3f(view).cross(right).normalize();
        return new Vector3f[]{right, up};
    }

    private static void set(String name, float value) {
        if (shader == null) return;
        var u = shader.getUniform(name);
        if (u != null) u.set(value);
    }
}
