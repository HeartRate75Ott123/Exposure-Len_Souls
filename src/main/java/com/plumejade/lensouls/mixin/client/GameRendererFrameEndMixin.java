package com.plumejade.lensouls.mixin.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererFrameEndMixin {

    @Inject(method = "render", at = @At("HEAD"), require = 1)
    private void lensouls$beginFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        com.plumejade.lensouls.client.fx.FrameEntitiesIndex.clear();
        com.plumejade.lensouls.client.fx.ScreenFxManager.beginFrame();
        com.plumejade.lensouls.client.fx.WorldFxPass.beginFrame();
    }

    @Inject(method = "render", at = @At("RETURN"), require = 1)
    private void lensouls$compositeAtFrameEnd(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        com.plumejade.lensouls.client.fx.FrameEntitiesIndex.clear();
        com.plumejade.lensouls.jicanggui.client.JicangguiClientEvents.ensureTransientHideGuiRestored();
        com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthClient.ensureTransientHideGuiRestored();
    }

    /**
     * HUD 之上的叠加层（取景器色晕 / 时停冷却指示 / 取景器提示文字 / 轮盘）。
     * <p>
     * 注入点 = vanilla 把 HUD / 屏幕 / toast 全部画完之后那一次 {@code GuiGraphics.flush()} 之后：
     * 此时 GUI 正交矩阵还没弹出，画的东西必然压在所有 GUI 之上。
     */
    @Inject(method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;flush()V",
                    shift = At.Shift.AFTER),
            require = 1)
    private void lensouls$hudTopOverlay(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        if (com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient.isCutsceneActive()
                || com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthClient.isCinematicHudHidden()) {
            return;
        }
        // 能力取景框色晕：压住 Exposure 取景框，但不压后面的提示文字/冷却环
        com.plumejade.lensouls.client.fx.AbilityViewfinderFx.render();
        // 时间定格冷却取景框叠加层（方案 A：冷银霜角 + 12 刻度环 + 剩余弧线，切能力平滑淡出）
        com.plumejade.lensouls.client.hud.TimeStopCooldownOverlay.render();
        com.plumejade.lensouls.client.hud.ViewfinderOverlay.render();
        // 取景器里的能力轮盘：必须在所有 GUI 之后画，取景器打开时才看得见
        com.plumejade.lensouls.ability.gui.AbilityWheelOverlay.render();
    }

    /**
     * 屏幕后处理（时空回溯 / 夺魂索命 / 削韧镜面炸碎）必须在<b>第一人称手部之后</b>绘制。
     * <p>
     * {@code GameRenderer.renderLevel} 的顺序是：{@code LevelRenderer.renderLevel}（世界，末尾发
     * {@code AFTER_LEVEL}）→ 清深度 → {@code renderItemInHand}（手部 / 手持物）。挂在 {@code AFTER_LEVEL}
     * 的后处理只盖住世界，手里的相机/手还是完整的 —— 实机表现就是"镜面没叠在最上层"。
     * 这里改在 {@code renderLevel} 的 RETURN（世界 + 手部都画完、HUD 之前）驱动。
     */
    @Inject(method = "renderLevel", at = @At("RETURN"), require = 1)
    private void lensouls$screenFxAfterHand(DeltaTracker deltaTracker, CallbackInfo ci) {
        com.plumejade.lensouls.client.fx.ScreenFxManager.renderFrame();
    }
}