package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.SoulDotEffect;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 3A 镜魂 DoT 武器挥砍刀光渲染器（事件驱动 + Better Combat 1:1 招式适配 + 零挖掘/切物品误触）。
 * <p>
 * <ul>
 *   <li><b>Better Combat 武器</b>：由 {@code BetterCombatSlashMixin} 在 {@code SlashParticleUtil.spawnParticles}
 *       挥出帧精准触发，按每招真实旋转矩阵（yaw/pitch/roll/localYaw/副手镜像）、武器射程与招式类型
 *       （{@code slash45/90/180/270/360} 挥斩与旋风斩、{@code stab} 贯刺尖刃）生成 3A 元素刀光，
 *       并替换掉 BC 原版素白刀光；</li>
 *   <li><b>非 Better Combat 武器</b>：由 {@code MinecraftSwingMixin.startAttack} 在真实左键攻击
 *       （非挖掘态、非点击方块、非切物品、非右键交互）时触发；彻底移除旧版 {@code attackAnim} 轮询。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class SoulBladeTrailRenderer {

    private static final long VANILLA_MIN_INTERVAL_NS = 170_000_000L; // 0.17s 防连点刷屏

    private static final class Trail {
        final int ownerId;
        final Vector3f origin;
        final Vector3f forward;
        final Vector3f sweepRight;
        final Vector3f planeNormal;
        final int elementId;
        final int rgb;
        final float arcSpanRad;
        final float radius;
        final boolean stab;
        final boolean fullSpin;
        final float duration;
        float t;

        Trail(int ownerId, Vector3f origin, Vector3f forward, Vector3f sweepRight, Vector3f planeNormal,
              int elementId, int rgb, float arcSpanRad, float radius, boolean stab, boolean fullSpin, float duration) {
            this.ownerId = ownerId;
            this.origin = origin;
            this.forward = forward;
            this.sweepRight = sweepRight;
            this.planeNormal = planeNormal;
            this.elementId = elementId;
            this.rgb = rgb;
            this.arcSpanRad = arcSpanRad;
            this.radius = radius;
            this.stab = stab;
            this.fullSpin = fullSpin;
            this.duration = duration;
        }
    }

    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final Int2IntOpenHashMap SWING_PARITY = new Int2IntOpenHashMap();
    private static final Int2LongOpenHashMap LAST_VANILLA_NS = new Int2LongOpenHashMap();

    private SoulBladeTrailRenderer() {
    }

    public static void clear() {
        TRAILS.clear();
        SWING_PARITY.clear();
        LAST_VANILLA_NS.clear();
    }

    public static boolean wantsRender() {
        return !TRAILS.isEmpty();
    }

    public static boolean hasActiveSoulDot(Player player) {
        if (player == null || !player.isAlive()) return false;
        for (MobEffectInstance inst : player.getActiveEffects()) {
            if (inst.getEffect().value() instanceof SoulDotEffect dot) {
                ElementDamage el = dot.getElement();
                if (el != null && el != ElementDamage.PROJECTILE) return true;
            }
        }
        return false;
    }

    public static int nextSwingParity(int playerId) {
        int parity = SWING_PARITY.getOrDefault(playerId, 0);
        SWING_PARITY.put(playerId, parity + 1);
        return parity;
    }

    /**
     * Better Combat 招式精准刀光入口（由 {@code BetterCombatSlashMixin} 调用）。
     * 使用与 Better Combat {@code SlashParticle} 完全一致的 4 阶欧拉旋转矩阵，1:1 对齐所有招式。
     */
    public static boolean spawnBetterCombatPlacement(
            Player player,
            boolean mirror,
            float weaponRange,
            String particleType,
            float xAdd,
            float yAdd,
            float zAdd,
            float localYawDeg,
            float pitchAddDeg,
            float rollSetDeg,
            int colorIndex) {
        List<ElementDamage> els = activeSoulDotElements(player);
        if (els.isEmpty()) return false;

        ElementDamage picked = els.get(Math.floorMod(colorIndex, els.size()));
        int elId = clampElId(ElementAuraRenderer.elementId(picked));
        int rgb = ElementAuraRenderer.elementRgb(picked);

        float mirrorRollAdd = mirror ? 180.0F : 0.0F;
        float mirrorSign = mirror ? -1.0F : 1.0F;
        float effectiveRange = Math.max(1.25F, weaponRange - 0.25F);

        float yawDeg = player.getYRot();
        float pitchDeg = player.getXRot() + pitchAddDeg;
        float effLocalYaw = localYawDeg * mirrorSign;
        float effRoll = (rollSetDeg + mirrorRollAdd) * mirrorSign;

        // 与 Better Combat SlashParticle 字节码完全一致的旋转矩阵
        Matrix4f rot = new Matrix4f()
                .rotate((float) Math.toRadians(-yawDeg), 0F, 1F, 0F)
                .rotate((float) Math.toRadians(pitchDeg), 1F, 0F, 0F)
                .rotate((float) Math.toRadians(effRoll), 0F, 0F, 1F)
                .rotate((float) Math.toRadians(-effLocalYaw), 0F, 1F, 0F);

        // 在 BC 局部坐标系下：+Z 为正前方，-X 为右挥起点，+X 为左挥终点，+Y 为斩击平面法向
        Vector3f sweepRight = rot.transformDirection(new Vector3f(-1F, 0F, 0F)).normalize();
        Vector3f forward = rot.transformDirection(new Vector3f(0F, 0F, 1F)).normalize();
        Vector3f planeNormal = rot.transformDirection(new Vector3f(0F, 1F, 0F)).normalize();

        Vec3 root = WorldFx.position(player);
        Vec3 flatRight = Vec3.directionFromRotation(0.0F, yawDeg + 90.0F).normalize();
        Vec3 lookDir = Vec3.directionFromRotation(player.getXRot(), yawDeg).normalize();

        Vector3f origin = new Vector3f(
                (float) (root.x + lookDir.x * zAdd + flatRight.x * (xAdd * mirrorSign)),
                (float) (root.y + player.getEyeHeight() - 0.25 + yAdd + lookDir.y * zAdd),
                (float) (root.z + lookDir.z * zAdd + flatRight.z * (xAdd * mirrorSign)));

        String normType = particleType.toLowerCase(java.util.Locale.ROOT);
        boolean isStab = normType.contains("stab");
        if (isStab) {
            float stabLen = clamp(effectiveRange * 0.84F, 1.50F, 3.55F);
            // 突刺略微前推避免穿插第一人称近裁面
            origin.fma(0.26F, forward);
            TRAILS.add(new Trail(player.getId(), origin, forward, sweepRight, planeNormal,
                    elId, rgb, 0.0F, stabLen, true, false, 0.23F));
            Vec3 sparkStart = new Vec3(origin.x, origin.y, origin.z);
            ElementGpuParticles.spawnBladeStabSparks(sparkStart, forward, sweepRight, elId, stabLen / 2.2F);
            return true;
        }

        float arcSpan;
        boolean fullSpin = false;
        float duration = 0.26F;
        if (normType.contains("360")) {
            arcSpan = 6.08F; // ~348° 旋风斩
            fullSpin = true;
            duration = 0.34F;
        } else if (normType.contains("270")) {
            arcSpan = 4.65F;
            duration = 0.31F;
        } else if (normType.contains("180")) {
            arcSpan = 3.05F;
            duration = 0.28F;
        } else if (normType.contains("45")) {
            arcSpan = 1.42F;
            duration = 0.22F;
        } else {
            arcSpan = 2.08F; // slash90 默认单手斩
            duration = 0.25F;
        }

        float radius = clamp(effectiveRange * 0.62F, 1.18F, 2.95F);
        TRAILS.add(new Trail(player.getId(), origin, forward, sweepRight, planeNormal,
                elId, rgb, arcSpan, radius, false, fullSpin, duration));

        // 切向星火：从挥斩起手侧向收尾侧沿弧甩出
        Vector3f swingDir = new Vector3f(sweepRight).negate();
        Vec3 sparkPos = new Vec3(
                origin.x + forward.x * (radius * 0.78F),
                origin.y + forward.y * (radius * 0.78F),
                origin.z + forward.z * (radius * 0.78F));
        ElementGpuParticles.spawnBladeSwingSparks(sparkPos, swingDir, forward, elId, clamp(radius / 1.65F, 0.75F, 1.75F));
        return true;
    }

    /**
     * 非 Better Combat 武器（空手 / 普通工具 / 未配 BC 属性武器）的真实左键攻击入口。
     * 由 {@code MinecraftSwingMixin.startAttack} 在排除挖掘、点击方块、切物品和 BC 武器后调用。
     */
    public static void onVanillaAttack(Player player) {
        if (player == null || !player.isAlive()) return;
        List<ElementDamage> els = activeSoulDotElements(player);
        if (els.isEmpty()) return;

        long now = System.nanoTime();
        long prev = LAST_VANILLA_NS.getOrDefault(player.getId(), 0L);
        if (now - prev < VANILLA_MIN_INTERVAL_NS) return;
        // 避免极低冷却下无意义狂点刷屏（刚换栏位/刚挥完的 0.0~0.25 蓄力期不刷）
        if (player.getAttackStrengthScale(0.5F) < 0.28F) return;
        LAST_VANILLA_NS.put(player.getId(), now);

        int parity = nextSwingParity(player.getId());
        ElementDamage picked = els.get(parity % els.size());
        int elId = clampElId(ElementAuraRenderer.elementId(picked));
        int rgb = ElementAuraRenderer.elementRgb(picked);

        boolean even = (parity % 2 == 0);
        float yawDeg = player.getYRot();
        float pitchDeg = player.getXRot();
        float rollDeg = even ? 18.0F : 162.0F; // 左右斜掠交替

        Matrix4f rot = new Matrix4f()
                .rotate((float) Math.toRadians(-yawDeg), 0F, 1F, 0F)
                .rotate((float) Math.toRadians(pitchDeg), 1F, 0F, 0F)
                .rotate((float) Math.toRadians(rollDeg), 0F, 0F, 1F);

        Vector3f sweepRight = rot.transformDirection(new Vector3f(-1F, 0F, 0F)).normalize();
        Vector3f forward = rot.transformDirection(new Vector3f(0F, 0F, 1F)).normalize();
        Vector3f planeNormal = rot.transformDirection(new Vector3f(0F, 1F, 0F)).normalize();

        Vec3 root = WorldFx.position(player);
        Vector3f origin = new Vector3f(
                (float) root.x,
                (float) (root.y + player.getEyeHeight() - 0.22),
                (float) root.z);

        float radius = 1.62F;
        TRAILS.add(new Trail(player.getId(), origin, forward, sweepRight, planeNormal,
                elId, rgb, 2.15F, radius, false, false, 0.25F));

        Vector3f swingDir = new Vector3f(sweepRight).negate();
        Vec3 sparkPos = new Vec3(
                origin.x + forward.x * 1.25F,
                origin.y + forward.y * 1.25F,
                origin.z + forward.z * 1.25F);
        ElementGpuParticles.spawnBladeSwingSparks(sparkPos, swingDir, forward, elId, 1.0F);
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        if (mc.level == null || TRAILS.isEmpty()) return;

        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int selfId = mc.player != null ? mc.player.getId() : -1;

        Iterator<Trail> it = TRAILS.iterator();
        while (it.hasNext()) {
            Trail tr = it.next();
            tr.t += dt;
            if (tr.t >= tr.duration) {
                it.remove();
                continue;
            }
            float u = Math.min(1.0F, tr.t / tr.duration);
            float ease = 1.0F - (1.0F - u) * (1.0F - u) * (1.0F - u);
            float env = smoothstep(0.0F, 0.08F, u) * (1.0F - smoothstep(0.50F, 1.0F, u));
            if (env < 0.02F) continue;

            boolean isSelfFp = firstPerson && tr.ownerId == selfId;
            int r = (tr.rgb >> 16) & 0xFF;
            int g = (tr.rgb >> 8) & 0xFF;
            int b = tr.rgb & 0xFF;
            int slashMode = ElementVfxShaders.SLASH_FIRE + tr.elementId;
            int alpha = Math.round(248.0F * env);

            BufferBuilder buf = ElementVfxShaders.beginAura(time, u, env);
            if (tr.stab) {
                emitStabLance(buf, pose, camera, tr, u, ease, isSelfFp, r, g, b, alpha, slashMode);
            } else {
                emitArcSlash(buf, pose, camera, tr, u, ease, isSelfFp, r, g, b, alpha, slashMode);
            }
            ElementVfxShaders.flushAura(buf);
        }
    }

    /** 挥斩 / 竖劈 / 斜挑 / 360° 旋风斩新月刀光。 */
    private static void emitArcSlash(BufferBuilder buf, Matrix4f pose, Vec3 camera,
                                     Trail tr, float u, float ease, boolean isSelfFp,
                                     int r, int g, int b, int alpha, int slashMode) {
        float head = Math.min(1.0F, ease * 1.48F);
        float tail = Math.max(0.0F, (u - 0.15F) * 1.18F);
        if (head <= tail + 0.03F) return;

        float radOut = tr.radius * (0.94F + 0.14F * ease);
        float scaleFactor = clamp(tr.radius / 1.65F, 0.78F, 1.65F);
        float maxBladeW = (isSelfFp ? 0.34F : 0.44F) * scaleFactor * (1.0F - u * 0.24F);
        float fwdPush = (isSelfFp && !tr.fullSpin) ? 0.18F : 0.0F;
        float forwardSquash = tr.fullSpin ? 1.0F : 0.90F;

        int segs = tr.fullSpin ? 32 : (tr.arcSpanRad > 2.8F ? 22 : 18);
        Vector3f[] innerPts = new Vector3f[segs];
        Vector3f[] outerPts = new Vector3f[segs];

        for (int i = 0; i < segs; i++) {
            float q = (float) i / (segs - 1);
            float spanU = tail + (head - tail) * q;
            // 从 +arcSpan/2 (+sweepRight 起手侧) 扫向 -arcSpan/2 (-sweepRight 收尾侧)
            float ang = (0.5F - spanU) * tr.arcSpanRad;
            float sinA = (float) Math.sin(ang);
            float cosA = (float) Math.cos(ang);

            float profile = (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * q)), 0.62) * (0.35F + 0.65F * q);
            float radIn = Math.max(0.22F, radOut - maxBladeW * profile);
            float camber = (float) Math.sin(Math.PI * q) * 0.045F * scaleFactor;

            Vector3f outLocal = new Vector3f(tr.sweepRight).mul(sinA * radOut)
                    .fma(cosA * radOut * forwardSquash + fwdPush, tr.forward)
                    .fma(camber, tr.planeNormal);
            Vector3f inLocal = new Vector3f(tr.sweepRight).mul(sinA * radIn)
                    .fma(cosA * radIn * forwardSquash + fwdPush, tr.forward)
                    .fma(-camber * 0.5F, tr.planeNormal);

            outerPts[i] = new Vector3f(
                    tr.origin.x + outLocal.x - (float) camera.x,
                    tr.origin.y + outLocal.y - (float) camera.y,
                    tr.origin.z + outLocal.z - (float) camera.z);
            innerPts[i] = new Vector3f(
                    tr.origin.x + inLocal.x - (float) camera.x,
                    tr.origin.y + inLocal.y - (float) camera.y,
                    tr.origin.z + inLocal.z - (float) camera.z);
        }

        ElementVfxShaders.emitSlashBand(buf, pose, innerPts, outerPts, r, g, b, alpha, slashMode);
    }

    /** 突刺（长枪 / 刺剑 / 匕首 / 拳套）：双正交十字贯穿尖枪刃带，任意视角立体锋利。 */
    private static void emitStabLance(BufferBuilder buf, Matrix4f pose, Vec3 camera,
                                      Trail tr, float u, float ease, boolean isSelfFp,
                                      int r, int g, int b, int alpha, int slashMode) {
        float head = Math.min(1.0F, ease * 1.65F);
        float tail = Math.max(0.0F, (u - 0.14F) * 1.16F);
        if (head <= tail + 0.04F) return;

        float basePush = isSelfFp ? 0.24F : 0.08F;
        float maxHalfW = (isSelfFp ? 0.18F : 0.24F) * clamp(tr.radius / 2.2F, 0.78F, 1.45F) * (1.0F - u * 0.30F);
        int segs = 14;

        // 两片正交贯穿刃面：水平面 (sweepRight) + 竖直面 (planeNormal)，各分左右双半片让中轴始终是炽亮锋刃
        Vector3f[] finAxes = {tr.sweepRight, tr.planeNormal};
        for (Vector3f fin : finAxes) {
            for (int side = -1; side <= 1; side += 2) {
                Vector3f[] innerPts = new Vector3f[segs];
                Vector3f[] outerPts = new Vector3f[segs];
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float spanU = tail + (head - tail) * q;
                    float dist = basePush + spanU * tr.radius;
                    // 尖枪轮廓：前段极尖、中前段鼓起、尾端收束
                    float lanceProfile = (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * q)), 0.72) * (0.28F + 0.72F * q);
                    float w = maxHalfW * lanceProfile;

                    float cx = tr.origin.x + tr.forward.x * dist - (float) camera.x;
                    float cy = tr.origin.y + tr.forward.y * dist - (float) camera.y;
                    float cz = tr.origin.z + tr.forward.z * dist - (float) camera.z;

                    // outerPts 在中轴线（v=1 炽白锋芒核心），innerPts 向两侧张开（v=0 撕裂气浪尾羽）
                    outerPts[i] = new Vector3f(cx, cy, cz);
                    innerPts[i] = new Vector3f(
                            cx + fin.x * (w * side),
                            cy + fin.y * (w * side),
                            cz + fin.z * (w * side));
                }
                ElementVfxShaders.emitSlashBand(buf, pose, innerPts, outerPts, r, g, b, alpha, slashMode);
            }
        }
    }

    private static List<ElementDamage> activeSoulDotElements(Player player) {
        List<ElementDamage> list = new ArrayList<>(4);
        for (MobEffectInstance inst : player.getActiveEffects()) {
            if (inst.getEffect().value() instanceof SoulDotEffect dot) {
                ElementDamage el = dot.getElement();
                if (el != null && el != ElementDamage.PROJECTILE && !list.contains(el)) {
                    list.add(el);
                }
            }
        }
        return list;
    }

    private static int clampElId(int elId) {
        return (elId < 0 || elId > 3) ? 0 : elId;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
