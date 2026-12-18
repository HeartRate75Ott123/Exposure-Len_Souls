package com.plumejade.lensouls.wenjing.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingWorldVfx;
import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 文镜辅助实体渲染器：
 * <ul>
 *   <li>{@link PhantomWolfRenderer}：将全骨骼三态姿态几何烘焙提交给 {@code WenJingWorldVfx} 的
 *       {@code AFTER_LEVEL} 管线用 {@code wenjing_holo_ghost} 渲染，<b>原生与所有 Iris 光影 100% 清晰可见</b>，
 *       并完整支持出生扫描实体化、寿命上浮消融与击杀全息崩解动画！</li>
 *   <li>{@link NoopRenderer}：弹幕控制器、纯着色器光弹与延时判定区（统一在 AFTER_LEVEL GLSL 管线批处理绘制）</li>
 * </ul>
 */
public final class WenJingSubRenderers {

    private static final ResourceLocation WHITE_TEX = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private WenJingSubRenderers() {
    }

    public static final class PhantomWolfRenderer extends EntityRenderer<PhantomWolfEntity> {

        private final ModelPart wolfRoot;

        public PhantomWolfRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
            this.wolfRoot = ctx.bakeLayer(ModelLayers.WOLF);
            this.shadowRadius = 0.0F;
        }

        @Override
        public void render(PhantomWolfEntity entity, float entityYaw, float partialTick, PoseStack ps,
                           MultiBufferSource buf, int packedLight) {
            // Iris 阴影贴图通道隔离：绝不在阴影相机下重复提交网格到 AFTER_LEVEL 队列，防止错位重影与双倍过曝！
            if (IrisCompat.isRenderingShadowPass()) return;
            float holoProg = entity.getHoloAnimProgress(partialTick);
            if (holoProg >= 0.995F) return;

            ps.pushPose();
            float yaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));

            int wolfState = entity.getWolfState();
            boolean aerial = entity.isAerialMode();
            float age = entity.tickCount + partialTick;
            float limbSwing = entity.walkAnimation.position(partialTick);
            float limbAmt = Math.min(1.0F, entity.walkAnimation.speed(partialTick));

            if (aerial && (wolfState == PhantomWolfEntity.STATE_STALK || wolfState == PhantomWolfEntity.STATE_LUNGE)) {
                double stepX = entity.getX() - entity.xOld;
                double stepY = entity.getY() - entity.yOld;
                double stepZ = entity.getZ() - entity.zOld;
                Vec3 move = (stepX * stepX + stepY * stepY + stepZ * stepZ) > 1e-4D
                        ? new Vec3(stepX, stepY, stepZ)
                        : entity.getDeltaMovement();
                double fwdX = -Mth.sin(yaw * Mth.DEG_TO_RAD);
                double fwdZ = Mth.cos(yaw * Mth.DEG_TO_RAD);
                double fwdProj = move.x * fwdX + move.z * fwdZ;
                double horiz = Math.hypot(move.x, move.z);
                if (horiz > 0.03D || Math.abs(move.y) > 0.03D) {
                    // 仅在前向/悬停推进时按垂直位移抬压机头；倒退时压低俯仰幅度避免反向翘头
                    double effHoriz = Math.max(0.10D, horiz);
                    float rawPitch = (float) Math.toDegrees(Math.atan2(move.y, effHoriz));
                    float pitchScale = fwdProj < -0.04D ? 0.35F : 1.0F;
                    float pitchDeg = Mth.clamp(rawPitch * pitchScale, -40.0F, 40.0F);
                    ps.translate(0.0F, 0.42F, 0.0F);
                    ps.mulPose(Axis.XP.rotationDegrees(pitchDeg));
                    ps.translate(0.0F, -0.42F, 0.0F);
                }
                if (wolfState == PhantomWolfEntity.STATE_STALK) {
                    ps.translate(0.0F, Mth.sin(age * 0.22F) * 0.06F, 0.0F);
                }
            }

            if (wolfState == PhantomWolfEntity.STATE_CHARGE) {
                ps.translate(0.0F, -0.10F, 0.06F);
                ps.mulPose(Axis.XP.rotationDegrees(12.0F));
            } else if (wolfState == PhantomWolfEntity.STATE_LUNGE) {
                ps.translate(0.0F, 0.08F, -0.06F);
                if (!aerial) {
                    ps.mulPose(Axis.XP.rotationDegrees(-10.0F));
                }
                ps.scale(0.96F, 0.94F, 1.12F);
            }

            ps.scale(-1.0F, -1.0F, 1.0F);
            ps.translate(0.0F, -1.501F, 0.0F);

            applyWolfPose(wolfRoot, wolfState, aerial, limbSwing, limbAmt, age);

            // 将当前帧的实体局部网格转换为世界坐标提交到 AFTER_LEVEL 渲染队列（绕过 Iris G-Buffer 丢弃问题！）
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float baseX = (float) Mth.lerp(partialTick, entity.xOld, entity.getX());
            float baseY = (float) Mth.lerp(partialTick, entity.yOld, entity.getY());
            float baseZ = (float) Mth.lerp(partialTick, entity.zOld, entity.getZ());
            List<Float> verts = new ArrayList<>(1280);
            HoloWorldCollector collector = new HoloWorldCollector(verts, cam, baseX, baseY, baseZ);
            wolfRoot.render(ps, collector, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

            // 全紫色系风魂配色：普通 #9B4DFF / 二阶段强化品紫 #D946EF，零青蓝、零机誓金
            boolean enhanced = entity.isEnhanced();
            float mode = (wolfState == PhantomWolfEntity.STATE_CHARGE || wolfState == PhantomWolfEntity.STATE_LUNGE) ? 2.0F : 1.0F;
            float r, g, b, a;
            if (wolfState == PhantomWolfEntity.STATE_CHARGE) {
                if (enhanced) {
                    r = 0.94F; g = 0.34F; b = 0.98F; a = 0.92F;
                } else {
                    r = 0.76F; g = 0.36F; b = 1.00F; a = 0.90F;
                }
            } else if (wolfState == PhantomWolfEntity.STATE_LUNGE) {
                if (enhanced) {
                    r = 0.96F; g = 0.44F; b = 1.00F; a = 0.95F;
                } else {
                    r = 0.82F; g = 0.48F; b = 1.00F; a = 0.94F;
                }
            } else if (enhanced) {
                r = 0.85F; g = 0.27F; b = 0.94F; a = 0.86F;
            } else {
                r = 0.61F; g = 0.30F; b = 1.00F; a = 0.82F;
            }
            if (holoProg > 0.0F) {
                a *= (1.0F - holoProg * 0.65F);
            }
            WenJingWorldVfx.submitWolfMesh(verts, mode, holoProg,
                    wolfState == PhantomWolfEntity.STATE_CHARGE ? 1.12F : 1.05F, r, g, b, a);

            // 精致双目发光点（风丝旋凝到达头部后以幽紫平滑亮起，蓄力亮品紫、扑咬亮淡薰衣草，进入风散态后熄灭）
            if (holoProg < 0.35F && wolfRoot.hasChild("head")) {
                float eyeFade = holoProg < 0.0F
                        ? Mth.clamp((1.0F + holoProg - 0.38F) / 0.45F, 0.0F, 1.0F)
                        : (1.0F - holoProg / 0.35F);
                if (eyeFade > 0.02F) {
                    ps.pushPose();
                    wolfRoot.getChild("head").translateAndRotate(ps);
                    VertexConsumer eyeVc = buf.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
                    int ea = Mth.clamp((int) (eyeFade * 255.0F), 0, 255);
                    int eyeRgb;
                    if (wolfState == PhantomWolfEntity.STATE_CHARGE) {
                        eyeRgb = 0xFF7AF6;
                    } else if (wolfState == PhantomWolfEntity.STATE_LUNGE) {
                        eyeRgb = 0xF4DCFF;
                    } else if (holoProg < 0.0F) {
                        float appear = Mth.clamp(1.0F + holoProg, 0.0F, 1.0F);
                        float eyeBlend = Mth.clamp((appear - 0.55F) / 0.45F, 0.0F, 1.0F);
                        eyeRgb = lerpRgb(enhanced ? 0xF08CFF : 0xD896FF, enhanced ? 0xF8C2FF : 0xE6C8FF, eyeBlend);
                    } else {
                        eyeRgb = enhanced ? 0xF8C2FF : 0xE6C8FF;
                    }
                    int eyeCol = (ea << 24) | eyeRgb;
                    Matrix4f hm = ps.last().pose();
                    drawBox(eyeVc, hm, -0.155F, -0.055F, -0.165F, -0.075F, 0.015F, -0.105F, eyeCol);
                    drawBox(eyeVc, hm, 0.075F, -0.055F, -0.165F, 0.155F, 0.015F, -0.105F, eyeCol);
                    ps.popPose();
                }
            }

            ps.popPose();
        }

        private static void applyWolfPose(ModelPart root, int state, boolean aerial, float limbSwing, float limbAmt, float age) {
            if (root.hasChild("body")) {
                ModelPart body = root.getChild("body");
                body.xRot = Mth.HALF_PI + (state == PhantomWolfEntity.STATE_CHARGE ? 0.16F : 0.0F);
                body.zRot = state == PhantomWolfEntity.STATE_STALK ? Mth.sin(age * 0.25F) * 0.04F : 0.0F;
            }
            if (root.hasChild("upper_body")) {
                root.getChild("upper_body").xRot = Mth.HALF_PI;
            }
            if (root.hasChild("head")) {
                ModelPart head = root.getChild("head");
                head.xRot = state == PhantomWolfEntity.STATE_CHARGE ? -0.22F : (state == PhantomWolfEntity.STATE_LUNGE ? 0.12F : 0.05F);
                head.yRot = 0.0F;
                head.zRot = state == PhantomWolfEntity.STATE_CHARGE ? Mth.sin(age * 1.4F) * 0.05F : 0.0F;
            }
            if (root.hasChild("tail")) {
                ModelPart tail = root.getChild("tail");
                if (state == PhantomWolfEntity.STATE_CHARGE) {
                    tail.xRot = 1.95F;
                    tail.yRot = Mth.sin(age * 1.8F) * 0.18F;
                } else if (state == PhantomWolfEntity.STATE_LUNGE) {
                    tail.xRot = 1.62F;
                    tail.yRot = 0.0F;
                } else {
                    tail.xRot = 1.35F + Mth.sin(age * 0.35F) * 0.12F;
                    tail.yRot = Mth.cos((aerial ? age * 0.55F : limbSwing) * 0.6662F) * 0.45F * (aerial ? Math.max(0.55F, limbAmt) : limbAmt);
                }
            }

            if (state == PhantomWolfEntity.STATE_CHARGE) {
                setLegX(root, "right_front_leg", -0.55F);
                setLegX(root, "left_front_leg", -0.55F);
                setLegX(root, "right_hind_leg", 0.58F);
                setLegX(root, "left_hind_leg", 0.58F);
            } else if (state == PhantomWolfEntity.STATE_LUNGE) {
                setLegX(root, "right_front_leg", -1.15F);
                setLegX(root, "left_front_leg", -1.05F);
                setLegX(root, "right_hind_leg", 1.05F);
                setLegX(root, "left_hind_leg", 1.15F);
            } else {
                float phase = aerial ? (age * 0.65F) : limbSwing;
                float amp = aerial ? Math.max(0.58F, limbAmt) : Math.max(0.25F, limbAmt);
                float swing = Mth.cos(phase * 0.6662F) * 1.35F * amp;
                setLegX(root, "right_hind_leg", swing);
                setLegX(root, "left_hind_leg", -swing);
                setLegX(root, "right_front_leg", -swing);
                setLegX(root, "left_front_leg", swing);
            }
        }

        private static void setLegX(ModelPart root, String name, float xRot) {
            if (root.hasChild(name)) root.getChild(name).xRot = xRot;
        }

        private static int lerpRgb(int c0, int c1, float t) {
            int r = (int) Mth.lerp(t, (c0 >> 16) & 0xFF, (c1 >> 16) & 0xFF);
            int g = (int) Mth.lerp(t, (c0 >> 8) & 0xFF, (c1 >> 8) & 0xFF);
            int b = (int) Mth.lerp(t, c0 & 0xFF, c1 & 0xFF);
            return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
        }

        /** 收集原版 ModelPart 顶点（相机空间 -> 世界空间），每 quad 存 23 float（含连续实体局部斜向坐标 u0..u3 与高度 h0..h3）。 */
        private static final class HoloWorldCollector implements VertexConsumer {
            private final List<Float> out;
            private final float camX, camY, camZ;
            private final float baseX, baseY, baseZ;
            private final float[] vx = new float[4], vy = new float[4], vz = new float[4];
            private int idx = 0;

            HoloWorldCollector(List<Float> out, Vec3 cam, float baseX, float baseY, float baseZ) {
                this.out = out;
                this.camX = (float) cam.x;
                this.camY = (float) cam.y;
                this.camZ = (float) cam.z;
                this.baseX = baseX;
                this.baseY = baseY;
                this.baseZ = baseZ;
            }

            @Override
            public VertexConsumer addVertex(float x, float y, float z) {
                vx[idx] = x + camX;
                vy[idx] = y + camY;
                vz[idx] = z + camZ;
                return this;
            }

            @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
            @Override public VertexConsumer setUv(float u, float v) { return this; }
            @Override public VertexConsumer setUv1(int u, int v) { return this; }
            @Override public VertexConsumer setUv2(int u, int v) { return this; }

            @Override
            public VertexConsumer setNormal(float x, float y, float z) {
                idx++;
                if (idx == 4) {
                    Vector3f e1 = new Vector3f(vx[1] - vx[0], vy[1] - vy[0], vz[1] - vz[0]);
                    Vector3f e2 = new Vector3f(vx[2] - vx[0], vy[2] - vy[0], vz[2] - vz[0]);
                    Vector3f n = e1.cross(e2);
                    if (n.lengthSquared() > 1e-8F) n.normalize();
                    else n.set(0.0F, 1.0F, 0.0F);

                    float invH = 1.0F / 0.92F;
                    float u0 = (vx[0] - baseX) * 0.85F + (vz[0] - baseZ) * 0.52F;
                    float u1 = (vx[1] - baseX) * 0.85F + (vz[1] - baseZ) * 0.52F;
                    float u2 = (vx[2] - baseX) * 0.85F + (vz[2] - baseZ) * 0.52F;
                    float u3 = (vx[3] - baseX) * 0.85F + (vz[3] - baseZ) * 0.52F;
                    float h0 = Mth.clamp((vy[0] - baseY) * invH, 0.0F, 1.0F);
                    float h1 = Mth.clamp((vy[1] - baseY) * invH, 0.0F, 1.0F);
                    float h2 = Mth.clamp((vy[2] - baseY) * invH, 0.0F, 1.0F);
                    float h3 = Mth.clamp((vy[3] - baseY) * invH, 0.0F, 1.0F);

                    out.add(vx[0]); out.add(vy[0]); out.add(vz[0]);
                    out.add(vx[1]); out.add(vy[1]); out.add(vz[1]);
                    out.add(vx[2]); out.add(vy[2]); out.add(vz[2]);
                    out.add(vx[3]); out.add(vy[3]); out.add(vz[3]);
                    out.add(n.x);   out.add(n.y);   out.add(n.z);
                    out.add(u0);    out.add(u1);    out.add(u2);    out.add(u3);
                    out.add(h0);    out.add(h1);    out.add(h2);    out.add(h3);
                    idx = 0;
                }
                return this;
            }
        }

        @Override
        public ResourceLocation getTextureLocation(PhantomWolfEntity entity) {
            return WHITE_TEX;
        }
    }

    public static final class NoopRenderer<T extends Entity> extends EntityRenderer<T> {
        public NoopRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return WHITE_TEX;
        }
    }

    private static void drawBox(VertexConsumer vc, Matrix4f m,
                                float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, 0, 0, 1);
        quad(vc, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a, 0, 0, -1);
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a, -1, 0, 0);
        quad(vc, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a, 1, 0, 0);
        quad(vc, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a, 0, 1, 0);
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a, 0, -1, 0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int r, int g, int b, int a, float nx, float ny, float nz) {
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
    }
}
