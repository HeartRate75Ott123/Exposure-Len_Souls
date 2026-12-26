package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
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

import java.util.Random;

/**
 * 3A 元素 GPU 程序化微粒池（替代 Photon 2 默认白圆点辅助层）。
 * <p>
 * 零外部依赖、固定容量池零 GC、支持实体跟随与速度拉伸公告板、
 * 单批次合批渲染 5 种元素专属微粒形态（火星针 / 焦炭灰烬 / 水滴星芒 / 棱角碎岩 / 虚空暗裂片）。
 */
@OnlyIn(Dist.CLIENT)
public final class ElementGpuParticles {

    public static final int KIND_SPARK = 0;
    public static final int KIND_EMBER = 1;
    public static final int KIND_DROPLET = 2;
    public static final int KIND_SHARD = 3;
    public static final int KIND_VOID = 4;

    private static final int MAX_PARTICLES = 512;
    private static final Random RNG = new Random();

    private static final class Slot {
        boolean alive;
        float age;
        float life;
        double x, y, z;
        float vx, vy, vz;
        float drag;
        float gravity;
        float inwardPull;
        double anchorX, anchorY, anchorZ;
        float sizeStart, sizePeak, sizeEnd;
        float stretch; // >0: velocity-stretched billboard, <=0: rotating quad
        float rot, rotSpeed;
        int kind;
        int r0, g0, b0;
        int r1, g1, b1;
        float peakAlpha;
        int followId = -1;
        float followWeight;
        double lastEx, lastEy, lastEz;
        boolean hideFirstPersonSelf;
    }

    private static final Slot[] POOL = new Slot[MAX_PARTICLES];
    private static int cursor;
    private static int activeCount;

    static {
        for (int i = 0; i < MAX_PARTICLES; i++) {
            POOL[i] = new Slot();
        }
    }

    private ElementGpuParticles() {
    }

    public static void clear() {
        for (Slot s : POOL) {
            s.alive = false;
        }
        activeCount = 0;
        cursor = 0;
    }

    public static boolean wantsRender() {
        return activeCount > 0;
    }

    // =====================================================================
    //  发射器：常驻活性魂炎 / DoT / 命中爆发 / 元素抑制
    // =====================================================================

    /** 身上常驻活性魂炎微粒（跟随实体移动，不脱节）。 */
    public static void spawnAuraMotes(LivingEntity le, int elId, float scale, boolean aggressiveDot) {
        if (le == null) return;
        float s = clamp(scale, 0.55F, 3.2F);
        float w = Math.max(0.38F, le.getBbWidth() * 0.65F);
        float h = le.getBbHeight();
        Vec3 base = WorldFx.position(le);
        int count = aggressiveDot ? 3 : 2;
        boolean hideSelf = !aggressiveDot;

        for (int i = 0; i < count; i++) {
            float ang = RNG.nextFloat() * 6.283185F;
            float rad = w * (0.68F + RNG.nextFloat() * 0.55F);
            double px = base.x + Math.cos(ang) * rad;
            double py = base.y + h * (0.14F + RNG.nextFloat() * 0.72F);
            double pz = base.z + Math.sin(ang) * rad;
            float tx = -(float) Math.sin(ang);
            float tz = (float) Math.cos(ang);

            switch (elId) {
                case 0 -> { // FIRE: 锐利上升拉丝火星 + 焦炭余烬
                    boolean isSpark = (i % 2 == 0);
                    Slot sl = alloc(le, 0.72F, hideSelf);
                    setPos(sl, px, py, pz);
                    sl.life = isSpark ? (0.42F + RNG.nextFloat() * 0.28F) : (0.62F + RNG.nextFloat() * 0.35F);
                    sl.vx = tx * (0.45F + RNG.nextFloat() * 0.55F) + (RNG.nextFloat() - 0.5F) * 0.45F;
                    sl.vy = (isSpark ? 1.45F : 0.85F) * s + RNG.nextFloat() * 0.75F;
                    sl.vz = tz * (0.45F + RNG.nextFloat() * 0.55F) + (RNG.nextFloat() - 0.5F) * 0.45F;
                    sl.drag = isSpark ? 2.4F : 1.6F;
                    sl.gravity = isSpark ? -1.4F : -0.65F;
                    sl.kind = isSpark ? KIND_SPARK : KIND_EMBER;
                    sl.stretch = isSpark ? 2.8F : 0.0F;
                    sl.sizeStart = (isSpark ? 0.022F : 0.030F) * s;
                    sl.sizePeak = (isSpark ? 0.044F : 0.056F) * s;
                    sl.sizeEnd = 0.005F;
                    setColor(sl, isSpark ? 0xFFF2B0 : 0xFF6418, isSpark ? 0xFF420C : 0x4A120A);
                    sl.peakAlpha = aggressiveDot ? 0.94F : 0.86F;
                }
                case 1 -> { // WATER: 晶莹水滴/寒霜微光（轻旋缓落）
                    Slot sl = alloc(le, 0.75F, hideSelf);
                    setPos(sl, px, py, pz);
                    sl.life = 0.52F + RNG.nextFloat() * 0.34F;
                    sl.vx = tx * (0.65F + RNG.nextFloat() * 0.45F);
                    sl.vy = (RNG.nextFloat() - 0.35F) * 0.55F;
                    sl.vz = tz * (0.65F + RNG.nextFloat() * 0.45F);
                    sl.drag = 2.0F;
                    sl.gravity = 1.25F;
                    sl.kind = KIND_DROPLET;
                    sl.stretch = 1.45F;
                    sl.sizeStart = 0.020F * s;
                    sl.sizePeak = 0.050F * s;
                    sl.sizeEnd = 0.006F;
                    setColor(sl, 0xD8FAFF, 0x1694E8);
                    sl.peakAlpha = aggressiveDot ? 0.90F : 0.82F;
                }
                case 2 -> { // EARTH: 悬浮再沉降的棱角砂金碎岩
                    Slot sl = alloc(le, 0.78F, hideSelf);
                    setPos(sl, px, base.y + h * (0.10F + RNG.nextFloat() * 0.55F), pz);
                    sl.life = 0.65F + RNG.nextFloat() * 0.38F;
                    sl.vx = tx * 0.32F + (RNG.nextFloat() - 0.5F) * 0.30F;
                    sl.vy = 0.65F + RNG.nextFloat() * 0.45F;
                    sl.vz = tz * 0.32F + (RNG.nextFloat() - 0.5F) * 0.30F;
                    sl.drag = 1.8F;
                    sl.gravity = 2.4F;
                    sl.kind = KIND_SHARD;
                    sl.stretch = 0.0F;
                    sl.sizeStart = 0.026F * s;
                    sl.sizePeak = 0.058F * s;
                    sl.sizeEnd = 0.010F;
                    setColor(sl, 0xFFE07A, 0x8F5E1E);
                    sl.peakAlpha = aggressiveDot ? 0.94F : 0.88F;
                }
                default -> { // ENDER: 向内微吸又闪烁消隐的纯黑电紫虚空裂片
                    Slot sl = alloc(le, 0.82F, hideSelf);
                    setPos(sl, px, py, pz);
                    sl.life = 0.42F + RNG.nextFloat() * 0.28F;
                    sl.vx = (RNG.nextFloat() - 0.5F) * 0.65F;
                    sl.vy = (RNG.nextFloat() - 0.45F) * 0.60F;
                    sl.vz = (RNG.nextFloat() - 0.5F) * 0.65F;
                    sl.drag = 2.2F;
                    sl.gravity = -0.15F;
                    sl.inwardPull = 2.6F;
                    sl.anchorX = base.x;
                    sl.anchorY = base.y + h * 0.52;
                    sl.anchorZ = base.z;
                    sl.kind = KIND_VOID;
                    sl.stretch = 0.0F;
                    sl.sizeStart = 0.022F * s;
                    sl.sizePeak = 0.062F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xD896FF, 0x6A18C4);
                    sl.peakAlpha = aggressiveDot ? 0.94F : 0.88F;
                }
            }
        }
    }

    /** 活性对上时的命中切向飞溅（贴合斩击方向，彻底告别球形默认圆点）。 */
    public static void spawnHitSplash(Vec3 hitPos, Vector3f slashDir, Vector3f slashPerp,
                                      int elId, float scale) {
        if (hitPos == null) return;
        float s = clamp(scale, 0.55F, 3.0F);
        Vector3f dir = (slashDir != null && slashDir.lengthSquared() > 1.0E-5F)
                ? new Vector3f(slashDir).normalize() : new Vector3f(1F, 0F, 0F);
        Vector3f perp = (slashPerp != null && slashPerp.lengthSquared() > 1.0E-5F)
                ? new Vector3f(slashPerp).normalize() : new Vector3f(0F, 1F, 0F);
        Vector3f depth = new Vector3f(dir).cross(perp);
        if (depth.lengthSquared() < 1.0E-5F) depth.set(0F, 0F, 1F);
        else depth.normalize();

        if (elId == 4) { // 弱点透镜：锐利光学青白星火
            for (int i = 0; i < 8; i++) {
                Slot sl = alloc(null, 0.0F, false);
                setPos(sl, hitPos.x, hitPos.y, hitPos.z);
                float a = (float) (Math.PI * 2.0 * i / 8.0 + (RNG.nextFloat() - 0.5F) * 0.35F);
                float spd = (2.6F + RNG.nextFloat() * 2.4F) * s;
                sl.vx = (dir.x * (float) Math.cos(a) + perp.x * (float) Math.sin(a)) * spd;
                sl.vy = (dir.y * (float) Math.cos(a) + perp.y * (float) Math.sin(a)) * spd;
                sl.vz = (dir.z * (float) Math.cos(a) + perp.z * (float) Math.sin(a)) * spd;
                sl.life = 0.24F + RNG.nextFloat() * 0.14F;
                sl.drag = 6.2F;
                sl.gravity = 0.0F;
                sl.kind = KIND_SPARK;
                sl.stretch = 3.2F;
                sl.sizeStart = 0.022F * s;
                sl.sizePeak = 0.044F * s;
                sl.sizeEnd = 0.004F;
                setColor(sl, 0xE6FFFF, 0x38D4EC);
                sl.peakAlpha = 0.92F;
            }
            return;
        }

        // 第1组：沿斩击切线高速喷射的锐利拉丝主星火（10~12 颗）
        int primaryCount = (elId == 0) ? 13 : 10;
        for (int i = 0; i < primaryCount; i++) {
            Slot sl = alloc(null, 0.0F, false);
            float spread = (RNG.nextFloat() - 0.5F) * 0.22F * s;
            setPos(sl, hitPos.x + dir.x * spread, hitPos.y + dir.y * spread, hitPos.z + dir.z * spread);
            float side = (i % 2 == 0) ? 1.0F : -0.55F;
            float along = side * (2.8F + RNG.nextFloat() * 3.8F) * s;
            float cross = (RNG.nextFloat() - 0.5F) * 2.4F * s;
            float out = (RNG.nextFloat() - 0.5F) * 2.0F * s;
            sl.vx = dir.x * along + perp.x * cross + depth.x * out;
            sl.vy = dir.y * along + perp.y * cross + depth.y * out;
            sl.vz = dir.z * along + perp.z * cross + depth.z * out;
            sl.life = 0.24F + RNG.nextFloat() * 0.20F;
            sl.drag = 5.4F;

            switch (elId) {
                case 0 -> { // FIRE
                    sl.gravity = -1.6F;
                    sl.kind = KIND_SPARK;
                    sl.stretch = 3.8F;
                    sl.sizeStart = 0.026F * s;
                    sl.sizePeak = 0.056F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xFFF6C4, 0xFF4208);
                    sl.peakAlpha = 0.96F;
                }
                case 1 -> { // WATER
                    sl.gravity = 3.8F;
                    sl.kind = KIND_DROPLET;
                    sl.stretch = 2.6F;
                    sl.sizeStart = 0.028F * s;
                    sl.sizePeak = 0.062F * s;
                    sl.sizeEnd = 0.006F;
                    setColor(sl, 0xE6FFFF, 0x169EFF);
                    sl.peakAlpha = 0.92F;
                }
                case 2 -> { // EARTH
                    sl.gravity = 7.2F;
                    sl.vy += 1.4F * s;
                    sl.kind = KIND_SHARD;
                    sl.stretch = 0.0F;
                    sl.sizeStart = 0.036F * s;
                    sl.sizePeak = 0.078F * s;
                    sl.sizeEnd = 0.012F;
                    setColor(sl, 0xFFE68A, 0x9C6822);
                    sl.peakAlpha = 0.95F;
                }
                default -> { // ENDER
                    sl.gravity = 0.0F;
                    sl.inwardPull = 5.8F; // 爆出后迅速被空间裂隙回吸
                    sl.anchorX = hitPos.x;
                    sl.anchorY = hitPos.y;
                    sl.anchorZ = hitPos.z;
                    sl.kind = KIND_VOID;
                    sl.stretch = 2.2F;
                    sl.sizeStart = 0.030F * s;
                    sl.sizePeak = 0.072F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xE2AAFF, 0x5E12B8);
                    sl.peakAlpha = 0.96F;
                }
            }
        }

        // 第2组：次级余烬/焦炭/碎晶（慢速留尾，撑起质感层次，6 颗）
        for (int i = 0; i < 6; i++) {
            Slot sl = alloc(null, 0.0F, false);
            setPos(sl,
                    hitPos.x + (RNG.nextFloat() - 0.5F) * 0.35F * s,
                    hitPos.y + (RNG.nextFloat() - 0.5F) * 0.35F * s,
                    hitPos.z + (RNG.nextFloat() - 0.5F) * 0.35F * s);
            float spd = (1.1F + RNG.nextFloat() * 1.6F) * s;
            float a = RNG.nextFloat() * 6.283185F;
            sl.vx = (dir.x * (float) Math.cos(a) + perp.x * (float) Math.sin(a)) * spd;
            sl.vy = (dir.y * (float) Math.cos(a) + perp.y * (float) Math.sin(a)) * spd + (elId == 0 ? 0.9F : 0.2F);
            sl.vz = (dir.z * (float) Math.cos(a) + perp.z * (float) Math.sin(a)) * spd;
            sl.life = 0.40F + RNG.nextFloat() * 0.26F;
            sl.drag = 2.6F;
            sl.stretch = 0.0F;
            sl.sizeStart = 0.032F * s;
            sl.sizePeak = 0.068F * s;
            sl.sizeEnd = 0.008F;

            if (elId == 0) {
                sl.gravity = -0.95F;
                sl.kind = KIND_EMBER;
                setColor(sl, 0xFF6A16, 0x360C08);
            } else if (elId == 1) {
                sl.gravity = 1.9F;
                sl.kind = KIND_DROPLET;
                setColor(sl, 0xC6F6FF, 0x106AC0);
            } else if (elId == 2) {
                sl.gravity = 4.6F;
                sl.kind = KIND_SHARD;
                setColor(sl, 0xF0C258, 0x523614);
            } else {
                sl.gravity = -0.25F;
                sl.kind = KIND_VOID;
                setColor(sl, 0xC878FF, 0x3A0A6E);
            }
            sl.peakAlpha = 0.88F;
        }
    }

    /** 元素抑制触发瞬间：元素鲜艳余烬向内抽干褪成死灰 + 冷玄银锁扣崩星。 */
    public static void spawnSuppressDrain(Entity target, int rgb, float scale) {
        if (target == null) return;
        float s = clamp(scale, 0.55F, 3.2F);
        Vec3 center = WorldFx.position(target).add(0, target.getBbHeight() * 0.50, 0);
        LivingEntity le = (target instanceof LivingEntity living) ? living : null;

        // 14 颗向内塌缩抽干的褪色灰烬（由鲜艳元素色急速褪成冷死灰）
        for (int i = 0; i < 14; i++) {
            Slot sl = alloc(le, 0.85F, false);
            float theta = RNG.nextFloat() * 6.283185F;
            float phi = (RNG.nextFloat() - 0.5F) * 1.4F;
            float r = (0.65F + RNG.nextFloat() * 0.42F) * s;
            float ox = (float) (Math.cos(theta) * Math.cos(phi)) * r;
            float oy = (float) Math.sin(phi) * r * 0.85F;
            float oz = (float) (Math.sin(theta) * Math.cos(phi)) * r;
            setPos(sl, center.x + ox, center.y + oy, center.z + oz);

            // 切向微旋 + 向心收缩
            float spd = 1.6F + RNG.nextFloat() * 1.2F;
            sl.vx = -ox * spd - oz * 0.85F;
            sl.vy = -oy * spd - 0.35F;
            sl.vz = -oz * spd + ox * 0.85F;
            sl.inwardPull = 5.2F;
            sl.anchorX = center.x;
            sl.anchorY = center.y;
            sl.anchorZ = center.z;
            sl.drag = 2.4F;
            sl.gravity = 0.45F;
            sl.life = 0.42F + RNG.nextFloat() * 0.24F;
            sl.kind = KIND_EMBER;
            sl.stretch = 0.0F;
            sl.sizeStart = 0.048F * s;
            sl.sizePeak = 0.068F * s;
            sl.sizeEnd = 0.008F;
            setColor(sl, rgb, 0x3C424C);
            sl.peakAlpha = 0.92F;
        }

        // 8 颗冷玄银锁死火花（短促向外一弹再熄灭）
        for (int i = 0; i < 8; i++) {
            Slot sl = alloc(le, 0.55F, false);
            float ang = (float) (Math.PI * 2.0 * i / 8.0 + (RNG.nextFloat() - 0.5F) * 0.28F);
            float r = 0.36F * s;
            setPos(sl, center.x + Math.cos(ang) * r, center.y + (RNG.nextFloat() - 0.5F) * 0.18F * s, center.z + Math.sin(ang) * r);
            float spd = (1.8F + RNG.nextFloat() * 1.4F) * s;
            sl.vx = (float) Math.cos(ang) * spd;
            sl.vy = (RNG.nextFloat() - 0.3F) * 0.8F;
            sl.vz = (float) Math.sin(ang) * spd;
            sl.drag = 6.5F;
            sl.gravity = 1.2F;
            sl.life = 0.24F + RNG.nextFloat() * 0.14F;
            sl.kind = KIND_SPARK;
            sl.stretch = 2.6F;
            sl.sizeStart = 0.022F * s;
            sl.sizePeak = 0.042F * s;
            sl.sizeEnd = 0.004F;
            setColor(sl, 0xDCE8F8, 0x626E80);
            sl.peakAlpha = 0.90F;
        }
    }

    /** 镜魂 DoT 每 5 tick 跳伤瞬间的克制元素迸射微粒（4~6 颗，强化跳伤节奏且不糊屏）。 */
    public static void spawnDotTickPulse(LivingEntity le, int elId, float scale) {
        if (le == null) return;
        float s = clamp(scale, 0.55F, 3.2F);
        Vec3 base = WorldFx.position(le);
        float h = le.getBbHeight();
        float w = Math.max(0.35F, le.getBbWidth() * 0.55F);
        double cx = base.x;
        double cy = base.y + h * (0.42 + RNG.nextDouble() * 0.24);
        double cz = base.z;

        int count = (elId == 0) ? 6 : 5;
        for (int i = 0; i < count; i++) {
            Slot sl = alloc(le, 0.45F, false);
            float ang = (float) (Math.PI * 2.0 * i / count + (RNG.nextFloat() - 0.5F) * 0.55F);
            float elev = (RNG.nextFloat() - 0.35F) * 1.15F;
            float rOff = w * (0.55F + RNG.nextFloat() * 0.35F);
            setPos(sl, cx + Math.cos(ang) * rOff, cy + (RNG.nextFloat() - 0.5F) * h * 0.22F, cz + Math.sin(ang) * rOff);

            float spd = (1.8F + RNG.nextFloat() * 1.9F) * s;
            sl.vx = (float) Math.cos(ang) * spd;
            sl.vy = elev * spd;
            sl.vz = (float) Math.sin(ang) * spd;
            sl.life = 0.22F + RNG.nextFloat() * 0.16F;
            sl.drag = 5.0F;

            switch (elId) {
                case 0 -> { // FIRE: 焦焰火星向上窜
                    sl.vy += 1.25F * s;
                    sl.gravity = -1.6F;
                    sl.kind = (i % 3 == 0) ? KIND_EMBER : KIND_SPARK;
                    sl.stretch = (sl.kind == KIND_SPARK) ? 3.2F : 0.0F;
                    sl.sizeStart = 0.022F * s;
                    sl.sizePeak = 0.048F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xFFF4B8, 0xFF3A08);
                }
                case 1 -> { // WATER: 寒霜水花
                    sl.gravity = 3.2F;
                    sl.kind = KIND_DROPLET;
                    sl.stretch = 2.2F;
                    sl.sizeStart = 0.024F * s;
                    sl.sizePeak = 0.052F * s;
                    sl.sizeEnd = 0.005F;
                    setColor(sl, 0xE4FFFF, 0x1696F2);
                }
                case 2 -> { // EARTH: 岩晶迸屑
                    sl.vy += 1.1F * s;
                    sl.gravity = 6.4F;
                    sl.kind = KIND_SHARD;
                    sl.stretch = 0.0F;
                    sl.sizeStart = 0.028F * s;
                    sl.sizePeak = 0.062F * s;
                    sl.sizeEnd = 0.010F;
                    setColor(sl, 0xFFE282, 0x8C5E1C);
                }
                default -> { // ENDER: 虚空裂片外爆再微回吸
                    sl.gravity = 0.0F;
                    sl.inwardPull = 5.4F;
                    sl.anchorX = cx;
                    sl.anchorY = cy;
                    sl.anchorZ = cz;
                    sl.kind = KIND_VOID;
                    sl.stretch = 2.0F;
                    sl.sizeStart = 0.024F * s;
                    sl.sizePeak = 0.056F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xE0A2FF, 0x5C12B4);
                }
            }
            sl.peakAlpha = 0.92F;
        }
    }

    /** 镜魂 DoT 武器挥刀切向星火（沿挥斩弧线甩出，替代旧 Photon 挥刀星火）。 */
    public static void spawnBladeSwingSparks(Vec3 origin, Vector3f swingTangent, Vector3f forward,
                                             int elId, float scale) {
        if (origin == null) return;
        float s = clamp(scale, 0.65F, 2.2F);
        Vector3f tan = (swingTangent != null && swingTangent.lengthSquared() > 1.0E-5F)
                ? new Vector3f(swingTangent).normalize() : new Vector3f(1F, 0F, 0F);
        Vector3f fwd = (forward != null && forward.lengthSquared() > 1.0E-5F)
                ? new Vector3f(forward).normalize() : new Vector3f(0F, 0F, 1F);
        Vector3f up = new Vector3f(tan).cross(fwd);
        if (up.lengthSquared() < 1.0E-5F) up.set(0F, 1F, 0F);
        else up.normalize();

        for (int i = 0; i < 8; i++) {
            Slot sl = alloc(null, 0.0F, false);
            float spreadT = (RNG.nextFloat() - 0.5F) * 0.72F * s;
            float spreadF = (RNG.nextFloat() - 0.25F) * 0.42F * s;
            setPos(sl,
                    origin.x + tan.x * spreadT + fwd.x * spreadF,
                    origin.y + tan.y * spreadT + fwd.y * spreadF + (RNG.nextFloat() - 0.5F) * 0.18F,
                    origin.z + tan.z * spreadT + fwd.z * spreadF);

            float vTan = (2.2F + RNG.nextFloat() * 3.0F) * s;
            float vFwd = (1.6F + RNG.nextFloat() * 2.2F) * s;
            float vUp = (RNG.nextFloat() - 0.45F) * 1.4F * s;
            sl.vx = tan.x * vTan + fwd.x * vFwd + up.x * vUp;
            sl.vy = tan.y * vTan + fwd.y * vFwd + up.y * vUp;
            sl.vz = tan.z * vTan + fwd.z * vFwd + up.z * vUp;
            sl.life = 0.20F + RNG.nextFloat() * 0.16F;
            sl.drag = 5.2F;

            switch (elId) {
                case 0 -> {
                    sl.gravity = -1.2F;
                    sl.kind = (i % 3 == 0) ? KIND_EMBER : KIND_SPARK;
                    sl.stretch = (sl.kind == KIND_SPARK) ? 3.5F : 0.0F;
                    sl.sizeStart = 0.022F * s;
                    sl.sizePeak = 0.048F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xFFF4BC, 0xFF420A);
                }
                case 1 -> {
                    sl.gravity = 2.8F;
                    sl.kind = KIND_DROPLET;
                    sl.stretch = 2.4F;
                    sl.sizeStart = 0.024F * s;
                    sl.sizePeak = 0.052F * s;
                    sl.sizeEnd = 0.005F;
                    setColor(sl, 0xE6FFFF, 0x1698F8);
                }
                case 2 -> {
                    sl.gravity = 5.8F;
                    sl.kind = KIND_SHARD;
                    sl.stretch = 0.0F;
                    sl.sizeStart = 0.028F * s;
                    sl.sizePeak = 0.058F * s;
                    sl.sizeEnd = 0.010F;
                    setColor(sl, 0xFFE686, 0x926220);
                }
                default -> {
                    sl.gravity = 0.0F;
                    sl.kind = KIND_VOID;
                    sl.stretch = 2.2F;
                    sl.sizeStart = 0.024F * s;
                    sl.sizePeak = 0.056F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xE2A6FF, 0x6012BA);
                }
            }
            sl.peakAlpha = 0.90F;
        }
    }

    /** 镜魂 DoT 武器突刺喷射星火（长枪/刺剑/拳套前刺专用：沿前刺轴向前高速贯穿飞溅）。 */
    public static void spawnBladeStabSparks(Vec3 origin, Vector3f forward, Vector3f right,
                                            int elId, float scale) {
        if (origin == null) return;
        float s = clamp(scale, 0.65F, 2.4F);
        Vector3f fwd = (forward != null && forward.lengthSquared() > 1.0E-5F)
                ? new Vector3f(forward).normalize() : new Vector3f(0F, 0F, 1F);
        Vector3f rVec = (right != null && right.lengthSquared() > 1.0E-5F)
                ? new Vector3f(right).normalize() : new Vector3f(1F, 0F, 0F);
        Vector3f up = new Vector3f(fwd).cross(rVec);
        if (up.lengthSquared() < 1.0E-5F) up.set(0F, 1F, 0F);
        else up.normalize();

        for (int i = 0; i < 9; i++) {
            Slot sl = alloc(null, 0.0F, false);
            float along = (0.15F + RNG.nextFloat() * 0.85F) * s;
            float ringA = RNG.nextFloat() * 6.283185F;
            float ringR = (0.04F + RNG.nextFloat() * 0.14F) * s;
            float ox = rVec.x * (float) Math.cos(ringA) + up.x * (float) Math.sin(ringA);
            float oy = rVec.y * (float) Math.cos(ringA) + up.y * (float) Math.sin(ringA);
            float oz = rVec.z * (float) Math.cos(ringA) + up.z * (float) Math.sin(ringA);
            setPos(sl,
                    origin.x + fwd.x * along + ox * ringR,
                    origin.y + fwd.y * along + oy * ringR,
                    origin.z + fwd.z * along + oz * ringR);

            float vFwd = (3.4F + RNG.nextFloat() * 3.2F) * s;
            float vRad = (0.55F + RNG.nextFloat() * 0.85F) * s;
            sl.vx = fwd.x * vFwd + ox * vRad;
            sl.vy = fwd.y * vFwd + oy * vRad;
            sl.vz = fwd.z * vFwd + oz * vRad;
            sl.life = 0.18F + RNG.nextFloat() * 0.14F;
            sl.drag = 5.6F;

            switch (elId) {
                case 0 -> {
                    sl.gravity = -1.1F;
                    sl.kind = (i % 3 == 0) ? KIND_EMBER : KIND_SPARK;
                    sl.stretch = (sl.kind == KIND_SPARK) ? 4.0F : 0.0F;
                    sl.sizeStart = 0.020F * s;
                    sl.sizePeak = 0.046F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xFFF4BC, 0xFF420A);
                }
                case 1 -> {
                    sl.gravity = 2.6F;
                    sl.kind = KIND_DROPLET;
                    sl.stretch = 2.8F;
                    sl.sizeStart = 0.022F * s;
                    sl.sizePeak = 0.050F * s;
                    sl.sizeEnd = 0.005F;
                    setColor(sl, 0xE6FFFF, 0x1698F8);
                }
                case 2 -> {
                    sl.gravity = 5.4F;
                    sl.kind = KIND_SHARD;
                    sl.stretch = 0.0F;
                    sl.sizeStart = 0.026F * s;
                    sl.sizePeak = 0.056F * s;
                    sl.sizeEnd = 0.010F;
                    setColor(sl, 0xFFE686, 0x926220);
                }
                default -> {
                    sl.gravity = 0.0F;
                    sl.kind = KIND_VOID;
                    sl.stretch = 2.6F;
                    sl.sizeStart = 0.022F * s;
                    sl.sizePeak = 0.054F * s;
                    sl.sizeEnd = 0.004F;
                    setColor(sl, 0xE2A6FF, 0x6012BA);
                }
            }
            sl.peakAlpha = 0.92F;
        }
    }

    /** 元素抑制持续态：稀疏下沉的冷灰余烬与被锁死的暗淡残屑。 */
    public static void spawnSuppressAmbient(LivingEntity le, int rgb, float scale) {
        if (le == null) return;
        float s = clamp(scale, 0.55F, 3.2F);
        Vec3 base = WorldFx.position(le);
        float w = Math.max(0.40F, le.getBbWidth() * 0.72F);
        float ang = RNG.nextFloat() * 6.283185F;
        Slot sl = alloc(le, 0.75F, true);
        setPos(sl,
                base.x + Math.cos(ang) * w,
                base.y + le.getBbHeight() * (0.36F + RNG.nextFloat() * 0.34F),
                base.z + Math.sin(ang) * w);
        sl.vx = (RNG.nextFloat() - 0.5F) * 0.22F;
        sl.vy = -0.45F - RNG.nextFloat() * 0.35F;
        sl.vz = (RNG.nextFloat() - 0.5F) * 0.22F;
        sl.drag = 1.6F;
        sl.gravity = 0.85F;
        sl.life = 0.55F + RNG.nextFloat() * 0.30F;
        sl.kind = KIND_EMBER;
        sl.stretch = 0.0F;
        sl.sizeStart = 0.024F * s;
        sl.sizePeak = 0.048F * s;
        sl.sizeEnd = 0.008F;
        setColor(sl, lerpRgb(rgb, 0x7A8494, 0.45F), 0x2E323A);
        sl.peakAlpha = 0.82F;
    }

    // =====================================================================
    //  更新 + 单批次合批渲染
    // =====================================================================

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        if (activeCount <= 0 || mc.level == null) return;
        ClientLevel level = mc.level;
        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int selfId = mc.player != null ? mc.player.getId() : -1;

        BufferBuilder buf = ElementVfxShaders.beginSpark(time);
        boolean wrote = false;
        int aliveNow = 0;

        Vector3f rel = new Vector3f();
        Vector3f toCam = new Vector3f();
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        Vector3f vel = new Vector3f();
        Vector3f axisX = new Vector3f();
        Vector3f axisY = new Vector3f();

        for (Slot s : POOL) {
            if (!s.alive) continue;
            s.age += dt;
            if (s.age >= s.life) {
                s.alive = false;
                continue;
            }
            aliveNow++;

            // 平滑跟随移动中的实体（不再留在原地脱节）
            if (s.followId >= 0 && s.followWeight > 0.0F) {
                Entity e = level.getEntity(s.followId);
                if (e != null && e.isAlive()) {
                    Vec3 ep = WorldFx.position(e);
                    double dx = ep.x - s.lastEx;
                    double dy = ep.y - s.lastEy;
                    double dz = ep.z - s.lastEz;
                    if (dx * dx + dy * dy + dz * dz < 9.0) {
                        s.x += dx * s.followWeight;
                        s.y += dy * s.followWeight;
                        s.z += dz * s.followWeight;
                        s.anchorX += dx;
                        s.anchorY += dy;
                        s.anchorZ += dz;
                    }
                    s.lastEx = ep.x;
                    s.lastEy = ep.y;
                    s.lastEz = ep.z;
                } else {
                    s.followId = -1;
                }
            }

            if (dt > 0.0F) {
                if (s.inwardPull > 0.0F) {
                    float dx = (float) (s.anchorX - s.x);
                    float dy = (float) (s.anchorY - s.y);
                    float dz = (float) (s.anchorZ - s.z);
                    s.vx += dx * s.inwardPull * dt;
                    s.vy += dy * s.inwardPull * dt;
                    s.vz += dz * s.inwardPull * dt;
                }
                s.vy -= s.gravity * dt;
                float damp = (float) Math.exp(-s.drag * dt);
                s.vx *= damp;
                s.vy *= damp;
                s.vz *= damp;
                s.x += s.vx * dt;
                s.y += s.vy * dt;
                s.z += s.vz * dt;
                s.rot += s.rotSpeed * dt;
            }

            if (firstPerson && s.hideFirstPersonSelf && s.followId == selfId) continue;

            rel.set((float) (s.x - camera.x), (float) (s.y - camera.y), (float) (s.z - camera.z));
            float distSqr = rel.lengthSquared();
            if (distSqr < 0.04F || distSqr > 56.0F * 56.0F) continue;

            float u = s.age / s.life;
            float size = u < 0.18F
                    ? lerp(s.sizeStart, s.sizePeak, u / 0.18F)
                    : lerp(s.sizePeak, s.sizeEnd, (u - 0.18F) / 0.82F);
            if (size <= 0.002F) continue;

            float env = smoothstep(0.0F, 0.10F, u) * (1.0F - smoothstep(0.45F, 1.0F, u));
            int alpha = Math.round(255.0F * s.peakAlpha * env);
            if (alpha <= 2) continue;

            int r = Math.round(lerp(s.r0, s.r1, u));
            int g = Math.round(lerp(s.g0, s.g1, u));
            int b = Math.round(lerp(s.b0, s.b1, u));

            toCam.set(-rel.x, -rel.y, -rel.z).normalize();
            float halfU = size;
            float halfV = size;

            if (s.stretch > 0.0F) {
                vel.set(s.vx, s.vy, s.vz);
                // 投影速度到视线垂直平面作为拉丝主轴
                float vDot = vel.dot(toCam);
                axisX.set(vel.x - toCam.x * vDot, vel.y - toCam.y * vDot, vel.z - toCam.z * vDot);
                float projLen = axisX.length();
                if (projLen > 0.05F) {
                    axisX.div(projLen);
                    axisY.set(toCam).cross(axisX).normalize();
                    halfU = size * (1.0F + Math.min(4.2F, projLen * 0.42F) * s.stretch);
                    halfV = size * 0.68F;
                } else {
                    buildBillboard(toCam, s.rot, right, up, axisX, axisY);
                }
            } else {
                buildBillboard(toCam, s.rot, right, up, axisX, axisY);
            }

            float u0 = s.kind * 2.0F;
            float u1 = u0 + 1.0F;
            float ux = axisX.x * halfU, uy = axisX.y * halfU, uz = axisX.z * halfU;
            float vx = axisY.x * halfV, vy = axisY.y * halfV, vz = axisY.z * halfV;

            float x00 = rel.x - ux - vx, y00 = rel.y - uy - vy, z00 = rel.z - uz - vz;
            float x10 = rel.x + ux - vx, y10 = rel.y + uy - vy, z10 = rel.z + uz - vz;
            float x11 = rel.x + ux + vx, y11 = rel.y + uy + vy, z11 = rel.z + uz + vz;
            float x01 = rel.x - ux + vx, y01 = rel.y - uy + vy, z01 = rel.z - uz + vz;

            buf.addVertex(pose, x00, y00, z00).setUv(u0, 0.0F).setColor(r, g, b, alpha);
            buf.addVertex(pose, x10, y10, z10).setUv(u1, 0.0F).setColor(r, g, b, alpha);
            buf.addVertex(pose, x11, y11, z11).setUv(u1, 1.0F).setColor(r, g, b, alpha);

            buf.addVertex(pose, x00, y00, z00).setUv(u0, 0.0F).setColor(r, g, b, alpha);
            buf.addVertex(pose, x11, y11, z11).setUv(u1, 1.0F).setColor(r, g, b, alpha);
            buf.addVertex(pose, x01, y01, z01).setUv(u0, 1.0F).setColor(r, g, b, alpha);
            wrote = true;
        }

        activeCount = aliveNow;
        if (wrote) {
            ElementVfxShaders.flushSpark(buf);
        } else {
            ElementVfxShaders.discard(buf);
        }
    }

    // =====================================================================
    //  内部工具
    // =====================================================================

    private static Slot alloc(LivingEntity follow, float followWeight, boolean hideFirstPersonSelf) {
        Slot picked = null;
        for (int i = 0; i < MAX_PARTICLES; i++) {
            int idx = (cursor + i) % MAX_PARTICLES;
            if (!POOL[idx].alive) {
                picked = POOL[idx];
                cursor = (idx + 1) % MAX_PARTICLES;
                break;
            }
        }
        if (picked == null) {
            picked = POOL[cursor];
            cursor = (cursor + 1) % MAX_PARTICLES;
        } else {
            activeCount++;
        }
        picked.alive = true;
        picked.age = 0.0F;
        picked.inwardPull = 0.0F;
        picked.rot = RNG.nextFloat() * 6.283185F;
        picked.rotSpeed = (RNG.nextFloat() - 0.5F) * 5.2F;
        picked.hideFirstPersonSelf = hideFirstPersonSelf;
        if (follow != null) {
            Vec3 ep = WorldFx.position(follow);
            picked.followId = follow.getId();
            picked.followWeight = followWeight;
            picked.lastEx = ep.x;
            picked.lastEy = ep.y;
            picked.lastEz = ep.z;
        } else {
            picked.followId = -1;
            picked.followWeight = 0.0F;
        }
        return picked;
    }

    private static void setPos(Slot s, double x, double y, double z) {
        s.x = x;
        s.y = y;
        s.z = z;
    }

    private static void setColor(Slot s, int rgb0, int rgb1) {
        s.r0 = (rgb0 >> 16) & 0xFF;
        s.g0 = (rgb0 >> 8) & 0xFF;
        s.b0 = rgb0 & 0xFF;
        s.r1 = (rgb1 >> 16) & 0xFF;
        s.g1 = (rgb1 >> 8) & 0xFF;
        s.b1 = rgb1 & 0xFF;
    }

    private static void buildBillboard(Vector3f toCam, float rot,
                                       Vector3f right, Vector3f up,
                                       Vector3f outX, Vector3f outY) {
        right.set(0F, 1F, 0F).cross(toCam);
        if (right.lengthSquared() < 1.0E-5F) right.set(1F, 0F, 0F);
        else right.normalize();
        up.set(toCam).cross(right).normalize();
        float c = (float) Math.cos(rot);
        float sn = (float) Math.sin(rot);
        outX.set(right).mul(c).fma(sn, up);
        outY.set(right).mul(-sn).fma(c, up);
    }

    private static int lerpRgb(int c0, int c1, float t) {
        float k = clamp(t, 0.0F, 1.0F);
        int r = Math.round(((c0 >> 16) & 0xFF) * (1.0F - k) + ((c1 >> 16) & 0xFF) * k);
        int g = Math.round(((c0 >> 8) & 0xFF) * (1.0F - k) + ((c1 >> 8) & 0xFF) * k);
        int b = Math.round((c0 & 0xFF) * (1.0F - k) + (c1 & 0xFF) * k);
        return (r << 16) | (g << 8) | b;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
