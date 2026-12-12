package com.plumejade.lensouls.wenjing.client.vfx;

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
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cylinder;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Sphere;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleRendererSetting;
import com.lowdragmc.photon.client.gameobject.emitter.renderpipeline.FXCompositeMode;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 文镜专属 Photon 2 卡通体素特效隔离桥（严格遵守：仅本类直接引用 Photon 2 API；缺失时静默降级至纯程序绘制）。
 * <p>
 * 卡通体素化调优：
 * <ul>
 *   <li>{@link FXCompositeMode#VANILLA} + {@link BlendMode.Preset#ALPHA} + 真实深度测试，保证 Iris 光影下高饱和自发光可见；</li>
 *   <li>严锁四色高饱和色板（#00F0FF 主青 / #FFD426 明金 / #F0FFFF 内核白 / #FF1E42 猩红），用硬切阶梯缩放与色块跳变替代软边渐淡。</li>
 * </ul>
 */
public final class WenJingPhotonBridge {

    private WenJingPhotonBridge() {
    }

    public static void play(Level level, Vec3 pos, WenJingVfxKind kind, float scale, int rgb) {
        if (level == null) return;
        try {
            List<ParticleEmitter> emitters = buildEmitters(kind, Math.max(0.4F, scale), rgb != 0 ? (rgb & 0xFFFFFF) : 0x00F0FF);
            if (emitters.isEmpty()) return;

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
        } catch (Throwable ignored) {
            // 运行期无 Photon 2 或版本差异时自动静默降级，由 WenJingWorldVfx 几何体素层兜底
        }
    }

    private static List<ParticleEmitter> buildEmitters(WenJingVfxKind kind, float s, int rgb) {
        List<ParticleEmitter> list = new ArrayList<>(3);
        switch (kind) {
            case BLINK_BURST, GRAPPLE_SNAP_SPARK, WOLF_DASH_BURST -> {
                Box box = new Box();
                box.setEmitFrom(Box.Type.Shell);
                list.add(burstVoxel(box, s * 0.35F, 0x00F0FF, 0xF0FFFF, 10, 20, 4.2F, 0.115F));
                list.add(ringVoxel(s * 0.45F, 0x00F0FF, 9, 16, 3.0F, 0.095F));
            }
            case RED_DANGER_FLASH -> {
                Sphere sp = new Sphere();
                sp.setRadius(0.18F);
                list.add(burstVoxel(sp, 0.25F, 0xFF1E42, 0xFFFFFF, 9, 22, 5.2F, 0.11F));
            }
            case EXECUTION_BEAM_RIPPLE, RAILGUN_BEAM -> {
                list.add(ringVoxel(Math.max(0.60F, s * 0.45F), 0x00F0FF, 12, 26, 4.2F, 0.13F));
                list.add(burstVoxel(new Sphere(), 0.30F, 0xF0FFFF, kind == WenJingVfxKind.EXECUTION_BEAM_RIPPLE ? 0xFF1E42 : 0x00F0FF, 11, 20, 5.8F, 0.10F));
            }
            case RUNE_PILLAR_ERUPT -> {
                Cylinder cyl = new Cylinder();
                cyl.setRadius(Math.max(0.50F, s * 0.42F));
                list.add(pillarVoxel(cyl, 0x00F0FF, 0xF0FFFF, 16, 30, 6.2F, 0.145F));
                list.add(ringVoxel(Math.max(0.70F, s * 0.58F), 0xFFD426, 14, 24, 3.4F, 0.115F));
            }
            case METEOR_SHOCKWAVE, PHASE_BURST -> {
                list.add(ringVoxel(Math.max(0.95F, s * 0.44F), 0x00F0FF, 20, 44, 5.6F, 0.17F));
                list.add(ringVoxel(Math.max(0.70F, s * 0.34F), 0xFFD426, 18, 34, 4.4F, 0.145F));
                list.add(burstVoxel(new Sphere(), 0.50F, 0xF0FFFF, rgb, 18, 34, 6.8F, 0.125F));
            }
            case OVERLOAD_SPARKS -> {
                list.add(burstVoxel(new Sphere(), 0.38F, 0xFFD426, 0x00F0FF, 14, 30, 5.8F, 0.115F));
                list.add(burstVoxel(new Sphere(), 0.25F, 0xF0FFFF, 0xFF1E42, 11, 18, 5.0F, 0.095F));
            }
            case HOLO_WIREFRAME_BUILD -> {
                Box box = new Box();
                box.setEmitFrom(Box.Type.Edge);
                list.add(burstVoxel(box, 0.55F, 0xFFD426, 0x00F0FF, 12, 22, 1.8F, 0.095F));
            }
            default -> {
            }
        }
        return list;
    }

    private static ParticleEmitter burstVoxel(com.lowdragmc.photon.client.gameobject.emitter.data.shape.IShape shape,
                                              float scale, int primaryRgb, int hiRgb,
                                              int life, int count, float speed, float size) {
        ParticleConfig cfg = base(life, primaryRgb, count + 12);
        cfg.shape.setShape(shape);
        cfg.shape.setScale(new NumberFunction3(scale, scale, scale));
        cfg.setStartSpeed(new RandomConstant(speed * 0.65F, speed * 1.15F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(1.35F);
        cfg.renderer.setVelocityScale(2.4F);
        addBurst(cfg, count);
        applySteppedColor(cfg, hiRgb, primaryRgb);
        applySteppedSize(cfg, 1.0F);
        return new ConfiguredEmitter(cfg);
    }

    private static ParticleEmitter ringVoxel(float radius, int rgb, int life, int count, float speed, float size) {
        ParticleConfig cfg = base(life, rgb, count + 12);
        Circle circle = new Circle();
        circle.setRadius(radius);
        circle.setRadiusThickness(0.15F);
        cfg.shape.setShape(circle);
        cfg.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
        cfg.setStartSpeed(new RandomConstant(speed * 0.80F, speed * 1.10F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        addBurst(cfg, count);
        applySteppedColor(cfg, 0xF0FFFF, rgb);
        applySteppedSize(cfg, 1.25F);
        return new ConfiguredEmitter(cfg);
    }

    private static ParticleEmitter pillarVoxel(Cylinder cyl, int primaryRgb, int hiRgb,
                                               int life, int count, float speed, float size) {
        ParticleConfig cfg = base(life, primaryRgb, count + 24);
        cfg.shape.setShape(cyl);
        cfg.setStartSpeed(new RandomConstant(speed * 0.7F, speed * 1.2F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
        cfg.renderer.setLengthScale(2.0F);
        cfg.renderer.setVelocityScale(3.0F);
        addBurst(cfg, count);
        applySteppedColor(cfg, hiRgb, primaryRgb);
        applySteppedSize(cfg, 1.15F);
        return new ConfiguredEmitter(cfg);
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

    /** 2~3 段高饱和色块跳变（纯白内芯 -> 高饱和主青/明金 -> 硬切消失） */
    private static void applySteppedColor(ParticleConfig cfg, int hiRgb, int mainRgb) {
        GradientColor gc = new GradientColor();
        gc.getAP().clear();
        gc.addAlpha(0.00F, 0.96F);
        gc.addAlpha(0.75F, 0.90F);
        gc.addAlpha(1.00F, 0.00F);
        gc.getRgbP().clear();
        gc.addRGB(0.00F, ((hiRgb >> 16) & 0xFF) / 255.0F, ((hiRgb >> 8) & 0xFF) / 255.0F, (hiRgb & 0xFF) / 255.0F);
        gc.addRGB(0.35F, ((mainRgb >> 16) & 0xFF) / 255.0F, ((mainRgb >> 8) & 0xFF) / 255.0F, (mainRgb & 0xFF) / 255.0F);
        gc.addRGB(1.00F, ((mainRgb >> 16) & 0xFF) / 255.0F, ((mainRgb >> 8) & 0xFF) / 255.0F, (mainRgb & 0xFF) / 255.0F);
        cfg.colorOverLifetime.setEnable(true);
        cfg.colorOverLifetime.setColor(new Gradient(gc));
    }

    /** 卡通快入定格 + 末 20% 迅速坍缩的顿挫缩放曲线 */
    private static void applySteppedSize(ParticleConfig cfg, float peak) {
        float upper = Math.max(0.2F, peak);
        ECBCurves curves = new ECBCurves(
                0.00F, 0.85F, 0.05F, 1.00F, 0.12F, 1.00F, 0.78F, 1.00F,
                0.78F, 1.00F, 0.88F, 0.80F, 0.95F, 0.25F, 1.00F, 0.00F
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
