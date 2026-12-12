package com.plumejade.lensouls.jicanggui.client.arena;

import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 瞄准可交互「朝之核」时，在快捷栏上方（ActionBar）显示交互提示。
 * <p>
 * 每 10 tick 刷新一次，离开瞄准后自然淡出消失。
 */
public final class DawnCoreInteractHint {

    private static final double MAX_RANGE = 10.0D;
    private static final double MAX_RANGE_SQR = MAX_RANGE * MAX_RANGE;
    private static final int REFRESH_INTERVAL_TICKS = 10;

    private static int refreshCooldown = 0;

    private DawnCoreInteractHint() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || ArenaCutsceneClient.isCutsceneActive()) {
            refreshCooldown = 0;
            return;
        }

        if (isAimingAtInteractableCore(mc, player)) {
            if (refreshCooldown <= 0) {
                player.displayClientMessage(
                        Component.translatable("message.lensouls.dawn_core.interact_hint"),
                        true
                );
                refreshCooldown = REFRESH_INTERVAL_TICKS;
            } else {
                refreshCooldown--;
            }
        } else {
            refreshCooldown = 0;
        }
    }

    private static boolean isAimingAtInteractableCore(Minecraft mc, Player player) {
        // 1. 优先检查原版准星实体命中
        if (mc.crosshairPickEntity instanceof DawnCoreEntity core
                && core.isInteractable()
                && player.distanceToSqr(core) <= MAX_RANGE_SQR) {
            return true;
        }

        // 2. 扩展至 10 格内的精确视线射线检测（带方块遮挡剔除）
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(MAX_RANGE));

        double maxDistSqr = MAX_RANGE_SQR;
        BlockHitResult blockHit = mc.level.clip(new ClipContext(
                eyePos, endPos, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (blockHit.getType() != HitResult.Type.MISS) {
            maxDistSqr = blockHit.getLocation().distanceToSqr(eyePos);
            endPos = blockHit.getLocation();
        }

        AABB searchBox = player.getBoundingBox()
                .expandTowards(lookVec.scale(MAX_RANGE))
                .inflate(1.0D);

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player,
                eyePos,
                endPos,
                searchBox,
                e -> e instanceof DawnCoreEntity core && core.isInteractable(),
                maxDistSqr
        );
        return entityHit != null && entityHit.getEntity() instanceof DawnCoreEntity;
    }

    public static void reset() {
        refreshCooldown = 0;
    }
}
