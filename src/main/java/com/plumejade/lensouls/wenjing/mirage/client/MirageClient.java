package com.plumejade.lensouls.wenjing.mirage.client;

import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import com.plumejade.lensouls.wenjing.client.WenJingClientEvents;
import com.plumejade.lensouls.wenjing.client.sound.WenJingBgmHandler;
import com.plumejade.lensouls.wenjing.client.vfx.WenJingWorldVfx;
import com.plumejade.lensouls.wenjing.mirage.*;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.network.WenJingVfxPayload;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.PacketDistributor;
import static com.plumejade.lensouls.wenjing.mirage.Mirage.*;

public final class MirageClient {
    static MirageWire.State state;
    static double time, age, session, phase = 1;
    private static long last;
    private static double heartbeat, phaseStart, fromPhase, stageStart, pageStart, previous;
    private static int lastSerial;
    private static boolean paused;
    private static final java.util.Set<String> firedCues = new java.util.HashSet<>();
    private static int lastCueStage = -1;
    // JiCangGui-identical transient hideGui guard to silence Jade and third-party Post-HUD overlays cleanly
    private static boolean transientPostHideGuiActive = false;
    private static boolean savedHideGuiBeforePost = false;

    static Minecraft mc() { return Minecraft.getInstance(); }
    static int stage() { return state == null ? 0 : state.stage(); }
    static double x() { return state == null ? .5 : state.origin() + .5; }
    static boolean reduced() { return mc().options.screenEffectScale().get() < .1; }

    static double smooth(double a, double b, double t) {
        double v = Mth.clamp((t - a) / (b - a), 0, 1);
        return v * v * (3 - 2 * v);
    }

    static double window(double t, double start, double end, double fade) {
        return smooth(start, start + fade, t) * (1 - smooth(end - fade, end, t));
    }

    public static void init(IEventBus bus) {
        MirageWire.receive = MirageClient::accept;
        MirageGuide.clientCueResolver = MirageCamera::animationCue;
        bus.addListener(MirageArt::register);
        bus.addListener(MirageArt::dimension);
        bus.addListener(MirageGuideRenderer::register);
        NeoForge.EVENT_BUS.register(MirageClient.class);
        NeoForge.EVENT_BUS.register(MirageArt.class);
        NeoForge.EVENT_BUS.register(MirageCamera.class);
    }

    static void input(int action) {
        if (stage() == TALK) PacketDistributor.sendToServer(new MirageWire.Input(state.serial(), state.page(), action));
    }

    private static void accept(MirageWire.State s) {
        if (!in(mc().level) || s.serial() < lastSerial || mc().player == null || !mc().player.isAlive()) return;
        if (state != null && s.stage() == ROAD && s.serial() != lastSerial) WenJingClientEvents.reset();
        boolean joined = state == null, transition = stage() != s.stage(), next = joined || s.serial() != state.serial();
        int prevStage = stage();
        if (joined) {
            WenJingBgmHandler.stop();
            last = System.nanoTime();
            phase = fromPhase = s.phase();
        }
        if (transition) {
            MirageCamera.change(prevStage, s.stage());
            MirageArt.change(prevStage, s.stage());
            stageStart = session - s.elapsed();
            previous = -.01;
            // Seamless animation-driven INTRO -> FIGHT handoff (mirage_cutscene_to_combat lands on exact idle_p1 pose — ZERO jarring flash/scaling ring!)
        }
        if (next) pageStart = session - s.elapsed();
        if (joined || state.phase() != s.phase()) { phaseStart = session; fromPhase = phase; }
        lastSerial = s.serial();
        state = s;
        heartbeat = session;
        updateTimes();
        if (stage() == TALK && next) {
            if (mc().screen instanceof MirageDialogue dialog) dialog.turn(s.page());
            else mc().setScreen(new MirageDialogue(s.page()));
        } else if (stage() != TALK && mc().screen instanceof MirageDialogue dialog) dialog.finish();
        if (transition) MirageMusic.change(s.stage());
    }

    private static void updateTimes() {
        age = session - pageStart;
        time = session - stageStart;
        phase = Mth.lerp(smooth(0, 1.2, session - phaseStart), fromPhase, stage() >= POEM ? 1 : state.phase());
    }

    @SubscribeEvent public static void frame(RenderFrameEvent.Pre event) { advance(); }

    private static void advance() {
        if (state == null) return;
        long now = System.nanoTime();
        boolean pause = mc().isPaused();
        if (pause != paused) { paused = pause; MirageServer.pause(pause); }
        if (!pause) session += Math.max(0, (now - last) * 1e-9);
        last = now;
        updateTimes();
        if (!pause && in(mc().level)) {
            cues();
            previous = time;
        }
    }

    public static boolean tick() {
        if (!in(mc().level) || mc().player == null || !mc().player.isAlive() || mc().player.isSpectator()) {
            if (state != null) clear();
            return false;
        }
        if (state == null) return true;
        advance();
        if (session - heartbeat > 12) { clear(); return true; }
        if (!paused) MirageMusic.manage();
        return true;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); lastSerial = 0; }

    public static void clear() {
        ensureTransientHideGuiRestored();
        firedCues.clear();
        lastCueStage = -1;
        state = null;
        MirageDialogue.clear();
        MirageCamera.clear();
        MirageMusic.clear();
        MirageArt.clear();
        if (paused) MirageServer.pause(false);
        paused = false;
        time = age = session = 0;
    }

    static boolean crossing(double at) { return previous < at && time >= at && time - at < .7; }

    /** Bulletproof once-per-stage cue gate: NEVER skips gunshots or audio cues even on dropped frames! */
    private static boolean fireOnce(String id, double at) {
        if (time < at || firedCues.contains(id)) return false;
        firedCues.add(id);
        return true;
    }

    /** Exact live-world gun muzzle position (falls back to clean actorYaw-rotated geometry so bullets NEVER vanish!). */
    private static Vec3 liveMuzzle(double at) {
        if (MirageArt.muzzle != null) return MirageArt.muzzle;
        Vec3 bp = MirageCamera.actor(at);
        double rad = Math.toRadians(MirageCamera.actorYaw(at));
        Vec3 fwd = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 rgt = new Vec3(-Math.cos(rad), 0, -Math.sin(rad));
        return bp.add(fwd.scale(0.92)).add(rgt.scale(0.34)).add(0, 1.44, 0);
    }

    static void vfx(WenJingVfxKind kind, Vec3 pos, Vec3 endPos, float scale, int color, int durationTicks, int extraInt) {
        WenJingWorldVfx.addTransient(new WenJingVfxPayload(kind, pos, endPos, scale, color, durationTicks, extraInt));
    }

    static void sound(SoundEvent event, float volume, float pitch) {
        mc().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    /**
     * Exact dark-fantasy cinematic anime SFX & VFX cue table powered by `fireOnce(...)` (ZERO skipped shots, ZERO wrong sounds!).
     */
    private static void cues() {
        if (stage() != lastCueStage || time < 0.04) {
            firedCues.clear();
            lastCueStage = stage();
        }
        if (stage() == INTRO) {
            // 0.55s: Holographic backpack construct -> 1.12s: heavy tactical lock-in -> 1.22s: dual thruster ignite!
            if (fireOnce("pack_holo", 0.55)) {
                sound(WenJingSounds.HOLO_CONSTRUCT.get(), 0.55f, 1.0f);
            }
            if (fireOnce("pack_lock", 1.12)) {
                sound(WenJingSounds.MIRAGE_REEL_PACK_LOCK.get(), 0.72f, 1.0f);
                vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.14f, 0, 5, 0);
            }
            if (fireOnce("pack_ignite", 1.22)) {
                sound(WenJingSounds.THRUSTER_SONIC.get(), 0.52f, 1.08f);
            }

            // All 7 WARP_RIFT Blinks -> Authentic combat WenJingSounds.BLINK_STEP (source: jicanggui/dash.ogg)!
            for (int i = 0; i < MirageCamera.BLINKS.length; i++) {
                double bt = MirageCamera.BLINKS[i];
                if (fireOnce("blink_" + i, bt)) {
                    Vec3 from = MirageCamera.actor(bt - 0.04).add(0, 1.15, 0);
                    Vec3 to = MirageCamera.actor(bt + 0.10).add(0, 1.15, 0);
                    sound(WenJingSounds.BLINK_STEP.get(), 0.78f, 0.96f + (i % 3) * 0.04f);
                    vfx(WenJingVfxKind.WARP_RIFT, from, Vec3.ZERO, 1.15f, 0x00DCFF, 10, 0);
                    vfx(WenJingVfxKind.WARP_RIFT, to, Vec3.ZERO, 1.15f, 0x00DCFF, 10, 0);
                    vfx(WenJingVfxKind.BLINK_BURST, from, to, 1.10f, 0x00DCFF, 10, 0);
                }
            }

            // 0-12s Precision-Aligned CQC Choreography: Rapid Punches -> Varied Impacts -> Crisp Dodges!
            // Combo A (1.98-3.72s): Inch-punch(2.14->2.24 palm-block) -> Jab/Parry(2.58->2.70 slap) -> Spin-elbow(2.86) vs Matrix lean dodge(2.98)!
            if (fireOnce("fp_inch", 2.06))   sound(WenJingSounds.MIRAGE_FAST_PUNCH_1.get(), 0.68f, 1.04f);
            if (fireOnce("hit_palm", 2.18))  sound(WenJingSounds.MIRAGE_HIT_PALM.get(),     0.78f, 1.00f);
            if (fireOnce("fp_jab", 2.50))    sound(WenJingSounds.MIRAGE_FAST_PUNCH_2.get(), 0.62f, 1.06f);
            if (fireOnce("hit_parry", 2.68)) sound(WenJingSounds.MIRAGE_HIT_PARRY.get(),    0.76f, 1.02f);
            if (fireOnce("fp_elbow", 2.82))  sound(WenJingSounds.MIRAGE_FAST_PUNCH_3.get(), 0.72f, 0.96f);
            if (fireOnce("dg_lean", 2.90))   sound(WenJingSounds.MIRAGE_DODGE_LEAN.get(),   0.74f, 1.02f);

            // Parry Counter (4.34-5.14s): Player thrust jab(4.42->4.50 cross-block) -> Backfist whip(4.80) vs Player low duck dodge(4.90)!
            if (fireOnce("fp_thrust", 4.34)) sound(WenJingSounds.MIRAGE_FAST_PUNCH_1.get(), 0.64f, 1.08f);
            if (fireOnce("hit_block", 4.46)) sound(WenJingSounds.MIRAGE_HIT_BLOCK.get(),    0.80f, 0.98f);
            if (fireOnce("fp_whip", 4.72))   sound(WenJingSounds.MIRAGE_FAST_PUNCH_2.get(), 0.70f, 1.02f);
            if (fireOnce("dg_duck", 4.81))   sound(WenJingSounds.MIRAGE_DODGE_DUCK.get(),   0.76f, 1.00f);

            // Heavy Roundhouse (5.26-6.72s): Sweeping kick wind-up(5.52) -> Booming double-forearm guard impact(5.72)!
            if (fireOnce("wh_round", 5.52))  sound(WenJingSounds.MIRAGE_WHOOSH.get(),          0.66f, 0.94f);
            if (fireOnce("hit_heavy", 5.71)) sound(WenJingSounds.MIRAGE_HIT_HEAVY_BLOCK.get(), 0.86f, 0.96f);

            // Low Iron Sweep (6.72-7.52s): Low heavy sweep(7.05) -> Player wide split-leg leap dodge(7.12)!
            if (fireOnce("wh_sweep", 7.05))  sound(WenJingSounds.MIRAGE_WHOOSH.get(),      0.66f, 0.86f);
            if (fireOnce("dg_leap", 7.12)) {
                sound(WenJingSounds.MIRAGE_DODGE_LEAP.get(), 0.74f, 1.02f);
                sound(WenJingSounds.MIRAGE_LEAP.get(),       0.32f, 1.08f);
            }

            // Flying Knee -> Twin-Palm Blast (7.64-8.95s): Knee drive(7.77->7.92 body hit!) -> Twin-palm thrust(8.13->8.30 shockwave!)
            if (fireOnce("fp_knee", 7.77))   sound(WenJingSounds.MIRAGE_FAST_PUNCH_3.get(), 0.68f, 0.92f);
            if (fireOnce("hit_knee", 7.91)) {
                sound(WenJingSounds.MIRAGE_HIT_KNEE.get(), 0.86f, 0.96f);
                sound(SoundEvents.PLAYER_HURT,             0.56f, 0.98f);
            }
            if (fireOnce("fp_palm", 8.13))   sound(WenJingSounds.MIRAGE_FAST_PUNCH_2.get(), 0.68f, 0.94f);
            if (fireOnce("hit_blast", 8.30)) {
                sound(WenJingSounds.MIRAGE_PALM_BLAST.get(),       0.78f, 1.00f);
                sound(WenJingSounds.MIRAGE_HIT_HEAVY_BLOCK.get(),  0.42f, 0.88f);
                sound(SoundEvents.PLAYER_HURT,                     0.54f, 0.92f);
            }

            // Final Flying Kick wind-up whoosh (20.88s)
            if (fireOnce("wh_kick", 20.88))  sound(WenJingSounds.MIRAGE_WHOOSH.get(), 0.66f, 0.90f);

            // CQC visual hit sparks / rings / camera shakes synced to exact visual contact frames
            double[] martialVfx = {2.24, 2.70, 4.50, 5.72, 7.26, 7.92, 8.30};
            for (int i = 0; i < martialVfx.length; i++) {
                double ht = martialVfx[i];
                if (fireOnce("mvfx_" + i, ht)) {
                    boolean isBlock = (ht == 2.24 || ht == 2.70 || ht == 4.50);
                    boolean isBlast = (ht == 8.30);
                    double yOff = (ht == 7.26) ? 0.32 : (ht == 5.72 ? 1.32 : 1.18);
                    Vec3 mid = MirageCamera.actor(ht).lerp(MirageCamera.player(ht), 0.52).add(0, yOff, 0);

                    if (isBlast) {
                        vfx(WenJingVfxKind.METEOR_SHOCKWAVE, new Vec3(mid.x, FLOOR + 0.08, mid.z), Vec3.ZERO, 3.8f, 0x4CEBFF, 14, 0);
                        vfx(WenJingVfxKind.GRAZE_SPARK, mid, Vec3.ZERO, 1.45f, 0xFFFFFF, 11, 0);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.28f, 0, 8, 0);
                    } else if (isBlock) {
                        vfx(WenJingVfxKind.GRAZE_SPARK, mid, Vec3.ZERO, 1.05f, 0x7CEEFF, 8, 0);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.11f, 0, 4, 0);
                    } else if (ht == 7.26) {
                        // Sweep air-graze shockwave beneath jumping player (no body hit!)
                        vfx(WenJingVfxKind.METEOR_SHOCKWAVE, new Vec3(mid.x, FLOOR + 0.08, mid.z), Vec3.ZERO, 2.4f, 0x8CE8FF, 11, 0);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.14f, 0, 5, 0);
                    } else {
                        vfx(WenJingVfxKind.GRAZE_SPARK, mid, Vec3.ZERO, 1.35f, 0xFFFFFF, 10, 0);
                        if (ht == 5.72) {
                            vfx(WenJingVfxKind.LANCE_REDIRECT_RING, mid, Vec3.ZERO, 1.55f, 0x4CEBFF, 10, 0);
                        }
                        vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.22f, 0, 7, 0);
                    }
                }
            }
            if (fireOnce("sep_thrust", 8.95)) {
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.58f, 1.04f);
            }

            // Line 5 (10.65 - 12.68s): Crisp pistol draw + 2x clean non-overlapping EM rapid bursts (NO echo, NO muddy graze crackle!)
            if (fireOnce("gun_draw", 10.65)) {
                sound(WenJingSounds.MIRAGE_GUN_DRAW.get(), 0.56f, 1.05f);
            }
            if (fireOnce("dg_slide_r", 10.98)) {
                sound(WenJingSounds.MIRAGE_DODGE_SLIDE_R.get(), 0.48f, 1.00f);
            }
            if (fireOnce("em_burst_1", 11.08)) {
                sound(WenJingSounds.MIRAGE_EM_BURST.get(), 0.80f, 1.00f);
            }
            if (fireOnce("dg_slide_l", 12.14)) {
                sound(WenJingSounds.MIRAGE_DODGE_SLIDE_L.get(), 0.48f, 1.02f);
            }
            if (fireOnce("em_burst_2", 12.23)) {
                sound(WenJingSounds.MIRAGE_EM_BURST.get(), 0.80f, 1.05f);
            }
            for (int i = 0; i < MirageCamera.SHOTS.length; i++) {
                double st = MirageCamera.SHOTS[i];
                if (fireOnce("shot_" + i, st)) {
                    Vec3 from = liveMuzzle(st);
                    Vec3 pAim = MirageCamera.player(st - 0.04).add((i % 2 == 0 ? -0.22 : 0.22), 1.05, 0.0);
                    Vec3 overshoot = pAim.add(pAim.subtract(from).normalize().scale(5.0));
                    vfx(WenJingVfxKind.GUN_MUZZLE_TRACER, from, overshoot, 1.05f, 0x00EEFF, 9, 0);
                }
            }
            double[] grazes = {11.20, 11.50, 12.35, 12.65};
            for (int i = 0; i < grazes.length; i++) {
                double gt = grazes[i];
                if (fireOnce("graze_" + i, gt)) {
                    Vec3 pAt = MirageCamera.player(gt).add(gt < 11.8 ? -0.45 : 0.45, 1.02, 0.15);
                    vfx(WenJingVfxKind.GRAZE_SPARK, pAt, Vec3.ZERO, 1.05f, 0x78E6FF, 9, 0);
                }
            }

            // Line 6 (12.68 - 13.80s): Subtle short-jet rise into aerial hover -> "吾名文镜" crisp pure-music accent beat!
            if (fireOnce("hover_lift", 12.68)) {
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.36f, 1.12f);
            }
            if (fireOnce("name_freeze", 13.25)) {
                vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.14f, 0, 5, 0);
            }

            // Line 7 (14.12 - 17.95s): Arm-swing -> crisp Book Flip -> arcane cast bloom -> continuous rapid spell-barrage volley!
            if (fireOnce("book_arm_swing", 14.12)) {
                sound(JicangguiSounds.ARM_SWING.get(), 0.72f, 1.04f);
            }
            if (fireOnce("book_open", 14.20)) {
                sound(WenJingSounds.BOOK_FLIP.get(), 0.95f, 1.00f);
                sound(WenJingSounds.MIRAGE_REEL_BOOK_CHIME.get(), 0.20f, 1.05f);
            }
            if (fireOnce("barrage_1", 14.78)) {
                sound(WenJingSounds.MIRAGE_BARRAGE_CAST.get(), 0.46f, 1.00f);
            }
            if (fireOnce("barrage_volley_1", 15.05)) {
                sound(WenJingSounds.MIRAGE_BARRAGE_VOLLEY.get(), 0.76f, 1.00f);
            }
            if (fireOnce("barrage_volley_2", 16.32)) {
                sound(WenJingSounds.MIRAGE_BARRAGE_VOLLEY.get(), 0.68f, 1.06f);
            }
            if (fireOnce("barrage_graze_1", 16.10)) {
                Vec3 pAt = MirageCamera.player(16.10).add(-0.55, 1.02, -0.2);
                sound(WenJingSounds.GRAZE_SPARK.get(), 0.36f, 1.12f);
                vfx(WenJingVfxKind.GRAZE_SPARK, pAt, Vec3.ZERO, 1.10f, 0xFFE070, 9, 0);
            }
            if (fireOnce("barrage_graze_2", 17.05)) {
                Vec3 pAt = MirageCamera.player(17.05).add(0.55, 1.02, -0.2);
                sound(WenJingSounds.GRAZE_SPARK.get(), 0.36f, 1.12f);
                vfx(WenJingVfxKind.GRAZE_SPARK, pAt, Vec3.ZERO, 1.10f, 0x4CEBFF, 9, 0);
            }

            // Line 8 (18.14 - 20.60s): 3 crisp shots cleanly dodged (right -> left -> duck) -> Grapple Lock -> Short-Jet Vault -> Exec!
            if (fireOnce("gvdodge_1", 18.14)) {
                sound(WenJingSounds.MIRAGE_DODGE_LEAN.get(), 0.38f, 1.06f);
            }
            if (fireOnce("em_burst_3", 18.20)) {
                sound(WenJingSounds.MIRAGE_EM_BURST.get(), 0.74f, 1.12f);
            }
            double[] gvShots = {18.22, 18.36, 18.50};
            double[][] gvMissOff = {{-0.72, 1.08, 0.0}, {0.72, 1.06, 0.0}, {0.0, 1.62, 0.0}};
            for (int i = 0; i < gvShots.length; i++) {
                double st = gvShots[i];
                if (fireOnce("gvshot_" + i, st)) {
                    Vec3 from = liveMuzzle(st);
                    Vec3 nearMiss = MirageCamera.player(st).add(gvMissOff[i][0], gvMissOff[i][1], gvMissOff[i][2]);
                    Vec3 overshoot = nearMiss.add(nearMiss.subtract(from).normalize().scale(5.2));
                    vfx(WenJingVfxKind.GUN_MUZZLE_TRACER, from, overshoot, 1.00f, 0x00EEFF, 8, 0);
                    vfx(WenJingVfxKind.GRAZE_SPARK, nearMiss, Vec3.ZERO, 0.92f, 0x78E6FF, 7, 0);
                }
            }
            if (fireOnce("grapple_fire", 18.66)) {
                sound(WenJingSounds.GRAPPLE_FIRE.get(), 0.68f, 1.05f);
            }
            if (fireOnce("grapple_hit", 18.82)) {
                Vec3 pChest = MirageCamera.player(18.82).add(0, 1.08, 0);
                sound(WenJingSounds.GRAPPLE_HIT.get(), 0.72f, 1.06f);
                sound(SoundEvents.PLAYER_HURT, 0.68f, 1.04f);
                vfx(WenJingVfxKind.TACTICAL_LOCK_RETICLE, pChest, Vec3.ZERO, 1.32f, 0x00EEFF, 14, 0);
                vfx(WenJingVfxKind.LANCE_REDIRECT_RING, pChest, Vec3.ZERO, 1.68f, 0xFF3B66, 11, 0);
                vfx(WenJingVfxKind.GRAZE_SPARK, pChest, Vec3.ZERO, 1.65f, 0xFF5577, 10, 0);
                vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.28f, 0, 7, 0);
            }
            if (fireOnce("grapple_vault", 18.96)) {
                Vec3 p0 = MirageCamera.actor(18.96).add(0, 1.15, 0);
                Vec3 apex = MirageCamera.at(0.4, 5.20, -13.4);
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.62f, 1.10f);
                vfx(WenJingVfxKind.BLINK_BURST, p0, apex, 1.15f, 0x00DCFF, 11, 0);
            }
            if (fireOnce("grapple_snap", 19.24)) {
                Vec3 snapPos = MirageCamera.actor(19.24).lerp(MirageCamera.player(19.24).add(0, 1.1, 0), 0.5);
                sound(WenJingSounds.MIRAGE_GRAPPLE_SNAP.get(), 0.56f, 1.0f);
                vfx(WenJingVfxKind.GRAPPLE_SNAP_SPARK, snapPos, Vec3.ZERO, 1.10f, 0x00DCFF, 10, 0);
            }
            if (fireOnce("grapple_exec", 19.80)) {
                Vec3 from = liveMuzzle(19.80);
                Vec3 aim = MirageCamera.player(19.80).add(0.38, 1.05, 0.0);
                Vec3 overshoot = aim.add(aim.subtract(from).normalize().scale(6.5));
                sound(WenJingSounds.CHARGED_EXECUTION.get(), 0.72f, 1.22f);
                sound(SoundEvents.PLAYER_HURT, 0.72f, 0.96f);
                vfx(WenJingVfxKind.EXECUTION_BEAM_RIPPLE, from, overshoot, 1.22f, 0xFF2E54, 11, 0);
                vfx(WenJingVfxKind.LANCE_REDIRECT_RING, aim, Vec3.ZERO, 1.75f, 0xFF2E54, 11, 0);
                vfx(WenJingVfxKind.GRAZE_SPARK, aim, Vec3.ZERO, 1.60f, 0xFF6080, 10, 0);
                vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.32f, 0, 8, 0);
            }

            // Line 9 (20.78 - 22.50s): Kick Finisher -> Mirror-Floor Skid -> Clean 1.0s runway into 23.5s drum drop!
            if (fireOnce("kick_impact", 21.02)) {
                Vec3 hitPos = MirageCamera.player(21.02).add(0, 1.10, 0.25);
                sound(WenJingSounds.MIRAGE_PALM_BLAST.get(), 0.88f, 0.88f);
                sound(WenJingSounds.MIRAGE_HIT_KNEE.get(), 0.52f, 0.82f);
                sound(SoundEvents.PLAYER_HURT, 0.78f, 0.88f);
                vfx(WenJingVfxKind.LANCE_REDIRECT_RING, hitPos, Vec3.ZERO, 1.85f, 0x8CE8FF, 12, 0);
                vfx(WenJingVfxKind.GRAZE_SPARK, hitPos, Vec3.ZERO, 1.50f, 0xFFFFFF, 11, 0);
                vfx(WenJingVfxKind.CAMERA_SHAKE, Vec3.ZERO, Vec3.ZERO, 0.36f, 0, 10, 0);
            }
            if (fireOnce("floor_skid_sfx", 21.48)) {
                sound(WenJingSounds.MIRAGE_FLOOR_SKID.get(), 0.62f, 1.0f);
            }
            if (fireOnce("glide_center_jet", 21.65)) {
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.48f, 0.98f);
            }
            double[] skidSparks = {21.52, 21.82, 22.14, 22.46};
            for (int i = 0; i < skidSparks.length; i++) {
                double skt = skidSparks[i];
                if (fireOnce("skid_fx_" + i, skt)) {
                    Vec3 boot = MirageCamera.player(skt).add(0, 0.12, 0.15);
                    vfx(WenJingVfxKind.GRAZE_SPARK, boot, Vec3.ZERO, 0.88f, 0x8AE8FF, 8, 0);
                }
            }
        } else if (stage() == POEM) {
            if (fireOnce("poem_shutter", 31.0)) sound(SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath("exposure", "item.camera.shutter_close")), .13f, .98f);
        } else if (stage() == EXIT && fireOnce("exit_burst", 0.32)) {
            vfx(WenJingVfxKind.PHASE_BURST, new Vec3(x(), FLOOR + 1.8, GATE), Vec3.ZERO, 2.0f, 0x8CE8FF, 24, 0);
        }
    }

    public static boolean isCinematicHudHidden() {
        return state != null && in(mc().level)
                && (stage() == TALK || (stage() == INTRO && time < INTRO_SECONDS) || stage() == POEM || stage() == LEAVE);
    }

    /** Block ALL attack / use / pick-block actions during cutscene (matching JiCangGui cutscene lock!). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void blockInteractions(InputEvent.InteractionKeyMappingTriggered event) {
        if (state != null && in(mc().level) && stage() == INTRO && time < INTRO_SECONDS) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void blockMouseClicks(InputEvent.MouseButton.Pre event) {
        if (state != null && in(mc().level) && stage() == INTRO && time < INTRO_SECONDS && mc().screen == null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hideHudLayers(RenderGuiLayerEvent.Pre event) {
        if (isCinematicHudHidden()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void hideNameTags(RenderNameTagEvent event) {
        if (isCinematicHudHidden()) {
            event.setCanRender(TriState.FALSE);
        }
    }

    /** Suppress Jade & third-party RenderGuiEvent.Post overlays during TALK/INTRO without touching user's real F1! */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiPostBegin(RenderGuiEvent.Post event) {
        if (!isCinematicHudHidden()) return;
        Minecraft mc = mc();
        if (mc.options == null || transientPostHideGuiActive) return;
        savedHideGuiBeforePost = mc.options.hideGui;
        mc.options.hideGui = true;
        transientPostHideGuiActive = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hud(RenderGuiEvent.Post event) {
        ensureTransientHideGuiRestored();
        if (state == null || mc().options.hideGui) return;
        MirageArt.text(event.getGuiGraphics());
        MirageDialogue.overlay(event.getGuiGraphics());
    }

    private static void ensureTransientHideGuiRestored() {
        if (!transientPostHideGuiActive) return;
        transientPostHideGuiActive = false;
        Minecraft mc = mc();
        if (mc.options != null) {
            mc.options.hideGui = savedHideGuiBeforePost;
        }
    }

    @SubscribeEvent
    public static void move(MovementInputUpdateEvent event) {
        if (state == null) return;
        var keys = event.getInput();
        if (stage() == TALK || stage() == INTRO && time < INTRO_SECONDS) {
            keys.leftImpulse = keys.forwardImpulse = 0;
            keys.up = keys.down = keys.left = keys.right = keys.jumping = keys.shiftKeyDown = false;
        } else if (stage() == ROAD || stage() == FOLD) {
            double yaw = Math.toRadians(mc().player.getYRot()), dx = mc().player.getX() - x();
            double lateral = keys.leftImpulse * Math.cos(yaw) - keys.forwardImpulse * Math.sin(yaw);
            if (dx * lateral > 0) {
                double width = stage() == ROAD ? 7.5 : 6.5;
                double loss = lateral * smooth(width - 1.8, width, Math.abs(dx));
                keys.leftImpulse -= loss * Math.cos(yaw);
                keys.forwardImpulse += loss * Math.sin(yaw);
            }
        }
    }
}
