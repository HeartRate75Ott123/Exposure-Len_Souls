package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.plumejade.lensouls.LenSoulsClient;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.network.ElementStatePacket;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.Random;

/**
 * 3A 元素活性常驻魂炎 + 元素抑制持续封锁环渲染器。
 * <p>
 * <ul>
 *   <li><b>玩家实体</b>：保持常驻绘制（第一人称隐藏本地玩家自身）；</li>
 *   <li><b>非玩家生物</b>：仅在服务端下发药水新增/有效刷新位（{@code refreshMask}）时批准独立
 *       {@link #NON_PLAYER_WINDOW_SEC 5.0s} 显示窗口，进视野不自动重亮；
 *       窗口内前 ~0.25s 平滑淡入、末 ~0.45s 平滑淡出；药水提前消失立刻淡出；
 *       淡出途中再次刷新从当前透明度无缝拉回并重算 5.0s；粒子同步受透明度阈值门控；</li>
 *   <li>活性默认使用 element_wisp，可切回 element_aura，元素抑制走 {@code element_sigil} Mode 6 碎裂玄银刻度封锁环。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class ElementAuraRenderer {

    private static final float HUMANOID_SPAN = 1.90F;
    private static final double MAX_RANGE_SQR = 48.0 * 48.0;
    private static final float NON_PLAYER_WINDOW_SEC = 5.0F;
    private static final float FADE_OUT_WINDOW_SEC = 0.45F;
    private static final float MOTE_VISIBLE_THRESHOLD = 0.25F;
    private static final Random RNG = new Random();

    private static final ElementDamage[] FOUR_ELEMENTS = {
            ElementDamage.FIRE, ElementDamage.WATER, ElementDamage.EARTH, ElementDamage.ENDER
    };

    private static final class AuraState {
        final float[] elAlpha = new float[4];
        final float[] elTimer = new float[4];
        final float[] supAlpha = new float[4];
        final float[] supTimer = new float[4];
        final ElementWisp.Timing wispTiming = new ElementWisp.Timing();
        float moteTimer;
        float suppressMoteTimer;
        Vec3 previous;
        Vec3 drift = Vec3.ZERO;
        boolean seen;
    }

    private static final Int2ObjectOpenHashMap<AuraState> STATES = new Int2ObjectOpenHashMap<>();
    private static final Int2IntOpenHashMap SYNCED = new Int2IntOpenHashMap();
    private static final Int2IntOpenHashMap PENDING_REFRESH = new Int2IntOpenHashMap();

    private ElementAuraRenderer() {
    }

    public static void sync(int id, int mask) {
        sync(id, mask, 0);
    }

    public static void sync(int id, int mask, int refreshMask) {
        if (mask == 0) SYNCED.remove(id);
        else SYNCED.put(id, mask);
        if (refreshMask != 0) {
            PENDING_REFRESH.put(id, PENDING_REFRESH.get(id) | refreshMask);
        }
    }

    public static void clear() {
        SYNCED.clear();
        PENDING_REFRESH.clear();
        STATES.clear();
    }

    static boolean prepare(Minecraft mc, Vec3 camera, float dt) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return false;

        for (AuraState s : STATES.values()) {
            s.seen = false;
        }

        SYNCED.keySet().removeIf((int id) -> level.getEntity(id) == null);
        PENDING_REFRESH.keySet().removeIf((int id) -> level.getEntity(id) == null);

        float kIn = dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-8.5F * dt);   // ~0.25s 平滑淡入
        float kOut = dt <= 0.0F ? 1.0F : 1.0F - (float) Math.exp(-5.5F * dt);  // ~0.42s 平滑淡出

        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;
            if (le.distanceToSqr(camera) > MAX_RANGE_SQR) continue;

            int id = le.getId();
            boolean isPlayer = le instanceof Player;
            int mask = SYNCED.get(id);
            if (isPlayer && mask == 0 && !le.getActiveEffects().isEmpty()) {
                mask = ElementStatePacket.capture(le);
            }
            int refreshed = PENDING_REFRESH.remove(id);
            AuraState existing = STATES.get(id);

            // 非玩家既无待刷新事件、也没有正在显示的窗口/淡出残影 → 不创建状态也不绘制
            if (!isPlayer && refreshed == 0 && existing == null) continue;
            if (isPlayer && mask == 0 && existing == null) continue;

            AuraState st = existing != null ? existing : STATES.computeIfAbsent(id, k -> new AuraState());
            st.seen = true;

            for (int i = 0; i < 4; i++) {
                int elBit = 1 << i;
                int supBit = 1 << (i + 4);
                boolean hasEl = (mask & elBit) != 0;
                boolean hasSup = (mask & supBit) != 0;

                if (isPlayer) {
                    st.elAlpha[i] = stepPermanentAlpha(st.elAlpha[i], hasEl, kIn, kOut, dt);
                    st.supAlpha[i] = stepPermanentAlpha(st.supAlpha[i], hasSup, kIn, kOut, dt);
                } else {
                    if ((refreshed & elBit) != 0 && hasEl) {
                        st.elTimer[i] = NON_PLAYER_WINDOW_SEC;
                    }
                    if (!hasEl) {
                        st.elTimer[i] = 0.0F;
                    } else if (st.elTimer[i] > 0.0F) {
                        st.elTimer[i] = Math.max(0.0F, st.elTimer[i] - dt);
                    }
                    st.elAlpha[i] = stepTimedAlpha(st.elAlpha[i], hasEl, st.elTimer[i], kIn, kOut, dt);

                    if ((refreshed & supBit) != 0 && hasSup) {
                        st.supTimer[i] = NON_PLAYER_WINDOW_SEC;
                    }
                    if (!hasSup) {
                        st.supTimer[i] = 0.0F;
                    } else if (st.supTimer[i] > 0.0F) {
                        st.supTimer[i] = Math.max(0.0F, st.supTimer[i] - dt);
                    }
                    st.supAlpha[i] = stepTimedAlpha(st.supAlpha[i], hasSup, st.supTimer[i], kIn, kOut, dt);
                }
            }
        }

        // 超出 48 格未在本帧消费的刷新信号直接丢弃，避免几分钟后走近时延迟补播
        PENDING_REFRESH.clear();

        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int selfId = mc.player.getId();
        boolean hasVisible = false;
        Iterator<Int2ObjectMap.Entry<AuraState>> it = STATES.int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            AuraState st = entry.getValue();
            if (!st.seen) {
                for (int i = 0; i < 4; i++) {
                    st.elTimer[i] = 0.0F;
                    st.supTimer[i] = 0.0F;
                    st.elAlpha[i] = fadeOutOnly(st.elAlpha[i], kOut, dt);
                    st.supAlpha[i] = fadeOutOnly(st.supAlpha[i], kOut, dt);
                }
            }
            if (!hasAnyActive(st)) {
                it.remove();
            } else if (!firstPerson || entry.getIntKey() != selfId) {
                hasVisible = true;
            }
        }

        return hasVisible;
    }

    private static float stepPermanentAlpha(float cur, boolean on, float kIn, float kOut, float dt) {
        if (on) {
            return Math.min(1.0F, cur + (1.0F - cur) * kIn);
        }
        return fadeOutOnly(cur, kOut, dt);
    }

    private static float stepTimedAlpha(float cur, boolean hasEffect, float timer, float kIn, float kOut, float dt) {
        if (!hasEffect || timer <= 0.0F) {
            return fadeOutOnly(cur, kOut, dt);
        }
        if (timer > FADE_OUT_WINDOW_SEC) {
            // 淡入 & 稳定展示阶段（若从淡出中途被再次刷新，直接从当前透明度平滑拉回 1.0）
            return Math.min(1.0F, cur + (1.0F - cur) * kIn);
        }
        // 最后 0.45s 平滑收尾淡出至 0
        float ratio = timer / FADE_OUT_WINDOW_SEC;
        float target = ratio * ratio * (3.0F - 2.0F * ratio);
        float next = cur > target ? Math.max(target, cur - dt * 2.6F) : Math.min(target, cur + (target - cur) * kIn);
        return next <= 0.012F ? 0.0F : next;
    }

    private static float fadeOutOnly(float cur, float kOut, float dt) {
        if (cur <= 0.012F) return 0.0F;
        float next = cur - cur * kOut - dt * 0.42F;
        return next <= 0.012F ? 0.0F : next;
    }

    private static boolean hasAnyActive(AuraState st) {
        for (int i = 0; i < 4; i++) {
            if (st.elAlpha[i] > 0.012F || st.supAlpha[i] > 0.012F) return true;
        }
        return false;
    }

    static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt, Frustum frustum) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || STATES.isEmpty()) return;
        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int selfId = mc.player.getId();

        var style = LenSoulsClient.AURA_STYLE.get();
        boolean wisp = style == LenSoulsClient.AuraStyle.WISP && ElementVfxShaders.wispShader != null;
        BufferBuilder auraBuf = wisp ? ElementVfxShaders.beginWisp() : ElementVfxShaders.beginAura(time, 0.0F, 1.0F);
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

            int visibleSupCount = 0;
            int visibleElCount = 0;
            for (int i = 0; i < 4; i++) {
                if (st.supAlpha[i] > 0.015F) {
                    anySuppress = true;
                    if (st.supAlpha[i] >= MOTE_VISIBLE_THRESHOLD) visibleSupCount++;
                }
                if (st.elAlpha[i] > 0.015F) visibleElCount++;
            }

            if (visibleSupCount > 0) {
                st.suppressMoteTimer -= dt;
                if (st.suppressMoteTimer <= 0.0F) {
                    st.suppressMoteTimer = 0.44F + RNG.nextFloat() * 0.28F;
                    int pickedSup = pickVisibleSlot(st.supAlpha);
                    if (pickedSup >= 0) {
                        ElementGpuParticles.spawnSuppressAmbient(le, elementRgb(FOUR_ELEMENTS[pickedSup]), scale);
                    }
                }
            }

            if (style == LenSoulsClient.AuraStyle.OFF) continue;
            if (wisp) {
                st.wispTiming.advance(time, entityId, st.elAlpha);
                // 裁剪只跳过提交。用插值后的中心，给离体碎焰及移动拖尾留出余量。
                double margin = Math.max(scale, le.getBbWidth()) * 1.25 + 0.95;
                if (frustum != null && !frustum.isVisible(new AABB(sample.x - margin, sample.y - margin,
                        sample.z - margin, sample.x + margin, sample.y + le.getBbHeight() + margin,
                        sample.z + margin))) continue;
                ElementWisp.draw(auraBuf, pose, sample.subtract(camera), st.drift, le.getBbWidth(),
                        le.getBbHeight(), scale, entityId, st.elAlpha, time, st.wispTiming);
                continue;
            }

            int idx = 0;
            for (int elId = 0; elId < 4; elId++) {
                float a = st.elAlpha[elId];
                if (a <= 0.015F) continue;
                int rgb = elementRgb(FOUR_ELEMENTS[elId]);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                int strands = switch (elId) {
                    case 0 -> visibleElCount == 1 ? 3 : 2;
                    case 2 -> 2;
                    default -> visibleElCount == 1 ? 3 : 2;
                };
                float layerOffset = visibleElCount <= 1 ? 0.0F : (idx - (visibleElCount - 1) * 0.5F) * 0.09F;
                for (int k = 0; k < strands; k++) {
                    int slot = idx * 3 + k;
                    wroteAura |= drawElementalAuraStrand(
                            auraBuf, pose, camera, le, st.drift, scale, slot, layerOffset, time, a, r, g, b, elId);
                }
                idx++;
            }

            // 魂炎 GPU 微粒：仅在透明度超过可见阈值时发射，淡出后自动停止刷微粒
            st.moteTimer -= dt;
            if (st.moteTimer <= 0.0F) {
                int pickedEl = pickVisibleSlot(st.elAlpha);
                if (pickedEl >= 0) {
                    st.moteTimer = 0.26F + RNG.nextFloat() * 0.18F;
                    ElementGpuParticles.spawnAuraMotes(le, pickedEl, scale, false);
                }
            }
        }

        if (wisp) {
            ElementVfxShaders.flushWisp(auraBuf);
        } else if (wroteAura) {
            ElementVfxShaders.flushAura(auraBuf);
        } else {
            ElementVfxShaders.discard(auraBuf);
        }

        // Pass 2: 元素抑制 · 碎裂玄银刻度封锁环（element_sigil Mode 6，逐元素独立淡入淡出）
        if (!anySuppress) return;
        BufferBuilder supBuf = ElementVfxShaders.beginSigil(time, 0.0F, ElementVfxShaders.SIGIL_SUPPRESS_ONGOING, 1.0F);
        boolean wroteSup = false;

        for (var entry : STATES.int2ObjectEntrySet()) {
            int entityId = entry.getIntKey();
            AuraState st = entry.getValue();
            if (firstPerson && entityId == selfId) continue;
            Entity e = level.getEntity(entityId);
            if (!(e instanceof LivingEntity le) || !le.isAlive()) continue;

            Vec3 root = WorldFx.position(le);
            float span = (float) Math.sqrt(le.getBbWidth() * le.getBbWidth() + le.getBbHeight() * le.getBbHeight());
            float scale = Math.max(0.55F, Math.min(3.40F, span / HUMANOID_SPAN));
            float radius = Math.max(0.58F, le.getBbWidth() * 0.96F) + 0.16F * scale;

            int band = 0;
            for (int elId = 0; elId < 4; elId++) {
                float sa = st.supAlpha[elId];
                if (sa <= 0.015F) continue;

                int rgb = elementRgb(FOUR_ELEMENTS[elId]);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                int a = Math.round(230.0F * sa);
                if (a <= 2) continue;

                float yFrac = 0.40F + band * 0.14F;
                Vector3f center = new Vector3f(
                        (float) (root.x - camera.x),
                        (float) (root.y - camera.y) + le.getBbHeight() * Math.min(0.84F, yFrac),
                        (float) (root.z - camera.z));

                float tiltSign = (band % 2 == 0) ? 1.0F : -1.0F;
                float tiltX = tiltSign * (0.20F + 0.05F * (float) Math.sin(time * 0.9F + band * 1.7F));
                float tiltZ = -tiltSign * (0.14F + 0.05F * (float) Math.cos(time * 0.75F + band * 2.1F));
                Vector3f axisU = new Vector3f(1.0F, tiltX, 0.0F).normalize();
                Vector3f axisV = new Vector3f(0.0F, tiltZ, 1.0F);
                axisV.fma(-axisV.dot(axisU), axisU).normalize();

                // 淡入/淡出时轻微缩放收束，过渡更自然不硬切
                float scaleEnv = 0.92F + 0.08F * sa;
                float ringSize = radius * (1.0F + band * 0.07F) * scaleEnv;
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

    /** 按四元素物理特质定制贴身几何轮廓。 */
    private static boolean drawElementalAuraStrand(BufferBuilder buf, Matrix4f pose, Vec3 camera,
                                                   LivingEntity le, Vec3 drift, float scale, int slot,
                                                   float layerOffset, float time, float alpha,
                                                   int r, int g, int b, int elId) {
        double speed = switch (elId) {
            case 0 -> 0.92;
            case 1 -> 0.62;
            case 2 -> 0.34;
            default -> 0.84;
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
            case 0 -> {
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
            case 1 -> {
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
            case 2 -> {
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
            default -> {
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

    private static int pickVisibleSlot(float[] alphas) {
        int picked = -1;
        int seen = 0;
        for (int i = 0; i < alphas.length; i++) {
            if (alphas[i] < MOTE_VISIBLE_THRESHOLD) continue;
            seen++;
            if (RNG.nextInt(seen) == 0) picked = i;
        }
        return picked;
    }

    private static void applyLag(Vector3f pt, Vec3 drift, float q, float env) {
        float lag = q * q * (0.64F + 0.32F * env);
        pt.sub((float) drift.x * lag, (float) drift.y * lag, (float) drift.z * lag);
    }

    private static float clampY(float y, float h) {
        return Math.max(0.08F, Math.min(h * 1.12F, y));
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
