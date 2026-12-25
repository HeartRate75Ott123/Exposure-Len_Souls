package com.plumejade.lensouls.wenjing.mirage.client;

import com.plumejade.lensouls.jicanggui.client.arena.ArenaActorStencilFade;
import com.plumejade.lensouls.jicanggui.client.vfx.GeoAfterimageManager;
import com.plumejade.lensouls.wenjing.mirage.MirageGuide;
import net.minecraft.client.Camera;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import static com.plumejade.lensouls.wenjing.mirage.Mirage.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageClient.*;

/**
 * 120fps monotonic-clock AAA cinematic camera & action choreography for WenJing's 23.5s pre-fight cutscene.
 *
 * Storyboard (synced verbatim to MirageStory.INTRO & 23.5s musical drop):
 * - 0.00–10.05s (Lines 1-4): Backpack materializes -> Close-Quarters Combat ("打打停停" clash & standoff rhythm) + flanking WARP_RIFT blinks.
 * - 10.10–12.50s (Line 5): Pistol draw -> 2x flanking blinks + real combat `gun_burst` 3-round bursts with authentic muzzle tracer & shell casings.
 * - 12.64–14.55s (Line 6): "吾名文镜" — aerial hover, time-freeze close-up push-in, crystal stasis.
 * - 14.80–17.95s (Line 7): Floating spellbook front-cast (`cast_barrage`) + authentic Mode 1/2 combat barrage & arcane sigils while player weaves.
 * - 18.15–20.65s (Line 8): Real combat `grapple_vault` — electric grapple arc lock + quadratic Bezier over-the-top aerial flip & cable snap!
 * - 20.85–23.85s (Line 9): Blink directly behind player -> explosive thruster flying kick (`mirage_cutscene_kick`) -> player struggles to keep footing
 *   sliding backward along the mirror floor into `(0, 0, -16)` -> WenJing glides to `(0, 0, 0)` completing `mirage_cutscene_to_combat` into exact `idle_p1`!
 */
public final class MirageCamera {
    public record Frame(Vec3 pos, float yaw, float pitch) {}

    // Close-quarters afterimage dashes (NO portals — pure WenJingAfterimageManager Fresnel trails!)
    static final double[] CQC_DASHES = {4.22, 5.14, 7.52};
    // True cross-arena WARP_RIFT spatial warps (Gun flanks + Behind-the-back ambush!)
    static final double[] WARPS      = {10.85, 12.00, 20.78};
    // Exact pistol shot timestamps synced to smooth `gun_burst` (0.10s blend + 0.10s raise + 0.15/0.30/0.50s recoil)
    static final double[] SHOTS      = {11.20, 11.35, 11.55, 12.35, 12.50, 12.70};

    /** Single-Take 23.85s One-Shot Spline Keyframes: {t, dx, dy, dz, bossWeight, lookOffY}. */
    private static final double[][] CAM_SPLINE = {
        { 0.00,  0.00, 1.50,  -2.15, 0.85, 1.38}, // Dynamically bound to talkExitSnapshot at runtime!
        { 0.32,  3.15, 1.18,  -1.95, 0.50, 1.24}, // Tighter low side-wide catching 0.26s opening kick launching player 11m!
        { 0.95,  1.95, 1.05,   2.05, 0.92, 1.24}, // Sweeps behind WenJing: backpack lock-in + distant skidding player!
        { 1.42,  2.55, 1.15,   0.80, 0.86, 1.24}, // Dual thruster ignite ready for jetpack pursuit!
        { 2.05,  3.35, 1.35, -13.45, 0.50, 1.30}, // Tighter high-speed mirror-skim tracking jetpack pursuit into CQC!
        { 3.25,  3.15, 1.28, -13.65, 0.52, 1.26}, // Close Side-3/4 Combo A clash (inch-punch -> jab -> spin-elbow)
        { 4.05,  0.00, 2.30,  -9.90, 0.50, 1.28}, // High rear-over-WenJing arc crossing cleanly from +X to -X!
        { 4.68, -3.15, 1.42, -13.80, 0.50, 1.30}, // Opposite -X flank Parry Counter OTS (breaks single-side monotony!)
        { 5.35,  0.00, 1.95, -17.15, 0.50, 1.32}, // Smooth rear-over-player return arc setting up Roundhouse dive
        { 5.90,  3.35, 0.66, -14.45, 0.50, 1.44}, // Dramatic worm's-eye low dive for soaring Roundhouse!
        { 7.35,  3.55, 0.64, -15.55, 0.44, 1.16}, // Razor-low side framing for crisp backward jump over Low Sweep!
        { 8.18,  3.10, 0.96, -16.05, 0.50, 1.24}, // Tight close-in Flying Knee -> Twin-Palm impact!
        { 9.35,  5.95, 1.85, -18.55, 0.54, 1.16}, // Dramatic wide pull-back releasing Twin-Palm skid & thruster retreat
        {11.35,  5.85, 1.78, -18.60, 0.50, 1.14}, // Elevated Steadicam Gun Burst #1 (player strictly lateral at z=-18.80)
        {12.50,  5.25, 1.60, -17.50, 0.58, 1.22}, // Gun Burst #2 gliding smoothly into aerial rise
        {13.35,  4.10, 1.65, -14.50, 0.84, 1.38}, // Continuous aerial hover & ground sigil bloom (direct spellcasting)
        {14.10,  0.40, 2.55, -14.30, 0.78, 1.32}, // Continuous high-arc sweep across front-mid for book summon & flip
        {14.80, -4.95, 3.10, -15.40, 0.66, 1.24}, // Wide elevated right-shoulder tracking Wave 0 barrage
        {15.65, -5.45, 3.30, -19.20, 0.46, 1.18}, // Wide continuous pull-back along -X flank
        {16.65, -0.45, 3.05, -22.10, 0.50, 1.16}, // Continuous rear-over-player sweep
        {17.60,  2.20, 2.25, -21.40, 0.34, 1.16}, // Shifting focus onto player as Wave 1 concludes & WenJing swoops
        {18.18, -1.65, 1.48, -21.85, 0.22, 1.10}, // Swinging behind player onto -X side as 3-shot fan & flash-step launch!
        {18.68, -5.15, 1.05, -20.40, 0.26, 1.06}, // Low -X player-focused tracking through full lateral flash-step & grapple!
        {19.18, -0.90, 3.65, -16.10, 0.62, 1.35}, // High sweeping crane lift over grapple pull & WenJing's aerial vault!
        {19.62,  3.20, 2.15, -19.60, 0.56, 1.18}, // Rotating onto +X flank into WenJing-right / player-left standoff framing!
        {20.05,  3.55, 1.18, -18.80, 0.44, 0.96}, // Low +X WenJing-right / player-left framing for red execution beam!
        {20.82,  3.15, 1.28, -13.50, 0.54, 1.06}, // Tight tense framing for behind-the-back warp ambush!
        {21.22,  3.25, 1.05, -13.65, 0.36, 1.02}, // Punchy low side framing on explosive behind-the-back flying kick!
        {22.45,  3.05, 0.62, -18.10, 0.34, 1.04}, // Razor-low mirror-floor reverse skid tracking!
        {23.15,  2.15, 1.38, -19.85, 0.44, 1.28}, // Smooth outer rear arc AROUND player (zero torso clipping!)
        {23.85,  0.00, 1.90, -20.00, 0.50, 1.50}, // Dynamically bound to exact vanilla 1st/3rd-person camera!
    };

    private static final double STENCIL_FAR_DIST = 4.20;
    private static final double STENCIL_NEAR_DIST = 0.72;
    // Exact continuous TALK -> INTRO polar transition state (zero frame-0 snap/flash!)
    private static Frame lastTalk;
    private static Frame talkExitSnapshot;
    private static Vec3 lastTalkPlayerOff;
    private static Vec3 talkPlayerStartOff;
    private static Vec3 lastDodgeGhostPos;
    private static double lastDodgeGhostTime = -10.0;
    private static float[][] lastPlayerPoseSnapshot;
    private static double dismiss = -1;
    private static double lastIntroSnapTime = -1;
    private static boolean exitPanActive;
    private static float exitStartYaw, exitStartPitch;

    // Temporary saved player rotations for clean RenderPlayerEvent.Pre/Post restore
    private static boolean savedPlayerRot;
    private static float svBody, svBodyO, svYaw, svYawO, svHead, svHeadO;
    private static int svHurt;

    static void clear() {
        lastTalk = null;
        talkExitSnapshot = null;
        lastTalkPlayerOff = null;
        talkPlayerStartOff = null;
        lastDodgeGhostPos = null;
        lastDodgeGhostTime = -10.0;
        lastPlayerPoseSnapshot = null;
        dismiss = -1;
        lastIntroSnapTime = -1;
        exitPanActive = false;
        ArenaActorStencilFade.reset();
        GeoAfterimageManager.clearPlayerDodge();
    }

    static void change(int from, int to) {
        if (from == TALK && to == HALL) {
            dismiss = session;
        } else if (from == TALK && to == INTRO) {
            dismiss = -1;
            talkExitSnapshot = lastTalk;
            talkPlayerStartOff = sanitizeTalkStart(lastTalkPlayerOff);
            lastIntroSnapTime = -1;
        } else if (from == INTRO && to == FIGHT) {
            // Lock player's actual camera yaw/pitch to exact cutscene end angle (facing +Z WenJing, pitch -4°)
            // so handing back control NEVER snaps back to pre-cutscene look direction!
            var pl = mc().player;
            if (pl != null) {
                pl.setYRot(0.0f); pl.yRotO = 0.0f;
                pl.setXRot(-4.0f); pl.xRotO = -4.0f;
                pl.yHeadRot = 0.0f; pl.yHeadRotO = 0.0f;
                pl.yBodyRot = 0.0f; pl.yBodyRotO = 0.0f;
            }
            clear();
        } else if (from == POEM && to == EXIT) {
            clear();
            var pl = mc().player;
            if (pl != null) {
                exitPanActive = true;
                exitStartYaw = pl.getYRot();
                exitStartPitch = pl.getXRot();
            }
        } else {
            clear();
        }
    }

    public static boolean isStencilFadeActive() {
        return shooting() || stage() == TALK || (stage() == HALL && lastTalk != null && session - dismiss < 0.48);
    }

    public static boolean isCutsceneActor(Entity entity) {
        return isStencilFadeActive() && entity != null && entity == mc().player;
    }

    static Vec3 at(double dx, double dy, double dz) {
        return new Vec3(x() + dx, FLOOR + dy, CENTRE + dz);
    }

    private static Frame look(Vec3 eye, Vec3 target) {
        Vec3 d = target.subtract(eye);
        return new Frame(eye, (float) Math.toDegrees(Math.atan2(-d.x, d.z)),
                (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
    }

    private static Frame mix(Frame a, Frame b, double u) {
        return new Frame(a.pos.lerp(b.pos, u), Mth.rotLerp((float) u, a.yaw, b.yaw), Mth.rotLerp((float) u, a.pitch, b.pitch));
    }

    private static float yawToward(Vec3 from, Vec3 to) {
        double dx = to.x - from.x, dz = to.z - from.z;
        if (dx * dx + dz * dz < 1e-6) return 180.0f;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Resolves exact Blockbench animation cue for MirageGuide across the 23.85s cutscene. */
    static MirageGuide.AnimCue animationCue(MirageGuide e) {
        if (stage() != INTRO || state == null || state.actor() != e.getId()) {
            return new MirageGuide.AnimCue(0, MirageGuide.MIRAGE_IDLE);
        }
        double t = time;
        if (t < 0.46)  return new MirageGuide.AnimCue(1,  MirageGuide.CUTSCENE_KICK, 1.00f);       // 0.26s opening front-kick launching player 14m!
        if (t < 1.42)  return new MirageGuide.AnimCue(2,  MirageGuide.BACKPACK_EQUIP, 1.75f);      // Crisp 1.75x tactical backpack equip & lock-in!
        if (t < 2.06)  return new MirageGuide.AnimCue(3,  MirageGuide.MOVE_HOVER, 1.25f);          // Full-afterburner 14m jetpack pursuit!
        if (t < 3.72)  return new MirageGuide.AnimCue(4,  MirageGuide.MARTIAL_COMBO_A);            // 寸拳 -> 化劲 -> 旋肘 + 冷峻停顿
        if (t < 4.22)  return new MirageGuide.AnimCue(5,  MirageGuide.CUTSCENE_PACE);
        if (t < 4.40)  return new MirageGuide.AnimCue(6,  MirageGuide.MOVE_HOVER, 1.30f);          // CQC afterimage dash #1 (no portal!)
        if (t < 5.14)  return new MirageGuide.AnimCue(7,  MirageGuide.MARTIAL_PARRY_COUNTER);      // 十字格挡 -> 卸力 -> 反手鞭拳
        if (t < 5.32)  return new MirageGuide.AnimCue(8,  MirageGuide.MOVE_HOVER, 1.30f);          // CQC afterimage dash #2 (no portal!)
        if (t < 6.72)  return new MirageGuide.AnimCue(9,  MirageGuide.MARTIAL_ROUNDHOUSE);         // 旋风回旋踢
        if (t < 7.50)  return new MirageGuide.AnimCue(10, MirageGuide.MARTIAL_SWEEP);              // 贴地扫堂腿
        if (t < 7.66)  return new MirageGuide.AnimCue(11, MirageGuide.MOVE_HOVER, 1.30f);          // CQC afterimage dash #3 (zero weird portal at 7.66s!)
        if (t < 8.95)  return new MirageGuide.AnimCue(12, MirageGuide.MARTIAL_KNEE_PALM);          // 冲膝 -> 排山掌震退拉开距离!
        if (t < 10.82) return new MirageGuide.AnimCue(13, MirageGuide.MOVE_HOVER);                 // Back-off thruster glide + pistol ready
        if (t < 10.95) return new MirageGuide.AnimCue(14, MirageGuide.BLINK_Z);                    // Cross-arena Gun Warp #1
        if (t < 11.95) return new MirageGuide.AnimCue(15, MirageGuide.GUN_BURST);                  // Real combat Gun Burst #1 (10.95 -> 11.75)
        if (t < 12.10) return new MirageGuide.AnimCue(16, MirageGuide.BLINK_Z);                    // Cross-arena Gun Warp #2
        if (t < 13.05) return new MirageGuide.AnimCue(17, MirageGuide.GUN_BURST);                  // Real combat Gun Burst #2 (12.10 -> 12.90)
        if (t < 13.72) return new MirageGuide.AnimCue(18, MirageGuide.MOVE_HOVER);                 // "吾名文镜" poised hover as grimoire floats to center!
        if (t < 18.02) return new MirageGuide.AnimCue(19, MirageGuide.CAST_BARRAGE);               // Smooth blend straight into front-floating grimoire barrage!
        if (t < 20.65) return new MirageGuide.AnimCue(20, MirageGuide.GRAPPLE_VAULT);              // Smooth 0.10s blend + 0.10s raise -> 3 shots + grapple + flip!
        if (t < 20.88) return new MirageGuide.AnimCue(21, MirageGuide.BLINK_Z);                    // Blink behind player!
        if (t < 22.05) return new MirageGuide.AnimCue(22, MirageGuide.CUTSCENE_KICK);              // Explosive flying thrust kick!
        return new MirageGuide.AnimCue(23, MirageGuide.CUTSCENE_TO_COMBAT);                        // Smooth settle into exact `idle_p1` pose!
    }

    private static Vec3 sanitizeTalkStart(Vec3 raw) {
        if (raw == null || raw.z > -1.0) return new Vec3(0.0, 0.0, -2.55);
        return new Vec3(Mth.clamp(raw.x, -0.8, 0.8), 0.0, Mth.clamp(raw.z, -3.2, -2.2));
    }

    /**
     * WenJing's world position across the 23.85s choreography:
     * 0.26s opening kick blasts player 14 blocks -> 0.46-1.40s backpack lock-in -> 1.42-2.04s 14m jetpack pursuit
     * -> spacious CQC with smooth afterimage dashes -> Gun Duel -> Barrage -> Grapple Vault -> Final Kick -> (0,0,0)!
     */
    static Vec3 actor(double t) {
        Vec3 v = at(0, 0, 0);
        // 0.00 -> 0.24s: Crisp forward step-in for 0.26s opening front-kick -> 0.32 -> 0.56s settle for backpack equip!
        v = v.lerp(at(0.0, 0.08, -1.05), smooth(0.04, 0.24, t));
        v = v.lerp(at(0.0, 0.00, -0.25), smooth(0.32, 0.56, t));

        // 1.42 -> 2.04s: Full-afterburner jetpack pursuit right into CQC striking range (-12.15)!
        if (t >= 1.42 && t < 2.04) {
            double u = smoothSnap(1.42, 2.04, t);
            double arcY = Math.sin(Mth.clamp((t - 1.42) / 0.62, 0.0, 1.0) * Math.PI) * 0.36;
            return at(Mth.lerp(u, 0.0, 0.10), arcY, Mth.lerp(u, -0.25, -12.15));
        } else if (t < 1.42) {
            return v;
        }

        v = at(0.10, 0.0, -12.15);
        // Combo A: planted during wind-ups, explosive forward lunge ONLY inside each strike impulse window!
        v = v.lerp(at(-0.08, 0.0, -12.52), smoothSnap(2.38, 2.56, t)); // 寸拳发力
        v = v.lerp(at( 0.14, 0.0, -12.88), smoothSnap(2.78, 2.98, t)); // 化劲直刺发力
        v = v.lerp(at(-0.12, 0.0, -13.24), smoothSnap(3.08, 3.26, t)); // 旋肘发力
        // Standoff reset step back (3.38 - 3.82)
        v = v.lerp(at( 0.05, 0.0, -12.30), smooth(3.38, 3.82, t));
        // 4.22s: Smooth 0.16s CQC afterimage dash #1 (no portal!)
        v = v.lerp(at(-0.48, 0.0, -13.12), smooth(4.22, 4.38, t));
        // Parry Counter: planted firmly during cross-block (4.40-4.94), lunge ONLY on backfist impulse (4.94-5.12)!
        v = v.lerp(at(-0.16, 0.0, -13.38), smoothSnap(4.94, 5.12, t));
        // 5.14s: Smooth 0.16s CQC afterimage dash #2 to FAR (-X) side away from camera!
        v = v.lerp(at(-0.45, 0.0, -12.88), smooth(5.14, 5.30, t));
        // Roundhouse (5.70-5.98): planted during crouch wind-up, airborne impulse ONLY during kick!
        v = v.lerp(at( 0.10, 0.0, -13.42), smoothSnap(5.70, 5.98, t));
        // Low Sweep: 100% planted from 5.98-7.24 (ZERO skating!), slide-kick impulse ONLY in 7.24-7.46!
        v = v.lerp(at(-0.08, 0.0, -14.08), smoothSnap(7.24, 7.46, t));
        // 7.52s: Jet-boosted CQC afterimage dash #3 pursuing player's backward jump (-15.16 -> -16.56)!
        v = v.lerp(at( 0.12, 0.08, -14.92), smoothSnap(7.52, 7.66, t));
        v = v.lerp(at( 0.12, 0.00, -14.92), smooth(7.66, 7.74, t));
        // Flying Knee (7.98-8.15): planted in crouch 7.74-7.98, lunge ONLY on airborne knee impulse!
        v = v.lerp(at( 0.05, 0.00, -15.42), smoothSnap(7.98, 8.15, t));
        // Twin-Palm (8.38-8.52): planted 8.15-8.38, explosive step-in ONLY on twin-palm push!
        v = v.lerp(at( 0.06, 0.00, -15.78), smoothSnap(8.38, 8.52, t));
        // Slight recoil settle (8.52-8.86) -> thruster-matched retreat strictly synced to `short_jet.ogg` (8.95-9.95s)!
        v = v.lerp(at( 0.04, 0.00, -15.48), smoothSnap(8.52, 8.86, t));
        if (t >= 8.95) {
            v = v.lerp(at(-0.45, 0.45, -11.40), jetRetreatEase(Mth.clamp((t - 8.95) / 1.00, 0.0, 1.0)));
        }

        // 10.85s & 12.00s: True long-range Gun Burst Spatial Warps!
        v = v.lerp(at( 2.85, 0.48, -12.00), smooth(10.85, 10.91, t));
        v = v.lerp(at( 2.30, 0.45, -11.60), smooth(11.05, 11.88, t));
        v = v.lerp(at(-2.75, 0.56, -12.40), smooth(12.00, 12.06, t));
        v = v.lerp(at(-2.15, 0.52, -12.00), smooth(12.20, 12.95, t));

        // 12.74 -> 13.28s: Heroic aerial hover rise for "吾名文镜" (starts right after 12.70s final shot)
        v = v.lerp(at(0.0, 1.85, -10.80), smooth(12.74, 13.28, t));

        // 14.15 -> 14.80s: Aerial Spellbook Barrage float
        v = v.lerp(at(0.0, 2.20, -10.20), smooth(14.15, 14.80, t));
        if (t > 13.30 && t < 18.00) {
            v = v.add(0, Math.sin(t * 3.1) * 0.09, 0);
        }

        // 18.00 -> 18.45s: Swoop down to engage Gun Fan + Grapple Vault
        v = v.lerp(at(0.0, 0.25, -12.40), smooth(18.00, 18.45, t));

        // 18.92 -> 19.57s: REAL COMBAT QUADRATIC BEZIER OVER-THE-TOP VAULT FLIP OVER PLAYER!
        if (t >= 18.92 && t <= 19.57) {
            double tNorm = Mth.clamp((t - 18.92) / 0.65, 0.0, 1.0);
            double u = (1.0 - Math.cos(Math.PI * tNorm)) * 0.5;
            double omt = 1.0 - u;
            Vec3 p0 = at(0.0, 0.25, -12.40);
            Vec3 p1 = at(-2.20, 5.20, -17.60);
            Vec3 p2 = at(-2.95, 0.0, -22.20);
            v = p0.scale(omt * omt).add(p1.scale(2.0 * omt * u)).add(p2.scale(u * u));
        } else if (t > 19.57) {
            v = at(-2.95, 0.0, -22.20);
            v = v.lerp(at(-2.75, 0.0, -21.60), smooth(19.57, 20.55, t));
            // 20.78s: WARP_RIFT BLINK DIRECTLY BEHIND THE RISING PLAYER!
            v = v.lerp(at(0.0, 0.05, -11.10), smooth(20.78, 20.84, t));
            // Kick lunge impact at 21.15s (stops at -11.60, 1.60 blocks behind rising player at -13.20)
            v = v.lerp(at(0.0, 0.22, -11.60), smooth(20.98, 21.18, t));
            // 21.65 -> 23.15s: Smooth thruster glide backward to exact arena center `(0, 0, 0)`!
            v = v.lerp(at(0.0, 0.0, 0.0), smooth(21.65, 23.15, t));
        }
        return v;
    }

    /** Smooth dynamic world yaw so WenJing ALWAYS aims & faces the player cleanly (never frozen at 180°!). */
    static float actorYaw(double t) {
        if (t >= 22.15) {
            // Smoothly settle to exact combat spawn facing 180° (-Z toward player)
            return Mth.rotLerp((float) smooth(22.15, 23.20, t), yawToward(actor(22.15), player(22.15)), 180.0f);
        }
        return yawToward(actor(t), player(t));
    }

    /** Measured `short_jet.ogg` envelope integral: rapid ignition -> peak at u=0.28 (9.23s) -> ~34% tail at 9.63s -> C2 stop at 9.95s! */
    private static double jetRetreatEase(double u) {
        double om = 1.0 - u;
        double om3 = om * om * om;
        double p3 = 1.0 - om3 * (1.0 + 3.0 * u);
        double p4 = 1.0 - om3 * om * (1.0 + 4.0 * u);
        return 0.5 * (p3 + p4);
    }

    /** Smooth C1-continuous biased ease: zero velocity jump at takeoff, brisk mid-travel, soft landing! */
    private static double smoothSnap(double a, double b, double t) {
        double u = Mth.clamp((t - a) / Math.max(1e-5, b - a), 0.0, 1.0);
        double s = u * u * (3.0 - 2.0 * u);
        double o = 1.0 - (1.0 - u) * (1.0 - u) * (1.0 - u);
        return Mth.lerp(0.32, s, o);
    }

    /** Whole-body knockdown pitch (degrees backward around player's local right axis) during 19.80s red-beam knockdown -> push-up! */
    static float playerBodyPitchDeg(double t) {
        if (t < 19.80 || t > 21.40) return 0.0f;
        if (t < 20.34) {
            // Blasted off feet onto back on the mirror floor!
            return (float) (76.0 * smooth(19.80, 20.34, t));
        }
        if (t < 20.56) {
            // Briefly stunned flat on the mirror floor
            return 76.0f;
        }
        if (t < 21.14) {
            // Struggling to push themselves back up onto their feet (76° -> 18°)
            return (float) Mth.lerp(smooth(20.56, 21.14, t), 76.0, 18.0);
        }
        // Blindsided mid-rise by 21.15s flying kick -> smoothly resolves back to upright rig space
        return (float) Mth.lerp(smooth(21.14, 21.40, t), 18.0, 0.0);
    }

    /** Player's world position: starts at real dialogue stand -> blasted 14m by 0.26s opening kick -> spacious arena battle -> -16.0! */
    static Vec3 player(double t) {
        Vec3 startOff = talkPlayerStartOff != null ? talkPlayerStartOff : new Vec3(0.0, 0.0, -2.55);
        if (t < 0.26) {
            return at(startOff.x, 0.0, startOff.z);
        }
        // 0.26 -> 1.52s: Blasted 11+ blocks backward by WenJing's opening kick (airborne arc -> mirror-floor braking skid to -13.60!)
        if (t < 1.52) {
            double skidU = smooth(0.26, 1.52, t);
            double slideProg = 1.0 - Math.pow(1.0 - skidU, 2.35);
            double xPos = Mth.lerp(slideProg, startOff.x, 0.0);
            double zPos = Mth.lerp(slideProg, startOff.z, -13.60);
            double hopY = (t < 0.74) ? Math.sin(Mth.clamp((t - 0.26) / 0.48, 0.0, 1.0) * Math.PI) * 0.62 : 0.0;
            return at(xPos, hopY, zPos);
        }

        Vec3 v = at(0.0, 0.0, -13.60);
        // Combo A: knockback only — player NEVER steps toward WenJing!
        v = v.lerp(at(-0.10, 0, -14.02), smoothSnap(2.44, 2.70, t));
        v = v.lerp(at( 0.08, 0, -14.42), smoothSnap(3.14, 3.42, t));
        // Parry Counter: stay planted at -14.42 -> slight defensive slip back to -14.56 (ZERO forward lunge!)
        v = v.lerp(at(-0.08, 0, -14.42), smooth(4.52, 4.74, t));
        v = v.lerp(at( 0.18, 0, -14.56), smooth(5.02, 5.26, t));
        // Roundhouse (5.92): booming high-block pushes player back a forceful 0.60m!
        v = v.lerp(at( 0.12, 0, -15.16), smoothSnap(5.92, 6.32, t));
        // Post-Roundhouse grounded weight settle (stay planted at -15.16)
        v = v.lerp(at( 0.02, 0, -15.16), smooth(6.50, 7.12, t));
        // 7.22 -> 7.60s: Crisp BACKWARD jump clearing low sweep (-15.16 -> -16.56; Y driven by player_react_sweep root.y!)
        if (t >= 7.22 && t < 7.60) {
            double ju = Mth.clamp((t - 7.22) / 0.38, 0.0, 1.0);
            double backProg = 1.0 - Math.pow(1.0 - ju, 2.05);
            v = at(Mth.lerp(backProg, 0.02, 0.04), 0.0, Mth.lerp(backProg, -15.16, -16.56));
        } else if (t >= 7.60) {
            v = at(0.04, 0.0, -16.56);
        }
        // Knee(8.12) stagger (-16.56 -> -16.96) -> Twin-Palm(8.50) airborne blast & braking skid (-16.96 -> -18.80)!
        v = v.lerp(at( 0.12, 0.0, -16.96), smoothSnap(8.12, 8.40, t));
        if (t >= 8.50 && t < 9.88) {
            double skidU = smooth(8.50, 9.88, t);
            double slideProg = 1.0 - Math.pow(1.0 - skidU, 2.25);
            double zPos = Mth.lerp(slideProg, -16.96, -18.80);
            double xPos = Mth.lerp(slideProg, 0.12, 0.0);
            double hopY = (t < 8.88) ? Math.sin(Mth.clamp((t - 8.50) / 0.38, 0.0, 1.0) * Math.PI) * 0.40 : 0.0;
            v = at(xPos, hopY, zPos);
        } else if (t >= 9.88) {
            v = at(0.0, 0.0, -18.80);
        }

        // 11.06 -> 18.05s: STRICTLY LATERAL dodges at z = -18.80 (ZERO forward approach toward WenJing!)
        v = v.lerp(at( 1.85, 0.0, -18.80), smooth(11.06, 11.66, t));
        v = v.lerp(at(-1.90, 0.0, -18.80), smooth(12.20, 12.78, t));
        v = v.lerp(at( 0.00, 0.0, -18.80), smooth(12.92, 13.48, t));

        // 14.55 -> 18.05s: Synchronized 1:1 with `player_weave_barrage` + Wave 0 & Wave 1 (locked at z = -18.80!)
        v = v.lerp(at(-1.80, 0.00, -18.80), smooth(14.66, 15.22, t));
        if (t >= 15.26 && t < 15.92) {
            double u = Mth.clamp((t - 15.26) / 0.66, 0.0, 1.0);
            double s = smooth(15.26, 15.92, t);
            double hopY = Math.sin(u * Math.PI) * 0.24;
            v = at(Mth.lerp(s, -1.80, 1.80), hopY, -18.80);
        } else if (t >= 15.92) {
            v = at(1.80, 0.00, -18.80);
        }
        v = v.lerp(at(-1.45, 0.00, -18.80), smooth(16.02, 16.64, t));
        v = v.lerp(at( 1.05, 0.00, -18.80), smooth(16.72, 17.34, t));
        v = v.lerp(at( 0.00, 0.00, -18.80), smooth(17.38, 18.05, t));

        // 18.22 -> 18.60s: JiCangGui-style lateral FLASH-STEP (-X 2.85m, slight backward cut -0.25m, low airy arc!)
        if (t >= 18.22 && t < 18.60) {
            double p = Mth.clamp((t - 18.22) / 0.38, 0.0, 1.0);
            double uX = 1.0 - Math.pow(1.0 - p, 2.45);
            double hopY = Math.sin(Math.pow(p, 0.80) * Math.PI) * 0.34;
            v = at(Mth.lerp(uX, 0.00, -2.85), hopY, Mth.lerp(p, -18.80, -19.05));
        } else if (t >= 18.60) {
            v = at(-2.85, 0.00, -19.05);
        }
        // Low crouch braking skid avoiding shot #3 (18.60 -> 18.78)
        v = v.lerp(at(-2.95, 0.00, -19.05), smooth(18.60, 18.78, t));

        // 18.84s: Grapple impact brief flinch -> short ~1.03m yank along cable toward WenJing (-2.55, 0, -18.20)!
        v = v.lerp(at(-2.95, 0.00, -19.15), smooth(18.80, 18.92, t));
        v = v.lerp(at(-2.55, 0.00, -18.20), smoothSnap(18.92, 19.22, t));

        // 19.80s: RED EXECUTION BEAM BLASTS PLAYER OFF THEIR FEET & KNOCKS THEM DOWN!
        if (t >= 19.80 && t < 21.15) {
            if (t < 20.34) {
                double u = Mth.clamp((t - 19.80) / 0.54, 0.0, 1.0);
                double p = smoothSnap(19.80, 20.34, t);
                double arcY = Math.sin(u * Math.PI) * 0.48;
                v = at(Mth.lerp(p, -2.55, -0.15), arcY, Mth.lerp(p, -18.20, -13.00));
            } else if (t < 20.56) {
                v = at(-0.15, 0.0, -13.00);
            } else {
                double riseU = smooth(20.56, 21.15, t);
                v = at(Mth.lerp(riseU, -0.15, 0.0), 0.0, Mth.lerp(riseU, -13.00, -13.20));
            }
        } else if (t >= 21.15) {
            // 21.15s: BLINDSIDED MID-RISE BY FLYING KICK! Launched cleanly from -13.20 -> exact combat READY (-16.0)!
            double kickT = smooth(21.15, 22.90, t);
            double slideProg = 1.0 - Math.pow(1.0 - kickT, 2.30);
            double zPos = Mth.lerp(slideProg, -13.20, -16.0);
            double airArc = (t < 21.62) ? Math.sin(Mth.clamp((t - 21.15) / 0.47, 0.0, 1.0) * Math.PI) * 0.58 : 0.0;
            v = at(0.0, airArc, zPos);
        }
        return v;
    }

    /** Movement-aware body yaw offset during lateral gun-dodges, barrage weaves & 18.5s flash-step. */
    static float playerMoveYawOffset(double t) {
        double moveWeight = window(t, 10.95, 12.88, 0.14)
                          + window(t, 14.50, 17.95, 0.16);
        double flashWeight = window(t, 18.18, 18.68, 0.08);
        if (moveWeight < 0.005 && flashWeight < 0.005) return 0.0f;
        Vec3 p0 = player(t - 0.08);
        Vec3 p1 = player(t + 0.08);
        double vx = (p1.x - p0.x) / 0.16;
        // Player faces +Z (yaw = 0°); moving right (+X) turns torso left-negative in MC yaw (-atan2(dx, dz))
        float baseDeg = (float) Mth.clamp(-vx * 11.5, -48.0, 48.0);
        float flashDeg = (float) Mth.clamp(-vx * 5.2, -34.0, 34.0);
        return (float) (baseDeg * Mth.clamp(moveWeight, 0.0, 1.0) + flashDeg * flashWeight);
    }

    /** Player facing yaw: tracks WenJing cleanly, turning into lateral sprints while head stays locked on WenJing! */
    static float playerYaw(double t) {
        if (t < 19.35) {
            return yawToward(player(t), actor(t)) + playerMoveYawOffset(t);
        }
        if (t < 20.92) {
            // Player whips around toward WenJing who vaulted behind them
            float frontYaw = yawToward(player(19.35), actor(19.35));
            float backYaw = yawToward(player(t), actor(Math.min(t, 20.60)));
            return Mth.rotLerp((float) smooth(19.35, 19.72, t), frontYaw, backYaw);
        }
        // Hit from behind by kick -> player twists mid-skid back to face +Z (`0°`) toward WenJing!
        return Mth.rotLerp((float) smooth(21.18, 21.75, t), 180.0f, 0.0f);
    }

    // Hold exact exit camera frame briefly past INTRO_SECONDS while awaiting server FIGHT packet (ZERO 1-frame snap-back!)
    static boolean shooting() { return stage() == INTRO && time < INTRO_SECONDS + 0.35; }

    public static Frame frame(Camera camera) {
        if (state == null || mc().player == null || !in(mc().level)) {
            ArenaActorStencilFade.reset();
            return null;
        }
        Frame vanilla = new Frame(camera.getPosition(), camera.getYRot(), camera.getXRot());
        if (stage() == TALK) {
            Vec3 centre = at(0, 0, 0), dir = mc().player.position().subtract(centre).multiply(1, 0, 1).normalize();
            lastTalkPlayerOff = mc().player.position().subtract(centre);
            if (dir.lengthSqr() < .5) dir = new Vec3(0, 0, -1);
            lastTalk = mix(vanilla, look(centre.add(dir.scale(2.15)).add(0, 1.50, 0), centre.add(0, 1.38, 0)), smooth(0, .75, time));
            ArenaActorStencilFade.setOpacity(mc().options.getCameraType().isFirstPerson() ? 0.0F : (float) (1.0 - smooth(0.0, 0.38, time)));
            return lastTalk;
        }
        if (stage() == HALL && lastTalk != null && session - dismiss < .48) {
            ArenaActorStencilFade.setOpacity(mc().options.getCameraType().isFirstPerson() ? 0.0F : (float) smooth(0.05, 0.42, session - dismiss));
            return mix(lastTalk, vanilla, smooth(0, .48, session - dismiss));
        }
        if (stage() == EXIT && exitPanActive) {
            var pl = mc().player;
            double u = smooth(0.0, 0.62, time);
            Vec3 eyePos = pl.getEyePosition();
            Vec3 portalCenter = new Vec3(x(), FLOOR + 2.85, GATE);
            Vec3 d = portalCenter.subtract(eyePos);
            float targetYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float targetPitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), -35.0, 25.0);
            float yaw = Mth.rotLerp((float) u, exitStartYaw, targetYaw);
            float pitch = Mth.lerp((float) u, exitStartPitch, targetPitch);
            pl.setYRot(yaw); pl.yRotO = yaw;
            pl.setXRot(pitch); pl.xRotO = pitch;
            pl.yHeadRot = yaw; pl.yHeadRotO = yaw;
            if (time >= 0.62) exitPanActive = false;
            ArenaActorStencilFade.reset();
            return null;
        }
        if (!shooting()) {
            ArenaActorStencilFade.reset();
            return null;
        }

        if (stage() == INTRO && time >= INTRO_SECONDS) {
            boolean isFirst = mc().options.getCameraType().isFirstPerson();
            boolean front = mc().options.getCameraType().isMirrored();
            var pl = mc().player;
            if (pl != null) {
                pl.setYRot(0.0f); pl.yRotO = 0.0f;
                pl.setXRot(-4.0f); pl.xRotO = -4.0f;
                pl.yHeadRot = 0.0f; pl.yHeadRotO = 0.0f;
                pl.yBodyRot = 0.0f; pl.yBodyRotO = 0.0f;
            }
            double eyeY = pl.getEyeHeight();
            Vec3 pAnchor = at(0, eyeY, -16.0);
            float endYaw = front ? 180.0f : 0.0f;
            float endPitch = front ? 4.0f : -4.0f;
            double pitchRad = Math.toRadians(endPitch);
            Vec3 endPos = isFirst ? pAnchor
                    : pAnchor.add(0.0, (front ? -1.0 : 1.0) * 4.0 * Math.sin(pitchRad), (front ? 1.0 : -1.0) * 4.0 * Math.cos(pitchRad));
            ArenaActorStencilFade.setOpacity(isFirst ? 0.0F : 1.0F);
            return new Frame(endPos, endYaw, endPitch);
        }

        double t = time;
        Vec3 bossPos = actor(t);
        Vec3 pPos = player(t);
        Vec3 pEyes = pPos.add(0, mc().player.getEyeHeight(), 0);

        if (lastIntroSnapTime < 0 || t < lastIntroSnapTime) {
            if (talkExitSnapshot == null) talkExitSnapshot = lastTalk != null ? lastTalk : vanilla;
            lastIntroSnapTime = t;
        }

        // Exact vanilla exit camera pose (dynamically bound to final spline waypoint for true unbroken 0.00 -> 23.85s one-take!)
        boolean isFirst = mc().options.getCameraType().isFirstPerson();
        boolean front = mc().options.getCameraType().isMirrored();
        double eyeY = mc().player.getEyeHeight();
        Vec3 pAnchor = at(0, eyeY, -16.0);
        float endYaw = front ? 180.0f : 0.0f;
        float endPitch = front ? 4.0f : -4.0f;
        double endPitchRad = Math.toRadians(endPitch);
        Vec3 endPos = isFirst ? pAnchor
                : pAnchor.add(0.0, (front ? -1.0 : 1.0) * 4.0 * Math.sin(endPitchRad), (front ? 1.0 : -1.0) * 4.0 * Math.cos(endPitchRad));
        Vec3 startRel = talkExitSnapshot.pos.subtract(at(0, 0, 0));
        Vec3 endRel = endPos.subtract(at(0, 0, 0));

        // ------------------------------------------------------------------
        // TRUE 23.85s Single-Take Cinema Camera (Fritsch-Carlson C1 Hermite Spline + 7-Tap Gaussian Look-At Damping)
        // Zero shot-cut stutters, zero braking stops (13.85 / 14.84 / 15.35 / 16.0 silky smooth!), continuous momentum!
        // ------------------------------------------------------------------
        double[] sp = evalSpline(t, startRel, endRel);
        double breathX = reduced() ? 0.0 : Math.sin(t * 1.85) * 0.028;
        double breathY = reduced() ? 0.0 : Math.cos(t * 1.40) * 0.020;
        double punch = reduced() ? 0.0 : (
                tensionPulse(t, 0.26, 0.72)   // 开场飞踹 14 格!
              + tensionPulse(t, 2.45, 0.50)   // 寸拳
              + tensionPulse(t, 3.18, 0.64)   // 旋肘
              + tensionPulse(t, 5.10, 0.48)   // 反手鞭拳
              + tensionPulse(t, 5.92, 0.78)   // 旋风回旋踢
              + tensionPulse(t, 7.42, 0.56)   // 贴地扫堂腿
              + tensionPulse(t, 8.12, 0.64)   // 冲膝
              + tensionPulse(t, 8.50, 0.72)   // 排山掌
              + tensionPulse(t, 18.82, 0.54)  // 钩锁刺胸
              + tensionPulse(t, 19.80, 0.64)  // 钩锁二段红弹
              + tensionPulse(t, 21.15, 0.84)  // 终结飞踢
        );

        // Adaptive Steadicam Gaussian-damped look-at target (tightens on impacts/flash-step, stays silk-smooth across warps!)
        double lookSpan = adaptiveLookSpan(t);
        Vec3 smoothBoss = gaussianActor(t, lookSpan);
        Vec3 smoothPlayer = gaussianPlayer(t, lookSpan);
        double bossW = Mth.clamp(sp[3], 0.0, 1.0);
        double lookY = sp[4];
        Vec3 lookTarget = smoothPlayer.lerp(smoothBoss, bossW).add(0.0, lookY, 0.0);

        Vec3 rawEye = at(sp[0] + breathX, sp[1] + breathY, sp[2]);
        // Additive impact punch-in along sightline + directional strike recoil kick (never breaks spline continuity!)
        if (!reduced() && t < 22.30) {
            Vec3 toTarget = lookTarget.subtract(rawEye);
            double d = toTarget.length();
            if (Math.abs(punch) > 1e-4 && d > 2.2) {
                rawEye = rawEye.add(toTarget.scale((punch * 0.78) / d));
            }
            Vec3 kick = impactKick(t, rawEye, lookTarget);
            if (kick.lengthSqr() > 1e-8) {
                rawEye = rawEye.add(kick);
            }
        }

        Frame result = look(rawEye, lookTarget);

        // Exact frame-0 blend out of talkExitSnapshot orientation (0.00 -> 0.18s)
        if (t < 0.18) {
            result = mix(talkExitSnapshot, result, smooth(0.0, 0.18, t));
        }

        // Exact continuous orientation handoff into vanilla 1st/3rd-person camera (22.55 -> 23.85s)
        // ZERO runtime distance clamping (all clearances pre-solved mathematically on the spline -> 100% stutter-free one-take!)
        if (t > 22.55) {
            double u = smooth(22.55, INTRO_SECONDS, t);
            result = new Frame(
                    result.pos,
                    Mth.rotLerp((float) u, result.yaw, endYaw),
                    Mth.lerp((float) u, result.pitch, endPitch));
        }

        // Spawn authentic JiCangGui-identical player dodge afterimages & wind ribbons on high-speed evasive moves!
        spawnPlayerDodgeAfterimages(t, pPos);

        // Hardware 8x8 Bayer stencil dissolve whenever camera glides into player's head
        if (mc().options.getCameraType().isFirstPerson() && t >= 22.00) {
            double dist = result.pos.distanceTo(pEyes);
            float op = ArenaActorStencilFade.distanceRamp(dist, 0.85, 3.20);
            ArenaActorStencilFade.setOpacity(op);
        } else {
            ArenaActorStencilFade.setOpacity(1.0F);
        }
        return result;
    }

    private static double splineVal(int idx, int ch, Vec3 startRel, Vec3 endRel) {
        if (idx == 0 && ch <= 2) {
            return ch == 0 ? startRel.x : (ch == 1 ? startRel.y : startRel.z);
        }
        if (idx == CAM_SPLINE.length - 1 && ch <= 2) {
            return ch == 0 ? endRel.x : (ch == 1 ? endRel.y : endRel.z);
        }
        return CAM_SPLINE[idx][ch + 1];
    }

    private static double splineTangent(int idx, int ch, Vec3 startRel, Vec3 endRel) {
        int n = CAM_SPLINE.length;
        if (idx == 0) {
            double dt = CAM_SPLINE[1][0] - CAM_SPLINE[0][0];
            return (splineVal(1, ch, startRel, endRel) - splineVal(0, ch, startRel, endRel)) / dt;
        }
        if (idx == n - 1) {
            double dt = CAM_SPLINE[n - 1][0] - CAM_SPLINE[n - 2][0];
            return (splineVal(n - 1, ch, startRel, endRel) - splineVal(n - 2, ch, startRel, endRel)) / dt;
        }
        double dt0 = CAM_SPLINE[idx][0] - CAM_SPLINE[idx - 1][0];
        double dt1 = CAM_SPLINE[idx + 1][0] - CAM_SPLINE[idx][0];
        double vPrev = splineVal(idx - 1, ch, startRel, endRel);
        double vCur  = splineVal(idx,     ch, startRel, endRel);
        double vNext = splineVal(idx + 1, ch, startRel, endRel);
        double s0 = (vCur - vPrev) / dt0;
        double s1 = (vNext - vCur) / dt1;
        if (s0 * s1 <= 0.0) {
            // Smooth gentle curve turn (never brakes to a full dead stop, never rings!)
            return 0.25 * (s0 * dt1 + s1 * dt0) / (dt0 + dt1);
        }
        // Fritsch-Carlson weighted harmonic mean: guaranteed C1 continuous with ZERO overshoot!
        double w0 = 2.0 * dt1 + dt0;
        double w1 = dt1 + 2.0 * dt0;
        return (w0 + w1) / (w0 / s0 + w1 / s1);
    }

    /** Evaluates the 5-channel Fritsch-Carlson C1 Hermite single-take spline at timestamp `t`. */
    private static double[] evalSpline(double t, Vec3 startRel, Vec3 endRel) {
        double[] out = new double[5];
        int n = CAM_SPLINE.length;
        if (t <= CAM_SPLINE[0][0]) {
            for (int ch = 0; ch < 5; ch++) out[ch] = splineVal(0, ch, startRel, endRel);
            return out;
        }
        if (t >= CAM_SPLINE[n - 1][0]) {
            for (int ch = 0; ch < 5; ch++) out[ch] = splineVal(n - 1, ch, startRel, endRel);
            return out;
        }
        int i = 0;
        while (i < n - 2 && t > CAM_SPLINE[i + 1][0]) i++;
        double t0 = CAM_SPLINE[i][0];
        double t1 = CAM_SPLINE[i + 1][0];
        double dt = Math.max(1e-5, t1 - t0);
        double u = (t - t0) / dt;
        double u2 = u * u, u3 = u2 * u;
        double h00 = 2.0 * u3 - 3.0 * u2 + 1.0;
        double h10 = u3 - 2.0 * u2 + u;
        double h01 = -2.0 * u3 + 3.0 * u2;
        double h11 = u3 - u2;
        for (int ch = 0; ch < 5; ch++) {
            double p0 = splineVal(i, ch, startRel, endRel);
            double p1 = splineVal(i + 1, ch, startRel, endRel);
            double m0 = splineTangent(i, ch, startRel, endRel);
            double m1 = splineTangent(i + 1, ch, startRel, endRel);
            out[ch] = h00 * p0 + h10 * dt * m0 + h01 * p1 + h11 * dt * m1;
        }
        return out;
    }

    // Dense 17-tap (0.03s step) smooth Gaussian kernel: step < half of 0.06s warp duration -> ZERO staircase camera tremble at 21.06s!
    private static final double[] GAUSS_OFF = {
        -0.24, -0.21, -0.18, -0.15, -0.12, -0.09, -0.06, -0.03,
         0.00,
         0.03,  0.06,  0.09,  0.12,  0.15,  0.18,  0.21,  0.24
    };
    private static final double[] GAUSS_W = {
        0.014, 0.023, 0.036, 0.052, 0.070, 0.088, 0.103, 0.114,
        0.118,
        0.114, 0.103, 0.088, 0.070, 0.052, 0.036, 0.023, 0.014
    };

    /** Adaptive look-at Gaussian span: 1.0 (±0.24s) across warps & glides, tightening to 0.50 (±0.12s) on heavy hits & flash-step. */
    private static double adaptiveLookSpan(double t) {
        double tight = Math.max(
                Math.max(window(t, 0.20, 0.50, 0.10), window(t, 2.35, 3.35, 0.14)),
                Math.max(window(t, 5.80, 6.20, 0.12), window(t, 8.00, 8.75, 0.14))
        );
        tight = Math.max(tight, Math.max(
                Math.max(window(t, 18.18, 19.05, 0.12), window(t, 19.72, 20.20, 0.12)),
                window(t, 21.08, 21.50, 0.12)
        ));
        return Mth.lerp(Mth.clamp(tight, 0.0, 1.0), 1.0, 0.50);
    }

    private static Vec3 gaussianActor(double t, double spanScale) {
        Vec3 sum = Vec3.ZERO;
        double wSum = 0.0;
        for (int i = 0; i < GAUSS_OFF.length; i++) {
            double w = GAUSS_W[i];
            sum = sum.add(actor(Mth.clamp(t + GAUSS_OFF[i] * spanScale, 0.0, INTRO_SECONDS)).scale(w));
            wSum += w;
        }
        return sum.scale(1.0 / wSum);
    }

    private static Vec3 gaussianPlayer(double t, double spanScale) {
        Vec3 sum = Vec3.ZERO;
        double wSum = 0.0;
        for (int i = 0; i < GAUSS_OFF.length; i++) {
            double w = GAUSS_W[i];
            sum = sum.add(player(Mth.clamp(t + GAUSS_OFF[i] * spanScale, 0.0, INTRO_SECONDS)).scale(w));
            wSum += w;
        }
        return sum.scale(1.0 / wSum);
    }

    /** Directional strike-synced camera recoil jolt in camera local (right, up) space for tactile hit weight. */
    private static Vec3 impactKick(double t, Vec3 eye, Vec3 target) {
        double rightKick =
                kickDecay(t, 0.26, 0.28,  0.24)  // opening kick
              + kickDecay(t, 2.45, 0.20, -0.14)  // inch-punch
              + kickDecay(t, 3.18, 0.22,  0.18)  // spin-elbow
              + kickDecay(t, 5.10, 0.20, -0.16)  // backfist
              + kickDecay(t, 5.92, 0.28,  0.26)  // soaring roundhouse
              + kickDecay(t, 7.42, 0.22,  0.14)  // low sweep
              + kickDecay(t, 8.12, 0.24, -0.18)  // flying knee
              + kickDecay(t, 8.50, 0.30,  0.26)  // twin-palm shockwave
              + kickDecay(t, 18.82, 0.24, -0.18) // grapple lock pierce
              + kickDecay(t, 19.80, 0.30,  0.28) // red execution beam
              + kickDecay(t, 21.15, 0.32, -0.32);// flying kick finisher
        double upKick =
                kickDecay(t, 0.26, 0.28, -0.16)
              + kickDecay(t, 2.45, 0.20, -0.08)
              + kickDecay(t, 3.18, 0.22,  0.09)
              + kickDecay(t, 5.10, 0.20, -0.08)
              + kickDecay(t, 5.92, 0.28,  0.20)
              + kickDecay(t, 7.42, 0.22, -0.16)
              + kickDecay(t, 8.12, 0.24,  0.18)
              + kickDecay(t, 8.50, 0.30, -0.14)
              + kickDecay(t, 18.82, 0.24, -0.10)
              + kickDecay(t, 19.80, 0.30, -0.20)
              + kickDecay(t, 21.15, 0.32, -0.22);
        if (Math.abs(rightKick) < 1e-4 && Math.abs(upKick) < 1e-4) return Vec3.ZERO;
        Vec3 fwd = target.subtract(eye);
        double len = fwd.length();
        if (len < 1e-4) return Vec3.ZERO;
        fwd = fwd.scale(1.0 / len);
        Vec3 right = fwd.cross(new Vec3(0.0, 1.0, 0.0));
        double rLen = right.length();
        right = rLen > 1e-4 ? right.scale(1.0 / rLen) : new Vec3(1.0, 0.0, 0.0);
        Vec3 up = right.cross(fwd);
        double fade = 1.0 - smooth(21.85, 22.30, t);
        return right.scale(rightKick * fade).add(up.scale(upKick * fade));
    }

    /** Crisp fast-attack, damped-oscillation kick impulse for impact recoil & roll jolt. */
    private static double kickDecay(double t, double hit, double dur, double amp) {
        double dt = t - hit;
        if (dt < 0.0 || dt > dur) return 0.0;
        double u = dt / dur;
        double attack = Math.min(1.0, u / 0.14);
        double env = Math.sin(attack * Math.PI * 0.5) * Math.pow(1.0 - u, 2.2);
        double rebound = Math.cos(u * Math.PI * 1.35);
        return amp * env * rebound;
    }

    /** Bounded Dutch Angle / Roll (<= ±7.0°) combining macro expressive bank + micro impact jolt, zeroed cleanly before handoff. */
    private static double dutchRollDeg(double t) {
        double macro =
                2.8 * bell(t, 1.42, 2.04)     // jetpack pursuit banking
              - 2.6 * bell(t, 4.22, 5.30)     // -X Parry Counter counter-tilt
              + 3.8 * bell(t, 5.70, 6.28)     // worm's-eye Roundhouse bank
              - 4.5 * bell(t, 18.18, 18.88)   // -X flash-step lean
              + 4.2 * bell(t, 19.00, 19.72)   // high crane sweep & vault rotation bank
              + 3.2 * bell(t, 19.80, 20.42)   // red execution beam tilt
              - 3.8 * bell(t, 21.12, 22.20);  // final kick & razor-low skid bank
        double micro =
                kickDecay(t, 0.26, 0.30,  3.0)
              + kickDecay(t, 2.45, 0.20, -1.8)
              + kickDecay(t, 3.18, 0.24,  2.2)
              + kickDecay(t, 5.92, 0.30,  3.2)
              + kickDecay(t, 8.12, 0.24, -2.4)
              + kickDecay(t, 8.50, 0.32,  3.2)
              + kickDecay(t, 18.82, 0.24, -2.4)
              + kickDecay(t, 19.80, 0.32,  3.4)
              + kickDecay(t, 21.15, 0.36, -3.8);
        double fade = 1.0 - smooth(22.00, 22.60, t);
        return Mth.clamp((macro + micro) * fade, -7.0, 7.0);
    }

    /** Smooth C1 sine-squared bell on [a, b]. */
    private static double bell(double t, double a, double b) {
        if (t <= a || t >= b) return 0.0;
        double s = Math.sin(((t - a) / Math.max(1e-5, b - a)) * Math.PI);
        return s * s;
    }

    /** Macro narrative FOV curve (degrees) layered beneath micro impact fovKicks; neutral during 13.25-14.15s direct spellcast. */
    private static double macroFov(double t) {
        double v =
                4.0 * bell(t, 1.38, 2.08)                 // jetpack pursuit speed stretch
              - 3.5 * window(t, 2.10, 8.42, 0.26)         // CQC martial compression
              + 4.5 * bell(t, 8.48, 9.95)                 // twin-palm shockwave & retreat wide release
              + 3.0 * window(t, 14.20, 17.65, 0.35)       // book flip & barrage wide spatial readability
              + 3.8 * bell(t, 18.18, 18.86)               // -X flash-step speed stretch
              + 2.5 * bell(t, 18.92, 19.62)               // high grapple vault crane arc
              - 2.5 * window(t, 19.62, 20.32, 0.16)       // WenJing-right / player-left execution tension
              + 4.2 * bell(t, 21.15, 22.75);              // final kick & razor-low skid stretch
        return v * (1.0 - smooth(22.65, 23.25, t));
    }

    /** Anticipation pull-back (-0.22*amp before impact) -> explosive punch-in (+amp on impact) -> damped settle! */
    private static double tensionPulse(double t, double hit, double amp) {
        double dt = t - hit;
        if (dt < -0.16 || dt > 0.34) return 0.0;
        if (dt < 0.0) {
            double u = (dt + 0.16) / 0.16;
            return -amp * 0.22 * Math.sin(u * Math.PI);
        }
        double u = dt / 0.34;
        return amp * Math.sin(Math.min(1.0, u * 4.2) * Math.PI * 0.5) * Math.pow(1.0 - u, 1.9);
    }

    /** Reuses JiCangGui's exact `GeoAfterimageManager.addPlayerDodge` + wind ribbon during player dodges & skids! */
    private static void spawnPlayerDodgeAfterimages(double t, Vec3 pPos) {
        boolean active = (t >= 0.26 && t <= 0.96)     // Opening kick knockback + skid!
                || (t >= 8.50 && t <= 9.12)           // Twin-palm shockwave knockback
                || (t >= 11.09 && t <= 11.62)         // Gun burst #1 right slide dodge
                || (t >= 12.23 && t <= 12.78)         // Gun burst #2 left counter-slide
                || (t >= 14.60 && t <= 17.40)         // Multi-directional 5-beat barrage evasion
                || (t >= 18.22 && t <= 18.62)         // JiCangGui-style lateral flash-step dodging 3 gunshots!
                || (t >= 19.80 && t <= 20.18)         // Red execution shot knockback
                || (t >= 21.15 && t <= 22.40);        // Flying kick knockback + mirror-floor skid
        if (!active) {
            if (lastDodgeGhostPos != null) lastDodgeGhostPos = null;
            return;
        }
        float py = playerYaw(t);
        Vec3 rootOff = MiragePlayerChoreography.rootOffsetWorld(t, py);
        Vec3 pos = pPos.add(rootOff);
        Vec3 nextPos = player(t + 0.03).add(MiragePlayerChoreography.rootOffsetWorld(t + 0.03, playerYaw(t + 0.03)));
        Vec3 moveDir = nextPos.subtract(pos);
        Vec3 driftBack = moveDir.lengthSqr() > 1.0E-5D ? moveDir.normalize().scale(-1.0D) : new Vec3(0.0D, 0.0D, -1.0D);

        if (t < lastDodgeGhostTime) lastDodgeGhostTime = -10.0;
        boolean isFlashStep = (t >= 18.22 && t <= 18.62);
        double minDist = isFlashStep ? 0.58 : ((t >= 21.15) ? 0.96 : 0.88);
        double minDt   = isFlashStep ? 0.068 : 0.115;
        double spdSq = moveDir.lengthSqr();
        boolean moving = spdSq > 0.0005;
        if (moving && lastPlayerPoseSnapshot != null
                && (lastDodgeGhostPos == null || (lastDodgeGhostPos.distanceToSqr(pos) >= minDist * minDist && t - lastDodgeGhostTime >= minDt))) {
            lastDodgeGhostPos = pos;
            lastDodgeGhostTime = t;
            boolean isKickSkid = t >= 21.15;
            boolean isExec = t >= 19.80 && t <= 20.34;
            int ghostCol = isExec ? 0xFF8AA8
                    : (isFlashStep ? (t < 18.42 ? 0x9EE8FF : 0xC8F0FF)
                    : (isKickSkid ? 0x8EE8FF : ((t >= 15.18 && t <= 17.28) ? 0x9CF0FF : 0xB8F0FF)));
            float peakA = isFlashStep ? 0.25F : (isKickSkid ? 0.24F : (isExec ? 0.24F : 0.21F));
            float dur = isFlashStep ? 0.36F : (isKickSkid ? 0.30F : 0.26F);
            float[][] copy = new float[6][6];
            for (int i = 0; i < 6; i++) System.arraycopy(lastPlayerPoseSnapshot[i], 0, copy[i], 0, 6);
            GeoAfterimageManager.addPlayerDodgePosed(
                    pos, driftBack, py, playerBodyPitchDeg(t), copy,
                    ghostCol, peakA, dur);
        }
        if (moving) {
            GeoAfterimageManager.addDodgeRibbonSample(pos.add(0.18D, 1.38D, -0.05D), pos.add(-0.18D, 0.58D, -0.05D));
        }
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        if (shooting() || stage() == TALK || lastTalk != null && session - dismiss < .48) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void body(RenderPlayerEvent.Pre e) {
        if (e.getEntity() != mc().player) return;
        if (stage() == TALK || (stage() == HALL && lastTalk != null && session - dismiss < 0.48)) {
            if (!ArenaActorStencilFade.isVisible()) e.setCanceled(true);
            return;
        }
        if (!shooting()) return;
        if (!ArenaActorStencilFade.isVisible()) {
            e.setCanceled(true);
            return;
        }
        Vec3 p = player(time);
        if (p.add(0, 1.52, 0).distanceToSqr(mc().gameRenderer.getMainCamera().getPosition()) < 0.55) {
            e.setCanceled(true);
            return;
        }
        var pl = e.getEntity();
        svBody = pl.yBodyRot; svBodyO = pl.yBodyRotO;
        svYaw = pl.getYRot(); svYawO = pl.yRotO;
        svHead = pl.yHeadRot; svHeadO = pl.yHeadRotO;
        svHurt = pl.hurtTime;
        savedPlayerRot = true;
        float py = playerYaw(time);
        pl.yBodyRot = pl.yBodyRotO = py;
        pl.setYRot(py); pl.yRotO = py;
        pl.yHeadRot = pl.yHeadRotO = py;

        // Trigger unmistakable brief crimson skin hit-flash on major player impacts (synced to exact WenJing contact!)
        boolean hitFlash = (time >= 0.26 && time <= 0.52)
                || (time >= 5.92 && time <= 6.16)
                || (time >= 8.12 && time <= 8.40)
                || (time >= 8.50 && time <= 8.78)
                || (time >= 18.82 && time <= 19.26)
                || (time >= 19.80 && time <= 20.18)
                || (time >= 21.15 && time <= 21.50);
        pl.hurtTime = hitFlash ? 10 : 0;

        Vec3 rootOff = MiragePlayerChoreography.rootOffsetWorld(time, py);
        Vec3 delta = p.add(rootOff).subtract(pl.getPosition(e.getPartialTick()));
        e.getPoseStack().translate(delta.x, delta.y, delta.z);

        // Whole-body backward knockdown pitch (19.80s red-beam blast onto mirror floor -> struggling push-up before 21.15s flying kick!)
        float bodyPitch = playerBodyPitchDeg(time);
        if (Math.abs(bodyPitch) > 0.05f) {
            float pitchRad = (float) Math.toRadians(bodyPitch);
            float yawRad = (float) Math.toRadians(py);
            // Lift slightly as player lies back so torso + backpack rest cleanly ON the mirror surface (zero floor clipping!)
            float backLift = 0.34f * Mth.sin(pitchRad);
            e.getPoseStack().translate(0.0, backLift, 0.0);
            float rx = -Mth.cos(yawRad);
            float rz = -Mth.sin(yawRad);
            e.getPoseStack().mulPose(new Quaternionf(new AxisAngle4f(pitchRad, rx, 0.0f, rz)));
        }
    }

    @SubscribeEvent
    public static void bodyPost(RenderPlayerEvent.Post e) {
        if (!savedPlayerRot || e.getEntity() != mc().player) return;
        savedPlayerRot = false;
        var pl = e.getEntity();
        pl.yBodyRot = svBody; pl.yBodyRotO = svBodyO;
        pl.setYRot(svYaw); pl.yRotO = svYawO;
        pl.yHeadRot = svHead; pl.yHeadRotO = svHeadO;
        pl.hurtTime = svHurt;
    }

    @SubscribeEvent
    public static void roll(ViewportEvent.ComputeCameraAngles e) {
        if (state == null || !in(mc().level)) return;
        if (stage() == INTRO && !reduced() && time < INTRO_SECONDS) {
            double deg = dutchRollDeg(time);
            if (Math.abs(deg) > 0.01) {
                e.setRoll(e.getRoll() + (float) deg);
            }
        }
    }

    @SubscribeEvent
    public static void leaveFov(ViewportEvent.ComputeFov e) {
        if (state == null || !in(mc().level)) return;
        if (stage() == LEAVE) {
            double u = smooth(0.0, 0.95, time);
            e.setFOV(e.getFOV() * (1.0 + 0.16 * Math.sin(u * Math.PI * 0.72)));
            return;
        }
        if (stage() == INTRO && !reduced() && time < INTRO_SECONDS) {
            // Dual-layer cinema FOV: macro narrative breathing + micro impact punches!
            double microFov =
                    fovKick(time, 0.26, 0.34, -6.5)   // opening 14m front kick!
                  + fovKick(time, 2.45, 0.22, -3.4)   // inch-punch block
                  + fovKick(time, 3.18, 0.24, -3.8)   // spin-elbow
                  + fovKick(time, 5.10, 0.22, -3.2)   // parry backfist
                  + fovKick(time, 5.92, 0.30, -6.6)   // booming roundhouse
                  + fovKick(time, 7.42, 0.24, -3.6)   // low sweep
                  + fovKick(time, 8.12, 0.26, -5.4)   // flying knee
                  + fovKick(time, 8.50, 0.36,  7.0)   // twin-palm shockwave pop-wide!
                  + fovKick(time, 18.82, 0.28, -4.8)  // grapple lock pierce
                  + fovKick(time, 19.80, 0.36, -7.0)  // red execution beam blast!
                  + fovKick(time, 20.34, 0.24,  3.2)  // mirror floor slam
                  + fovKick(time, 21.15, 0.40, -8.2); // flying kick finisher!
            double fovDelta = Mth.clamp(macroFov(time) + microFov, -11.0, 11.0);
            if (Math.abs(fovDelta) > 0.01) {
                e.setFOV(e.getFOV() + fovDelta);
            }
        }
    }

    /** Fast impact FOV snap + smooth damped settle (negative = punch-in, positive = shockwave expand). */
    private static double fovKick(double t, double hit, double dur, double deg) {
        double dt = t - hit;
        if (dt < 0.0 || dt > dur) return 0.0;
        double u = dt / dur;
        double rise = Math.min(1.0, u / 0.16);
        return deg * Math.sin(rise * Math.PI * 0.5) * Math.pow(1.0 - u, 2.0);
    }

    /** Expressive player martial posture driven directly by Blockbench-authored `mirage_player_duel.animation.json`. */
    public static void pose(LivingEntity e, ModelPart head, ModelPart body, ModelPart right, ModelPart left, ModelPart leg, ModelPart other) {
        if (!shooting() || e != mc().player) return;
        MiragePlayerChoreography.applyPose(time, -playerMoveYawOffset(time), head, body, right, left, leg, other);
        // Capture exact posed limb transforms so player dodge afterimages match the true real-time silhouette 1:1!
        lastPlayerPoseSnapshot = new float[][] {
            {head.x,  head.y,  head.z,  head.xRot,  head.yRot,  head.zRot},
            {body.x,  body.y,  body.z,  body.xRot,  body.yRot,  body.zRot},
            {right.x, right.y, right.z, right.xRot, right.yRot, right.zRot},
            {left.x,  left.y,  left.z,  left.xRot,  left.yRot,  left.zRot},
            {leg.x,   leg.y,   leg.z,   leg.xRot,   leg.yRot,   leg.zRot},
            {other.x, other.y, other.z, other.xRot, other.yRot, other.zRot},
        };
    }
}
