package com.plumejade.lensouls.jicanggui.client;

import com.plumejade.lensouls.jicanggui.network.GrabStrugglePayload;
import com.plumejade.lensouls.jicanggui.network.GrabSyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 客户端投技锁定与 QTE 挣扎管理器：
 * <ul>
 *   <li>锁定期间清零玩家移动输入，同时监听跳跃/移动按键向服务端发送 {@link GrabStrugglePayload} 减伤；</li>
 *   <li>平滑插值玩家镜头朝向 Boss 面部/火焰右手（《赤炎焚面》《断首处决》电影级演出感！）；</li>
 *   <li>内置本地超时看门狗（最多 70 tick），即使极端丢包也绝不卡死客户端操控！</li>
 * </ul>
 */
public final class ClientGrabState {

    private static boolean locked;
    private static int bossId = -1;
    private static boolean forceLookAtBoss;
    private static int localTimeout;
    private static boolean prevStruggleKey;

    private ClientGrabState() {
    }

    public static void handleSync(GrabSyncPayload p) {
        if (p.locked()) {
            locked = true;
            bossId = p.bossId();
            forceLookAtBoss = p.forceLookAtBoss();
            localTimeout = 70;
        } else {
            reset();
        }
    }

    public static void onClientTick() {
        if (!locked) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || --localTimeout <= 0) {
            reset();
        }
    }

    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!locked) return;
        var input = event.getInput();
        boolean pressed = input.jumping || input.up || input.down || input.left || input.right;
        if (pressed && !prevStruggleKey && bossId >= 0) {
            PacketDistributor.sendToServer(new GrabStrugglePayload(bossId));
        }
        prevStruggleKey = pressed;

        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!locked || !forceLookAtBoss) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Entity boss = mc.level.getEntity(bossId);
        if (boss == null) return;

        Vec3 eye = mc.player.getEyePosition((float) event.getPartialTick());
        Vec3 target = boss.position().add(0.0D, 2.25D, 0.0D);
        Vec3 d = target.subtract(eye);
        double horiz = Math.hypot(d.x, d.z);
        if (horiz < 1.0E-4D) return;

        float desiredYaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0D);
        float desiredPitch = (float) (-Math.toDegrees(Math.atan2(d.y, horiz)));

        float curYaw = event.getYaw();
        float curPitch = event.getPitch();
        float newYaw = curYaw + Mth.wrapDegrees(desiredYaw - curYaw) * 0.28F;
        float newPitch = Mth.lerp(0.28F, curPitch, desiredPitch);
        event.setYaw(newYaw);
        event.setPitch(newPitch);
    }

    public static void reset() {
        locked = false;
        bossId = -1;
        forceLookAtBoss = false;
        localTimeout = 0;
        prevStruggleKey = false;
    }
}
