package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 五指悬庭演出玩家姿态 Mixin：
 * <ul>
 *   <li>触核阶段（INTRO 0..44t / OUTRO 0..44t）：平滑抬起主交互玩家右臂前伸触核；</li>
 *   <li>闪身躲开阶段（INTRO 47..70t）：自然衔接「戒备蓄势 → 凌空侧身闪步 → 低伏滑步缓冲起身」，
 *       彻底告别僵直木偶平飞感，且在 {@code HumanoidModel#setupAnim} TAIL 注入自动同步外层衣袖/裤腿。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
@Mixin(HumanoidModel.class)
public abstract class ArenaCutscenePoseMixin<T extends LivingEntity> {

    @Shadow
    @Final
    public ModelPart head;

    @Shadow
    @Final
    public ModelPart hat;

    @Shadow
    @Final
    public ModelPart body;

    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    @Final
    public ModelPart leftArm;

    @Shadow
    @Final
    public ModelPart rightLeg;

    @Shadow
    @Final
    public ModelPart leftLeg;

    private static boolean lensouls$wasMiragePosing;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void lensouls$poseCutsceneActor(T entity, float limbSwing, float limbSwingAmount,
                                            float ageInTicks, float netHeadYaw, float headPitch,
                                            CallbackInfo ci) {
        if (com.plumejade.lensouls.wenjing.mirage.client.MirageCamera.isCutsceneActor(entity)) {
            com.plumejade.lensouls.wenjing.mirage.client.MirageCamera.pose(entity, head, body, rightArm, leftArm, rightLeg, leftLeg);
            lensouls$wasMiragePosing = true;
            this.hat.copyFrom(this.head);
            if ((Object) this instanceof net.minecraft.client.model.PlayerModel<?> pm) {
                pm.jacket.copyFrom(this.body);
                pm.rightSleeve.copyFrom(this.rightArm);
                pm.leftSleeve.copyFrom(this.leftArm);
                pm.rightPants.copyFrom(this.rightLeg);
                pm.leftPants.copyFrom(this.leftLeg);
            }
        } else if (lensouls$wasMiragePosing && entity == Minecraft.getInstance().player) {
            lensouls$wasMiragePosing = false;
            this.head.setPos(0.0F, 0.0F, 0.0F);
            this.body.setPos(0.0F, 0.0F, 0.0F);
            this.rightArm.setPos(-5.0F, 2.0F, 0.0F);
            this.leftArm.setPos(5.0F, 2.0F, 0.0F);
            this.rightLeg.setPos(-1.9F, 12.0F, 0.0F);
            this.leftLeg.setPos(1.9F, 12.0F, 0.0F);
            this.hat.copyFrom(this.head);
            if ((Object) this instanceof net.minecraft.client.model.PlayerModel<?> pm) {
                pm.jacket.copyFrom(this.body);
                pm.rightSleeve.copyFrom(this.rightArm);
                pm.leftSleeve.copyFrom(this.leftArm);
                pm.rightPants.copyFrom(this.rightLeg);
                pm.leftPants.copyFrom(this.leftLeg);
            }
        }
        if (!ArenaCutsceneClient.isCutsceneActor(entity)) return;
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);

        // 1. 触核前伸姿态
        float reach = ArenaCutsceneClient.getReachArmProgress(partialTick);
        if (reach > 0.001F) {
            this.rightArm.xRot = Mth.lerp(reach, this.rightArm.xRot, -1.35F);
            this.rightArm.yRot = Mth.lerp(reach, this.rightArm.yRot, -0.15F);
            this.rightArm.zRot = Mth.lerp(reach, this.rightArm.zRot, 0.06F);
            this.leftArm.xRot = Mth.lerp(reach, this.leftArm.xRot, -0.16F);
        }

        // 2. 闪身躲开组合姿态：戒备压低 -> 凌空侧闪护胸 -> 滑步缓冲起身
        float brace = ArenaCutsceneClient.getDodgeBraceWeight();
        float air = ArenaCutsceneClient.getDodgeAirWeight();
        float land = ArenaCutsceneClient.getDodgeLandWeight();

        if (brace > 0.001F) {
            this.body.xRot = Mth.lerp(brace, this.body.xRot, 0.14F);
            this.rightArm.xRot = Mth.lerp(brace, this.rightArm.xRot, -0.82F);
            this.rightArm.yRot = Mth.lerp(brace, this.rightArm.yRot, -0.42F);
            this.leftArm.xRot = Mth.lerp(brace, this.leftArm.xRot, -0.58F);
            this.leftArm.yRot = Mth.lerp(brace, this.leftArm.yRot, 0.34F);
            this.rightLeg.xRot = Mth.lerp(brace, this.rightLeg.xRot, -0.24F);
            this.leftLeg.xRot = Mth.lerp(brace, this.leftLeg.xRot, 0.28F);
        }

        if (air > 0.001F) {
            // 凌空侧身闪避：身体微侧后仰，右臂横挡护胸，左臂后摆平衡，双腿轻盈前后错步
            this.body.xRot = Mth.lerp(air, this.body.xRot, -0.16F);
            this.body.yRot = Mth.lerp(air, this.body.yRot, 0.22F);
            this.head.xRot = Mth.lerp(air, this.head.xRot, 0.10F);
            this.rightArm.xRot = Mth.lerp(air, this.rightArm.xRot, -0.96F);
            this.rightArm.yRot = Mth.lerp(air, this.rightArm.yRot, -0.52F);
            this.rightArm.zRot = Mth.lerp(air, this.rightArm.zRot, 0.26F);
            this.leftArm.xRot = Mth.lerp(air, this.leftArm.xRot, 0.68F);
            this.leftArm.yRot = Mth.lerp(air, this.leftArm.yRot, 0.22F);
            this.leftArm.zRot = Mth.lerp(air, this.leftArm.zRot, -0.34F);
            this.rightLeg.xRot = Mth.lerp(air, this.rightLeg.xRot, -0.48F);
            this.rightLeg.zRot = Mth.lerp(air, this.rightLeg.zRot, 0.08F);
            this.leftLeg.xRot = Mth.lerp(air, this.leftLeg.xRot, 0.42F);
            this.leftLeg.zRot = Mth.lerp(air, this.leftLeg.zRot, -0.08F);
        }

        if (land > 0.001F) {
            // 落地低伏缓冲滑停 -> 稳步起身戒备
            this.body.xRot = Mth.lerp(land, this.body.xRot, 0.24F);
            this.body.yRot = Mth.lerp(land, this.body.yRot, -0.10F);
            this.rightArm.xRot = Mth.lerp(land, this.rightArm.xRot, -0.62F);
            this.rightArm.zRot = Mth.lerp(land, this.rightArm.zRot, 0.28F);
            this.leftArm.xRot = Mth.lerp(land, this.leftArm.xRot, 0.45F);
            this.leftArm.zRot = Mth.lerp(land, this.leftArm.zRot, -0.32F);
            this.rightLeg.xRot = Mth.lerp(land, this.rightLeg.xRot, -0.36F);
            this.leftLeg.xRot = Mth.lerp(land, this.leftLeg.xRot, 0.40F);
        }
    }
}
