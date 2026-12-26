package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 五指悬庭电影演出相机接管：
 * 演出激活期间强制进入第三人称（显示玩家完整身体，即便原为第一人称），
 * 并应用 {@link ArenaCutsceneClient} 计算的电影分镜机位与朝向。
 */
@OnlyIn(Dist.CLIENT)
@Mixin(value = Camera.class, priority = 1500)
public abstract class ArenaCutsceneCameraMixin {

    @Shadow
    private boolean detached;

    @Shadow
    private float eyeHeight;

    @Shadow
    private float eyeHeightOld;

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void lensouls$applyArenaCutsceneCamera(BlockGetter level, Entity entity,
                                                   boolean detached, boolean thirdPersonReverse,
                                                   float partialTick, CallbackInfo ci) {
        var mirage = com.plumejade.lensouls.wenjing.mirage.client.MirageCamera.frame((Camera) (Object) this);
        if (mirage != null) {
            this.detached = true;
            this.setPosition(mirage.pos().x, mirage.pos().y, mirage.pos().z);
            this.setRotation(mirage.yaw(), mirage.pitch());
            return;
        }
        var lab = com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthCamera.frame((Camera) (Object) this, partialTick);
        if (lab != null) {
            this.detached = com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthCamera.shouldDetachCamera();
            this.setPosition(lab.pos().x, lab.pos().y, lab.pos().z);
            this.setRotation(lab.yaw(), lab.pitch());
            return;
        }
        var labClamp = com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthCamera.clampInteriorCamera(
                (Camera) (Object) this, entity, partialTick);
        if (labClamp != null) {
            this.setPosition(labClamp.x, labClamp.y, labClamp.z);
            return;
        }
        if (!ArenaCutsceneClient.isCutsceneActive()) return;
        float eyeHeightInterp = Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight);
        ArenaCutsceneClient.CameraFrame frame = ArenaCutsceneClient.computeCameraFrame(
                partialTick, (Camera) (Object) this, level, entity, eyeHeightInterp);
        if (frame == null) return;

        this.detached = ArenaCutsceneClient.shouldDetachCamera(frame, entity, partialTick, eyeHeightInterp);
        this.setPosition(frame.pos().x, frame.pos().y, frame.pos().z);
        this.setRotation(frame.yaw(), frame.pitch());
    }
}
