package com.plumejade.lensouls.ncorp.client.vfx;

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
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Sphere;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleRendererSetting;
import com.lowdragmc.photon.client.gameobject.emitter.renderpipeline.FXCompositeMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * N公司2级员工专属 Photon 2 血浆与黏液飞溅隔离桥（彻底替代原版红石粒子）。
 * <p>
 * 仅本类直接引用 Photon 2 API；运行时若未安装 Photon 2 则静默跳过，由 {@code ncorp_plasma} 着色器层独立兜底。
 * 全部发射器采用 {@link FXCompositeMode#VANILLA} + {@link BlendMode.Preset#ALPHA} + 深度测试，完美兼容 Iris 光影。
 */
public final class NCorpPhotonBridge {

    private NCorpPhotonBridge() {}

    /** 二阶段假体破绽 / 受击 / 死亡：三层猩红黏稠血浆飞溅（高速拉伸血滴 + 黑红雾核 + 故障猩红裂片）。 */
    public static void plasmaBurst(Level level, Vec3 center, float scale) {
        if (level == null || center == null) return;
        try {
            float s = Math.max(0.6F, scale);
            List<ParticleEmitter> emitters = new ArrayList<>(3);

            // 1) 高速拉伸黏稠血滴（带拉伸拖尾与重力下坠感）
            ParticleConfig droplets = base(16, 0xFF1434, Math.round(32 * s) + 16);
            Sphere sp1 = new Sphere();
            sp1.setRadius(0.28F * s);
            droplets.shape.setShape(sp1);
            droplets.setStartSpeed(new RandomConstant(2.4F * s, 5.6F * s));
            droplets.setStartSize(new NumberFunction3(0.065F * s, 0.145F * s, 0.065F * s));
            droplets.physics.setEnable(true);
            droplets.physics.setGravity(NumberFunction.constant(1.35F));
            droplets.physics.setHasCollision(false);
            droplets.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
            droplets.renderer.setLengthScale(1.85F);
            droplets.renderer.setVelocityScale(2.5F);
            addBurst(droplets, Math.round(26 * s));
            applyPlasmaColor(droplets, 0xFF5C6E, 0xD80A26, 0x38020A);
            applyBurstSize(droplets, 1.15F);
            emitters.add(new ConfiguredEmitter(droplets));

            // 2) 黑红黏稠血雾核心（缓慢膨胀、凝血深红）
            ParticleConfig mist = base(22, 0x7A0416, Math.round(18 * s) + 12);
            Sphere sp2 = new Sphere();
            sp2.setRadius(0.35F * s);
            mist.shape.setShape(sp2);
            mist.setStartSpeed(new RandomConstant(0.45F * s, 1.35F * s));
            mist.setStartSize(new NumberFunction3(0.18F * s, 0.28F * s, 0.18F * s));
            mist.physics.setEnable(true);
            mist.physics.setGravity(NumberFunction.constant(0.18F));
            mist.physics.setHasCollision(false);
            addBurst(mist, Math.round(14 * s));
            applyPlasmaColor(mist, 0xB80822, 0x5C0310, 0x1A0105);
            applyBurstSize(mist, 1.35F);
            emitters.add(new ConfiguredEmitter(mist));

            // 3) 横向猩红裂环飞溅火花（高辨识度破绽闪环）
            ParticleConfig ring = base(12, 0xFF2242, Math.round(22 * s) + 12);
            Circle circle = new Circle();
            circle.setRadius(0.32F * s);
            circle.setRadiusThickness(0.25F);
            ring.shape.setShape(circle);
            ring.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
            ring.setStartSpeed(new RandomConstant(2.8F * s, 4.8F * s));
            ring.setStartSize(new NumberFunction3(0.055F * s, 0.11F * s, 0.055F * s));
            ring.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
            ring.renderer.setLengthScale(1.45F);
            ring.renderer.setVelocityScale(1.9F);
            addBurst(ring, Math.round(18 * s));
            applyPlasmaColor(ring, 0xFF9AA6, 0xFF1A3A, 0x6A0414);
            applyBurstSize(ring, 1.0F);
            emitters.add(new ConfiguredEmitter(ring));

            execute(level, center, emitters);
        } catch (LinkageError | RuntimeException ignored) {
            // 未装 Photon 2 时静默降级，由 ncorp_plasma 着色器层独立渲染
        }
    }

    /** 二阶段分裂黏液拉丝：在起止点与中段同步溅射拉伸血丝液滴。 */
    public static void slimeTendrilBurst(Level level, Vec3 from, Vec3 to, float intensity) {
        if (level == null || from == null || to == null) return;
        Vec3 mid = from.lerp(to, 0.5D);
        plasmaBurst(level, from, 0.72F * intensity);
        plasmaBurst(level, mid, 0.62F * intensity);
        plasmaBurst(level, to, 0.85F * intensity);
    }

    /** 相机快门白色灵魂微尘（替代旧版原版粒子）。 */
    public static void cameraFlash(Level level, Vec3 center, float scale) {
        if (level == null || center == null) return;
        try {
            float s = Math.max(0.7F, scale);
            ParticleConfig cfg = base(14, 0xFFF4F6, 36);
            Sphere sp = new Sphere();
            sp.setRadius(0.35F * s);
            cfg.shape.setShape(sp);
            cfg.setStartSpeed(new RandomConstant(1.2F, 3.2F));
            cfg.setStartSize(new NumberFunction3(0.05F, 0.10F, 0.05F));
            cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
            cfg.renderer.setLengthScale(1.5F);
            cfg.renderer.setVelocityScale(1.8F);
            addBurst(cfg, 18);
            applyPlasmaColor(cfg, 0xFFFFFF, 0xFFE4EA, 0xFF3A54);
            applyBurstSize(cfg, 1.0F);
            execute(level, center, List.of(new ConfiguredEmitter(cfg)));
        } catch (LinkageError | RuntimeException ignored) {
        }
    }

    private static void execute(Level level, Vec3 pos, List<ParticleEmitter> emitters) {
        FX fx = new FX();
        for (ParticleEmitter em : emitters) {
            fx.getFxData().objects().add(em);
        }
        BlockPos anchor = BlockPos.containing(pos.x, pos.y, pos.z);
        BlockEffectExecutor exec = new BlockEffectExecutor(fx, level, anchor);
        exec.setOffset(new Vector3f(
                (float) (pos.x - (anchor.getX() + 0.5D)),
                (float) (pos.y - (anchor.getY() + 0.5D)),
                (float) (pos.z - (anchor.getZ() + 0.5D))
        ));
        exec.setAllowMulti(true);
        exec.start();
    }

    private static ParticleConfig base(int life, int rgb, int maxParticles) {
        ParticleConfig cfg = new ParticleConfig();
        cfg.setDuration(life + 6);
        cfg.setLooping(false);
        cfg.setParallelUpdate(false);
        cfg.setStartLifetime(NumberFunction.constant(life));
        cfg.setStartColor(NumberFunction.color(0xFF000000 | (rgb & 0xFFFFFF)));
        cfg.setMaxParticles(Math.max(24, maxParticles));
        cfg.emission.setEmissionRate(NumberFunction.constant(0));
        cfg.emission.setEmissionMode(EmissionSetting.Mode.Exacting);
        cfg.renderer.setCompositeMode(FXCompositeMode.VANILLA);
        cfg.renderer.setVertexSortingMode(RendererSetting.SortMode.DISTANCE);
        if (!cfg.renderer.getMaterials().isEmpty()) {
            MaterialSetting mat = cfg.renderer.getMaterials().get(0);
            mat.setRenderStateSource(MaterialSetting.RenderStateSource.CUSTOM);
            mat.setBlend(BlendMode.Preset.ALPHA.create());
            mat.setDepthTest(true);
            mat.setDepthMask(false);
            mat.setCull(false);
        }
        return cfg;
    }

    private static void addBurst(ParticleConfig cfg, int count) {
        EmissionSetting.Burst burst = new EmissionSetting.Burst();
        burst.time = 0;
        burst.cycles = 1;
        burst.interval = 1;
        burst.probability = 1.0F;
        burst.setCount(NumberFunction.constant(Math.max(1, count)));
        cfg.emission.getBursts().add(burst);
    }

    private static void applyPlasmaColor(ParticleConfig cfg, int hiRgb, int midRgb, int darkRgb) {
        GradientColor gc = new GradientColor();
        gc.getAP().clear();
        gc.addAlpha(0.00F, 0.96F);
        gc.addAlpha(0.68F, 0.88F);
        gc.addAlpha(1.00F, 0.00F);
        gc.getRgbP().clear();
        gc.addRGB(0.00F, ((hiRgb >> 16) & 0xFF) / 255.0F, ((hiRgb >> 8) & 0xFF) / 255.0F, (hiRgb & 0xFF) / 255.0F);
        gc.addRGB(0.32F, ((midRgb >> 16) & 0xFF) / 255.0F, ((midRgb >> 8) & 0xFF) / 255.0F, (midRgb & 0xFF) / 255.0F);
        gc.addRGB(1.00F, ((darkRgb >> 16) & 0xFF) / 255.0F, ((darkRgb >> 8) & 0xFF) / 255.0F, (darkRgb & 0xFF) / 255.0F);
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(new Gradient(gc));
    }

    private static void applyBurstSize(ParticleConfig cfg, float peak) {
        float upper = Math.max(0.25F, peak);
        ECBCurves curves = new ECBCurves(
                0.00F, 0.65F, 0.08F, 1.00F, 0.22F, 1.00F, 0.72F, 0.88F,
                0.72F, 0.88F, 0.86F, 0.55F, 0.96F, 0.18F, 1.00F, 0.00F
        );
        Curve sizeCurve = new Curve(0.0F, upper, 0.0F, upper, "lifetime", "size", curves);
        cfg.sizeOverLifetime.setEnable(true);
        cfg.sizeOverLifetime.setSize(new NumberFunction3(sizeCurve, sizeCurve.copy(), sizeCurve.copy()));
    }

    private static final class ConfiguredEmitter extends ParticleEmitter {
        ConfiguredEmitter(ParticleConfig cfg) {
            super(cfg);
        }
    }
}
