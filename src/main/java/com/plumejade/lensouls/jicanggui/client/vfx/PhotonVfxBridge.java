package com.plumejade.lensouls.jicanggui.client.vfx;

import com.lowdragmc.lowdraglib2.math.GradientColor;
import com.lowdragmc.photon.client.fx.BlockEffectExecutor;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.gameobject.emitter.data.EmissionSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.MaterialSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.RendererSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.BlendMode;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.RandomConstant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.Curve;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.ECBCurves;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Box;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Circle;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cone;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cylinder;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.IShape;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Sphere;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleRendererSetting;
import com.lowdragmc.photon.client.gameobject.emitter.renderpipeline.FXCompositeMode;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Photon 2 特效唯一隔离桥（全模组仅本类直接接触 {@code com.lowdragmc.photon.*}）。
 * <p>
 * 兼顾原版与 Iris 光影下的可见性、真实 3D 遮挡与丝滑淡入淡出：
 * <ul>
 *   <li>采用 {@link FXCompositeMode#VANILLA} + {@code depthTest=true / depthMask=false}，
 *       直接复用主深度缓冲参与实体、武器与地形的真实遮挡；</li>
 *   <li>采用 {@link BlendMode.Preset#ALPHA} 标准半透明混合，使 Iris 光影预乘累积管线保留真实覆盖 Alpha
 *       （避免纯加色模式在光影下 alpha=0 导致粒子被吃掉几乎不可见）；</li>
 *   <li>结合 Photon 形状内置 {@code 0.05x} 速度倍率校准初速度、粒子尺寸与爆发量，
 *       并通过 {@code colorOverLifetime} / {@code sizeOverLifetime} 实现柔顺淡入淡出。</li>
 * </ul>
 */
public final class PhotonVfxBridge {

    private PhotonVfxBridge() {
    }

    public static void play(Level level, Vec3 pos, float yaw, float pitch, VfxKind kind, float scale, int argb, int durationTicks) {
        if (level == null) return;
        try {
            int rgb = (argb & 0xFFFFFF) != 0 ? (argb & 0xFFFFFF) : defaultRgb(kind);
            List<ParticleEmitter> emitters = buildLayeredEmitters(kind, Math.max(0.35F, scale), rgb, Math.max(8, durationTicks));
            if (emitters.isEmpty()) return;

            FX fx = new FX();
            for (ParticleEmitter emitter : emitters) {
                fx.getFxData().objects().add(emitter);
            }
            BlockPos anchor = BlockPos.containing(pos.x, pos.y, pos.z);
            BlockEffectExecutor executor = new BlockEffectExecutor(fx, level, anchor);
            executor.setOffset(new Vector3f(
                    (float) (pos.x - (anchor.getX() + 0.5D)),
                    (float) (pos.y - (anchor.getY() + 0.5D)),
                    (float) (pos.z - (anchor.getZ() + 0.5D))
            ));
            // 喷火/穿刺类定向特效：将 Cone 默认 +Y 发射轴旋转对齐到真实 (yaw, pitch) 喷射方向
            if (kind == VfxKind.IGNI_FLAME_JET || kind == VfxKind.PIERCE_FLAME_SPEAR) {
                executor.setRotation(aimUpToDirection(yaw, pitch));
            }
            executor.setAllowMulti(true);
            executor.start();
        } catch (Throwable ignored) {
            // 隔离版本差异，防止渲染线程刷错
        }
    }

    /**
     * 朝之核专属 Photon 2 轻量流光微粒（支持连续魔化度 {@code corruption ∈ [0, 1]} 平滑过渡）。
     */
    public static void playDawnCoreMote(Level level, Vec3 center, float corruption, boolean postDeath) {
        if (level == null) return;
        try {
            float c = Math.max(0.0F, Math.min(1.0F, corruption));
            FX fx = new FX();
            if (c > 0.04F) {
                // 魔化过渡态：金光碎屑被排斥飞散 + 猩红暗金魔能粒子向核心躁动汇聚
                int crimsonRgb = lerpRgb(0xFF9C28, 0xFF1E14, c);
                int darkRgb = lerpRgb(0xFF6618, 0x7A0810, c);
                Sphere outer = new Sphere();
                outer.setRadius(1.25F - c * 0.35F);
                outer.setRadiusThickness(0.24F);
                // 暗红魔气微粒（速度随魔化加深加快）
                fx.getFxData().objects().add(burst(outer, 0.90F, darkRgb, 16, 4 + (int) (c * 5), 1.4F + c * 1.4F, 0.092F, 0.86F));
                fx.getFxData().objects().add(sparks(0.58F, crimsonRgb, 14, 3 + (int) (c * 4), 1.5F + c * 1.6F, 0.058F, 0.92F));
                // 在 0.05..0.78 阶段逐渐崩解逸散的残余圣金光屑（呈现金被红吞噬的过渡过程）
                if (c < 0.82F) {
                    float goldFrac = 1.0F - c / 0.82F;
                    fx.getFxData().objects().add(sparks(0.55F, 0xFFEE8A, 13, Math.max(1, (int) (4 * goldFrac)), 2.2F, 0.052F, 0.88F * goldFrac));
                }
            } else {
                int rgb = postDeath ? 0xFFF5BE : 0xFFCC38;
                int coreRgb = 0xFFFDF0;
                Sphere shell = new Sphere();
                shell.setRadius(0.78F);
                shell.setRadiusThickness(0.28F);
                fx.getFxData().objects().add(burst(shell, 0.78F, rgb, 18, 3, 0.9F, 0.068F, 0.86F));
                fx.getFxData().objects().add(sparks(0.45F, coreRgb, 14, 2, 0.7F, 0.048F, 0.90F));
            }

            BlockPos anchor = BlockPos.containing(center.x, center.y, center.z);
            BlockEffectExecutor executor = new BlockEffectExecutor(fx, level, anchor);
            executor.setOffset(new Vector3f(
                    (float) (center.x - (anchor.getX() + 0.5D)),
                    (float) (center.y - (anchor.getY() + 0.5D)),
                    (float) (center.z - (anchor.getZ() + 0.5D))
            ));
            executor.setAllowMulti(true);
            executor.start();
        } catch (Throwable ignored) {
            // 未安装 Photon 2 或版本差异时静默降级（由 GLSL 着色器光弧独立承担主视觉）
        }
    }

    /** 玩家闪身躲开瞬间的轻盈风尘星芒（起跳与落地滑步缓冲）。 */
    public static void playPlayerDodgeWhoosh(Level level, Vec3 pos, boolean landing) {
        if (level == null) return;
        try {
            FX fx = new FX();
            fx.getFxData().objects().add(ring(landing ? 0.35F : 0.25F, 1.45F, 0xC4ECFF, 11, landing ? 12 : 10, landing ? 2.1F : 2.8F, 0.088F, 0.76F));
            fx.getFxData().objects().add(sparks(0.32F, 0xF0FAFF, 10, landing ? 8 : 10, 3.2F, 0.055F, 0.82F));
            BlockPos anchor = BlockPos.containing(pos.x, pos.y, pos.z);
            BlockEffectExecutor executor = new BlockEffectExecutor(fx, level, anchor);
            executor.setOffset(new Vector3f(
                    (float) (pos.x - (anchor.getX() + 0.5D)),
                    (float) (pos.y - (anchor.getY() + 0.5D)),
                    (float) (pos.z - (anchor.getZ() + 0.5D))
            ));
            executor.setAllowMulti(true);
            executor.start();
        } catch (Throwable ignored) {
        }
    }

    /** 结界外缘被血浪点燃瞬间升腾的恶魔红血焰微粒束。 */
    public static void playBarrierPerimeterIgnition(Level level, Vec3 pos) {
        if (level == null) return;
        try {
            FX fx = new FX();
            fx.getFxData().objects().add(pillar(new Cylinder(), 0.75F, 5.2F, 0xCC1618, 22, 1.6F, 12, 5.2F, 0.165F, 0.84F));
            fx.getFxData().objects().add(sparks(0.65F, 0xFF6E24, 16, 10, 4.6F, 0.085F, 0.88F));
            BlockPos anchor = BlockPos.containing(pos.x, pos.y, pos.z);
            BlockEffectExecutor executor = new BlockEffectExecutor(fx, level, anchor);
            executor.setOffset(new Vector3f(
                    (float) (pos.x - (anchor.getX() + 0.5D)),
                    (float) (pos.y - (anchor.getY() + 0.5D)),
                    (float) (pos.z - (anchor.getZ() + 0.5D))
            ));
            executor.setAllowMulti(true);
            executor.start();
        } catch (Throwable ignored) {
        }
    }

    private static int lerpRgb(int c0, int c1, float t) {
        int r = Math.round(((c0 >> 16) & 0xFF) * (1.0F - t) + ((c1 >> 16) & 0xFF) * t);
        int g = Math.round(((c0 >> 8) & 0xFF) * (1.0F - t) + ((c1 >> 8) & 0xFF) * t);
        int b = Math.round((c0 & 0xFF) * (1.0F - t) + (c1 & 0xFF) * t);
        return (Math.max(0, Math.min(255, r)) << 16)
                | (Math.max(0, Math.min(255, g)) << 8)
                | Math.max(0, Math.min(255, b));
    }

    /** 将局部 +Y 轴旋转到 Minecraft (yawDeg, pitchDeg) 指向的 3D 单位向量。 */
    private static Quaternionf aimUpToDirection(float yawDeg, float pitchDeg) {
        double yRad = Math.toRadians(yawDeg);
        double pRad = Math.toRadians(pitchDeg);
        float cosP = (float) Math.cos(pRad);
        float fx = (float) (-Math.sin(yRad) * cosP);
        float fy = (float) (-Math.sin(pRad));
        float fz = (float) (Math.cos(yRad) * cosP);
        Vector3f dir = new Vector3f(fx, fy, fz);
        if (dir.lengthSquared() < 1.0E-6F) return new Quaternionf();
        dir.normalize();
        return new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), dir);
    }

    private static List<ParticleEmitter> buildLayeredEmitters(VfxKind kind, float scale, int rgb, int dur) {
        List<ParticleEmitter> list = new ArrayList<>(3);
        float s = Math.min(3.2F, scale);
        switch (kind) {
            case SLASH_ARC_EMERALD -> {
                // 外缘空心环飞散翠绿剑气星火（中心留空不挡 Boss 动作，光影与原版皆清晰通透）
                list.add(arcSparks(Math.max(1.0F, s * 0.78F), 0x4BFF95, 13, 20, 3.6F, 0.115F, 0.88F));
                list.add(arcSparks(Math.max(0.9F, s * 0.68F), 0xE8FFF4, 10, 12, 4.4F, 0.085F, 0.82F));
            }
            case SLASH_ARC_MAGMA, COLOSSAL_SLASH_WAVE -> {
                // 外缘灼白锐星 + 炽橙火星 + 绯红余烬外环
                list.add(arcSparks(Math.max(1.05F, s * 0.72F), 0xFFF29A, 12, 16, 4.4F, 0.095F, 0.88F));
                list.add(arcSparks(Math.max(1.15F, s * 0.84F), 0xFF5A10, 15, 24, 3.8F, 0.130F, 0.90F));
                list.add(ring(Math.max(0.90F, s * 0.65F), 1.55F, 0xD82A18, 15, 18, 2.0F, 0.145F, 0.75F));
            }
            case SHOCKWAVE_RING -> {
                list.add(ring(Math.max(0.55F, s * 0.35F), 1.65F, rgb, 15, 24, 2.6F, 0.150F, 0.82F));
                list.add(sparks(Math.min(0.95F, s * 0.26F), 0xFFFFFF, 11, 14, 3.8F, 0.090F, 0.84F));
            }
            case FROST_RING -> {
                list.add(ring(Math.max(0.55F, s * 0.35F), 1.70F, 0x5CF4FF, 16, 26, 2.5F, 0.145F, 0.84F));
                list.add(sparks(Math.min(1.05F, s * 0.30F), 0xE6FCFF, 14, 18, 4.0F, 0.095F, 0.86F));
            }
            case FLAME_PILLAR -> {
                list.add(pillar(new Cylinder(), s * 0.28F, s * 2.8F, 0xFFF090, 16, 2.8F, 14, 5.2F, 0.130F, 0.86F));
                list.add(pillar(new Cylinder(), s * 0.54F, s * 2.4F, 0xFF5208, 20, 3.6F, 18, 4.2F, 0.160F, 0.84F));
            }
            case IGNI_FLAME_JET -> {
                // 掐脖赤炎焚面四层定向喷火 + 贴身包裹火云：
                // 1. 炽白-金黄高压喷芯（直接穿透玩家胸面）
                list.add(flameJetCore(s));
                // 2. 宽幅翻涌橙红火舌主喷流（覆盖玩家全身并向后席卷）
                list.add(flameJetPlume(s));
                // 3. 贴身包裹玩家躯干的爆燃球状烈焰云（消除近距离发空感）
                list.add(flameJetEngulf(s));
                // 4. 外周高速飞溅火星余烬
                list.add(flameJetSparks(s));
            }
            case PIERCE_FLAME_SPEAR -> {
                // 贯胸穿背定向锐利火星束（收束锥角、不生烟雾，精准配合 jicanggui_flame.fsh 穿刺枪芒）
                list.add(pierceSpearSparks(s));
            }
            case DASH_BLINK -> {
                Box box = new Box();
                box.setEmitFrom(Box.Type.Shell);
                list.add(burst(box, s * 0.34F, rgb, 12, 22, 3.0F, 0.120F, 0.84F));
                list.add(sparks(s * 0.24F, 0xFFFFFF, 10, 12, 3.8F, 0.085F, 0.80F));
            }
            case PARRY_SPARK, GRAB_WARN_SPARK -> {
                list.add(sparks(s * 0.18F, 0xFFFFFF, 11, 16, 4.8F, 0.090F, 0.92F));
                list.add(sparks(s * 0.28F, rgb, 13, 20, 4.2F, 0.115F, 0.88F));
            }
            case PHASE_TRANS_IGNITE -> {
                list.add(sparks(s * 0.28F, 0xFF7A14, 13, 18, 3.0F, 0.115F, 0.86F));
                list.add(sparks(s * 0.18F, 0xFFF6B0, 11, 12, 3.6F, 0.085F, 0.84F));
            }
            case PHASE_TRANS_BURST, APOCALYPSE_IMPACT -> {
                list.add(ring(Math.max(0.75F, s * 0.35F), 1.85F, 0xFF5208, 22, 30, 3.4F, 0.165F, 0.88F));
                list.add(ring(Math.max(0.60F, s * 0.28F), 1.70F, 0x5CF4FF, 20, 26, 3.0F, 0.150F, 0.85F));
                list.add(sparks(Math.min(1.2F, s * 0.36F), 0xFFF08A, 20, 28, 5.4F, 0.115F, 0.92F));
            }
            case DAWN_CORE_CORRUPT_BURST -> {
                // 纯恶魔猩红 + 暗渊黑红 + 灼热余烬金爆裂（彻底剔除二阶段冰蓝色）
                list.add(ring(Math.max(0.75F, s * 0.42F), 2.05F, 0xD8141C, 24, 34, 4.4F, 0.175F, 0.92F));
                list.add(ring(Math.max(0.55F, s * 0.30F), 1.75F, 0x62060C, 22, 26, 3.2F, 0.160F, 0.86F));
                list.add(sparks(Math.min(1.35F, s * 0.45F), 0xFF6820, 22, 32, 6.2F, 0.120F, 0.94F));
                list.add(sparks(Math.min(0.95F, s * 0.32F), 0xFFF2B0, 14, 16, 7.0F, 0.088F, 0.92F));
            }
            case ICE_SPIKE_ERUPT -> {
                Cone cone = new Cone();
                cone.setRadius(s * 0.30F);
                cone.setAngle(18.0F);
                list.add(pillar(cone, s * 0.42F, s * 1.8F, 0x5CF4FF, 15, 2.2F, 14, 4.5F, 0.125F, 0.86F));
                list.add(sparks(s * 0.28F, 0xEEFFFF, 13, 14, 3.8F, 0.090F, 0.84F));
            }
            case FIRE_MORTAR_BURST -> {
                list.add(sparks(s * 0.34F, 0xFF6010, 14, 22, 3.8F, 0.120F, 0.88F));
                list.add(ring(s * 0.35F, 1.60F, 0xFF3808, 14, 18, 2.4F, 0.140F, 0.80F));
            }
            default -> {
                // DEBRIS / CAMERA_SHAKE / GEO_AFTERIMAGE / BEHEAD_SCREEN_CUT 由专用渲染器处理
            }
        }
        return list;
    }

    // ------------------------------------------------------------------
    //  掐脖喷火三层定向火焰喷射（Cone 沿 +Y 发射，由 executor.setRotation 对准目标）
    // ------------------------------------------------------------------

    /** 贯胸穿背定向细长火星束（收束 11° 锥角，干净利落不遮视野） */
    private static ParticleEmitter pierceSpearSparks(float scale) {
        ParticleConfig cfg = base(9, 0xFFFFFF, 0.96F, 24);
        Cone cone = new Cone();
        cone.setRadius(0.10F * scale);
        cone.setAngle(11.0F);
        cfg.shape.setShape(cone);
        cfg.setStartSpeed(new RandomConstant(5.8F, 9.6F));
        float sz = 0.115F * Math.min(1.4F, scale);
        cfg.setStartSize(new NumberFunction3(sz, sz, sz));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(2.1F);
        cfg.renderer.setVelocityScale(3.6F);
        addBurst(cfg, 0, 14);
        applyColorRamp(cfg, 0xFFFCE4, 0xFF9620, 0xD82A08, 0.95F);
        applySizeCurve(cfg, 0.65F, 1.15F, 0.08F);
        applyDrag(cfg, 0.90F, 0.02F);
        return new ConfiguredEmitter(cfg);
    }

    /** 1. 炽白-金黄高压喷火核心束 */
    private static ParticleEmitter flameJetCore(float scale) {
        ParticleConfig cfg = base(9, 0xFFFFFF, 0.96F, 56);
        Cone cone = new Cone();
        cone.setRadius(0.18F * scale);
        cone.setAngle(16.0F);
        cfg.shape.setShape(cone);
        cfg.setStartSpeed(new RandomConstant(4.5F, 7.8F));
        float sz = 0.19F * Math.min(1.5F, scale * 0.92F);
        cfg.setStartSize(new NumberFunction3(sz, sz, sz));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(1.75F);
        cfg.renderer.setVelocityScale(3.2F);
        addBurst(cfg, 0, 16);
        cfg.emission.setEmissionRate(NumberFunction.constant(4.5F));
        applyColorRamp(cfg, 0xFFFCE0, 0xFFB830, 0xFF4A08, 0.96F);
        applySizeCurve(cfg, 0.45F, 1.35F, 0.12F);
        applyDrag(cfg, 0.90F, -0.05F);
        return new ConfiguredEmitter(cfg);
    }

    /** 2. 宽幅翻涌橙红火舌主喷流（从掌心起就宽阔包住目标并向后翻滚消散） */
    private static ParticleEmitter flameJetPlume(float scale) {
        ParticleConfig cfg = base(13, 0xFFFFFF, 0.92F, 72);
        Cone cone = new Cone();
        cone.setRadius(0.28F * scale);
        cone.setAngle(28.0F);
        cfg.shape.setShape(cone);
        cfg.setStartSpeed(new RandomConstant(3.2F, 6.2F));
        float sz = 0.28F * Math.min(1.5F, scale * 0.92F);
        cfg.setStartSize(new NumberFunction3(sz, sz, sz));
        addBurst(cfg, 0, 20);
        cfg.emission.setEmissionRate(NumberFunction.constant(5.5F));
        applyColorRamp(cfg, 0xFFD048, 0xFF4A06, 0x7A0C04, 0.92F);
        applySizeCurve(cfg, 0.55F, 2.05F, 0.28F);
        applyDrag(cfg, 0.87F, -0.10F);
        return new ConfiguredEmitter(cfg);
    }

    /** 3. 贴身包裹被抓玩家躯干与头部的爆燃烈焰云 */
    private static ParticleEmitter flameJetEngulf(float scale) {
        ParticleConfig cfg = base(12, 0xFFFFFF, 0.90F, 56);
        Sphere sphere = new Sphere();
        sphere.setRadius(0.55F * scale);
        sphere.setRadiusThickness(0.65F);
        cfg.shape.setShape(sphere);
        cfg.shape.setPosition(new NumberFunction3(0.0F, 0.42F * scale, 0.0F));
        cfg.setStartSpeed(new RandomConstant(1.4F, 3.6F));
        float sz = 0.25F * Math.min(1.5F, scale * 0.90F);
        cfg.setStartSize(new NumberFunction3(sz, sz, sz));
        addBurst(cfg, 0, 18);
        applyColorRamp(cfg, 0xFFF4A8, 0xFF5608, 0x6E0A04, 0.90F);
        applySizeCurve(cfg, 0.50F, 1.85F, 0.18F);
        applyDrag(cfg, 0.86F, -0.12F);
        return new ConfiguredEmitter(cfg);
    }

    /** 4. 外周高速飞溅火星余烬 */
    private static ParticleEmitter flameJetSparks(float scale) {
        ParticleConfig cfg = base(15, 0xFFDC68, 0.94F, 56);
        Cone cone = new Cone();
        cone.setRadius(0.24F * scale);
        cone.setAngle(34.0F);
        cfg.shape.setShape(cone);
        cfg.setStartSpeed(new RandomConstant(6.5F, 11.0F));
        cfg.setStartSize(new NumberFunction3(0.095F, 0.095F, 0.095F));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(1.7F);
        cfg.renderer.setVelocityScale(4.0F);
        addBurst(cfg, 0, 18);
        cfg.emission.setEmissionRate(NumberFunction.constant(3.5F));
        applySizeCurve(cfg, 0.35F, 1.1F, 0.0F);
        applyDrag(cfg, 0.87F, 0.04F);
        return new ConfiguredEmitter(cfg);
    }

    // ------------------------------------------------------------------
    //  通用层次发射器构建
    // ------------------------------------------------------------------

    /** 沿挥砍外弧分布的拉伸火星（空心外环发射，绝不遮挡中心 Boss 动作） */
    private static ParticleEmitter arcSparks(float radius, int rgb, int life, int count,
                                             float speed, float size, float peakAlpha) {
        ParticleConfig cfg = base(life, rgb, peakAlpha, count + 16);
        Circle circle = new Circle();
        circle.setRadius(radius);
        circle.setRadiusThickness(0.20F);
        cfg.shape.setShape(circle);
        cfg.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
        cfg.setStartSpeed(new RandomConstant(speed * 0.55F, speed * 1.15F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(1.55F);
        cfg.renderer.setVelocityScale(3.2F);
        addBurst(cfg, 0, count);
        applySizeCurve(cfg, 0.25F, 1.0F, 0.0F);
        applyDrag(cfg, 0.87F, 0.02F);
        return new ConfiguredEmitter(cfg);
    }

    /** 柔和扩散气浪/能量尘环 */
    private static ParticleEmitter ring(float fromR, float growthMul, int rgb, int life, int count,
                                        float speed, float size, float peakAlpha) {
        ParticleConfig cfg = base(life, rgb, peakAlpha, count + 16);
        Circle circle = new Circle();
        circle.setRadius(fromR);
        circle.setRadiusThickness(0.24F);
        cfg.shape.setShape(circle);
        cfg.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
        cfg.setStartSpeed(new RandomConstant(speed * 0.65F, speed * 1.15F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        addBurst(cfg, 0, count);
        applySizeCurve(cfg, 0.35F, Math.min(2.1F, growthMul), 0.12F);
        applyDrag(cfg, 0.89F, 0.0F);
        return new ConfiguredEmitter(cfg);
    }

    /** 上升烈焰/寒霜柱体粒子 */
    private static ParticleEmitter pillar(IShape shape, float radius, float height, int rgb, int life,
                                          float ratePerTick, int initialBurst, float speed, float size, float peakAlpha) {
        ParticleConfig cfg = base(life, rgb, peakAlpha, 72);
        if (shape instanceof Cylinder c) c.setRadius(radius);
        cfg.shape.setShape(shape);
        float effSpeed = speed * Math.min(1.8F, Math.max(0.70F, height * 0.35F));
        cfg.setStartSpeed(new RandomConstant(effSpeed * 0.60F, effSpeed * 1.15F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        cfg.emission.setEmissionRate(NumberFunction.constant(ratePerTick));
        if (initialBurst > 0) addBurst(cfg, 0, initialBurst);
        applySizeCurve(cfg, 0.28F, 1.10F, 0.0F);
        applyDrag(cfg, 0.89F, -0.06F);
        return new ConfiguredEmitter(cfg);
    }

    /** 轻盈锐利的飞溅星火（速度拉伸 + 空气阻尼 + 平滑消隐） */
    private static ParticleEmitter sparks(float radius, int rgb, int life, int count,
                                          float speed, float size, float peakAlpha) {
        ParticleConfig cfg = base(life, rgb, peakAlpha, count + 16);
        Sphere sphere = new Sphere();
        sphere.setRadius(radius);
        sphere.setRadiusThickness(0.38F);
        cfg.shape.setShape(sphere);
        cfg.setStartSpeed(new RandomConstant(speed * 0.55F, speed * 1.15F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(1.45F);
        cfg.renderer.setVelocityScale(3.0F);
        addBurst(cfg, 0, count);
        applySizeCurve(cfg, 0.25F, 1.0F, 0.0F);
        applyDrag(cfg, 0.86F, 0.06F);
        return new ConfiguredEmitter(cfg);
    }

    /** 瞬身外壳逸散尘屑 */
    private static ParticleEmitter burst(IShape shape, float radius, int rgb, int life, int count,
                                         float speed, float size, float peakAlpha) {
        ParticleConfig cfg = base(life, rgb, peakAlpha, count + 16);
        cfg.shape.setShape(shape);
        cfg.setStartSpeed(new RandomConstant(speed * 0.55F, speed * 1.15F));
        float s = Math.min(0.15F, Math.max(0.085F, size));
        cfg.setStartSize(new NumberFunction3(s, s, s));
        addBurst(cfg, 0, count);
        applySizeCurve(cfg, 0.28F, 1.0F, 0.0F);
        applyDrag(cfg, 0.86F, 0.02F);
        return new ConfiguredEmitter(cfg);
    }

    private static ParticleConfig base(int life, int rgb, float peakAlpha, int maxParticles) {
        ParticleConfig cfg = new ParticleConfig();
        int dur = Math.max(6, life);
        cfg.setDuration(dur);
        cfg.setLooping(false);
        cfg.setParallelUpdate(false);
        cfg.setMaxParticles(Math.max(20, Math.min(96, maxParticles)));
        // 交错寿命，避免全部粒子在同一 tick 齐刷刷消失
        int minLife = Math.max(5, (int) (dur * 0.58F));
        int maxLife = Math.max(minLife + 2, (int) (dur * 0.96F));
        cfg.setStartLifetime(new RandomConstant(minLife, maxLife));
        cfg.setStartColor(NumberFunction.color((rgb & 0xFFFFFF) | 0xFF000000));
        // 默认爆发发射而非每 tick 140+ 粒子糊墙
        cfg.emission.setEmissionRate(NumberFunction.constant(0.0F));
        cfg.emission.setEmissionMode(EmissionSetting.Mode.Exacting);

        // VANILLA 合成路径直接绑定主深度缓冲，确保实体/武器/地形真实 3D 遮挡
        cfg.renderer.setCompositeMode(FXCompositeMode.VANILLA);
        cfg.renderer.setVertexSortingMode(RendererSetting.SortMode.DISTANCE);
        if (!cfg.renderer.getMaterials().isEmpty()) {
            MaterialSetting mat = cfg.renderer.getMaterials().get(0);
            mat.setRenderStateSource(MaterialSetting.RenderStateSource.CUSTOM);
            mat.setDepthTest(true);
            mat.setDepthMask(false);
            mat.setCull(false);
            // ALPHA 混合：在 Iris 光影的预乘累积管线中保留真实覆盖 Alpha，彻底解决光影下粒子几乎看不见的问题
            mat.setBlend(BlendMode.Preset.ALPHA.create());
        }

        // 平滑淡入 -> 缓和维持 -> 彻底淡出（消除进入与切出生硬感）
        applyFadeGradient(cfg, peakAlpha);
        return cfg;
    }

    private static void addBurst(ParticleConfig cfg, int time, int count) {
        EmissionSetting.Burst b = new EmissionSetting.Burst();
        b.time = time;
        b.cycles = 1;
        b.interval = 1;
        b.probability = 1.0F;
        b.setCount(NumberFunction.constant(Math.max(1, count)));
        cfg.emission.getBursts().add(b);
    }

    private static void applyFadeGradient(ParticleConfig cfg, float peakAlpha) {
        float peak = Math.max(0.25F, Math.min(0.96F, peakAlpha));
        GradientColor gc = new GradientColor();
        gc.getAP().clear();
        gc.addAlpha(0.00F, 0.00F);
        gc.addAlpha(0.16F, peak);
        gc.addAlpha(0.58F, peak * 0.74F);
        gc.addAlpha(1.00F, 0.00F);
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(new Gradient(gc));
    }

    /** 三段色温渐变 + 平滑淡入淡出（用于喷火从炽白/亮橙过渡到暗红消散） */
    private static void applyColorRamp(ParticleConfig cfg, int rgbStart, int rgbMid, int rgbEnd, float peakAlpha) {
        float peak = Math.max(0.25F, Math.min(0.96F, peakAlpha));
        GradientColor gc = new GradientColor();
        gc.getAP().clear();
        gc.addAlpha(0.00F, 0.00F);
        gc.addAlpha(0.12F, peak);
        gc.addAlpha(0.62F, peak * 0.78F);
        gc.addAlpha(1.00F, 0.00F);
        gc.getRgbP().clear();
        gc.addRGB(0.00F, ((rgbStart >> 16) & 0xFF) / 255.0F, ((rgbStart >> 8) & 0xFF) / 255.0F, (rgbStart & 0xFF) / 255.0F);
        gc.addRGB(0.42F, ((rgbMid >> 16) & 0xFF) / 255.0F, ((rgbMid >> 8) & 0xFF) / 255.0F, (rgbMid & 0xFF) / 255.0F);
        gc.addRGB(1.00F, ((rgbEnd >> 16) & 0xFF) / 255.0F, ((rgbEnd >> 8) & 0xFF) / 255.0F, (rgbEnd & 0xFF) / 255.0F);
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(new Gradient(gc));
    }

    private static void applySizeCurve(ParticleConfig cfg, float startFrac, float peakMul, float endFrac) {
        float upper = Math.max(0.1F, peakMul);
        float y0 = Math.max(0.0F, Math.min(1.0F, startFrac / upper));
        float yEnd = Math.max(0.0F, Math.min(1.0F, endFrac / upper));
        // 两段三次贝塞尔：0..0.22 柔顺胀开，0.22..1.00 优雅收束消隐
        ECBCurves curves = new ECBCurves(
                0.00F, y0,    0.07F, 0.85F, 0.14F, 1.00F, 0.22F, 1.00F,
                0.22F, 1.00F, 0.50F, 0.88F, 0.80F, 0.25F, 1.00F, yEnd
        );
        Curve sizeCurve = new Curve(0.0F, upper, 0.0F, upper, "lifetime", "size", curves);
        cfg.sizeOverLifetime.setEnable(true);
        cfg.sizeOverLifetime.setSize(new NumberFunction3(sizeCurve, sizeCurve.copy(), sizeCurve.copy()));
    }

    private static void applyDrag(ParticleConfig cfg, float friction, float gravity) {
        cfg.physics.setEnable(true);
        cfg.physics.setHasCollision(false);
        cfg.physics.setFriction(NumberFunction.constant(friction));
        cfg.physics.setGravity(NumberFunction.constant(gravity));
    }

    private static final class ConfiguredEmitter extends ParticleEmitter {
        private ConfiguredEmitter(ParticleConfig config) {
            super(config);
        }
    }

    private static int defaultRgb(VfxKind kind) {
        return switch (kind) {
            case SLASH_ARC_EMERALD, DASH_BLINK -> 0x4BFF95;
            case FROST_RING, ICE_SPIKE_ERUPT -> 0x5CF4FF;
            case GRAB_WARN_SPARK -> 0xFF1E38;
            case PARRY_SPARK -> 0xFFF4B8;
            default -> 0xFF5A10;
        };
    }
}
