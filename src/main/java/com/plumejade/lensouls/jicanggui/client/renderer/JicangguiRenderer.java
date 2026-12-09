package com.plumejade.lensouls.jicanggui.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient;
import com.plumejade.lensouls.jicanggui.client.vfx.JicangguiWorldVfx;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

import javax.annotation.Nullable;

/**
 * 季沧癸 GeckoLib 4 主渲染器：
 * <ul>
 *   <li>挂载双阶段自发光遮罩层 {@link JicangguiEmissiveLayer}；</li>
 *   <li>每帧对 {@code sword_base_locator} / {@code sword_tip_locator} / {@code hand_r_anchor} 启用矩阵追踪，
 *       将真实剑骨世界坐标送入 {@link JicangguiWorldVfx#submitSwordSample} 驱动 4 倍细分 GLSL 刀光！</li>
 * </ul>
 */
public class JicangguiRenderer extends GeoEntityRenderer<JicangguiEntity> {

    private static final String[] TRACKED_BONES = {
            "sword_base_locator", "sword_mid_locator", "sword_tip_locator", "hand_r_anchor", "head_anchor"
    };

    public JicangguiRenderer(EntityRendererProvider.Context context) {
        super(context, new JicangguiModel());
        this.shadowRadius = 0.85F;
        this.addRenderLayer(new JicangguiEmissiveLayer(this));
    }

    /** 禁用原版生物死亡时的 90° 侧倒倾翻，完全交由自定义 death 骨骼动画演出。 */
    @Override
    protected float getDeathMaxRotation(JicangguiEntity animatable) {
        return 0.0F;
    }

    /** 死亡倒地动画期间不再保持全程原版通红覆盖，仅保留受击瞬间的闪红反馈。 */
    @Override
    public int getPackedOverlay(JicangguiEntity animatable, float u, float partialTick) {
        return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(animatable.hurtTime > 0));
    }

    /** 尸体消散段（deathTime >= 40）切换半透明管线以支持平滑羽化淡出；存活期间保持常规管线零开销。 */
    @Override
    public RenderType getRenderType(JicangguiEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        if ((!animatable.isAlive() || animatable.deathTime > 0)
                && animatable.deathTime >= JicangguiEntity.DEATH_FADE_START_TICKS) {
            return RenderType.entityTranslucent(texture);
        }
        return super.getRenderType(animatable, texture, bufferSource, partialTick);
    }

    /** 尸体化灰消散期间（40t..64t）平滑淡出透明并微沉为余烬灰调，彻底消除突然消失的突兀感。 */
    @Override
    public Color getRenderColor(JicangguiEntity animatable, float partialTick, int packedLight) {
        if (!animatable.isAlive() || animatable.deathTime > 0) {
            float alpha = animatable.getDeathCorpseAlpha(partialTick);
            if (alpha < 0.999F) {
                float u = 1.0F - alpha;
                float shade = 1.0F - 0.32F * u;
                return Color.ofRGBA(shade, shade, Math.min(1.0F, shade + 0.04F * u), Math.max(0.0F, alpha));
            }
        }
        return super.getRenderColor(animatable, partialTick, packedLight);
    }

    /** 脚底投影随尸体消散同步收缩至 0，避免实体消失瞬间黑影突然闪没。 */
    @Override
    protected float getShadowRadius(JicangguiEntity entity) {
        float base = super.getShadowRadius(entity);
        if (!entity.isAlive() || entity.deathTime > 0) {
            return base * Mth.clamp(entity.getDeathCorpseAlpha(0.0F), 0.0F, 1.0F);
        }
        return base;
    }

    @Override
    public void render(JicangguiEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        if ((!entity.isAlive() || entity.deathTime > 0) && entity.getDeathCorpseAlpha(partialTick) <= 0.01F) {
            return;
        }
        for (String name : TRACKED_BONES) {
            getGeoModel().getBone(name).ifPresent(b -> b.setTrackingMatrices(true));
        }

        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

        if (!entity.isAlive()) return;

        var baseOpt = getGeoModel().getBone("sword_base_locator");
        var tipOpt = getGeoModel().getBone("sword_tip_locator");
        if (baseOpt.isPresent() && tipOpt.isPresent()) {
            var bv = baseOpt.get().getWorldPosition();
            var tv = tipOpt.get().getWorldPosition();
            Vec3 base = new Vec3(bv.x, bv.y, bv.z);
            Vec3 tip = new Vec3(tv.x, tv.y, tv.z);
            if (base.lengthSqr() > 1.0E-4D && tip.lengthSqr() > 1.0E-4D && base.distanceToSqr(tip) < 180.0D) {
                JicangguiWorldVfx.submitSwordSample(entity.getId(), base, tip,
                        entity.getPhase(), entity.isSwordTrailActive());
            }
        }
        var handOpt = getGeoModel().getBone("hand_r_anchor");
        if (handOpt.isPresent()) {
            var hv = handOpt.get().getWorldPosition();
            Vec3 handPos = new Vec3(hv.x, hv.y, hv.z);
            if (handPos.lengthSqr() > 1.0E-4D) {
                ArenaCutsceneClient.updateBossHandAnchor(entity.getId(), handPos);
            }
        }
    }
}
