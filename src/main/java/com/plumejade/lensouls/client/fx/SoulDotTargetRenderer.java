package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.Random;

/**
 * 镜魂 DoT 受击目标持续态与每 5 tick 跳伤脉冲爆点渲染器（3A 专属着色器 + GPU 程序化微粒）。
 */
@OnlyIn(Dist.CLIENT)
public final class SoulDotTargetRenderer {

    private static final float HUMANOID_SPAN = 1.90F;
    private static final Random RNG = new Random();

    private SoulDotTargetRenderer() {
    }

    public static void clear() {
        ClientSoulDotCache.clear();
    }

    public static boolean wantsRender() {
        return !ClientSoulDotCache.entries().isEmpty();
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        ClientLevel level = mc.level;
        if (level == null || ClientSoulDotCache.entries().isEmpty()) return;

        // Pass 1: 四元素持续缠绕灼烧/侵蚀气焰（element_aura 着色器，跳伤瞬间脉动加宽提亮）
        BufferBuilder auraBuf = ElementVfxShaders.beginAura(time, 0.0F, 1.0F);
        boolean wroteAura = false;
        boolean anyPulse = false;

        Iterator<Int2ObjectMap.Entry<ClientSoulDotCache.Entry>> it =
                ClientSoulDotCache.entries().int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            var mapEntry = it.next();
            int entityId = mapEntry.getIntKey();
            ClientSoulDotCache.Entry st = mapEntry.getValue();
            Entity e = level.getEntity(entityId);
            if (!(e instanceof LivingEntity le) || !le.isAlive()) {
                it.remove();
                continue;
            }

            boolean anyAlive = false;
            float span = (float) Math.sqrt(le.getBbWidth() * le.getBbWidth() + le.getBbHeight() * le.getBbHeight());
            float scale = Math.max(0.55F, Math.min(3.30F, span / HUMANOID_SPAN));

            int activeElementForMote = -1;
            for (int el = 0; el < 4; el++) {
                if (st.pulseCooldown[el] > 0.0F) {
                    st.pulseCooldown[el] = Math.max(0.0F, st.pulseCooldown[el] - dt);
                }
                if (st.pulse[el] > 0.0F) {
                    st.pulse[el] = Math.max(0.0F, st.pulse[el] - dt * 3.85F); // ~0.26s 干脆跳伤脉冲
                }
                if (st.remaining[el] > 0.0F) {
                    anyAlive = true;
                    st.remaining[el] -= dt;
                    st.alpha[el] = Math.min(1.0F, st.alpha[el] + dt * 5.2F);
                } else {
                    st.alpha[el] = Math.max(0.0F, st.alpha[el] - dt * 3.0F);
                }
                if (st.pulse[el] > 0.02F) {
                    anyAlive = true;
                    anyPulse = true;
                }
                if (st.alpha[el] <= 0.015F) continue;
                anyAlive = true;
                activeElementForMote = el;
                wroteAura |= drawDotRibbons(auraBuf, pose, camera, le, scale, el, st.alpha[el], st.pulse[el], time);
            }

            if (!anyAlive) {
                it.remove();
                continue;
            }

            st.moteTimer -= dt;
            if (st.moteTimer <= 0.0F && activeElementForMote >= 0) {
                st.moteTimer = 0.22F + RNG.nextFloat() * 0.16F;
                ElementGpuParticles.spawnAuraMotes(le, activeElementForMote, scale, true);
            }
        }

        if (wroteAura) {
            ElementVfxShaders.flushAura(auraBuf);
        } else {
            ElementVfxShaders.discard(auraBuf);
        }

        // Pass 2: 每 5 tick 跳伤瞬间克制元素脉动爆点（贴近实体正面，体量克制不糊屏）
        if (!anyPulse) return;
        for (var mapEntry : ClientSoulDotCache.entries().int2ObjectEntrySet()) {
            int entityId = mapEntry.getIntKey();
            ClientSoulDotCache.Entry st = mapEntry.getValue();
            Entity e = level.getEntity(entityId);
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;

            float span = (float) Math.sqrt(le.getBbWidth() * le.getBbWidth() + le.getBbHeight() * le.getBbHeight());
            float scale = Math.max(0.55F, Math.min(3.30F, span / HUMANOID_SPAN));
            Vec3 root = WorldFx.position(le);
            float h = le.getBbHeight();
            float w = le.getBbWidth();

            for (int el = 0; el < 4; el++) {
                float p = st.pulse[el];
                if (p <= 0.02F) continue;

                float prog = 1.0F - p;
                Vector3f center = new Vector3f(
                        (float) (root.x - camera.x),
                        (float) (root.y + h * (0.52F + st.pulseOffsetY[el]) - camera.y),
                        (float) (root.z - camera.z));
                float dist = center.length();
                if (dist < 0.25F) continue;

                Vector3f view = new Vector3f(-center.x, -center.y, -center.z).normalize();
                Vector3f right = new Vector3f(0F, 1F, 0F).cross(view);
                if (right.lengthSquared() < 1.0E-5F) right.set(1F, 0F, 0F);
                else right.normalize();
                Vector3f up = new Vector3f(view).cross(right).normalize();

                // 拉至生物贴面外缘，避免被自身模型深度吞掉，同时保持场景地形遮挡
                float nearShift = Math.min(dist * 0.45F, Math.max(0.22F, w * 0.52F) + 0.06F);
                center.fma(nearShift, view);

                int rgb = colorOf(el);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int sigilMode = switch (el) {
                    case 0 -> ElementVfxShaders.SIGIL_FIRE_RING;
                    case 1 -> ElementVfxShaders.SIGIL_WATER_RING;
                    case 2 -> ElementVfxShaders.SIGIL_EARTH_FRACTURE;
                    default -> ElementVfxShaders.SIGIL_ENDER_RIFT;
                };

                BufferBuilder sigBuf = ElementVfxShaders.beginSigil(time, prog, sigilMode, 0.92F);
                if (el == 3) {
                    // 末影跳伤：短促倾斜的微型纯黑空间裂隙
                    float ang = st.pulseAngle[el];
                    float cA = (float) Math.cos(ang), sA = (float) Math.sin(ang);
                    Vector3f rU = new Vector3f(right).mul(cA).fma(sA, up);
                    Vector3f rV = new Vector3f(right).mul(-sA).fma(cA, up);
                    ElementVfxShaders.emitSigilQuad(sigBuf, pose, center, rU, rV,
                            0.28F * scale, 0.56F * scale, r, g, b, 232);
                } else {
                    float ease = 1.0F - (1.0F - prog) * (1.0F - prog);
                    float rad = (0.34F + 0.28F * ease) * scale;
                    ElementVfxShaders.emitSigilQuad(sigBuf, pose, center, right, up,
                            rad, rad, r, g, b, 215);
                }
                ElementVfxShaders.flushSigil(sigBuf);
            }
        }
    }

    private static boolean drawDotRibbons(BufferBuilder buf, Matrix4f pose, Vec3 camera,
                                          LivingEntity le, float scale, int el, float alpha, float pulse, float time) {
        int rgb = colorOf(el);
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        Vec3 root = WorldFx.position(le);
        float cx = (float) (root.x - camera.x);
        float cy = (float) (root.y - camera.y);
        float cz = (float) (root.z - camera.z);
        float h = le.getBbHeight();
        float radBase = Math.max(0.46F, le.getBbWidth() * 0.80F) * (1.0F + 0.08F * pulse);

        int strands = (el == 0) ? 3 : 2;
        for (int s = 0; s < strands; s++) {
            float cycle = (time * (el == 0 ? 1.45F : 1.00F) + s / (float) strands + el * 0.21F) % 1.0F;
            float env = (float) Math.sin(Math.PI * cycle);
            if (env < 0.05F) continue;
            int segs = 12;
            Vector3f[] pts = new Vector3f[segs];
            float[] alphas = new float[segs];
            for (int i = 0; i < segs; i++) {
                float q = (float) i / (segs - 1);
                float ang = (float) (time * 2.3 + s * Math.PI * 2.0 / strands + el * 1.4 + q * (el == 1 ? 3.2 : 1.7));
                float rad = radBase * (el == 0 ? (0.96F - q * 0.22F) : (1.04F + 0.14F * (float) Math.sin(Math.PI * q)));
                float y = switch (el) {
                    case 0 -> h * (0.10F + q * 0.96F + cycle * 0.12F); // 火：烈焰升腾
                    case 1 -> h * (0.24F + q * 0.52F + 0.08F * (float) Math.sin(q * 6.0)); // 水：寒霜旋流
                    case 2 -> h * (0.80F - q * 0.66F); // 土：岩脉沉压
                    default -> h * (0.20F + q * 0.78F); // 末影：虚空裂絮
                };
                pts[i] = new Vector3f(
                        cx + (float) Math.cos(ang) * rad,
                        cy + y,
                        cz + (float) Math.sin(ang) * rad);
                alphas[i] = (float) Math.sin(Math.PI * q);
            }
            float hw = 0.145F * (0.72F + 0.38F * scale) * (1.0F + 0.32F * pulse);
            int baseA = Math.min(255, Math.round((235.0F + 20.0F * pulse) * alpha * env));
            WorldFx.strand(buf, pose, pts, null, hw, r, g, b, baseA, alphas, el);
        }
        return true;
    }

    private static int colorOf(int el) {
        return switch (el) {
            case 0 -> 0xFF5A1E; // 火
            case 1 -> 0x4BD8FF; // 水
            case 2 -> 0xC89E44; // 土
            default -> 0xA84EFF; // 末影
        };
    }
}
