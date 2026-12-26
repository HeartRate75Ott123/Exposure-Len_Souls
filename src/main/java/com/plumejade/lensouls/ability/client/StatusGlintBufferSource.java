package com.plumejade.lensouls.ability.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import com.plumejade.lensouls.boss.BossToughnessClientCache;
import com.plumejade.lensouls.boss.StunGlintRenderTypes;
import com.plumejade.lensouls.client.fx.TimeStopEntityRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 实体贴身能量流光包裹 BufferSource 包装器（破定红态 + 时停蓝态同构镜像）。
 * <p>
 * 优先级：<b>时停蓝态（2.4s 窗口内） &gt; 破定红态</b>；
 * 双状态并存时优先挂载蓝态，随蓝态淡出平滑过渡为红态，反之破定先退则由蓝态维持至结束。
 */
@OnlyIn(Dist.CLIENT)
public class StatusGlintBufferSource implements MultiBufferSource {

    public enum State {
        NONE, STUNNED, FROZEN
    }

    public record GlintSpec(State state, float blueTone, float strength) {
        public static final GlintSpec NONE = new GlintSpec(State.NONE, 0.0F, 0.0F);
        public static final GlintSpec PURE_RED = new GlintSpec(State.STUNNED, 0.0F, 1.0F);

        public boolean isActive() {
            return state != State.NONE && strength > 0.015F;
        }
    }

    private final MultiBufferSource delegate;
    private final GlintSpec spec;

    public StatusGlintBufferSource(MultiBufferSource delegate, State state) {
        this(delegate, state == State.STUNNED ? GlintSpec.PURE_RED
                : (state == State.FROZEN ? new GlintSpec(State.FROZEN, 1.0F, 1.0F) : GlintSpec.NONE));
    }

    public StatusGlintBufferSource(MultiBufferSource delegate, GlintSpec spec) {
        this.delegate = delegate;
        this.spec = spec != null ? spec : GlintSpec.NONE;
    }

    public static State resolveState(Entity entity) {
        return resolve(entity).state();
    }

    public static GlintSpec resolve(Entity entity) {
        if (entity == null) return GlintSpec.NONE;
        int id = entity.getId();
        float blueWeight = TimeStopEntityRenderer.getVisualWeight(id);
        var entry = BossToughnessClientCache.find(id);
        boolean broken = entry != null && entry.broken();

        if (blueWeight > 0.02F) {
            if (broken) {
                // 时停与破定并存：优先蓝态，蓝态褪去时 blueWeight 1->0 平滑混色交接给红态
                return new GlintSpec(State.FROZEN, blueWeight, 1.0F);
            }
            return new GlintSpec(State.FROZEN, 1.0F, blueWeight);
        }
        if (broken) return GlintSpec.PURE_RED;
        return GlintSpec.NONE;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        if (!spec.isActive() || type.isOutline()) return delegate.getBuffer(type);
        VertexFormat format = type.format();
        if (format != DefaultVertexFormat.NEW_ENTITY
                && format != DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP) {
            return delegate.getBuffer(type);
        }
        int textureId = CaptureState.entityTextureId(type);
        VertexConsumer main = delegate.getBuffer(type);
        RenderType glintType = spec.state() == State.STUNNED
                ? StunGlintRenderTypes.bodyGlint(textureId)
                : FrozenBlueGlintRenderTypes.bodyGlint(textureId, spec.blueTone(), spec.strength());
        VertexConsumer glint = delegate.getBuffer(glintType);
        return VertexMultiConsumer.create(main, glint);
    }
}