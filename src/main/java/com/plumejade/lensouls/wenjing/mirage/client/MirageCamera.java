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

    // All WARP_RIFT blink instants (CQC flanks + Gun flanks + Behind-the-back ambush!)
    static final double[] BLINKS = {1.85, 4.22, 5.14, 7.52, 10.85, 12.00, 20.78};
    // Exact pistol shot timestamps synced to `gun_burst` keyframes (+0.15s, +0.30s, +0.50s) for bursts at 10.95s & 12.10s
    static final double[] SHOTS  = {11.10, 11.25, 11.45, 12.25, 12.40, 12.60};

    private static final double STENCIL_FAR_DIST = 4.20;
    private static final double STENCIL_NEAR_DIST = 0.72;
    // Exact continuous TALK -> INTRO polar transition state (zero frame-0 snap/flash!)
    private static Frame lastTalk;
    private static Frame talkExitSnapshot;
    private static Vec3 lastDodgeGhostPos;
    private static double lastDodgeGhostTime = -10.0;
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
        lastDodgeGhostPos = null;
        lastDodgeGhostTime = -10.0;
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
        if (t < 1.82)  return new MirageGuide.AnimCue(1, MirageGuide.BACKPACK_EQUIP);
        if (t < 1.98)  return new MirageGuide.AnimCue(2, MirageGuide.BLINK_Z);
        if (t < 3.72)  return new MirageGuide.AnimCue(3, MirageGuide.MARTIAL_COMBO_A);       // 寸拳 -> 化劲 -> 旋肘 + 冷峻停顿
        if (t < 4.22)  return new MirageGuide.AnimCue(4, MirageGuide.CUTSCENE_PACE);
        if (t < 4.34)  return new MirageGuide.AnimCue(5, MirageGuide.BLINK_Z);
        if (t < 5.14)  return new MirageGuide.AnimCue(6, MirageGuide.MARTIAL_PARRY_COUNTER); // 十字格挡 -> 卸力 -> 反手鞭拳
        if (t < 5.26)  return new MirageGuide.AnimCue(7, MirageGuide.BLINK_Z);
        if (t < 6.72)  return new MirageGuide.AnimCue(8, MirageGuide.MARTIAL_ROUNDHOUSE);    // 旋风回旋踢
        if (t < 7.52)  return new MirageGuide.AnimCue(9, MirageGuide.MARTIAL_SWEEP);         // 贴地扫堂腿
        if (t < 7.64)  return new MirageGuide.AnimCue(10, MirageGuide.BLINK_Z);
        if (t < 8.95)  return new MirageGuide.AnimCue(11, MirageGuide.MARTIAL_KNEE_PALM);    // 冲膝 -> 排山掌震退拉开距离!
        if (t < 10.82) return new MirageGuide.AnimCue(12, MirageGuide.MOVE_HOVER);           // Back-off thruster glide + pistol ready
        if (t < 10.95) return new MirageGuide.AnimCue(13, MirageGuide.BLINK_Z);
        if (t < 11.95) return new MirageGuide.AnimCue(14, MirageGuide.GUN_BURST);       // Real combat Gun Burst #1 (10.95 -> 11.75)
        if (t < 12.10) return new MirageGuide.AnimCue(15, MirageGuide.BLINK_Z);
        if (t < 13.05) return new MirageGuide.AnimCue(16, MirageGuide.GUN_BURST);       // Real combat Gun Burst #2 (12.10 -> 12.90)
        if (t < 13.72) return new MirageGuide.AnimCue(17, MirageGuide.MOVE_HOVER);      // "吾名文镜" poised hover as grimoire floats to center!
        if (t < 18.12) return new MirageGuide.AnimCue(18, MirageGuide.CAST_BARRAGE);    // Smooth blend straight into front-floating grimoire barrage!
        if (t < 20.65) return new MirageGuide.AnimCue(19, MirageGuide.GRAPPLE_VAULT);   // Real combat electric grapple + over-the-top flip!
        if (t < 20.88) return new MirageGuide.AnimCue(20, MirageGuide.BLINK_Z);         // Blink behind player!
        if (t < 22.05) return new MirageGuide.AnimCue(21, MirageGuide.CUTSCENE_KICK);   // Explosive flying thrust kick!
        return new MirageGuide.AnimCue(22, MirageGuide.CUTSCENE_TO_COMBAT);             // Smooth settle into exact `idle_p1` pose!
    }

    /**
     * WenJing's world position across the 23.85s choreography.
     * Every close-quarters strike lands at TRUE Minecraft reach (1.10 - 1.30 blocks from player)!
     */
    static Vec3 actor(double t) {
        Vec3 v = at(0, 0, 0);
        // 1.85s: WARP_RIFT blink RIGHT INTO striking range! (Player at z=-16.4)
        v = v.lerp(at(0.10, 0.0, -15.15), smooth(1.85, 1.91, t));
        // Combo A: 寸拳(2.24) lunge IN -> 化劲(2.70) pivot -> 旋肘(2.98) drive IN close! (NEVER retreating during elbow!)
        v = v.lerp(at(-0.08, 0.0, -15.42), smooth(2.06, 2.26, t));
        v = v.lerp(at(0.18, 0.0, -15.52), smooth(2.48, 2.74, t));
        v = v.lerp(at(-0.14, 0.0, -15.72), smooth(2.76, 3.00, t));
        // Standoff reset step back (3.20 - 3.68)
        v = v.lerp(at(0.05, 0.0, -14.85), smooth(3.20, 3.68, t));
        // 4.22s: Flanking WARP_RIFT blink left-front right outside player's jab!
        v = v.lerp(at(-0.95, 0.0, -15.85), smooth(4.22, 4.28, t));
        // Parry Counter: 十字格挡(4.50) hold line -> 反手鞭拳(4.90) step right across!
        v = v.lerp(at(-0.35, 0.0, -15.45), smooth(4.42, 4.92, t));
        // 5.14s: Quick flank WARP_RIFT right into roundhouse kick pocket!
        v = v.lerp(at(0.85, 0.0, -15.30), smooth(5.14, 5.20, t));
        // Roundhouse (5.72): sweep IN toward player's high guard (1.18 blocks!)
        v = v.lerp(at(0.12, 0.0, -15.62), smooth(5.38, 5.74, t));
        // Land close & drop straight into Low Sweep (7.26): stay RIGHT AT 1.18 blocks underfoot! (FIXED from 5.66!!)
        v = v.lerp(at(-0.10, 0.0, -15.68), smooth(6.35, 7.26, t));
        // 7.52s: Micro-blink right in front of landing player for Knee(7.92) -> Twin Palm(8.30)!
        v = v.lerp(at(0.22, 0.05, -15.35), smooth(7.52, 7.58, t));
        v = v.lerp(at(0.05, 0.0, -15.60), smooth(7.70, 8.28, t));
        // 8.32s: Twin-Palm shockwave pushes WenJing cleanly back to mid-range!
        v = v.lerp(at(-0.45, 0.45, -10.2), smooth(8.32, 9.85, t));

        // 10.85s & 12.00s: Flanking Gun Burst Blinks!
        v = v.lerp(at(2.85, 0.48, -10.8), smooth(10.85, 10.91, t));
        v = v.lerp(at(2.30, 0.45, -10.2), smooth(11.05, 11.88, t));
        v = v.lerp(at(-2.75, 0.56, -11.2), smooth(12.00, 12.06, t));
        v = v.lerp(at(-2.15, 0.52, -10.6), smooth(12.20, 12.95, t));

        // 12.68 -> 13.28s: Early smooth heroic aerial hover rise so WenJing settles calmly RIGHT as "吾名文镜" hits!
        v = v.lerp(at(0.0, 1.85, -9.2), smooth(12.68, 13.28, t));

        // 14.15 -> 14.80s: Aerial Spellbook Barrage float
        v = v.lerp(at(0.0, 2.20, -7.8), smooth(14.15, 14.80, t));
        if (t > 13.30 && t < 18.00) {
            v = v.add(0, Math.sin(t * 3.1) * 0.09, 0);
        }

        // 18.00 -> 18.45s: Swoop down to engage Grapple Vault (tight 3.6-block stretch!)
        v = v.lerp(at(0.0, 0.25, -9.8), smooth(18.00, 18.45, t));

        // 18.92 -> 19.57s: REAL COMBAT QUADRATIC BEZIER OVER-THE-TOP VAULT FLIP OVER PLAYER!
        if (t >= 18.92 && t <= 19.57) {
            double tNorm = Mth.clamp((t - 18.92) / 0.65, 0.0, 1.0);
            double u = (1.0 - Math.cos(Math.PI * tNorm)) * 0.5;
            double omt = 1.0 - u;
            Vec3 p0 = at(0.0, 0.25, -9.8);
            Vec3 p1 = at(0.4, 5.20, -13.4);
            Vec3 p2 = at(0.65, 0.0, -17.1);
            v = p0.scale(omt * omt).add(p1.scale(2.0 * omt * u)).add(p2.scale(u * u));
        } else if (t > 19.57) {
            v = at(0.65, 0.0, -17.1);
            v = v.lerp(at(0.45, 0.0, -16.7), smooth(19.57, 20.55, t));
            // 20.78s: WARP_RIFT BLINK DIRECTLY BEHIND THE TURNED PLAYER! (Player is at z = -12.6 facing -Z)
            v = v.lerp(at(0.0, 0.05, -11.45), smooth(20.78, 20.84, t));
            // Kick lunge impact at 21.02s (0.92 blocks behind player!)
            v = v.lerp(at(0.0, 0.22, -11.90), smooth(20.92, 21.12, t));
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

    /** Player's world position: tightly paired at 1.1-1.3 blocks during CQC -> gun slides -> barrage weave -> grapple tug -> long mirror-floor skid! */
    static Vec3 player(double t) {
        Vec3 v = at(0, 0, -17.2);
        // Step forward into duel pocket
        v = v.lerp(at(0, 0, -16.40), smooth(0.45, 1.75, t));
        // Combo A: absorb palm -> hold line -> dodge back-elbow (distance stays 1.10-1.25 blocks!)
        v = v.lerp(at(-0.08, 0, -16.62), smooth(2.22, 2.48, t));
        v = v.lerp(at(0.05, 0, -16.82), smooth(2.96, 3.22, t));
        // Parry Counter: step IN for thrust jab -> duck slip right
        v = v.lerp(at(-0.12, 0, -16.58), smooth(4.36, 4.56, t));
        v = v.lerp(at(0.18, 0, -16.68), smooth(4.82, 5.05, t));
        // Roundhouse (5.72): heavy block pushes player cleanly backward 0.55m across mirror floor!
        v = v.lerp(at(0.10, 0, -17.24), smooth(5.70, 6.08, t));
        // Low Sweep (7.26): step forward slightly & leap cleanly UP right over WenJing's sweeping leg!
        v = v.lerp(at(0.02, 0, -16.82), smooth(6.40, 7.12, t));
        // Knee(7.92) physical stagger knockback 0.48m -> Twin-Palm(8.30) shockwave blasts player cleanly back to z = -18.4 -> recover forward!
        v = v.lerp(at(0.08, 0, -16.68), smooth(7.52, 7.90, t));
        v = v.lerp(at(0.12, 0.05, -17.16), smooth(7.92, 8.20, t));
        v = v.lerp(at(0.16, 0.16, -18.40), smooth(8.30, 8.88, t));
        v = v.lerp(at(0.0, 0.0, -16.8), smooth(9.10, 10.10, t));

        // 11.05s: Explosive right evasive slide dodging Gun Burst #1!
        v = v.lerp(at(2.55, 0.12, -15.8), smooth(11.02, 11.55, t));
        // 12.18s: Explosive left counter-slide dodging Gun Burst #2!
        v = v.lerp(at(-2.25, 0.12, -15.4), smooth(12.15, 12.72, t));
        // Recover center stance during crisp "吾名文镜" beat
        v = v.lerp(at(0.0, 0.0, -15.0), smooth(12.90, 13.45, t));

        // 14.65 -> 18.05s: Multi-directional 5-beat agile barrage evasion (duck-right -> hurdle-left -> Matrix sway -> cut-left -> brake!)
        v = v.lerp(at( 2.10, 0.00, -14.6), smooth(14.55, 15.10, t));
        v = v.lerp(at(-2.15, 0.28, -14.0), smooth(15.20, 15.80, t));
        v = v.lerp(at( 1.65, 0.04, -14.3), smooth(15.90, 16.50, t));
        v = v.lerp(at(-1.45, 0.06, -13.5), smooth(16.60, 17.20, t));
        v = v.lerp(at( 0.00, 0.00, -13.4), smooth(17.30, 18.05, t));

        // 18.16 -> 18.64s: Rapid 3-shot evasion (snap right -> snap left -> low duck back to center!)
        v = v.lerp(at( 0.96, 0.04, -13.5), smooth(18.14, 18.28, t));
        v = v.lerp(at(-0.92, 0.04, -13.4), smooth(18.28, 18.42, t));
        v = v.lerp(at( 0.00, 0.00, -13.4), smooth(18.42, 18.62, t));

        // 18.82s: Grapple impact brief 0.22m chest flinch -> yanked forward to z = -12.4!
        v = v.lerp(at(0.0, 0.0, -13.62), smooth(18.80, 18.92, t));
        v = v.lerp(at(0.0, 0.0, -12.40), smooth(18.92, 19.22, t));
        // 19.80s: Red execution shot knocks player staggeringly backward 0.95m (toward +Z away from WenJing at z=-16.8!) -> recover toward -12.6!
        v = v.lerp(at(-0.28, 0.08, -11.45), smooth(19.80, 20.14, t));
        v = v.lerp(at(0.0, 0.0, -12.60), smooth(20.22, 20.76, t));

        // 21.02s: KICKED FLYING BACKWARD! Brief low-altitude knockback arc -> LONG GROUND-SKID SLIDE into `(0, 0, -16.0)`!
        if (t >= 21.02) {
            double kickT = smooth(21.02, 22.82, t);
            double slideProg = 1.0 - Math.pow(1.0 - kickT, 2.35);
            double zPos = Mth.lerp(slideProg, -12.6, -16.0);
            double airArc = (t < 21.46) ? Math.sin(Mth.clamp((t - 21.02) / 0.44, 0.0, 1.0) * Math.PI) * 0.42 : 0.0;
            v = at(0.0, airArc, zPos);
        }
        return v;
    }

    /** Player facing yaw: tracks WenJing cleanly (whipping around during vault, then facing +Z while sliding back from kick!). */
    static float playerYaw(double t) {
        if (t < 19.35) {
            return yawToward(player(t), actor(t));
        }
        if (t < 20.92) {
            // Player whips around toward WenJing who vaulted behind them (`z = -17.4` -> yaw ~180°)
            float backYaw = yawToward(player(t), actor(Math.min(t, 20.60)));
            return Mth.rotLerp((float) smooth(19.35, 19.72, t), 0.0f, backYaw);
        }
        // Hit from behind by kick -> player twists mid-skid back to face +Z (`0°`) toward WenJing!
        return Mth.rotLerp((float) smooth(21.05, 21.65, t), 180.0f, 0.0f);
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
        Vec3 bossEyes = bossPos.add(0, 1.55, 0);
        Vec3 pPos = player(t);
        Vec3 pEyes = pPos.add(0, mc().player.getEyeHeight(), 0);
        Vec3 mid = bossPos.lerp(pPos, 0.5).add(0, 1.22, 0);

        Frame result;

        // ------------------------------------------------------------------
        // 3A Action Cinema Camera (Sekiro / Ufotable / Endfield Direction)
        // - Strong elevation & azimuth contrast: OTS 3/4 <-> Worm's-Eye Up-Shot <-> Floor-Skim <-> High Crane
        // - Anticipation pull-back -> explosive impact punch-in (`tensionPulse`) on heavy blows!
        // - Honors 180-degree East hemisphere continuity with smooth bridges between every beat
        // ------------------------------------------------------------------
        double breathX = reduced() ? 0.0 : Math.sin(t * 1.85) * 0.032;
        double breathY = reduced() ? 0.0 : Math.cos(t * 1.40) * 0.024;
        // Negative = pull-back anticipation, Positive = explosive impact punch-in!
        double punch = reduced() ? 0.0 : (
                tensionPulse(t, 2.24, 0.34)   // 寸拳
              + tensionPulse(t, 2.98, 0.48)   // 旋肘
              + tensionPulse(t, 4.90, 0.36)   // 反手鞭拳
              + tensionPulse(t, 5.72, 0.56)   // 旋风回旋踢
              + tensionPulse(t, 7.26, 0.40)   // 贴地扫堂腿
              + tensionPulse(t, 7.92, 0.46)   // 冲膝
              + tensionPulse(t, 18.82, 0.42)  // 钩锁刺胸
              + tensionPulse(t, 19.80, 0.48)  // 钩锁二段红弹
              + tensionPulse(t, 21.02, 0.62)  // 终结飞踢
        );

        // Compute dynamic base frames with rich angle, height & focal-distance contrast!
        Frame shot1End = look(at(3.45, 1.18, 0.35), at(0.0, 1.24, 0.22).lerp(bossEyes, 1.0));

        // Shot 2 (1.85 - 4.22s): Over-Player-Shoulder 3/4 -> sweeping around to crisp side-3/4 for Spinning Elbow!
        double cqcU = smooth(1.85, 4.22, t);
        Frame shot2 = look(
                mid.add(Mth.lerp(cqcU, 2.75, 3.65) - punch * 0.85 + breathX,
                        Mth.lerp(cqcU, 0.26, -0.14) + breathY,
                        Mth.lerp(cqcU, -2.25, 0.55) + punch * 0.35),
                mid.add(0, Mth.lerp(cqcU, 0.14, 0.08), 0));

        // Shot 3 (4.22 - 6.72s): High OTS Parry Counter -> Dramatic Dive into Worm's-Eye Up-Shot for Soaring Roundhouse!
        double roundDive = smooth(5.12, 5.72, t);
        double parU = smooth(4.22, 6.72, t);
        Frame shot3 = look(
                mid.add(Mth.lerp(roundDive, 2.85, 3.60) - punch * 0.90 + breathX,
                        Mth.lerp(roundDive, 0.42, -0.68) + breathY,
                        Mth.lerp(parU, 1.65, -1.25)),
                mid.add(0, Mth.lerp(roundDive, 0.10, 0.32), 0));

        // Shot 4 (6.72 - 8.95s): Ultra-Low Mirror-Water Floor Skim (Sweep) -> Tight Knee Push -> Explosive Twin-Palm Whip-Pull Wide!
        double sweepU = smooth(6.72, 8.95, t);
        double kneeIn = smooth(7.42, 7.94, t);
        double palmPull = smooth(8.18, 8.92, t);
        Frame shot4 = look(
                mid.add(Mth.lerp(palmPull, Mth.lerp(kneeIn, 3.65, 2.95), 5.95) - punch * 0.85 + breathX,
                        Mth.lerp(palmPull, Mth.lerp(kneeIn, -0.78, -0.22), 0.72) + breathY,
                        Mth.lerp(palmPull, Mth.lerp(kneeIn, -0.85, -1.10), 0.75)),
                mid.add(0, Mth.lerp(sweepU, -0.10, 0.16), 0));

        // Shot 5 (8.95 - 12.95s): Low-Slung Kinetic Gun-Duel Tracking with dynamic lateral counter-pan!
        double gunU = smooth(8.95, 12.95, t);
        double gunLean = -pPos.x * 0.22;
        Frame shot5 = look(
                at(Mth.lerp(gunU, 5.55, 4.45) + gunLean + breathX, Mth.lerp(gunU, 1.15, 0.96) + breathY, Mth.lerp(gunU, -18.2, -16.4)),
                bossPos.add(0, 1.24, 0).lerp(pPos.add(0, 1.06, 0), 0.46));

        // Shot 6 (12.95 - 14.70s): "吾名文镜" — Commanding Low-Angle Upward Hero Orbit against the obsidian sky dome!
        double nameU = smooth(12.95, 14.70, t);
        double nameAng = Mth.lerp(nameU, 0.78, 0.46);
        double nameRad = Mth.lerp(nameU, 5.45, 4.45);
        Frame shot6 = look(
                bossPos.add(Math.sin(nameAng) * nameRad + breathX, Mth.lerp(nameU, -0.95, -0.35) + breathY, -Math.cos(nameAng) * nameRad),
                bossPos.add(0, 1.42, 0));

        // Shot 7 (14.70 - 18.10s): Epic High-Diagonal Crane Canvas — ground sigil, grimoire, full barrage rain & weaving player!
        double barU = smooth(14.70, 18.10, t);
        Frame shot7 = look(
                at(Mth.lerp(barU, 6.35, 5.35) + breathX, Mth.lerp(barU, 3.05, 2.38) + breathY, Mth.lerp(barU, -19.3, -17.4)),
                bossPos.add(0, 1.10, 0).lerp(pPos.add(0, 1.05, 0), 0.46));

        // Shot 8 (18.10 - 20.76s): Low Grapple Lock -> Dynamic High Crane Vault Tilt -> Tight Low Over-Shoulder Red Execution Shot!
        double vaultLift = window(t, 18.88, 19.65, 0.28);
        double execPush = smooth(19.55, 20.05, t);
        Frame shot8 = look(
                at(Mth.lerp(execPush, 5.45, 3.85) - punch * 0.70 + breathX,
                   Mth.lerp(execPush, 1.18 + vaultLift * 1.55, 1.05) + breathY,
                   Mth.lerp(execPush, -11.8 - smooth(18.10, 19.55, t) * 2.4, -15.4)),
                bossPos.add(0, 1.24, 0).lerp(pPos.add(0, 1.08, 0), Mth.lerp(execPush, 0.42 - vaultLift * 0.16, 0.56)));

        // Shot 9 (20.76 - 22.45s): Explosive Kick Punch-In -> Razor-Low Mirror-Floor Reverse Skid Tracking!
        double kickU = smooth(20.76, 22.45, t);
        Frame shot9 = look(
                pPos.add(Mth.lerp(kickU, 3.35, 2.95) - punch * 0.85 + breathX,
                         Mth.lerp(kickU, 0.92, 0.52) + breathY,
                         Mth.lerp(kickU, -0.55, -2.35)),
                pPos.add(0, 0.88, 0).lerp(bossPos.add(0, 1.32, 0), 0.34));

        // Shot 1 (0.00 - 1.85s): Single smooth polar orbit directly from `talkExitSnapshot` -> dramatic low rear 3/4 backpack view!
        if (t < 1.85) {
            Vec3 rearFocus = at(0.0, 1.24, 0.22);
            if (lastIntroSnapTime < 0 || t < lastIntroSnapTime) {
                if (talkExitSnapshot == null) talkExitSnapshot = lastTalk != null ? lastTalk : vanilla;
                lastIntroSnapTime = t;
            }
            if (t < 0.78) {
                double u = smooth(0.0, 0.78, t);
                Vec3 rel = talkExitSnapshot.pos.subtract(rearFocus);
                double startAng = Math.atan2(rel.x, -rel.z);
                double startRad = Math.max(2.2, Math.hypot(rel.x, rel.z));
                double startY = talkExitSnapshot.pos.y - FLOOR;
                double dAng = Mth.wrapDegrees((float) Math.toDegrees(2.45 - startAng)) * (Math.PI / 180.0);
                double ang = startAng + dAng * u;
                double rad = Mth.lerp(u, startRad, 3.15);
                Vec3 eye = at(Math.sin(ang) * rad, Mth.lerp(u, startY, 1.18), -Math.cos(ang) * rad);
                Frame orbit = look(eye, at(0.0, 1.38, 0.0).lerp(rearFocus, u));
                result = t < 0.20 ? mix(talkExitSnapshot, orbit, smooth(0.0, 0.20, t)) : orbit;
            } else if (t < 1.48) {
                double u = smooth(0.78, 1.48, t);
                Vec3 eye = at(Mth.lerp(u, Math.sin(2.45) * 3.15, 1.55), Mth.lerp(u, 1.18, 1.02), Mth.lerp(u, -Math.cos(2.45) * 3.15, 2.05));
                result = look(eye, rearFocus.add(0, 0.02, 0.08));
            } else {
                double u = smooth(1.48, 1.85, t);
                Vec3 eye = at(Mth.lerp(u, 1.55, 3.45), Mth.lerp(u, 1.02, 1.18), Mth.lerp(u, 2.05, 0.35));
                result = look(eye, rearFocus.lerp(bossEyes, u));
            }
        } else if (t < 4.22) {
            result = (t < 2.12) ? mix(shot1End, shot2, smooth(1.85, 2.12, t)) : shot2;
        } else if (t < 6.72) {
            result = (t < 4.46) ? mix(shot2, shot3, smooth(4.22, 4.46, t)) : shot3;
        } else if (t < 8.95) {
            result = (t < 6.96) ? mix(shot3, shot4, smooth(6.72, 6.96, t)) : shot4;
        } else if (t < 12.95) {
            result = (t < 9.32) ? mix(shot4, shot5, smooth(8.95, 9.32, t)) : shot5;
        } else if (t < 14.70) {
            result = (t < 13.35) ? mix(shot5, shot6, smooth(12.95, 13.35, t)) : shot6;
        } else if (t < 18.10) {
            result = (t < 15.14) ? mix(shot6, shot7, smooth(14.70, 15.14, t)) : shot7;
        } else if (t < 20.76) {
            result = (t < 18.44) ? mix(shot7, shot8, smooth(18.10, 18.44, t)) : shot8;
        } else if (t < 22.45) {
            result = (t < 21.02) ? mix(shot8, shot9, smooth(20.76, 21.02, t)) : shot9;
        } else {
            // Smooth polar arc around behind the player into EXACT vanilla camera pose (zero shoulder clipping, zero exit pop!)
            boolean isFirst = mc().options.getCameraType().isFirstPerson();
            boolean front = mc().options.getCameraType().isMirrored();
            double u = smooth(22.45, INTRO_SECONDS, t);
            double eyeY = mc().player.getEyeHeight();
            Vec3 pAnchor = at(0, eyeY, -16.0);
            float endYaw = front ? 180.0f : 0.0f;
            float endPitch = front ? 4.0f : -4.0f;
            double pitchRad = Math.toRadians(endPitch);
            Vec3 endPos = isFirst ? pAnchor
                    : pAnchor.add(0.0, (front ? -1.0 : 1.0) * 4.0 * Math.sin(pitchRad), (front ? 1.0 : -1.0) * 4.0 * Math.cos(pitchRad));

            // Arc gracefully outside the player's body instead of cutting straight through their ear/shoulder!
            Vec3 pEnd = player(22.45);
            Vec3 bEnd = actor(22.45);
            Vec3 startEye = pEnd.add(2.95, 0.52, -2.35);
            Frame startFrame = look(startEye, pEnd.add(0, 0.88, 0).lerp(bEnd.add(0, 1.32, 0), 0.34));

            if (isFirst) {
                double arcR = Mth.lerp(Math.pow(u, 1.5), Math.hypot(2.95, -2.35), 0.0);
                double ang = Mth.lerp(u, Math.atan2(2.95, -2.35), Math.PI);
                Vec3 arcPos = pAnchor.add(Math.sin(ang) * arcR, Mth.lerp(u, 0.52 - eyeY, 0.0), Math.cos(ang) * arcR);
                double blendToEnd = smooth(0.42, 1.0, u);
                result = new Frame(
                        arcPos.lerp(endPos, smooth(0.62, 1.0, u)),
                        Mth.rotLerp((float) blendToEnd, startFrame.yaw, endYaw),
                        Mth.lerp((float) blendToEnd, startFrame.pitch, endPitch)
                );
            } else {
                // Smooth curving rear arc directly into exact vanilla 3rd-person camera coordinates
                double ang = Mth.lerp(u, Math.atan2(2.95, -2.35), front ? 0.0 : Math.PI);
                double rad = Mth.lerp(u, Math.hypot(2.95, -2.35), Math.abs(4.0 * Math.cos(pitchRad)));
                Vec3 arcPos = pAnchor.add(Math.sin(ang) * rad, Mth.lerp(u, startEye.y - pAnchor.y, endPos.y - pAnchor.y), Math.cos(ang) * rad);
                Frame endFrame = new Frame(endPos, endYaw, endPitch);
                result = new Frame(arcPos, Mth.rotLerp((float) u, startFrame.yaw, endFrame.yaw), Mth.lerp((float) u, startFrame.pitch, endFrame.pitch));
            }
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

    /** Anticipation pull-back (-0.38*amp before impact) -> explosive punch-in (+amp on impact) -> damped settle! */
    private static double tensionPulse(double t, double hit, double amp) {
        double dt = t - hit;
        if (dt < -0.16 || dt > 0.34) return 0.0;
        if (dt < 0.0) {
            double u = (dt + 0.16) / 0.16;
            return -amp * 0.38 * Math.sin(u * Math.PI);
        }
        double u = dt / 0.34;
        return amp * Math.sin(Math.min(1.0, u * 4.2) * Math.PI * 0.5) * Math.pow(1.0 - u, 1.9);
    }

    /** Reuses JiCangGui's exact `GeoAfterimageManager.addPlayerDodge` + wind ribbon during player dodges & skids! */
    private static void spawnPlayerDodgeAfterimages(double t, Vec3 pPos) {
        boolean active = (t >= 8.30 && t <= 8.95)     // Twin-palm shockwave knockback
                || (t >= 11.02 && t <= 11.60)         // Gun burst #1 right slide dodge
                || (t >= 12.14 && t <= 12.76)         // Gun burst #2 left counter-slide
                || (t >= 14.60 && t <= 17.40)         // Multi-directional 5-beat barrage evasion
                || (t >= 18.14 && t <= 18.62)         // Rapid 3-shot right-left-duck dodge!
                || (t >= 19.80 && t <= 20.18)         // Red execution shot knockback
                || (t >= 21.02 && t <= 22.30);        // Flying kick knockback + mirror-floor skid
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
        double minDist = (t >= 21.02) ? 0.85 : 0.72;
        if (lastDodgeGhostPos == null || lastDodgeGhostPos.distanceToSqr(pos) >= minDist * minDist || t - lastDodgeGhostTime >= 0.085) {
            lastDodgeGhostPos = pos;
            lastDodgeGhostTime = t;
            float p = (float) ((t * 1.7) % 1.0);
            int ghostCol = (t >= 21.02) ? 0x9EE8FF : ((t >= 15.18 && t <= 17.28) ? 0xB8F2FF : 0xC8F0FF);
            GeoAfterimageManager.addPlayerDodge(
                    pos, driftBack, py, 0.14F, 0.0F, p,
                    ghostCol, 0.30F, 0.44F);
        }
        GeoAfterimageManager.addDodgeRibbonSample(pos.add(0.18D, 1.36D, -0.05D), pos.add(-0.18D, 0.60D, -0.05D));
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

        // Trigger unmistakable brief crimson skin hit-flash on major player impacts (NO real HP loss!)
        boolean hitFlash = (time >= 5.72 && time <= 5.96)
                || (time >= 7.92 && time <= 8.20)
                || (time >= 8.30 && time <= 8.58)
                || (time >= 18.82 && time <= 19.26)
                || (time >= 19.80 && time <= 20.18)
                || (time >= 21.02 && time <= 21.38);
        pl.hurtTime = hitFlash ? 10 : 0;

        Vec3 rootOff = MiragePlayerChoreography.rootOffsetWorld(time, py);
        Vec3 delta = p.add(rootOff).subtract(pl.getPosition(e.getPartialTick()));
        e.getPoseStack().translate(delta.x, delta.y, delta.z);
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
    public static void leaveFov(ViewportEvent.ComputeFov e) {
        if (state == null || !in(mc().level) || stage() != LEAVE) return;
        double u = smooth(0.0, 0.95, time);
        e.setFOV(e.getFOV() * (1.0 + 0.16 * Math.sin(u * Math.PI * 0.72)));
    }

    /** Expressive player martial posture driven directly by Blockbench-authored `mirage_player_duel.animation.json`. */
    public static void pose(LivingEntity e, ModelPart head, ModelPart body, ModelPart right, ModelPart left, ModelPart leg, ModelPart other) {
        if (!shooting() || e != mc().player) return;
        MiragePlayerChoreography.applyPose(time, head, body, right, left, leg, other);
    }
}
