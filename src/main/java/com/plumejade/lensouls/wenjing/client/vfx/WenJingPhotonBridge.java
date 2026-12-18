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

            execute(level,pos,emitters);
        } catch (LinkageError | RuntimeException ignored) {
            // Optional dependency. The geometry pass remains available.
        }
    }

    /** Short, non-looping paper dust and rising pinpricks with a continuous opacity envelope. */
    public static void ink(Level level, Vec3 pos, float size, int rgb) {
        try {
            List<ParticleEmitter> emitters = new ArrayList<>(2);
            for (int i=0;i<2;i++) {
                ParticleConfig cfg=base(i==0?18:30,0xffffff,36);
                Cylinder shape=new Cylinder();
                shape.setRadius(size*(i==0?.26f:.62f));
                cfg.shape.setShape(shape);
                cfg.setStartSpeed(new RandomConstant(.36f,i==0?2.6f:1.45f));
                cfg.setStartSize(new NumberFunction3(.035f*size,.12f*size,.035f*size));
                cfg.renderer.setRenderMode(ParticleRendererSetting.Mode.StretchedBillboard);
                cfg.renderer.setLengthScale(i==0?1.65f:.65f);
                cfg.renderer.setVelocityScale(.8f);
                addBurst(cfg,i==0?23:14);
                GradientColor wash=new GradientColor();
                wash.getAP().clear();wash.getRgbP().clear();
                wash.addAlpha(0,0);wash.addAlpha(.18f,.96f);wash.addAlpha(.52f,.74f);wash.addAlpha(1,0);
                wash.addRGB(0,1,1,1);
                wash.addRGB(.33f,((rgb>>16)&255)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f);
                wash.addRGB(1,.27f,.48f,.69f);
                cfg.colorOverLifetime.setEnable(true);
                cfg.colorOverLifetime.setColor(new Gradient(wash));
                applySteppedSize(cfg,1);
                emitters.add(new ConfiguredEmitter(cfg));
            }
            execute(level,pos,emitters);
        } catch (LinkageError | RuntimeException ignored) {
            // No Photon installed.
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

    private static List<ParticleEmitter> buildEmitters(WenJingVfxKind kind, float s, int rgb) {
        List<ParticleEmitter> list = new ArrayList<>(3);
        switch (kind) {
            case BLINK_BURST, GRAPPLE_SNAP_SPARK -> {
                Box box = new Box();
                box.setEmitFrom(Box.Type.Shell);
                list.add(burstVoxel(box, s * 0.35F, 0x00F0FF, 0xF0FFFF, 10, 20, 4.2F, 0.115F));
                list.add(ringVoxel(s * 0.45F, 0x00F0FF, 9, 16, 3.0F, 0.095F));
            }
            case WOLF_DASH_BURST -> {
                int mainRgb = rgb != 0 ? rgb : 0x9B4DFF;
                Box box = new Box();
                box.setEmitFrom(Box.Type.Shell);
                list.add(burstVoxel(box, s * 0.36F, mainRgb, 0xE6C8FF, 10, 18, 4.0F, 0.105F));
                list.add(ringVoxel(s * 0.48F, mainRgb, 0xE6C8FF, 9, 14, 2.8F, 0.088F));
            }
            case WOLF_SUMMON_SPIRIT -> {
                // 幽灵流光狼风魂召唤：Cylinder 上升紫白灵魂微尘（#9B4DFF/#D946EF -> #E6C8FF）+ 底部低速风环
                int mainRgb = rgb != 0 ? rgb : 0x9B4DFF;
                Cylinder cyl = new Cylinder();
                cyl.setRadius(Math.max(0.52F, s * 0.56F));
                list.add(pillarVoxel(cyl, mainRgb, 0xE6C8FF, 16, 20, 2.15F, 0.075F));
                list.add(ringVoxel(Math.max(0.56F, s * 0.62F), mainRgb, 0xE6C8FF, 12, 14, 1.65F, 0.072F));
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
                cyl.setRadius(Math.max(0.45F, s * 0.38F));
                list.add(pillarVoxel(cyl, 0x00F0FF, 0xF0FFFF, 10, 26, 8.4F, 0.135F));
                list.add(ringVoxel(Math.max(0.65F, s * 0.52F), 0xFFD426, 8, 18, 6.8F, 0.088F));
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
                // 精致全息层析打印细微青金光尘（取代旧版敷衍黄色大块粒子）
                Circle c = new Circle();
                c.setRadius(0.55F);
                c.setRadiusThickness(0.25F);
                list.add(burstVoxel(c, 0.85F, 0x00DCFF, 0xFFD426, 10, 10, 1.35F, 0.062F));
            }
            case HOLO_DECONSTRUCT -> {
                // 无人机解除构筑轻盈青金全息拆解微尘
                Sphere sp = new Sphere();
                sp.setRadius(0.42F);
                list.add(burstVoxel(sp, 0.72F, rgb, 0x9AF6FF, 12, 12, 1.15F, 0.056F));
            }
            case LIFESTEAL_SIPHON -> {
                Sphere sp = new Sphere();
                sp.setRadius(0.18F);
                list.add(burstVoxel(sp, 0.36F, 0xFF2848, 0xFFD426, 12, 8, 1.65F, 0.068F));
            }
            case BOLT_HIT_SPARK, GRAZE_SPARK -> {
                Sphere sp = new Sphere();
                sp.setRadius(0.14F);
                int hiRgb = isPurpleRgb(rgb) ? 0xE6C8FF : 0x7AEFFF;
                list.add(burstVoxel(sp, s * 0.22F, rgb, hiRgb, 8, kind == WenJingVfxKind.GRAZE_SPARK ? 6 : 12, 4.4F, 0.085F));
            }
            case SHIELD_SHATTER -> {
                Sphere sp = new Sphere();
                sp.setRadius(Math.max(0.9F, s * 0.65F));
                list.add(burstVoxel(sp, 0.85F, 0x00DCFF, 0xFFD426, 16, 36, 4.8F, 0.13F));
                list.add(ringVoxel(Math.max(0.95F, s * 0.72F), 0xFFD426, 14, 24, 3.8F, 0.11F));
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

    private static boolean isPurpleRgb(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return r >= 120 && b >= 160 && g <= Math.min(r, b) - 25;
    }

    private static ParticleEmitter ringVoxel(float radius, int rgb, int life, int count, float speed, float size) {
        return ringVoxel(radius, rgb, 0xF0FFFF, life, count, speed, size);
    }

    private static ParticleEmitter ringVoxel(float radius, int mainRgb, int hiRgb,
                                             int life, int count, float speed, float size) {
        ParticleConfig cfg = base(life, mainRgb, count + 12);
        Circle circle = new Circle();
        circle.setRadius(radius);
        circle.setRadiusThickness(0.15F);
        cfg.shape.setShape(circle);
        cfg.shape.setRotation(new NumberFunction3(90.0F, 0.0F, 0.0F));
        cfg.setStartSpeed(new RandomConstant(speed * 0.80F, speed * 1.10F));
        cfg.setStartSize(new NumberFunction3(size, size, size));
        addBurst(cfg, count);
        applySteppedColor(cfg, hiRgb, mainRgb);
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
