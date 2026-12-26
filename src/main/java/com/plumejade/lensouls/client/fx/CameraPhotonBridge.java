package com.plumejade.lensouls.client.fx;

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
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Circle;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cone;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.IShape;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Sphere;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleRendererSetting;
import com.lowdragmc.photon.client.gameobject.emitter.renderpipeline.FXCompositeMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 相机战斗反馈与能力特效专用 Photon 2 隔离桥。
 * <p>
 * 仅本类直接引用 {@code com.lowdragmc.photon.*}；未安装或版本不兼容时静默降级
 * （主视觉仍由 GLSL 核心着色器丝带/圆环独立承担）。
 * <p>
 * 遵循 Iris 兼容口径：{@link FXCompositeMode#VANILLA} + {@link BlendMode.Preset#ALPHA}
 * + {@code depthTest=true, depthMask=false, cull=false}，并通过寿命渐变与尺寸曲线实现平滑淡入淡出。
 */
public final class CameraPhotonBridge {

    private CameraPhotonBridge() {
    }

    /** 韧性核心受拍微粒爆发（按四态 + 要害配色与张力缩放）。 */
    public static void playToughnessBurst(Level level, Vec3 pos, byte hitKind, float scale, float power) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            float p = clamp(power, 0.4F, 1.8F);
            FX fx = new FX();
            switch (hitKind) {
                case 0 -> { // GRAY: restrained silver sparks
                    fx.getFxData().objects().add(sparks(0.13F * s, 0xDCE8F5, 8, 4, 2.4F * p, 0.048F * s, 0.68F));
                }
                case 1 -> { // GOLD
                    fx.getFxData().objects().add(sparks(0.22F * s, 0xFFF3B0, 13, 12, 4.6F * p, 0.075F * s, 0.92F));
                    fx.getFxData().objects().add(sparks(0.26F * s, 0xFFAE28, 15, 10, 3.8F * p, 0.064F * s, 0.88F));
                }
                case 2 -> { // BREAK: pure crimson burst (zero gold)
                    fx.getFxData().objects().add(sparks(0.28F * s, 0xFF223C, 20, 18, 5.6F * p, 0.088F * s, 0.96F));
                    fx.getFxData().objects().add(motes(0.36F * s, 0x9E0A1C, 24, 12, 2.4F, 0.096F * s, 0.80F, -0.02F));
                    fx.getFxData().objects().add(sparks(0.20F * s, 0xFFD8DC, 12, 8, 6.0F * p, 0.058F * s, 0.94F));
                }
                case 3 -> { // IMMUNE: amethyst rebound sparks (#A875F5 / #DEC5FF)
                    fx.getFxData().objects().add(sparks(0.16F * s, 0xA875F5, 11, 7, 2.9F, 0.054F * s, 0.82F));
                    fx.getFxData().objects().add(sparks(0.12F * s, 0xDEC5FF, 9, 4, 3.4F, 0.042F * s, 0.78F));
                }
                case 4 -> { // VITAL
                    fx.getFxData().objects().add(sparks(0.20F * s, 0xFF3355, 13, 12, 5.0F * p, 0.078F * s, 0.92F));
                    fx.getFxData().objects().add(sparks(0.14F * s, 0xFFE6EA, 10, 6, 5.6F * p, 0.054F * s, 0.90F));
                }
                default -> { // STUNNED_HIT (tiny faint red)
                    fx.getFxData().objects().add(sparks(0.14F * s, 0xFF4254, 9, 4, 2.0F, 0.045F * s, 0.62F));
                }
            }
            spawn(level, pos, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 破定红态持续过载微尘（终末地 A：稀疏上升赤红细电火花）。 */
    public static void playRedOverloadMotes(Level level, Vec3 center, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            Sphere shell = new Sphere();
            shell.setRadius(0.45F * s);
            shell.setRadiusThickness(0.32F);
            ParticleConfig cfg = base(14, 0xFF2840, 0.85F, 16);
            cfg.shape.setShape(shell);
            cfg.setStartSpeed(new RandomConstant(0.8F, 2.1F));
            float sz = clamp(0.050F * s, 0.036F, 0.095F);
            cfg.setStartSize(new NumberFunction3(sz, sz, sz));
            cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
            cfg.renderer.setLengthScale(1.6F);
            cfg.renderer.setVelocityScale(2.8F);
            addBurst(cfg, 0, 2);
            applyColorRamp(cfg, 0xFFE0E4, 0xFF2840, 0x8C0818, 0.86F);
            applySizeCurve(cfg, 0.35F, 1.0F, 0.0F);
            applyDrag(cfg, 0.90F, -0.04F);
            fx.getFxData().objects().add(new ConfiguredEmitter(cfg));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 元素活性常驻游离微光（配合 Joker 觉醒丝带，1~2 颗精致微粒）。 */
    public static void playElementRibbonMotes(Level level, Vec3 center, int rgb, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            fx.getFxData().objects().add(motes(0.48F * s, rgb, 18, 2, 1.1F, clamp(0.052F * s, 0.034F, 0.095F), 0.78F, -0.04F));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 命中点元素飞溅微粒（火/水/土/末影/弱点透镜）。 */
    public static void playElementHitSplash(Level level, Vec3 pos, int rgb, int elementId, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.0F);
            FX fx = new FX();
            switch (elementId) {
                case 0 -> { // FIRE
                    fx.getFxData().objects().add(sparks(0.18F * s, 0xFFD980, 12, 9, 4.4F, 0.068F * s, 0.92F));
                    fx.getFxData().objects().add(motes(0.24F * s, 0xFF5A1A, 16, 6, 2.2F, 0.072F * s, 0.80F, -0.06F));
                }
                case 1 -> { // WATER
                    fx.getFxData().objects().add(sparks(0.20F * s, 0xA8F2FF, 13, 10, 3.6F, 0.066F * s, 0.86F));
                    fx.getFxData().objects().add(motes(0.22F * s, 0x2FA8FF, 17, 5, 1.8F, 0.078F * s, 0.72F, 0.06F));
                }
                case 2 -> { // EARTH
                    fx.getFxData().objects().add(sparks(0.22F * s, 0xF5D28A, 12, 9, 3.8F, 0.068F * s, 0.88F));
                    fx.getFxData().objects().add(motes(0.25F * s, 0x9C7238, 16, 5, 2.1F, 0.070F * s, 0.74F, 0.10F));
                }
                case 3 -> { // ENDER
                    fx.getFxData().objects().add(sparks(0.20F * s, 0xD89CFF, 13, 9, 3.5F, 0.064F * s, 0.88F));
                    fx.getFxData().objects().add(motes(0.28F * s, 0x521899, 18, 6, 1.4F, 0.080F * s, 0.72F, -0.02F));
                }
                default -> { // WEAKNESS_LENS
                    fx.getFxData().objects().add(sparks(0.14F * s, 0xC8DCE8, 10, 6, 3.2F, 0.052F * s, 0.82F));
                }
            }
            spawn(level, pos, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 镜魂挥刀拖尾星火。 */
    public static void playSoulBladeSparks(Level level, Vec3 pos, Vec3 dir, int rgb, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.6F, 2.4F);
            FX fx = new FX();
            Cone cone = new Cone();
            cone.setRadius(0.16F * s);
            cone.setAngle(26.0F);
            ParticleConfig cfg = base(10, rgb, 0.88F, 18);
            cfg.shape.setShape(cone);
            cfg.setStartSpeed(new RandomConstant(2.4F, 5.2F));
            float sz = clamp(0.054F * s, 0.036F, 0.085F);
            cfg.setStartSize(new NumberFunction3(sz, sz, sz));
            cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
            cfg.renderer.setLengthScale(1.6F);
            cfg.renderer.setVelocityScale(2.8F);
            addBurst(cfg, 0, 7);
            applyColorRamp(cfg, 0xFFFFFF, rgb, lerpRgb(rgb, 0x101018, 0.5F), 0.88F);
            applySizeCurve(cfg, 0.4F, 1.0F, 0.0F);
            applyDrag(cfg, 0.87F, 0.02F);
            fx.getFxData().objects().add(new ConfiguredEmitter(cfg));
            spawn(level, pos, fx, aimUpToVec(dir));
        } catch (Throwable ignored) {
        }
    }

    /** 镜魂 DoT 持续态目标身周微粒。 */
    public static void playSoulDotMotes(Level level, Vec3 center, int rgb, int elementId, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            float grav = switch (elementId) {
                case 0 -> -0.07F; // FIRE rise
                case 1 -> 0.02F;  // WATER frost drift
                case 2 -> 0.06F;  // EARTH settle
                default -> -0.03F; // ENDER void drift
            };
            FX fx = new FX();
            fx.getFxData().objects().add(motes(0.42F * s, rgb, 18, 2, 1.1F, clamp(0.058F * s, 0.038F, 0.11F), 0.78F, grav));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 药水滤镜施加：保留高饱和药水主色的上升镀膜珠光微尘（不漂白发灰）。 */
    public static void playFilterCoatingMotes(Level level, Vec3 center, int rgb, float scale) {
        if (level == null || center == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            int hiCol = lerpRgb(rgb, 0xFFFFFF, 0.45F);
            int deepCol = lerpRgb(rgb, 0x080C12, 0.52F);

            ParticleConfig coating = base(22, rgb, 0.84F, 18);
            Sphere shell = new Sphere();
            shell.setRadius(0.46F * s);
            shell.setRadiusThickness(0.42F);
            coating.shape.setShape(shell);
            coating.setStartSpeed(new RandomConstant(0.45F, 1.35F));
            float sz = clamp(0.064F * s, 0.042F, 0.115F);
            coating.setStartSize(new NumberFunction3(sz, sz, sz));
            addBurst(coating, 0, 9);
            applyColorRamp(coating, hiCol, rgb, deepCol, 0.84F);
            applySizeCurve(coating, 0.30F, 1.15F, 0.0F);
            applyDrag(coating, 0.93F, -0.075F);
            fx.getFxData().objects().add(new ConfiguredEmitter(coating));

            fx.getFxData().objects().add(sparks(0.30F * s, hiCol, 12, 5, 1.7F,
                    clamp(0.040F * s, 0.028F, 0.075F), 0.74F));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 元素抑制：抽干褪色的微尘向内收敛。 */
    public static void playSuppressDrainMotes(Level level, Vec3 center, int rgb, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            ParticleConfig cfg = base(16, rgb, 0.80F, 24);
            Sphere shell = new Sphere();
            shell.setRadius(0.62F * s);
            shell.setRadiusThickness(0.18F);
            cfg.shape.setShape(shell);
            cfg.setStartSpeed(new RandomConstant(-2.4F, -1.2F));
            float sz = clamp(0.060F * s, 0.040F, 0.11F);
            cfg.setStartSize(new NumberFunction3(sz, sz, sz));
            addBurst(cfg, 0, 10);
            applyColorRamp(cfg, rgb, 0x90949C, 0x4A4E56, 0.82F);
            applySizeCurve(cfg, 0.9F, 1.0F, 0.05F);
            applyDrag(cfg, 0.92F, 0.0F);
            fx.getFxData().objects().add(new ConfiguredEmitter(cfg));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 时间定格入场星火爆发（与破定红态同构的纯冰蓝爆发）。 */
    public static void playTimeStopFreezeBurst(Level level, Vec3 pos, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            fx.getFxData().objects().add(sparks(0.28F * s, 0x28AEFF, 20, 16, 5.4F, 0.084F * s, 0.94F));
            fx.getFxData().objects().add(motes(0.36F * s, 0x0C48B8, 24, 10, 2.2F, 0.092F * s, 0.78F, -0.02F));
            fx.getFxData().objects().add(sparks(0.20F * s, 0xDCF8FF, 12, 8, 5.8F, 0.056F * s, 0.92F));
            spawn(level, pos, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 时间定格蓝态持续微尘（与破定红态 {@link #playRedOverloadMotes} 同构：稀疏上升冰蓝细电火花）。 */
    public static void playBlueOverloadMotes(Level level, Vec3 center, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            Sphere shell = new Sphere();
            shell.setRadius(0.45F * s);
            shell.setRadiusThickness(0.32F);
            ParticleConfig cfg = base(14, 0x2CAEFF, 0.85F, 16);
            cfg.shape.setShape(shell);
            cfg.setStartSpeed(new RandomConstant(0.8F, 2.1F));
            float sz = clamp(0.050F * s, 0.036F, 0.095F);
            cfg.setStartSize(new NumberFunction3(sz, sz, sz));
            cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
            cfg.renderer.setLengthScale(1.6F);
            cfg.renderer.setVelocityScale(2.8F);
            addBurst(cfg, 0, 2);
            applyColorRamp(cfg, 0xE0F8FF, 0x2CAEFF, 0x0A3C9C, 0.86F);
            applySizeCurve(cfg, 0.35F, 1.0F, 0.0F);
            applyDrag(cfg, 0.90F, -0.04F);
            fx.getFxData().objects().add(new ConfiguredEmitter(cfg));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 时间定格：目标周围几乎静止的冷银霜尘。 */
    public static void playTimeStopStasisMotes(Level level, Vec3 center, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            fx.getFxData().objects().add(motes(0.68F * s, 0xD8EEFF, 28, 2, 0.18F, clamp(0.048F * s, 0.032F, 0.095F), 0.70F, 0.0F));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 时间定格被拒：半成型时计碎裂成冰蓝玻璃屑。 */
    public static void playTimeStopShatter(Level level, Vec3 center, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.0F);
            FX fx = new FX();
            fx.getFxData().objects().add(sparks(0.28F * s, 0x9EE2FF, 15, 12, 3.8F, clamp(0.068F * s, 0.044F, 0.12F), 0.88F));
            fx.getFxData().objects().add(motes(0.32F * s, 0xE8F6FF, 18, 6, 1.9F, clamp(0.056F * s, 0.038F, 0.10F), 0.74F, 0.06F));
            spawn(level, center, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 夺魂索命（兼容旧 4 参签名）。 */
    public static void playSoulSeverWisps(Level level, Vec3 center, boolean success, float scale) {
        playSoulSeverWisps(level, center, new Vec3(0.0, 1.0, 0.0), success, scale);
    }

    /** 夺魂索命触发瞬间：成功三层苍翠玉焰（定向流萤 + 断脉星屑 + 慢浮魂絮）；失败两层淡紫拒魂薄絮。 */
    public static void playSoulSeverWisps(Level level, Vec3 center, Vec3 pullDir, boolean success, float scale) {
        if (level == null || center == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            Vec3 driftDir = (pullDir != null && pullDir.lengthSqr() > 1.0E-5)
                    ? pullDir.normalize().scale(0.82).add(0.0, 0.57, 0.0).normalize()
                    : new Vec3(0.0, 1.0, 0.0);

            if (success) {
                // 1) 沿离体剥离方向舒展的苍翠流萤长尾（带方向感，不冲镜头）
                FX streamFx = new FX();
                Cone cone = new Cone();
                cone.setRadius(0.22F * s);
                cone.setAngle(28.0F);
                ParticleConfig stream = base(24, 0x56E6B0, 0.86F, 28);
                stream.shape.setShape(cone);
                stream.setStartSpeed(new RandomConstant(1.4F * (0.75F + 0.25F * s), 3.1F * (0.75F + 0.25F * s)));
                float sSz = clamp(0.056F * s, 0.038F, 0.11F);
                stream.setStartSize(new NumberFunction3(sSz, sSz, sSz));
                stream.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
                stream.renderer.setLengthScale(1.85F);
                stream.renderer.setVelocityScale(2.6F);
                addBurst(stream, 2, 14);
                applyColorRamp(stream, 0xE6FFF4, 0x4CE2AC, 0x0F5C4E, 0.86F);
                applySizeCurve(stream, 0.25F, 1.05F, 0.0F);
                applyDrag(stream, 0.90F, -0.05F);
                streamFx.getFxData().objects().add(new ConfiguredEmitter(stream));
                spawn(level, center, streamFx, aimUpToVec(driftDir));

                // 2) 胸口断脉玉星 + 慢浮幽冥青絮
                FX burstFx = new FX();
                ParticleConfig ringSparks = base(14, 0xB8FFE2, 0.88F, 20);
                Circle ringShape = new Circle();
                ringShape.setRadius(0.26F * s);
                ringShape.setRadiusThickness(0.30F);
                ringSparks.shape.setShape(ringShape);
                ringSparks.setStartSpeed(new RandomConstant(1.6F, 3.0F));
                float rSz = clamp(0.044F * s, 0.030F, 0.085F);
                ringSparks.setStartSize(new NumberFunction3(rSz, rSz, rSz));
                ringSparks.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
                ringSparks.renderer.setLengthScale(1.35F);
                ringSparks.renderer.setVelocityScale(2.0F);
                addBurst(ringSparks, 1, 8);
                applyColorRamp(ringSparks, 0xF4FFFA, 0x62EAB8, 0x186E5C, 0.88F);
                applySizeCurve(ringSparks, 0.40F, 1.0F, 0.0F);
                applyDrag(ringSparks, 0.88F, -0.02F);
                burstFx.getFxData().objects().add(new ConfiguredEmitter(ringSparks));

                ParticleConfig mist = base(28, 0x3AC89A, 0.62F, 22);
                Sphere mistSphere = new Sphere();
                mistSphere.setRadius(0.42F * s);
                mistSphere.setRadiusThickness(0.45F);
                mist.shape.setShape(mistSphere);
                mist.setStartSpeed(new RandomConstant(0.35F, 1.05F));
                float mSz = clamp(0.092F * s, 0.056F, 0.165F);
                mist.setStartSize(new NumberFunction3(mSz, mSz, mSz));
                addBurst(mist, 0, 10);
                applyColorRamp(mist, 0xB8FFE4, 0x32C696, 0x0B443A, 0.62F);
                applySizeCurve(mist, 0.35F, 1.25F, 0.0F);
                applyDrag(mist, 0.94F, -0.06F);
                burstFx.getFxData().objects().add(new ConfiguredEmitter(mist));
                spawn(level, center, burstFx, null);
            } else {
                // 失败：两层短促紫罗兰拒魂薄絮 + 极少微星
                FX failFx = new FX();
                ParticleConfig mist = base(16, 0x9B76CC, 0.66F, 18);
                Sphere shell = new Sphere();
                shell.setRadius(0.38F * s);
                shell.setRadiusThickness(0.35F);
                mist.shape.setShape(shell);
                mist.setStartSpeed(new RandomConstant(0.45F, 1.25F));
                float sz = clamp(0.078F * s, 0.048F, 0.14F);
                mist.setStartSize(new NumberFunction3(sz, sz, sz));
                addBurst(mist, 0, 9);
                applyColorRamp(mist, 0xE8D8FC, 0x9B72CE, 0x452D6B, 0.66F);
                applySizeCurve(mist, 0.40F, 1.10F, 0.0F);
                applyDrag(mist, 0.91F, -0.015F);
                failFx.getFxData().objects().add(new ConfiguredEmitter(mist));

                failFx.getFxData().objects().add(sparks(0.24F * s, 0xD8BDF8, 10, 5, 2.2F,
                        clamp(0.040F * s, 0.028F, 0.075F), 0.72F));
                spawn(level, center, failFx, null);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 夺魂索命成功：离体命魂在半空悬停剥离 / 化烟归寂时逸散的苍翠玉火余烬。 */
    public static void playSoulSeverOrbTrail(Level level, Vec3 orbPos, float scale, boolean finalDissipate) {
        if (level == null || orbPos == null) return;
        try {
            float s = clamp(scale, 0.55F, 3.2F);
            FX fx = new FX();
            int count = finalDissipate ? 12 : 7;
            int life = finalDissipate ? 26 : 20;
            ParticleConfig embers = base(life, 0x62EBB8, finalDissipate ? 0.84F : 0.74F, count + 10);
            Sphere sp = new Sphere();
            sp.setRadius((finalDissipate ? 0.34F : 0.24F) * s);
            sp.setRadiusThickness(0.55F);
            embers.shape.setShape(sp);
            embers.setStartSpeed(new RandomConstant(0.30F, finalDissipate ? 1.35F : 0.85F));
            float sz = clamp((finalDissipate ? 0.064F : 0.054F) * s, 0.036F, 0.12F);
            embers.setStartSize(new NumberFunction3(sz, sz, sz));
            addBurst(embers, 0, count);
            applyColorRamp(embers, 0xEEFFF8, 0x4CE2AC, 0x0E5246, finalDissipate ? 0.84F : 0.74F);
            applySizeCurve(embers, 0.28F, 1.15F, 0.0F);
            applyDrag(embers, 0.94F, -0.075F);
            fx.getFxData().objects().add(new ConfiguredEmitter(embers));

            if (finalDissipate) {
                ParticleConfig wisps = base(28, 0x269E7C, 0.52F, 14);
                Sphere wsp = new Sphere();
                wsp.setRadius(0.30F * s);
                wsp.setRadiusThickness(0.60F);
                wisps.shape.setShape(wsp);
                wisps.setStartSpeed(new RandomConstant(0.18F, 0.65F));
                float wsz = clamp(0.105F * s, 0.065F, 0.18F);
                wisps.setStartSize(new NumberFunction3(wsz, wsz, wsz));
                addBurst(wisps, 0, 6);
                applyColorRamp(wisps, 0x9EFFDC, 0x28A682, 0x093A32, 0.52F);
                applySizeCurve(wisps, 0.40F, 1.30F, 0.0F);
                applyDrag(wisps, 0.95F, -0.085F);
                fx.getFxData().objects().add(new ConfiguredEmitter(wisps));
            }
            spawn(level, orbPos, fx, null);
        } catch (Throwable ignored) {
        }
    }

    /** 引力枪射击出膛微粒。 */
    public static void playGravityShotMotes(Level level, Vec3 pos, Vec3 dir, int rgb) {
        if (level == null) return;
        try {
            FX fx = new FX();
            Cone cone = new Cone();
            cone.setRadius(0.08F);
            cone.setAngle(18.0F);
            ParticleConfig cfg = base(10, rgb, 0.88F, 16);
            cfg.shape.setShape(cone);
            cfg.setStartSpeed(new RandomConstant(2.8F, 5.4F));
            cfg.setStartSize(new NumberFunction3(0.052F, 0.052F, 0.052F));
            cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
            cfg.renderer.setLengthScale(1.6F);
            cfg.renderer.setVelocityScale(2.8F);
            addBurst(cfg, 0, 7);
            applyColorRamp(cfg, 0xE6FBFF, rgb, 0x2088A8, 0.88F);
            applySizeCurve(cfg, 0.45F, 1.0F, 0.0F);
            applyDrag(cfg, 0.88F, 0.0F);
            fx.getFxData().objects().add(new ConfiguredEmitter(cfg));
            spawn(level, pos, fx, aimUpToVec(dir));
        } catch (Throwable ignored) {
        }
    }

    /** 引力牵引光束沿线微尘。 */
    public static void playGravityTetherMotes(Level level, Vec3 pos, float scale) {
        if (level == null) return;
        try {
            float s = clamp(scale, 0.6F, 2.5F);
            FX fx = new FX();
            fx.getFxData().objects().add(motes(0.18F * s, 0x9EF0FF, 14, 2, 0.65F, 0.044F, 0.72F, 0.0F));
            spawn(level, pos, fx, null);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    //  内部工具
    // ------------------------------------------------------------------

    private static void spawn(Level level, Vec3 pos, FX fx, Quaternionf rotation) {
        if (fx.getFxData().objects().isEmpty()) return;
        BlockPos anchor = BlockPos.containing(pos.x, pos.y, pos.z);
        BlockEffectExecutor executor = new BlockEffectExecutor(fx, level, anchor);
        executor.setOffset(new Vector3f(
                (float) (pos.x - (anchor.getX() + 0.5D)),
                (float) (pos.y - (anchor.getY() + 0.5D)),
                (float) (pos.z - (anchor.getZ() + 0.5D))
        ));
        if (rotation != null) {
            executor.setRotation(rotation);
        }
        executor.setAllowMulti(true);
        executor.start();
    }

    private static ParticleEmitter sparks(float radius, int rgb, int life, int count,
                                          float speed, float size, float peakAlpha) {
        ParticleConfig cfg = base(life, rgb, peakAlpha, Math.max(12, count + 8));
        Sphere sphere = new Sphere();
        sphere.setRadius(radius);
        sphere.setRadiusThickness(0.45F);
        cfg.shape.setShape(sphere);
        cfg.setStartSpeed(new RandomConstant(speed * 0.55F, speed * 1.15F));
        float sz = clamp(size, 0.028F, 0.16F);
        cfg.setStartSize(new NumberFunction3(sz, sz, sz));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(1.55F);
        cfg.renderer.setVelocityScale(3.0F);
        addBurst(cfg, 0, count);
        applySizeCurve(cfg, 0.30F, 1.0F, 0.0F);
        applyDrag(cfg, 0.87F, 0.03F);
        return new ConfiguredEmitter(cfg);
    }

    private static ParticleEmitter motes(float radius, int rgb, int life, int count,
                                         float speed, float size, float peakAlpha, float gravity) {
        ParticleConfig cfg = base(life, rgb, peakAlpha, Math.max(10, count + 8));
        Sphere sphere = new Sphere();
        sphere.setRadius(radius);
        sphere.setRadiusThickness(0.50F);
        cfg.shape.setShape(sphere);
        cfg.setStartSpeed(new RandomConstant(speed * 0.45F, speed * 1.15F));
        float sz = clamp(size, 0.028F, 0.18F);
        cfg.setStartSize(new NumberFunction3(sz, sz, sz));
        addBurst(cfg, 0, count);
        applySizeCurve(cfg, 0.28F, 1.05F, 0.0F);
        applyDrag(cfg, 0.92F, gravity);
        return new ConfiguredEmitter(cfg);
    }

    private static ParticleConfig base(int life, int rgb, float peakAlpha, int maxParticles) {
        ParticleConfig cfg = new ParticleConfig();
        int dur = Math.max(6, life);
        cfg.setDuration(dur);
        cfg.setLooping(false);
        cfg.setParallelUpdate(false);
        cfg.setMaxParticles(Math.max(12, Math.min(64, maxParticles)));
        int minLife = Math.max(5, (int) (dur * 0.60F));
        int maxLife = Math.max(minLife + 2, (int) (dur * 0.98F));
        cfg.setStartLifetime(new RandomConstant(minLife, maxLife));
        cfg.setStartColor(NumberFunction.color((rgb & 0xFFFFFF) | 0xFF000000));
        cfg.emission.setEmissionRate(NumberFunction.constant(0.0F));
        cfg.emission.setEmissionMode(EmissionSetting.Mode.Exacting);

        cfg.renderer.setCompositeMode(FXCompositeMode.VANILLA);
        cfg.renderer.setVertexSortingMode(RendererSetting.SortMode.DISTANCE);
        if (!cfg.renderer.getMaterials().isEmpty()) {
            MaterialSetting mat = cfg.renderer.getMaterials().get(0);
            mat.setRenderStateSource(MaterialSetting.RenderStateSource.CUSTOM);
            mat.setDepthTest(true);
            mat.setDepthMask(false);
            mat.setCull(false);
            mat.setBlend(BlendMode.Preset.ALPHA.create());
        }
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
        float peak = clamp(peakAlpha, 0.20F, 0.95F);
        GradientColor gc = new GradientColor();
        gc.getAP().clear();
        gc.addAlpha(0.00F, 0.00F);
        gc.addAlpha(0.18F, peak);
        gc.addAlpha(0.58F, peak * 0.72F);
        gc.addAlpha(1.00F, 0.00F);
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(new Gradient(gc));
    }

    private static void applyColorRamp(ParticleConfig cfg, int rgbStart, int rgbMid, int rgbEnd, float peakAlpha) {
        float peak = clamp(peakAlpha, 0.20F, 0.95F);
        GradientColor gc = new GradientColor();
        gc.getAP().clear();
        gc.addAlpha(0.00F, 0.00F);
        gc.addAlpha(0.14F, peak);
        gc.addAlpha(0.60F, peak * 0.74F);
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
        float y0 = clamp(startFrac / upper, 0.0F, 1.0F);
        float yEnd = clamp(endFrac / upper, 0.0F, 1.0F);
        ECBCurves curves = new ECBCurves(
                0.00F, y0,    0.08F, 0.85F, 0.16F, 1.00F, 0.24F, 1.00F,
                0.24F, 1.00F, 0.52F, 0.86F, 0.80F, 0.24F, 1.00F, yEnd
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

    private static Quaternionf aimUpToVec(Vec3 dir) {
        if (dir == null || dir.lengthSqr() < 1.0E-6D) return new Quaternionf();
        Vector3f v = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
        return new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), v);
    }

    private static int lerpRgb(int c0, int c1, float t) {
        float k = clamp(t, 0.0F, 1.0F);
        int r = Math.round(((c0 >> 16) & 0xFF) * (1.0F - k) + ((c1 >> 16) & 0xFF) * k);
        int g = Math.round(((c0 >> 8) & 0xFF) * (1.0F - k) + ((c1 >> 8) & 0xFF) * k);
        int b = Math.round((c0 & 0xFF) * (1.0F - k) + (c1 & 0xFF) * k);
        return (r << 16) | (g << 8) | b;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static final class ConfiguredEmitter extends ParticleEmitter {
        private ConfiguredEmitter(ParticleConfig config) {
            super(config);
        }
    }
}
