package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.effect.SoulDotEffect;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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
 * 3A 镜魂 DoT 武器挥砍新月刀光渲染器（element_aura 专属四元素斩痕 + 切向 GPU 星火）。
 * <p>
 * 监听 {@code player.attackAnim} 上升沿兼容原版与 Better Combat 挥击；
 * 多元素激活时逐刀轮换对应元素材质（火月牙炽焰 / 水焦散刃 / 土曜岩劈斩 / 末影虚空撕裂），
 * 外刃锋利炽亮、内侧随噪声撕裂消散，彻底告别旧版塑料霓虹灯带与 Photon 圆点。
 */
@OnlyIn(Dist.CLIENT)
public final class SoulBladeTrailRenderer {

    private static final class Trail {
        final int ownerId;
        final Vector3f origin;
        final Vector3f forward;
        final Vector3f right;
        final Vector3f up;
        final int elementId;
        final int rgb;
        final float tilt;
        final float sweepSign;
        final float radius;
        float t;
        final float duration = 0.27F;

        Trail(int ownerId, Vector3f origin, Vector3f forward, Vector3f right, Vector3f up,
              int elementId, int rgb, float tilt, float sweepSign, float radius) {
            this.ownerId = ownerId;
            this.origin = origin;
            this.forward = forward;
            this.right = right;
            this.up = up;
            this.elementId = elementId;
            this.rgb = rgb;
            this.tilt = tilt;
            this.sweepSign = sweepSign;
            this.radius = radius;
        }
    }

    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final Int2FloatOpenHashMap PREV_SWING = new Int2FloatOpenHashMap();
    private static final Int2IntOpenHashMap SWING_PARITY = new Int2IntOpenHashMap();

    private SoulBladeTrailRenderer() {
    }

    public static void clear() {
        TRAILS.clear();
        PREV_SWING.clear();
        SWING_PARITY.clear();
    }

    public static boolean wantsRender() {
        return true;
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        ClientLevel level = mc.level;
        if (level == null) return;

        // 扫描所有玩家的挥击上升沿
        for (Player player : level.players()) {
            List<ElementDamage> els = activeSoulDotElements(player);
            if (els.isEmpty()) {
                PREV_SWING.remove(player.getId());
                continue;
            }
            float anim = player.attackAnim;
            float prev = PREV_SWING.getOrDefault(player.getId(), 0.0F);
            PREV_SWING.put(player.getId(), anim);

            if (anim > 0.02F && (prev <= 0.01F || anim < prev - 0.35F)) {
                int parity = SWING_PARITY.getOrDefault(player.getId(), 0);
                SWING_PARITY.put(player.getId(), parity + 1);
                spawnSlash(player, els, parity);
            }
        }

        if (TRAILS.isEmpty()) return;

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

            // 头部极速扫满、尾部稍后跟进，形成凌厉的挥斩刀弧
            float head = Math.min(1.0F, ease * 1.45F);
            float tail = Math.max(0.0F, (u - 0.16F) * 1.18F);
            if (head <= tail + 0.03F) continue;

            boolean isSelfFp = firstPerson && tr.ownerId == selfId;
            float cosT = (float) Math.cos(tr.tilt);
            float sinT = (float) Math.sin(tr.tilt);
            Vector3f arcRight = new Vector3f(tr.right).mul(cosT).fma(sinT, tr.up);
            Vector3f arcNormal = new Vector3f(tr.right).mul(-sinT).fma(cosT, tr.up);

            float radOut = tr.radius * (0.94F + 0.14F * ease);
            float maxBladeW = (isSelfFp ? 0.36F : 0.44F) * (1.0F - u * 0.24F);
            float fwdPush = isSelfFp ? 0.18F : 0.0F;

            int segs = 18;
            Vector3f[] innerPts = new Vector3f[segs];
            Vector3f[] outerPts = new Vector3f[segs];

            for (int i = 0; i < segs; i++) {
                float q = (float) i / (segs - 1);
                float spanU = tail + (head - tail) * q;
                float ang = (spanU - 0.5F) * 2.38F * tr.sweepSign;
                float sinA = (float) Math.sin(ang);
                float cosA = (float) Math.cos(ang);

                // 新月轮廓：尾端针尖收束、中前腹宽大饱满、最前端利刃收尖
                float profile = (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * q)), 0.62) * (0.35F + 0.65F * q);
                float radIn = Math.max(0.24F, radOut - maxBladeW * profile);
                // 极轻微纵深弯弧，增强 3D 立体挥刀透视
                float camber = (float) Math.sin(Math.PI * q) * 0.05F;

                Vector3f outLocal = new Vector3f(arcRight).mul(sinA * radOut)
                        .fma(cosA * radOut * 0.88F + fwdPush, tr.forward)
                        .fma(camber, arcNormal);
                Vector3f inLocal = new Vector3f(arcRight).mul(sinA * radIn)
                        .fma(cosA * radIn * 0.88F + fwdPush, tr.forward)
                        .fma(-camber * 0.5F, arcNormal);

                outerPts[i] = new Vector3f(
                        tr.origin.x + outLocal.x - (float) camera.x,
                        tr.origin.y + outLocal.y - (float) camera.y,
                        tr.origin.z + outLocal.z - (float) camera.z);
                innerPts[i] = new Vector3f(
                        tr.origin.x + inLocal.x - (float) camera.x,
                        tr.origin.y + inLocal.y - (float) camera.y,
                        tr.origin.z + inLocal.z - (float) camera.z);
            }

            int r = (tr.rgb >> 16) & 0xFF;
            int g = (tr.rgb >> 8) & 0xFF;
            int b = tr.rgb & 0xFF;
            int slashMode = ElementVfxShaders.SLASH_FIRE + tr.elementId;

            BufferBuilder buf = ElementVfxShaders.beginAura(time, u, env);
            ElementVfxShaders.emitSlashBand(buf, pose, innerPts, outerPts, r, g, b, Math.round(248.0F * env), slashMode);
            ElementVfxShaders.flushAura(buf);
        }
    }

    private static void spawnSlash(Player player, List<ElementDamage> els, int parity) {
        Vec3 look = player.getLookAngle();
        Vec3 root = WorldFx.position(player);
        Vector3f fwd = new Vector3f((float) look.x, (float) look.y, (float) look.z).normalize();
        Vector3f right = new Vector3f(fwd).cross(new Vector3f(0F, 1F, 0F));
        if (right.lengthSquared() < 1.0E-5F) right.set(1F, 0F, 0F);
        else right.normalize();
        Vector3f up = new Vector3f(right).cross(fwd).normalize();

        Vector3f origin = new Vector3f(
                (float) root.x,
                (float) (root.y + player.getEyeHeight() * 0.80),
                (float) root.z);

        ElementDamage picked = els.get(parity % els.size());
        int elId = ElementAuraRenderer.elementId(picked);
        if (elId < 0 || elId > 3) elId = 0;
        int rgb = ElementAuraRenderer.elementRgb(picked);

        boolean even = (parity % 2 == 0);
        float tilt = even ? 0.36F : -0.42F;
        float sweepSign = even ? 1.0F : -1.0F;
        TRAILS.add(new Trail(player.getId(), origin, fwd, right, up, elId, rgb, tilt, sweepSign, 1.62F));

        float cosT = (float) Math.cos(tilt);
        float sinT = (float) Math.sin(tilt);
        Vector3f swingDir = new Vector3f(right).mul(cosT * sweepSign).fma(sinT * sweepSign, up);
        Vec3 sparkPos = root.add(0, player.getEyeHeight() * 0.80, 0).add(look.scale(1.22));
        ElementGpuParticles.spawnBladeSwingSparks(sparkPos, swingDir, fwd, elId, 1.0F);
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

    private static float smoothstep(float e0, float e1, float x) {
        float t = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
        return t * t * (3.0F - 2.0F * t);
    }
}
