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
        if (joined || (transition && s.stage() == ROAD)) {
            MirageDaylight.CLIENT.reset(mc().player.getZ(), s.stage() >= HALL);
        }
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
        if (!mc().isPaused()) MirageDaylight.CLIENT.tick(mc().player.getZ(), stage() >= HALL);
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
        MirageDaylight.CLIENT.reset(0, false);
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

    /** Exact live-world rendered player root position (base trajectory + Blockbench rootOffsetWorld!). */
    private static Vec3 playerActual(double at) {
        return MirageCamera.player(at).add(MiragePlayerChoreography.rootOffsetWorld(at, MirageCamera.playerYaw(at)));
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
            // 0.05s -> 0.26s: Instant opening kick launching player 14 blocks back (-2.4 -> -16.8)!
            if (fireOnce("open_kick_sfx", 0.05)) {
                sound(WenJingSounds.MIRAGE_ROUNDHOUSE_KICK.get(), 0.88f, 1.06f);
            }
            if (fireOnce("open_kick_hit", 0.26)) {
                Vec3 hitP = playerActual(0.26).add(0.0, 1.12, 0.28);
                vfx(WenJingVfxKind.LANCE_REDIRECT_RING, hitP, Vec3.ZERO, 1.48f, 0x6EEBFF, 10, 99);
                vfx(WenJingVfxKind.METEOR_SHOCKWAVE, new Vec3(hitP.x, FLOOR + 0.08, hitP.z), Vec3.ZERO, 3.2f, 0x4CEBFF, 12, 99);
                WenJingWorldVfx.emitFineSparks(hitP, new Vec3(0.0, 0.24, -1.0), 22, 4.8f, 0.135f, 0x9AF2FF, true);
            }
            double[] openSkidSparks = {0.78, 0.96, 1.16, 1.36};
            for (int i = 0; i < openSkidSparks.length; i++) {
                double skt = openSkidSparks[i];
                if (fireOnce("open_skid_" + i, skt)) {
                    boolean frontBoot = (i % 2 == 0);
                    Vec3 pNow = playerActual(skt);
                    Vec3 boot = new Vec3(pNow.x + (frontBoot ? -0.14 : 0.14), FLOOR + 0.04, pNow.z + (frontBoot ? 0.24 : -0.20));
                    WenJingWorldVfx.emitFineSparks(boot, new Vec3(0.0, 0.34, 1.0), 7, (float) (3.2 - i * 0.4), 0.098f, 0x8CEEFF, true);
                }
            }

            // 0.48s: Holographic backpack construct -> 1.22s: heavy tactical lock-in -> 1.34s: dual thruster ignite & 14m pursuit!
            if (fireOnce("pack_holo", 0.48)) {
                sound(WenJingSounds.HOLO_CONSTRUCT.get(), 0.55f, 1.0f);
            }
            if (fireOnce("pack_lock", 1.22)) {
                sound(WenJingSounds.MIRAGE_REEL_PACK_LOCK.get(), 0.72f, 1.0f);
                vfx(WenJingVfxKind.CAMERA_SHAKE, MirageCamera.actor(1.22), Vec3.ZERO, 0.28f, 0, 6, 0);
            }
            if (fireOnce("pack_ignite", 1.36)) {
                sound(WenJingSounds.THRUSTER_SONIC.get(), 0.78f, 1.12f);
            }
            if (fireOnce("pursuit_burst", 1.44)) {
                sound(WenJingSounds.BLINK_STEP.get(), 0.68f, 0.92f);
            }

            // Close-quarters afterimage dashes (4.22 / 5.14 / 7.52s): PURE Fresnel afterimages + jetpack thrust (NO mid-torso geometric sigil!)
            for (int i = 0; i < MirageCamera.CQC_DASHES.length; i++) {
                double dt = MirageCamera.CQC_DASHES[i];
                if (fireOnce("cqc_dash_" + i, dt)) {
                    sound(WenJingSounds.BLINK_STEP.get(), 0.72f, 1.02f + (i % 2) * 0.06f);
                }
            }

            // True long-range cross-arena WARP_RIFT spatial warps ONLY (10.85 / 12.00 Gun flanks & 20.78 Behind-the-back ambush!)
            for (int i = 0; i < MirageCamera.WARPS.length; i++) {
                double wt = MirageCamera.WARPS[i];
                if (fireOnce("warp_" + i, wt)) {
                    Vec3 from = MirageCamera.actor(wt - 0.04).add(0, 1.15, 0);
                    Vec3 to = MirageCamera.actor(wt + 0.10).add(0, 1.15, 0);
                    sound(WenJingSounds.BLINK_STEP.get(), 0.80f, 0.96f + (i % 3) * 0.04f);
                    vfx(WenJingVfxKind.WARP_RIFT, from, Vec3.ZERO, 1.15f, 0x00DCFF, 10, 0);
                    vfx(WenJingVfxKind.WARP_RIFT, to, Vec3.ZERO, 1.15f, 0x00DCFF, 10, 0);
                    vfx(WenJingVfxKind.BLINK_BURST, from, to, 1.10f, 0x00DCFF, 10, 0);
                }
            }

            // 0-10s Precision-Aligned CQC SFX: every impact peak calibrated to visual contact + 25..35ms (eye-leads-ear sweet spot!)
            // Combo A: Inch-punch(2.45 -> peak 2.48) -> Jab/Parry(2.88 -> peak 2.91) -> Spin-elbow dodge(3.18 -> peak 3.22)
            if (fireOnce("fp_inch", 2.33))   sound(WenJingSounds.MIRAGE_FAST_PUNCH_1.get(), 0.48f, 1.04f);
            if (fireOnce("hit_palm", 2.36))  sound(WenJingSounds.MIRAGE_HIT_PALM.get(),     0.78f, 1.00f);
            if (fireOnce("fp_jab", 2.78))    sound(WenJingSounds.MIRAGE_FAST_PUNCH_2.get(), 0.44f, 1.06f);
            if (fireOnce("hit_parry", 2.87)) sound(WenJingSounds.MIRAGE_HIT_PARRY.get(),    0.76f, 1.02f);
            if (fireOnce("fp_elbow", 3.07))  sound(WenJingSounds.MIRAGE_FAST_PUNCH_3.get(), 0.56f, 0.96f);
            if (fireOnce("dg_lean", 3.10))   sound(WenJingSounds.MIRAGE_DODGE_LEAN.get(),   0.48f, 1.02f);

            // Parry Counter: Hand kung-fu block/deflect(4.59 -> peak 4.73 = +30ms after 4.70!) -> duck under backfist(5.04 -> peak 5.13)
            if (fireOnce("parry_kungfu", 4.59))   sound(WenJingSounds.MIRAGE_HAND_KUNGFU.get(),    0.90f, 1.00f);
            if (fireOnce("dg_duck", 5.04))        sound(WenJingSounds.MIRAGE_DODGE_DUCK.get(),     0.55f, 1.00f);

            // Heavy Roundhouse: Custom single-track whoosh+impact(5.68 -> onset 5.78, heavy peak 5.95 = +30ms after 5.92!)
            if (fireOnce("rh_kick_sfx", 5.68)) sound(WenJingSounds.MIRAGE_ROUNDHOUSE_KICK.get(), 0.90f, 1.00f);

            // Low Iron Sweep: Early wind-up whoosh(7.05 -> peak 7.45 = +30ms after 7.42 floor graze!) + crisp leap cue(7.22)
            if (fireOnce("wh_sweep", 7.05))  sound(WenJingSounds.MIRAGE_WHOOSH.get(),     0.68f, 0.86f);
            if (fireOnce("dg_leap", 7.22))   sound(WenJingSounds.MIRAGE_DODGE_LEAP.get(), 0.52f, 1.02f);
            if (fireOnce("sweep_jump_sparks", 7.23)) {
                Vec3 pJ = playerActual(7.23);
                WenJingWorldVfx.emitFineSparks(new Vec3(pJ.x, FLOOR + 0.04, pJ.z + 0.16), new Vec3(0.0, 0.42, 0.90), 8, 2.8f, 0.095f, 0x8CEEFF, true);
            }
            if (fireOnce("sweep_land_sparks", 7.62)) {
                Vec3 pL = playerActual(7.62);
                WenJingWorldVfx.emitFineSparks(new Vec3(pL.x, FLOOR + 0.04, pL.z - 0.18), new Vec3(0.0, 0.36, -0.92), 9, 2.9f, 0.098f, 0x8CEEFF, true);
            }

            // Flying Knee(8.12 -> peak 8.15) -> Twin-Palm Blast(8.36 -> peak 8.53 = +30ms after 8.50, zero premature hurt sound!)
            if (fireOnce("fp_knee", 7.98))   sound(WenJingSounds.MIRAGE_FAST_PUNCH_3.get(), 0.50f, 0.92f);
            if (fireOnce("hit_knee", 8.14))  sound(WenJingSounds.MIRAGE_HIT_KNEE.get(),     0.82f, 0.96f);
            if (fireOnce("hit_blast", 8.36)) {
                sound(WenJingSounds.MIRAGE_CQC_PALM_BLAST.get(), 0.92f, 1.00f);
            }

            // Final Flying Kick (same crisp roundhouse_kick.ogg slightly deeper, 0.224s peak aligned to 21.15s!)
            if (fireOnce("wh_kick", 20.91))  sound(WenJingSounds.MIRAGE_ROUNDHOUSE_KICK.get(), 0.95f, 0.94f);

            // CQC restrained pinpoint sparks / rings (restores crisp 05:58 git visual clarity — zero muddy over-sized rings!)
            double[] martialVfx = {2.45, 2.88, 4.70, 5.92, 7.42, 8.12, 8.50};
            for (int i = 0; i < martialVfx.length; i++) {
                double ht = martialVfx[i];
                if (fireOnce("mvfx_" + i, ht)) {
                    Vec3 bossP = MirageCamera.actor(ht);
                    Vec3 playP = playerActual(ht);
                    Vec3 toPlayer = playP.subtract(bossP);
                    Vec3 pushDir = toPlayer.lengthSqr() > 1e-4 ? toPlayer.normalize() : new Vec3(0, 0, -1);

                    if (ht == 8.50) {
                        // Twin-palm blast right on player chest (+Z front of torso) -> restrained shockwave & crisp needle sparks
                        Vec3 hitP = playP.add(0.0, 1.14, 0.30);
                        vfx(WenJingVfxKind.METEOR_SHOCKWAVE, new Vec3(hitP.x, FLOOR + 0.08, hitP.z), Vec3.ZERO, 3.6f, 0x4CEBFF, 14, 99);
                        WenJingWorldVfx.emitFineSparks(hitP, pushDir.add(0, 0.22, 0), 18, 4.2f, 0.115f, 0x7CEEFF, true);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, hitP, Vec3.ZERO, 1.10f, 0, 10, 0);
                    } else if (ht == 2.45 || ht == 2.88 || ht == 4.70) {
                        // Light forearm-block / wrist-parry: sleek fine needle sparks ONLY (NO redirect ring!)
                        Vec3 contact = (ht == 4.70)
                                ? bossP.add(0.0, 1.22, -0.34)
                                : (ht == 2.88 ? playP.lerp(bossP, 0.46).add(0.10, 1.18, 0.0) : playP.add(0.0, 1.18, 0.34));
                        Vec3 tangent = new Vec3(-pushDir.z, 0.32, pushDir.x);
                        WenJingWorldVfx.emitFineSparks(contact, tangent, 9, 2.9f, 0.088f, 0x88EEFF, true);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, contact, Vec3.ZERO, 0.36f, 0, 5, 0);
                    } else if (ht == 7.42) {
                        // Low sweep skimming mirror floor strictly at FLOOR + 0.06 -> restrained floor ripple & fine sparks
                        Vec3 mid = bossP.lerp(playP, 0.52);
                        Vec3 floorGraze = new Vec3(mid.x, FLOOR + 0.06, mid.z);
                        vfx(WenJingVfxKind.METEOR_SHOCKWAVE, new Vec3(floorGraze.x, FLOOR + 0.08, floorGraze.z), Vec3.ZERO, 2.3f, 0x8CE8FF, 11, 99);
                        WenJingWorldVfx.emitFineSparks(floorGraze, new Vec3(0.6, 0.48, -0.4), 10, 3.0f, 0.085f, 0x8CE8FF, false);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, floorGraze, Vec3.ZERO, 0.45f, 0, 6, 0);
                    } else if (ht == 5.92) {
                        // Heavy roundhouse impact -> restrained crisp ring (1.30) + fine sparks
                        Vec3 guardP = playP.add(0.08, 1.32, 0.30);
                        WenJingWorldVfx.emitFineSparks(guardP, pushDir.add(0, 0.28, 0), 14, 3.8f, 0.105f, 0x88F0FF, true);
                        vfx(WenJingVfxKind.LANCE_REDIRECT_RING, guardP, Vec3.ZERO, 1.30f, 0x4CEBFF, 10, 99);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, guardP, Vec3.ZERO, 0.88f, 0, 9, 0);
                    } else {
                        // 8.12s Flying knee -> compact small ring (1.05) + crisp fine sparks
                        Vec3 kneeP = playP.add(0.0, 0.96, 0.26);
                        WenJingWorldVfx.emitFineSparks(kneeP, pushDir.add(0, 0.20, 0), 13, 3.5f, 0.100f, 0xA8F6FF, true);
                        vfx(WenJingVfxKind.LANCE_REDIRECT_RING, kneeP, Vec3.ZERO, 1.05f, 0x8CE8FF, 8, 99);
                        vfx(WenJingVfxKind.CAMERA_SHAKE, kneeP, Vec3.ZERO, 0.70f, 0, 8, 0);
                    }
                }
            }
            if (fireOnce("sep_thrust", 8.95)) {
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.58f, 1.04f);
            }
            // Subtle mirror-floor boot-heel sparks on the 2.2m twin-palm braking skid (NO floor-skid SFX — keeps final kick SFX unique!)
            double[] palmSkidSparks = {8.90, 9.10, 9.32, 9.56};
            for (int i = 0; i < palmSkidSparks.length; i++) {
                double skt = palmSkidSparks[i];
                if (fireOnce("palm_skid_" + i, skt)) {
                    boolean frontBoot = (i % 2 == 0);
                    Vec3 pNow = playerActual(skt);
                    Vec3 boot = new Vec3(pNow.x + (frontBoot ? -0.14 : 0.14), FLOOR + 0.04, pNow.z + (frontBoot ? 0.24 : -0.20));
                    WenJingWorldVfx.emitFineSparks(boot, new Vec3(0.0, 0.34, 1.0), 6, (float) (2.8 - i * 0.35), 0.092f, 0x8CEEFF, true);
                }
            }

            // Line 5 (10.65 - 12.68s): Crisp pistol draw + 2x clean non-overlapping EM rapid bursts (NO echo, NO muddy graze crackle!)
            if (fireOnce("gun_draw", 10.65)) {
                sound(WenJingSounds.MIRAGE_GUN_DRAW.get(), 0.56f, 1.05f);
            }
            if (fireOnce("dg_slide_r", 11.09)) {
                sound(WenJingSounds.MIRAGE_DODGE_SLIDE_R.get(), 0.48f, 1.00f);
            }
            if (fireOnce("em_burst_1", 11.19)) {
                sound(WenJingSounds.MIRAGE_EM_BURST.get(), 0.80f, 1.00f);
            }
            if (fireOnce("dg_slide_l", 12.23)) {
                sound(WenJingSounds.MIRAGE_DODGE_SLIDE_L.get(), 0.48f, 1.02f);
            }
            if (fireOnce("em_burst_2", 12.34)) {
                sound(WenJingSounds.MIRAGE_EM_BURST.get(), 0.80f, 1.05f);
            }
            for (int i = 0; i < MirageCamera.SHOTS.length; i++) {
                double st = MirageCamera.SHOTS[i];
                if (fireOnce("shot_" + i, st)) {
                    Vec3 from = liveMuzzle(st);
                    Vec3 pAim = MirageCamera.player(st - 0.04).add((i % 2 == 0 ? -0.22 : 0.22), 1.05, 0.0);
                    Vec3 overshoot = pAim.add(pAim.subtract(from).normalize().scale(5.0));
                    vfx(WenJingVfxKind.GUN_MUZZLE_TRACER, from, overshoot, 1.05f, 0x00EEFF, 9, state != null ? state.actor() : 0);
                }
            }
            // Crisp boot-friction sparks strictly flush on FLOOR + 0.04 at the trailing planted boot during evasive slides!
            double[] slideSparks = {11.14, 11.30, 11.46, 12.26, 12.44, 12.60};
            for (int i = 0; i < slideSparks.length; i++) {
                double gt = slideSparks[i];
                if (fireOnce("graze_" + i, gt)) {
                    boolean rightSlide = gt < 11.8;
                    Vec3 pNow = playerActual(gt);
                    Vec3 boot = new Vec3(pNow.x + (rightSlide ? -0.18 : 0.18), FLOOR + 0.04, pNow.z);
                    Vec3 spray = new Vec3(rightSlide ? -1.0 : 1.0, 0.40, -0.25);
                    WenJingWorldVfx.emitFineSparks(boot, spray, 8, 2.9f, 0.115f, 0x7CEEFF, true);
                }
            }

            // Line 6 (12.74 - 13.80s): Subtle short-jet rise into aerial hover -> "吾名文镜" crisp pure-music accent beat!
            if (fireOnce("hover_lift", 12.74)) {
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.36f, 1.12f);
            }
            if (fireOnce("name_freeze", 13.25)) {
                vfx(WenJingVfxKind.CAMERA_SHAKE, MirageCamera.actor(13.25), Vec3.ZERO, 0.26f, 0, 6, 0);
            }

            // Line 7 (14.20 - 17.80s): Softer custom Book Flip -> seamless 3.25s barrage_volley synced to exact 14.55s orb launch!
            if (fireOnce("book_open", 14.20)) {
                sound(WenJingSounds.BOOK_FLIP.get(), 0.46f, 1.00f);
            }
            if (fireOnce("barrage_volley_1", 14.55)) {
                sound(WenJingSounds.MIRAGE_BARRAGE_VOLLEY.get(), 1.00f, 1.00f);
            }
            if (fireOnce("barrage_graze_1", 15.68)) {
                Vec3 pAt = playerActual(15.68).add(-0.95, 1.18, 0.0);
                WenJingWorldVfx.emitFineSparks(pAt, new Vec3(-0.22, 0.18, -1.0), 10, 3.6f, 0.115f, 0xFFE070, true);
            }
            if (fireOnce("barrage_graze_2", 16.52)) {
                Vec3 pAt = playerActual(16.52).add(0.95, 1.12, 0.0);
                WenJingWorldVfx.emitFineSparks(pAt, new Vec3(0.22, 0.18, -1.0), 10, 3.6f, 0.115f, 0x4CEBFF, true);
            }

            // Line 8 (18.22 - 20.60s): JiCangGui-style lateral flash-step dodging 3 fan-sweep shots -> Grapple Lock -> Vault -> Red Beam!
            if (fireOnce("gvdodge_1", 18.22)) {
                sound(JicangguiSounds.DASH.get(), 0.48f, 1.16f);
            }
            if (fireOnce("em_burst_3", 18.24)) {
                sound(WenJingSounds.MIRAGE_EM_BURST.get(), 0.76f, 1.08f);
            }
            // Causal 3-shot fan sweep: #1 pierces ghost #1 at launch spot, #2 cuts mid-trail, #3 grazes over crouched landing shoulder!
            double[] gvShots = {18.26, 18.40, 18.54};
            Vec3[] gvTargets = {
                    MirageCamera.at( 0.00, 1.12, -18.80),
                    MirageCamera.at(-1.35, 1.10, -18.92),
                    MirageCamera.at(-2.45, 1.48, -19.00),
            };
            int actorId = state != null ? state.actor() : 0;
            for (int i = 0; i < gvShots.length; i++) {
                double st = gvShots[i];
                if (fireOnce("gvshot_" + i, st)) {
                    Vec3 from = liveMuzzle(st);
                    Vec3 targetP = gvTargets[i];
                    Vec3 shotDir = targetP.subtract(from).normalize();
                    Vec3 overshoot = targetP.add(shotDir.scale(5.2));
                    vfx(WenJingVfxKind.GUN_MUZZLE_TRACER, from, overshoot, 1.02f, 0x00EEFF, 6, actorId);
                }
            }
            double[] gvLandSparks = {18.58, 18.68};
            for (int i = 0; i < gvLandSparks.length; i++) {
                double lt = gvLandSparks[i];
                if (fireOnce("gvland_" + i, lt)) {
                    Vec3 pNow = playerActual(lt);
                    WenJingWorldVfx.emitFineSparks(new Vec3(pNow.x + 0.14, FLOOR + 0.04, pNow.z), new Vec3(0.92, 0.36, -0.18), 8, 2.8f, 0.105f, 0x8CEEFF, true);
                }
            }
            if (fireOnce("grapple_fire", 18.68)) {
                sound(WenJingSounds.GRAPPLE_FIRE.get(), 0.68f, 1.05f);
            }
            if (fireOnce("grapple_hit", 18.84)) {
                Vec3 pChest = playerActual(18.84).add(0.0, 1.10, 0.22);
                sound(WenJingSounds.GRAPPLE_HIT.get(), 0.72f, 1.06f);
                sound(SoundEvents.PLAYER_HURT, 0.68f, 1.04f);
                vfx(WenJingVfxKind.TACTICAL_LOCK_RETICLE, pChest, Vec3.ZERO, 1.25f, 0x00EEFF, 14, 0);
                WenJingWorldVfx.emitFineSparks(pChest, new Vec3(0, 0.32, -1.0), 18, 4.0f, 0.140f, 0xFF4B72, true);
                vfx(WenJingVfxKind.CAMERA_SHAKE, pChest, Vec3.ZERO, 0.56f, 0, 9, 0);
            }
            if (fireOnce("grapple_vault", 18.96)) {
                Vec3 p0 = MirageCamera.actor(18.96).add(0, 1.15, 0);
                Vec3 apex = MirageCamera.at(-0.4, 5.20, -16.80);
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.62f, 1.10f);
                vfx(WenJingVfxKind.BLINK_BURST, p0, apex, 1.15f, 0x00DCFF, 11, 0);
            }
            if (fireOnce("grapple_snap", 19.24)) {
                Vec3 snapPos = MirageCamera.actor(19.24).add(0, 1.15, 0).lerp(playerActual(19.24).add(0, 1.10, 0), 0.5);
                sound(WenJingSounds.MIRAGE_GRAPPLE_SNAP.get(), 0.56f, 1.0f);
                vfx(WenJingVfxKind.GRAPPLE_SNAP_SPARK, snapPos, Vec3.ZERO, 1.10f, 0x00DCFF, 10, 0);
            }
            // Real-combat GrappleVaultAction t=29 parity: crimson danger flash + Mode 4 shrinking 4-corner geometric lock reticle on player!
            if (fireOnce("grapple_lock_flash", 19.55)) {
                Vec3 bossFlash = MirageCamera.actor(19.55).add(0.0, 1.55, 0.0);
                Vec3 playerLock = playerActual(19.55).add(0.0, 1.10, 0.0);
                vfx(WenJingVfxKind.RED_DANGER_FLASH, bossFlash, playerLock, 1.40f, 0xFF1E42, 6, 0);
            }
            if (fireOnce("grapple_exec", 19.80)) {
                Vec3 bp = MirageCamera.actor(19.80);
                double rad = Math.toRadians(MirageCamera.actorYaw(19.80));
                Vec3 fwd = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
                Vec3 rgt = new Vec3(-Math.cos(rad), 0.0, -Math.sin(rad));
                // Exact grapple_vault (1.68s) loc_gun_muzzle offset verified from wen_jing_guide.geo.json + wen_jing.animation.json
                Vec3 from = bp.add(fwd.scale(1.20)).add(rgt.scale(0.455)).add(0.0, 1.481, 0.0);
                // Player has whipped around facing -Z toward WenJing -> beam strikes center chest (-Z front)!
                Vec3 aim = playerActual(19.80).add(0.0, 1.06, -0.22);
                Vec3 shotDir = aim.subtract(from).normalize();
                Vec3 overshoot = aim.add(shotDir.scale(6.5));
                sound(WenJingSounds.CHARGED_EXECUTION.get(), 0.76f, 1.18f);
                sound(SoundEvents.PLAYER_HURT, 0.78f, 0.94f);
                vfx(WenJingVfxKind.EXECUTION_BEAM_RIPPLE, from, overshoot, 1.40f, 0xFF1E42, 12, actorId);
                vfx(WenJingVfxKind.BOLT_HIT_SPARK, aim, Vec3.ZERO, 1.55f, 0xFF1E42, 11, 1);
                WenJingWorldVfx.emitFineSparks(aim, shotDir, 24, 5.0f, 0.160f, 0xFF3D64, true);
                vfx(WenJingVfxKind.CAMERA_SHAKE, aim, Vec3.ZERO, 0.80f, 0, 11, 0);
            }
            // 20.34s: Player slams flat onto the mirror floor (strictly at FLOOR + 0.06, zero floating, zero ring tremor!)
            if (fireOnce("exec_floor_slam", 20.34)) {
                Vec3 pNow = playerActual(20.34);
                Vec3 slamP = new Vec3(pNow.x, FLOOR + 0.06, pNow.z);
                sound(WenJingSounds.MIRAGE_HIT_HEAVY_BLOCK.get(), 0.62f, 0.76f);
                vfx(WenJingVfxKind.METEOR_SHOCKWAVE, new Vec3(slamP.x, FLOOR + 0.08, slamP.z), Vec3.ZERO, 2.4f, 0xFF5A7A, 12, 0);
                WenJingWorldVfx.emitFineSparks(slamP, new Vec3(0, 0.55, 0.85), 16, 3.8f, 0.135f, 0xFF7B96, true);
            }

            // Line 9 (20.91 - 22.85s): Kick Finisher -> exact foot-to-back contact (+Z back of rising player) -> Boot-Heel Skid!
            if (fireOnce("kick_impact", 21.15)) {
                Vec3 hitPos = playerActual(21.15).add(0.0, 0.88, 0.26);
                vfx(WenJingVfxKind.LANCE_REDIRECT_RING, hitPos, Vec3.ZERO, 1.65f, 0x8CE8FF, 11, 99);
                WenJingWorldVfx.emitFineSparks(hitPos, new Vec3(0, 0.24, -1.0), 26, 5.4f, 0.175f, 0x9AF2FF, true);
                vfx(WenJingVfxKind.CAMERA_SHAKE, hitPos, Vec3.ZERO, 1.25f, 0, 13, 0);
            }
            if (fireOnce("floor_skid_sfx", 21.55)) {
                sound(WenJingSounds.MIRAGE_FLOOR_SKID.get(), 0.85f, 1.0f);
            }
            if (fireOnce("glide_center_jet", 21.68)) {
                sound(WenJingSounds.MIRAGE_SHORT_JET.get(), 0.48f, 0.98f);
            }
            // Pinpoint high-speed boot-heel friction sparks strictly at FLOOR + 0.04 on alternating front (+Z) / rear (-Z) planted boots!
            double[] skidSparks = {21.62, 21.74, 21.86, 21.98, 22.10, 22.23, 22.36, 22.50, 22.64, 22.78};
            for (int i = 0; i < skidSparks.length; i++) {
                double skt = skidSparks[i];
                if (fireOnce("skid_fx_" + i, skt)) {
                    boolean frontBoot = (i % 2 == 0);
                    double footSide = frontBoot ? -0.14 : 0.14;
                    double footZ = frontBoot ? 0.24 : -0.22;
                    Vec3 pNow = playerActual(skt);
                    Vec3 boot = new Vec3(pNow.x + footSide, FLOOR + 0.04, pNow.z + footZ);
                    double decay = 1.0 - (i / (double) skidSparks.length) * 0.45;
                    WenJingWorldVfx.emitFineSparks(boot, new Vec3(footSide * 0.6, 0.38, 1.0),
                            i < 6 ? 9 : 5, (float) (3.6 * decay), 0.118f, 0x8CEEFF, true);
                }
            }
        } else if (stage() == POEM) {
            if (fireOnce("poem_shutter", 31.0)) sound(SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath("exposure", "item.camera.shutter_close")), .13f, .98f);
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
