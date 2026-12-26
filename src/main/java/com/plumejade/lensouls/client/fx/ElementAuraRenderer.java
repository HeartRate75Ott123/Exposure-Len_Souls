package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.network.ElementStatePacket;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;

/**
 * 3A 元素活性常驻魂炎 + 元素抑制持续封锁环渲染器。
 * <p>
 * <ul>
 *   <li>活性常驻魂炎：走专属 {@code element_aura} 着色器（暗底反衬 + 多段色温 + 噪声撕裂），
 *       四元素具备独立几何形态（火：螺旋上升火舌 / 水：双波焦散流体 / 土：倾角曜岩晶脉环 / 末影：反旋虚空撕裂），
 *       并配实体跟随的 {@link ElementGpuParticles} 程序化微粒；</li>
 *   <li>元素抑制持续态：抛弃旧版单色塑料腰环，改用 {@code element_sigil} Mode 6 碎裂玄银刻度封锁环
 *       （暗底压制 + 反向双断环 + 4 处卡口元素残色 + 稀疏下沉冷灰余烬）；</li>
 *   <li>第一人称完全隐藏本地玩家自身常驻魂炎、抑制环与微粒，第三人称与其他实体保持正常。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class ElementAuraRenderer {

    private static final float HUMANOID_SPAN = 1.90F;
    private static final double MAX_RANGE_SQR = 48.0 * 48.0;
    private static final Random RNG = new Random();

    private static final class AuraState {
        final Map<ElementDamage, Float> alpha = new EnumMap<>(ElementDamage.class);
        int suppression;
        float suppressAlpha;
        float moteTimer;
        float suppressMoteTimer;
        Vec3 previous;
        Vec3 drift = Vec3.ZERO;
        boolean seen;
    }

    private static final Int2ObjectOpenHashMap<AuraState> STATES = new Int2ObjectOpenHashMap<>();
    private static final Int2IntOpenHashMap SYNCED = new Int2IntOpenHashMap();

    private ElementAuraRenderer() {
    }

    public static void sync(int id, int mask) {
        if (mask == 0) SYNCED.remove(id);
        else SYNCED.put(id, mask);
    }

    public static void clear() {
        SYNCED.clear();
        STATES.clear();
    }

    static boolean prepare(Minecraft mc, Vec3 camera, float dt) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return false;

        for (AuraState s : STATES.values()) {
            s.seen = false;
        }

        SYNCED.keySet().removeIf((int id) -> level.getEntity(id) == null);
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;
            if (le.distanceToSqr(camera) > MAX_RANGE_SQR) continue;
            int mask = SYNCED.get(le.getId());
            if (mask == 0 && !le.getActiveEffects().isEmpty()) mask = ElementStatePacket.capture(le);
            if (mask == 0) continue;

            AuraState st = STATES.computeIfAbsent(le.getId(), k -> new AuraState());
            st.seen = true;
            st.suppression = mask >> 4;

            float kIn = dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-5.4F * dt);
            float kOut = dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-3.4F * dt);
            st.suppressAlpha = st.suppression != 0
                    ? Math.min(1.0F, st.suppressAlpha + (1.0F - st.suppressAlpha) * kIn)
                    : Math.max(0.0F, st.suppressAlpha - st.suppressAlpha * kOut - dt * 0.55F);

            for (ElementDamage el : ElementDamage.ALL) {
                if (el == ElementDamage.PROJECTILE) continue;
                boolean on = (mask & ElementStatePacket.bit(el)) != 0;
                float cur = st.alpha.getOrDefault(el, 0.0F);
                float next = on ? cur + (1.0F - cur) * kIn : cur - cur * kOut - dt * 0.45F;
                if (!on && next <= 0.015F) {
                    st.alpha.remove(el);
                } else {
                    st.alpha.put(el, Math.min(1.0F, next));
                }
            }
        }

        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int selfId = mc.player.getId();
        boolean hasVisible = false;
        Iterator<Int2ObjectMap.Entry<AuraState>> it = STATES.int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            AuraState st = entry.getValue();
            if (!st.seen) {
                st.suppression = 0;
                st.suppressAlpha = Math.max(0.0F, st.suppressAlpha - dt * 2.5F);
                st.alpha.entrySet().removeIf(e -> {
                    float v = e.getValue() - dt * 2.2F;
                    if (v <= 0.015F) return true;
                    e.setValue(v);
                    return false;
                });
            }
            if (st.alpha.isEmpty() && st.suppression == 0 && st.suppressAlpha <= 0.015F) {
                it.remove();
            } else if (!firstPerson || entry.getIntKey() != selfId) {
                hasVisible = true;
            }
        }

        return hasVisible;
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || STATES.isEmpty()) return;
        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int selfId = mc.player.getId();

        // Pass 1: 四元素常驻活性魂炎（专属 element_aura 着色器，合批单次绘制）
        BufferBuilder auraBuf = ElementVfxShaders.beginAura(time, 0.0F, 1.0F);
        boolean wroteAura = false;
        boolean anySuppress = false;

        for (var entry : STATES.int2ObjectEntrySet()) {
            int entityId = entry.getIntKey();
            AuraState st = entry.getValue();
            Entity e = level.getEntity(entityId);
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;

            Vec3 sample = WorldFx.position(le);
            if (st.previous == null || sample.distanceToSqr(st.previous) > 9.0 || dt <= 0.0F) {
                st.drift = Vec3.ZERO;
            } else {
                Vec3 speed = sample.subtract(st.previous).scale(0.048 / dt);
                if (speed.lengthSqr() > 0.81) speed = speed.normalize().scale(0.9);
                st.drift = st.drift.lerp(speed, 1.0 - Math.exp(-13.0 * dt));
            }
            st.previous = sample;

            if (firstPerson && entityId == selfId) continue;

            float span = (float) Math.sqrt(le.getBbWidth() * le.getBbWidth() + le.getBbHeight() * le.getBbHeight());
            float scale = Math.max(0.55F, Math.min(3.40F, span / HUMANOID_SPAN));

            if (st.suppression != 0 && st.suppressAlpha > 0.02F) {
                anySuppress = true;
                st.suppressMoteTimer -= dt;
                if (st.suppressMoteTimer <= 0.0F) {
                    st.suppressMoteTimer = 0.44F + RNG.nextFloat() * 0.28F;
                    ElementDamage supEl = pickSuppressed(st.suppression);
                    if (supEl != null) {
                        ElementGpuParticles.spawnSuppressAmbient(le, elementRgb(supEl), scale);
                    }
                }
            }

            int count = st.alpha.size();
            int idx = 0;
            for (var elEntry : st.alpha.entrySet()) {
                if (idx >= 4) break;
                ElementDamage el = elEntry.getKey();
                float a = elEntry.getValue();
                if (a <= 0.02F) continue;
                int elId = elementId(el);
                int rgb = elementRgb(el);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                int strands = switch (elId) {
                    case 0 -> count == 1 ? 3 : 2; // 火：3 缕升腾火舌
                    case 2 -> 2;                  // 土：2 道厚重岩脉
                    default -> count == 1 ? 3 : 2;
                };
                float layerOffset = count <= 1 ? 0.0F : (idx - (count - 1) * 0.5F) * 0.09F;
                for (int k = 0; k < strands; k++) {
                    int slot = idx * 3 + k;
                    wroteAura |= drawElementalAuraStrand(
                            auraBuf, pose, camera, le, st.drift, scale, slot, layerOffset, time, a, r, g, b, elId);
                }
                idx++;
            }

            // 跟随实体的自研 GPU 程序化微粒（火星/水滴/碎岩/虚空裂片）
            st.moteTimer -= dt;
            if (st.moteTimer <= 0.0F && !st.alpha.isEmpty()) {
                st.moteTimer = 0.26F + RNG.nextFloat() * 0.18F;
                ElementDamage pick = pickRandom(st.alpha);
                if (pick != null) {
                    ElementGpuParticles.spawnAuraMotes(le, elementId(pick), scale, false);
                }
            }
        }

        if (wroteAura) {
            ElementVfxShaders.flushAura(auraBuf);
        } else {
            ElementVfxShaders.discard(auraBuf);
        }

        // Pass 2: 元素抑制持续态 · 碎裂玄银刻度封锁环（element_sigil Mode 6，合批绘制）
        if (!anySuppress) return;
        BufferBuilder supBuf = ElementVfxShaders.beginSigil(time, 0.0F, ElementVfxShaders.SIGIL_SUPPRESS_ONGOING, 1.0F);
        boolean wroteSup = false;

        for (var entry : STATES.int2ObjectEntrySet()) {
            int entityId = entry.getIntKey();
            AuraState st = entry.getValue();
            if (st.suppression == 0 || st.suppressAlpha <= 0.02F) continue;
            if (firstPerson && entityId == selfId) continue;
            Entity e = level.getEntity(entityId);
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;

            Vec3 root = WorldFx.position(le);
            float span = (float) Math.sqrt(le.getBbWidth() * le.getBbWidth() + le.getBbHeight() * le.getBbHeight());
            float scale = Math.max(0.55F, Math.min(3.40F, span / HUMANOID_SPAN));
            float radius = Math.max(0.58F, le.getBbWidth() * 0.96F) + 0.16F * scale;

            int band = 0;
            for (ElementDamage el : ElementDamage.ALL) {
                if (el == ElementDamage.PROJECTILE) continue;
                if ((st.suppression & ElementStatePacket.bit(el)) == 0) continue;

                int rgb = elementRgb(el);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int a = Math.round(230.0F * st.suppressAlpha);

                float yFrac = 0.40F + band * 0.14F;
                Vector3f center = new Vector3f(
                        (float) (root.x - camera.x),
                        (float) (root.y - camera.y) + le.getBbHeight() * Math.min(0.84F, yFrac),
                        (float) (root.z - camera.z));

                // 轻度错角倾角（非死板水平，且随时间极缓沉重摇摆）
                float tiltSign = (band % 2 == 0) ? 1.0F : -1.0F;
                float tiltX = tiltSign * (0.20F + 0.05F * (float) Math.sin(time * 0.9F + band * 1.7F));
                float tiltZ = -tiltSign * (0.14F + 0.05F * (float) Math.cos(time * 0.75F + band * 2.1F));
                Vector3f axisU = new Vector3f(1.0F, tiltX, 0.0F).normalize();
                Vector3f axisV = new Vector3f(0.0F, tiltZ, 1.0F);
                axisV.fma(-axisV.dot(axisU), axisU).normalize();

                float ringSize = radius * (1.0F + band * 0.07F);
                ElementVfxShaders.emitSigilQuad(supBuf, pose, center, axisU, axisV, ringSize, ringSize, r, g, b, a);
                band++;
                wroteSup = true;
            }
        }

        if (wroteSup) {
            ElementVfxShaders.flushSigil(supBuf);
        } else {
            ElementVfxShaders.discard(supBuf);
        }
    }

    /** 按四元素物理特质定制贴身几何轮廓，彻底脱离统一塑料丝带。 */
    private static boolean drawElementalAuraStrand(BufferBuilder buf, Matrix4f pose, Vec3 camera,
                                                   LivingEntity le, Vec3 drift, float scale, int slot,
                                                   float layerOffset, float time, float alpha,
                                                   int r, int g, int b, int elId) {
        double speed = switch (elId) {
            case 0 -> 0.92; // 火：中快升腾
            case 1 -> 0.62; // 水：柔滑潮汐
            case 2 -> 0.34; // 土：厚重缓旋
            default -> 0.84; // 末影：急促撕裂
        } + (slot % 3) * 0.07;

        float cycle = (float) ((time * speed + slot * 0.33 + le.getId() * 0.17) % 1.0);
        float env = (float) Math.sin(Math.PI * cycle);
        env = env * env;
        if (env < 0.04F) return false;

        float h = le.getBbHeight();
        float w = Math.max(0.42F, le.getBbWidth() * 0.72F) + layerOffset * scale;
        Vec3 root = WorldFx.position(le);
        float cx = (float) (root.x - camera.x);
        float cy = (float) (root.y - camera.y);
        float cz = (float) (root.z - camera.z);

        int segs = 14;
        Vector3f[] pts = new Vector3f[segs];
        float[] alphas = new float[segs];
        float dirSign = (slot % 2 == 0) ? 1.0F : -1.0F;

        switch (elId) {
            case 0 -> { // FIRE: 螺旋升腾灼魂焰舌（下收上卷、顶部挑起）
                float baseAng = (float) (slot * 2.094 + time * 1.15 * dirSign);
                float yBase = h * (0.08F + cycle * 0.24F);
                float ySpan = h * (0.64F + 0.18F * (slot % 2));
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float ang = baseAng + dirSign * q * 1.95F + (float) Math.sin(q * 5.0 - time * 5.0 + slot) * 0.16F;
                    float rad = w * (0.92F + 0.22F * (float) Math.sin(Math.PI * q) - 0.18F * q * q) + 0.10F * scale;
                    float y = yBase + q * ySpan;
                    pts[i] = new Vector3f(cx + (float) Math.cos(ang) * rad, cy + Math.min(h * 1.18F, y), cz + (float) Math.sin(ang) * rad);
                    applyLag(pts[i], drift, q, env);
                    float tip = (float) Math.sin(Math.PI * q);
                    alphas[i] = tip * (0.55F + 0.45F * (1.0F - q * 0.35F));
                }
            }
            case 1 -> { // WATER: 优美 S 型波浪环绕流体带
                float baseAng = (float) (slot * 2.25 + time * 1.35 * dirSign);
                float yMid = h * (0.34F + 0.20F * (slot % 3));
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float ang = baseAng + dirSign * (q - 0.5F) * 3.15F;
                    float rad = w * (1.04F + 0.16F * (float) Math.sin(q * Math.PI * 2.0 - time * 3.2)) + 0.12F * scale;
                    float y = yMid + (float) Math.sin(q * Math.PI * 2.0 + slot * 1.3) * 0.24F * h;
                    pts[i] = new Vector3f(cx + (float) Math.cos(ang) * rad, cy + clampY(y, h), cz + (float) Math.sin(ang) * rad);
                    applyLag(pts[i], drift, q, env);
                    float tip = (float) Math.sin(Math.PI * q);
                    alphas[i] = tip * tip;
                }
            }
            case 2 -> { // EARTH: 贴近中下盘、厚重倾角绕行的曜岩晶脉弧
                float baseAng = (float) (slot * 3.1415 + time * 0.62 * dirSign);
                float tilt = (slot % 2 == 0 ? 0.34F : -0.32F);
                float yMid = h * (0.28F + 0.16F * (slot % 2));
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float ang = baseAng + dirSign * (q - 0.5F) * 2.45F;
                    float rad = w * 1.08F + 0.14F * scale;
                    float y = yMid + (float) Math.sin(ang) * rad * tilt;
                    pts[i] = new Vector3f(cx + (float) Math.cos(ang) * rad, cy + clampY(y, h), cz + (float) Math.sin(ang) * rad);
                    applyLag(pts[i], drift, q * 0.65F, env);
                    alphas[i] = (float) Math.sin(Math.PI * q);
                }
            }
            default -> { // ENDER: 陡斜急切、带空间错位折角的虚空裂带
                float baseAng = (float) (slot * 2.35 + time * (slot % 2 == 0 ? 1.55 : -1.35));
                float yStart = h * (0.20F + 0.18F * (slot % 3));
                float yRise = h * 0.54F * dirSign;
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float ang = baseAng + dirSign * (q - 0.5F) * 2.05F;
                    float shear = (float) Math.sin(q * 11.0 + time * 9.0 + slot * 2.3) * 0.08F * scale;
                    float rad = w * (1.00F + 0.24F * (float) Math.sin(Math.PI * q)) + 0.12F * scale + shear;
                    float y = yStart + (q - 0.5F) * yRise + shear * 0.6F;
                    pts[i] = new Vector3f(cx + (float) Math.cos(ang) * rad, cy + clampY(y, h), cz + (float) Math.sin(ang) * rad);
                    applyLag(pts[i], drift, q, env);
                    alphas[i] = (float) Math.sin(Math.PI * q);
                }
            }
        }

        float baseHalfW = switch (elId) {
            case 0 -> 0.148F;
            case 1 -> 0.132F;
            case 2 -> 0.126F;
            default -> 0.138F;
        };
        float halfW = (baseHalfW + 0.020F * (slot % 2)) * (0.72F + 0.42F * scale) * (0.62F + 0.38F * env);
        int baseA = Math.round(235.0F * alpha * env);
        if (baseA < 4) return false;

        WorldFx.strand(buf, pose, pts, null, halfW, r, g, b, baseA, alphas, elId);
        return true;
    }

    private static void applyLag(Vector3f pt, Vec3 drift, float q, float env) {
        float lag = q * q * (0.64F + 0.32F * env);
        pt.sub((float) drift.x * lag, (float) drift.y * lag, (float) drift.z * lag);
    }

    private static float clampY(float y, float h) {
        return Math.max(0.08F, Math.min(h * 1.12F, y));
    }

    private static ElementDamage pickRandom(Map<ElementDamage, Float> map) {
        int n = map.size();
        if (n == 0) return null;
        int pick = RNG.nextInt(n);
        int i = 0;
        for (ElementDamage el : map.keySet()) {
            if (i++ == pick) return el;
        }
        return null;
    }

    private static ElementDamage pickSuppressed(int supMask) {
        ElementDamage picked = null;
        int seen = 0;
        for (ElementDamage el : ElementDamage.ALL) {
            if (el == ElementDamage.PROJECTILE) continue;
            if ((supMask & ElementStatePacket.bit(el)) == 0) continue;
            seen++;
            if (RNG.nextInt(seen) == 0) picked = el;
        }
        return picked;
    }

    public static int elementRgb(ElementDamage el) {
        if (el == null) return 0xE8F1FA;
        return switch (el) {
            case FIRE -> 0xFF6B24;
            case WATER -> 0x35C8FF;
            case EARTH -> 0xD9A84E;
            case ENDER -> 0xB85CFF;
            case PROJECTILE -> 0x9EF0FF;
        };
    }

    public static int elementId(ElementDamage el) {
        if (el == null) return 4;
        return switch (el) {
            case FIRE -> 0;
            case WATER -> 1;
            case EARTH -> 2;
            case ENDER -> 3;
            case PROJECTILE -> 4;
        };
    }
}
