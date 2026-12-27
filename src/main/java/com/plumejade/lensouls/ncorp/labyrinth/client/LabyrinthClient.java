package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.client.fx.CameraShake;
import com.plumejade.lensouls.client.fx.PhotoShotScreenFx;
import com.plumejade.lensouls.client.fx.ScreenFxManager;
import com.plumejade.lensouls.ncorp.client.NCorpAudioChain;
import com.plumejade.lensouls.ncorp.client.fx.CanEntryScreenFx;
import com.plumejade.lensouls.ncorp.client.fx.LabyrinthGlitchScreenFx;
import com.plumejade.lensouls.ncorp.client.fx.LabyrinthNauseaScreenFx;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthBounds;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthServer;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthWire;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Random;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/**
 * 镜像迷宫客户端总控：状态同步、入维前拍摄+模糊过渡、类反胃扭曲、红字 `？？？`、长廊 Glitch 故障与抽搐演出。
 */
@OnlyIn(Dist.CLIENT)
public final class LabyrinthClient {
    static LabyrinthWire.State state;
    static double session, stageTime;
    private static long lastNanos;
    private static double stageStart, heartbeat;
    private static int lastSerial;
    private static boolean paused;

    private static double redTextStart = -10.0D;
    private static int nextGlitchTicks = 60;
    private static boolean twitchGlitch1, twitchGlitch2;
    private static boolean transientHideGuiActive;
    private static boolean savedHideGui;
    private static final Random RNG = new Random();

    private LabyrinthClient() {}

    static Minecraft mc() { return Minecraft.getInstance(); }
    public static int stage() { return state == null ? 0 : state.stage(); }
    static double originX() { return state == null ? 0.5D : state.origin() + 0.5D; }
    static double stageElapsed() { return stageTime; }

    /** 运镜/演出锁定阶段（入维俯冲、对话、抽搐、离场）：隐藏物品栏与手臂、屏蔽左右键交互与移动。 */
    public static boolean isCutsceneLocked() {
        Minecraft mc = mc();
        if (mc == null || !in(mc.level) || state == null) return false;
        int st = stage();
        return st == ARRIVE || st == TALK || st == TWITCH || st == LEAVE;
    }

    public static boolean isCinematicHudHidden() {
        return isCutsceneLocked();
    }

    public static void ensureTransientHideGuiRestored() {
        if (!transientHideGuiActive) return;
        Minecraft mc = mc();
        if (mc != null && mc.options != null) {
            mc.options.hideGui = savedHideGui;
        }
        transientHideGuiActive = false;
    }

    public static void init(IEventBus modBus) {
        LabyrinthWire.onState = LabyrinthClient::accept;
        LabyrinthWire.onEntryPreFx = LabyrinthClient::playEntryPreFx;
        modBus.addListener(LabyrinthArt::registerShaders);
        modBus.addListener(com.plumejade.lensouls.client.fx.Level2StaffFx::registerShaders);
        modBus.addListener(LabyrinthArt::registerDimensionEffects);
        modBus.addListener(LabyrinthGuideRenderer::register);
        NeoForge.EVENT_BUS.register(LabyrinthClient.class);
        NeoForge.EVENT_BUS.register(LabyrinthArt.class);
    }

    /** 右键经验罐头后立即触发：现成拍摄取景框闪白 + 渐强模糊 + 第一下进维音效 camera_shoot。 */
    private static void playEntryPreFx() {
        ScreenFxManager.push(new PhotoShotScreenFx());
        ScreenFxManager.push(new CanEntryScreenFx());
        NCorpAudioChain.playEntryCameraChain(0.85F, 1.0F);
    }

    static void sendInput(int action) {
        if (state != null && stage() == TALK) {
            PacketDistributor.sendToServer(new LabyrinthWire.Input(state.serial(), action));
        }
    }

    private static void accept(LabyrinthWire.State s) {
        Minecraft mc = mc();
        if (!in(mc.level) || mc.player == null || !mc.player.isAlive()) return;
        if (s.serial() < lastSerial) return;

        boolean joined = (state == null);
        int prevStage = stage();
        boolean changed = (prevStage != s.stage());
        if (joined) {
            lastNanos = System.nanoTime();
        }
        lastSerial = s.serial();
        state = s;
        heartbeat = session;

        if (changed) {
            stageStart = session - s.elapsed();
            stageTime = s.elapsed();
            LabyrinthCamera.onStageChange(prevStage, s.stage());
            LabyrinthMusic.onStageChange(s.stage());

            if (s.stage() == ARRIVE) {
                // 刚进维度：播放自定义 GLSL 类反胃波纹扭曲 + 第二下进维快门释放音 camera_shot
                ScreenFxManager.push(new LabyrinthNauseaScreenFx());
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        ModSounds.LEVEL2_STAFF_CAMERA_SHOT.get(), 1.0F, 0.85F));
            } else if (s.stage() == CORRIDOR && prevStage == ARRIVE) {
                // 镜头平滑落地并归位视角后，中央浮现猩红「？？？」
                redTextStart = session;
                mc.player.setYRot(0.0F);
                mc.player.yRotO = 0.0F;
                mc.player.setXRot(0.0F);
                mc.player.xRotO = 0.0F;
            } else if (s.stage() == LEAVE) {
                ScreenFxManager.push(new LabyrinthExitScreenFx());
                // 战后踏入出口光幕：血浆爆裂声（事件内含 3 个变体，游戏随机取一个）
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        ModSounds.LEVEL2_STAFF_BLOOD_BOOM.get(), 1.0F, 0.90F + RNG.nextFloat() * 0.12F));
            } else if (s.stage() == TALK) {
                mc.setScreen(new LabyrinthDialogueScreen());
            } else if (s.stage() == TWITCH) {
                twitchGlitch1 = false;
                twitchGlitch2 = false;
                if (mc.screen instanceof LabyrinthDialogueScreen dlg) {
                    dlg.beginDismiss();
                }
            }
        }
        if (s.stage() != TALK && s.stage() != TWITCH && mc.screen instanceof LabyrinthDialogueScreen dlg) {
            dlg.forceClose();
        }
    }

    @SubscribeEvent
    public static void onRenderFrame(RenderFrameEvent.Pre event) {
        if (state == null) return;
        long now = System.nanoTime();
        boolean isPaused = mc().isPaused();
        if (isPaused != paused) {
            paused = isPaused;
            LabyrinthServer.pause(isPaused);
        }
        if (!isPaused) {
            session += Math.max(0.0D, (now - lastNanos) * 1e-9D);
        }
        lastNanos = now;
        stageTime = session - stageStart;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = mc();
        if (!in(mc.level) || mc.player == null || !mc.player.isAlive()) {
            if (state != null) clear();
            return;
        }
        if (state == null) return;
        if (session - heartbeat > 15.0D) {
            clear();
            return;
        }
        if (mc.isPaused()) return;

        LabyrinthMusic.manage();

        // 处理跳过发包流程或在移动包之后直接改坐标的情况。
        applyBounds(mc.player);

        // 长廊徒步期间间歇随机出现 Glitch 故障效果（越靠近大厅越频繁/明显）
        if (stage() == CORRIDOR && mc.player.getZ() < HALL_JOIN_Z + 8.0D) {
            if (--nextGlitchTicks <= 0) {
                float depth = Mth.clamp((float) (mc.player.getZ() / HALL_JOIN_Z), 0.0F, 1.0F);
                float strength = 0.28F + depth * 0.36F;
                float dur = 0.16F + RNG.nextFloat() * 0.18F;
                ScreenFxManager.push(new LabyrinthGlitchScreenFx(dur, strength));
                nextGlitchTicks = (int) Mth.lerp(depth, 105, 58) + RNG.nextInt(45);
            }
        }

        // 对话确认后的抽搐阶段：两次强 Glitch + 镜头微震
        if (stage() == TWITCH) {
            if (!twitchGlitch1 && stageTime >= 0.18D) {
                twitchGlitch1 = true;
                ScreenFxManager.push(new LabyrinthGlitchScreenFx(0.26F, 0.72F));
                CameraShake.trigger(false);
            }
            if (!twitchGlitch2 && stageTime >= 0.92D) {
                twitchGlitch2 = true;
                ScreenFxManager.push(new LabyrinthGlitchScreenFx(0.32F, 0.88F));
                CameraShake.trigger(true);
            }
        }
    }

    private static boolean boundsActive(LocalPlayer player) {
        int st = stage();
        return (st == CORRIDOR || st == FIGHT || st == VICTORY)
                && player == mc().player && in(player.level()) && player.isAlive() && !player.isSpectator();
    }

    public static Vec3 clipMove(LocalPlayer player, Vec3 movement) {
        if (!boundsActive(player)) return movement;
        return LabyrinthBounds.clipMove(player.position(), movement, originX(), stage() >= FIGHT);
    }

    public static void applyBounds(LocalPlayer player) {
        if (!boundsActive(player)) return;
        boolean hallOnly = stage() >= FIGHT;
        double cx = originX();
        Vec3 pos = player.position();
        Vec3 target = LabyrinthBounds.limit(pos, cx, hallOnly);
        if (target.distanceToSqr(pos) > 1.0E-12D) player.setPos(target);
        Vec3 velocity = player.getDeltaMovement();
        Vec3 slide = LabyrinthBounds.slide(target, velocity, cx, hallOnly);
        if (pos.y < FLOOR && slide.y < 0) slide = new Vec3(slide.x, 0, slide.z);
        if (slide != velocity) player.setDeltaMovement(slide);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        if (isCinematicHudHidden()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiPostHideTransient(RenderGuiEvent.Post event) {
        if (!isCinematicHudHidden()) {
            ensureTransientHideGuiRestored();
            return;
        }
        Minecraft mc = mc();
        if (!transientHideGuiActive && mc != null && mc.options != null) {
            savedHideGui = mc.options.hideGui;
            mc.options.hideGui = true;
            transientHideGuiActive = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGuiPostRestoreTransient(RenderGuiEvent.Post event) {
        ensureTransientHideGuiRestored();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderHand(RenderHandEvent event) {
        if (isCutsceneLocked()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (event.getEntity() == mc().player && LabyrinthCamera.shouldHidePlayer()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (isCutsceneLocked()) {
            event.setCanRender(TriState.FALSE);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (isCutsceneLocked()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseButtonPre(InputEvent.MouseButton.Pre event) {
        if (isCutsceneLocked() && mc().screen == null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        if (isCutsceneLocked() && mc().screen == null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!isCutsceneLocked()) return;
        var input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!in(mc().level) || state == null) return;
        double age = session - redTextStart;
        if (age < 0.0D || age > 3.2D) return;

        float fadeIn = Mth.clamp((float) (age / 0.45D), 0.0F, 1.0F);
        float fadeOut = 1.0F - Mth.clamp((float) ((age - 2.1D) / 1.1D), 0.0F, 1.0F);
        float alpha = fadeIn * fadeIn * fadeOut * fadeOut;
        if (alpha <= 0.02F) return;

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc().font;
        String text = Component.translatable("labyrinth.lensouls.mystery_title").getString();
        int sw = mc().getWindow().getGuiScaledWidth();
        int sh = mc().getWindow().getGuiScaledHeight();

        float jx = (float) Math.sin(session * 39.0D) * 0.8F * alpha;
        float jy = (float) Math.cos(session * 47.0D) * 0.6F * alpha;

        int aByte = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
        int haloA = Mth.clamp(Math.round(alpha * 95.0F), 0, 255);
        // Minecraft Font.adjustColor() 将 alphaByte <= 3 强制视为 0xFF 满不透明，主字与光晕层分别守卫 >= 4
        if (aByte < 4 && haloA < 4) return;
        int color = (aByte << 24) | 0xE61C2E;
        int halo = (haloA << 24) | 0x6B040E;

        g.pose().pushPose();
        g.pose().translate(sw * 0.5F + jx, sh * 0.44F + jy, 0.0F);
        g.pose().scale(2.2F, 2.2F, 1.0F);
        int tw = font.width(text);
        if (haloA >= 4) {
            g.drawString(font, text, -tw / 2 + 1, -font.lineHeight / 2 + 1, halo, false);
            g.drawString(font, text, -tw / 2 - 1, -font.lineHeight / 2, halo, false);
        }
        if (aByte >= 4) {
            g.drawString(font, text, -tw / 2, -font.lineHeight / 2, color, false);
        }
        g.pose().popPose();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        lastSerial = 0;
    }

    public static void clear() {
        ensureTransientHideGuiRestored();
        if (mc().screen instanceof LabyrinthDialogueScreen dialogue) dialogue.forceClose();
        state = null;
        redTextStart = -10.0D;
        LabyrinthCamera.clear();
        LabyrinthMusic.clear();
        LabyrinthArt.clear();
        if (paused) {
            LabyrinthServer.pause(false);
            paused = false;
        }
        session = stageTime = 0.0D;
    }
}
