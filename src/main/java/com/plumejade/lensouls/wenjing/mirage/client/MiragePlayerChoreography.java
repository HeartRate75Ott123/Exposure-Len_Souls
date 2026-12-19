package com.plumejade.lensouls.wenjing.mirage.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.mirage.Mirage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Direct runtime player for Blockbench-authored `mirage_player_duel.animation.json`.
 * Lets the player keep their real skin/armor/Slim-or-Wide model while performing exact
 * Hong Kong martial-arts counter-choreography synced millisecond-for-millisecond with WenJing!
 */
final class MiragePlayerChoreography {
    private static final ResourceLocation ANIM_RES = Mirage.id("animations/entity/mirage_player_duel.animation.json");
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    private record Key(double time, float x, float y, float z, int easing) {}
    private record BoneTrack(Key[] pos, Key[] rot) {}
    private record Clip(double length, boolean loop, Map<String, BoneTrack> bones) {}
    private record Cue(String name, double start, double speed, double blendSec) {}

    // Exact 1:1 causality-synced timeline with natural 0.12-0.16s blends (snappy yet silky — zero hard clicks!)
    private static final Cue[] TIMELINE = {
        new Cue("player_opening_skid",        0.00, 1.00, 0.16), // Caught by 0.26s opening kick -> 14m flight & braking skid -> rise into guard!
        new Cue("player_react_combo_a",       2.18, 1.00, 0.13), // Synced to WenJing Combo A (punch 2.45 -> parry 2.88 -> elbow 3.18)
        new Cue("player_shift_guard",         3.90, 1.00, 0.15), // Grounded side-bladed martial stance during standoff
        new Cue("player_react_parry_counter", 4.50, 1.00, 0.20), // Smooth 0.20s blend into 4.70 cross-block -> compact slip under 5.10 backfist
        new Cue("player_react_roundhouse",    5.48, 1.00, 0.13), // Asymmetric high/low guard absorbing 5.92 roundhouse + clean step-in
        new Cue("player_react_sweep",         7.06, 1.00, 0.10), // Stay grounded until WenJing drops -> crisp jump over 7.34-7.52 sweep!
        new Cue("player_react_knee_palm",     7.82, 1.00, 0.12), // Absorb 8.12 knee -> blasted back by 8.50 twin-palm shockwave
        new Cue("player_advance_step",        9.18, 1.00, 0.20), // Natural 2-step combat walk-up closing distance smoothly into gun-duel!
        new Cue("player_dodge_gun",          10.70, 1.00, 0.26), // Silky 0.26s blend from walk settle -> athletic side-sprints dodging gun bursts
        new Cue("player_ready_stance",       13.20, 0.65, 0.24), // Crisp breath during "吾名文镜"
        new Cue("player_weave_barrage",      14.20, 1.00, 0.16), // Smooth diagonal weave through Mode 1/2 barrage orbs
        new Cue("player_react_grapple",      18.10, 1.00, 0.13), // Grapple tug -> whip turn -> blasted & knocked down by 19.80 red beam -> pushing up!
        new Cue("player_kicked_skid",        20.91, 1.00, 0.12), // Mid-rise blindsided by 21.15 flying kick -> airborne twist -> braking skid!
    };

    private static Map<String, Clip> clips;
    private static boolean loadAttempted;

    private static Map<String, Clip> ensureLoaded() {
        if (loadAttempted) return clips;
        loadAttempted = true;
        Map<String, Clip> map = new HashMap<>();
        try {
            var opt = Minecraft.getInstance().getResourceManager().getResource(ANIM_RES);
            if (opt.isEmpty()) {
                LenSouls.LOGGER.warn("Missing mirage player duel animations: {}", ANIM_RES);
                clips = map;
                return map;
            }
            try (var reader = new InputStreamReader(opt.get().open(), StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                JsonObject anims = root.getAsJsonObject("animations");
                for (var entry : anims.entrySet()) {
                    JsonObject obj = entry.getValue().getAsJsonObject();
                    double len = obj.has("animation_length") ? obj.get("animation_length").getAsDouble() : 1.0;
                    boolean loop = obj.has("loop") && obj.get("loop").isJsonPrimitive()
                            && obj.get("loop").getAsJsonPrimitive().isBoolean() && obj.get("loop").getAsBoolean();
                    Map<String, BoneTrack> bones = new HashMap<>();
                    JsonObject bonesObj = obj.getAsJsonObject("bones");
                    if (bonesObj != null) {
                        for (var be : bonesObj.entrySet()) {
                            JsonObject bo = be.getValue().getAsJsonObject();
                            bones.put(be.getKey(), new BoneTrack(
                                    parseKeys(bo.getAsJsonObject("position")),
                                    parseKeys(bo.getAsJsonObject("rotation"))));
                        }
                    }
                    map.put(entry.getKey(), new Clip(len, loop, bones));
                }
            }
        } catch (Exception ex) {
            LenSouls.LOGGER.warn("Failed to load mirage player duel animations", ex);
        }
        clips = map;
        return map;
    }

    private static Key[] parseKeys(JsonObject ch) {
        if (ch == null || ch.isEmpty()) return null;
        List<Key> list = new ArrayList<>(ch.size());
        for (var e : ch.entrySet()) {
            double t = Double.parseDouble(e.getKey());
            JsonElement val = e.getValue();
            int ease = 2; // easeInOutSine default
            var arr = val.isJsonObject() ? val.getAsJsonObject().getAsJsonArray("vector") : val.getAsJsonArray();
            if (val.isJsonObject() && val.getAsJsonObject().has("easing")) {
                ease = switch (val.getAsJsonObject().get("easing").getAsString()) {
                    case "linear" -> 0;
                    case "easeInQuad", "easeInCubic" -> 1;
                    case "easeOutQuad", "easeOutCubic" -> 3;
                    case "easeOutExpo" -> 4;
                    case "easeOutBack" -> 5;
                    case "easeInExpo" -> 6;
                    default -> 2;
                };
            }
            list.add(new Key(t, arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat(), ease));
        }
        list.sort(Comparator.comparingDouble(Key::time));
        return list.toArray(new Key[0]);
    }

    private static float ease(int mode, float u) {
        return switch (mode) {
            case 0 -> u;
            case 1 -> u * u; // Soft quadratic wind-up
            case 3 -> 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u); // Clean cubic settle
            case 4 -> { // Smooth-start snappy ease-out (C1 continuous at start, brisk middle, soft landing — ZERO 2-frame snap!)
                float s = u * u * (3.0f - 2.0f * u);
                float c = 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u);
                yield Mth.lerp(0.45f, s, c);
            }
            case 5 -> 1.0f - (1.0f - u) * (1.0f - u); // Soft quadratic settle (no plastic spring overshoot!)
            case 6 -> u * u * (3.0f - 2.0f * u) * u; // Gentle wind-up acceleration
            default -> u * u * (3.0f - 2.0f * u);
        };
    }

    private static float[] sampleKeys(Key[] keys, double localTime, float[] out) {
        out[0] = out[1] = out[2] = 0.0f;
        if (keys == null || keys.length == 0) return out;
        if (localTime <= keys[0].time || keys.length == 1) {
            out[0] = keys[0].x; out[1] = keys[0].y; out[2] = keys[0].z;
            return out;
        }
        Key last = keys[keys.length - 1];
        if (localTime >= last.time) {
            out[0] = last.x; out[1] = last.y; out[2] = last.z;
            return out;
        }
        for (int i = 0; i < keys.length - 1; i++) {
            Key a = keys[i], b = keys[i + 1];
            if (localTime >= a.time && localTime <= b.time) {
                float u = (float) Mth.clamp((localTime - a.time) / Math.max(1e-5, b.time - a.time), 0.0, 1.0);
                float e = ease(b.easing, u);
                out[0] = Mth.lerp(e, a.x, b.x);
                out[1] = Mth.lerp(e, a.y, b.y);
                out[2] = Mth.lerp(e, a.z, b.z);
                return out;
            }
        }
        return out;
    }

    private static void sampleBone(Clip clip, double t, String bone, boolean rot, float[] out) {
        if (clip == null) { out[0] = out[1] = out[2] = 0; return; }
        double lt = clip.loop ? (t % Math.max(0.05, clip.length)) : Math.min(t, clip.length);
        BoneTrack tr = clip.bones.get(bone);
        if (tr == null) { out[0] = out[1] = out[2] = 0; return; }
        sampleKeys(rot ? tr.rot : tr.pos, Math.max(0.0, lt), out);
    }

    private static int activeIndex(double t) {
        int idx = 0;
        for (int i = 0; i < TIMELINE.length; i++) {
            if (t >= TIMELINE[i].start) idx = i;
        }
        return idx;
    }

    private static void sampleBlended(double t, String bone, boolean rot, float[] out) {
        Map<String, Clip> map = ensureLoaded();
        if (map == null || map.isEmpty()) { out[0] = out[1] = out[2] = 0; return; }
        int idx = activeIndex(t);
        Cue cur = TIMELINE[idx];
        Clip cClip = map.get(cur.name);
        double curLocal = (t - cur.start) * cur.speed;
        sampleBone(cClip, curLocal, bone, rot, out);

        double blendSec = Math.max(0.05, cur.blendSec);
        if (idx > 0 && (t - cur.start) < blendSec) {
            Cue prev = TIMELINE[idx - 1];
            Clip pClip = map.get(prev.name);
            double prevLocal = (t - prev.start) * prev.speed;
            float[] pOut = new float[3];
            sampleBone(pClip, prevLocal, bone, rot, pOut);
            float w = (float) Mth.clamp((t - cur.start) / blendSec, 0.0, 1.0);
            float e = w * w * (3.0f - 2.0f * w);
            out[0] = Mth.lerp(e, pOut[0], out[0]);
            out[1] = Mth.lerp(e, pOut[1], out[1]);
            out[2] = Mth.lerp(e, pOut[2], out[2]);
        }
    }

    /** Returns local-space `root` animation translation in world blocks (rotated by player's cutscene yaw). */
    static Vec3 rootOffsetWorld(double t, float yawDeg) {
        float[] px = new float[3];
        sampleBlended(t, "root", false, px);
        // Convert Blockbench pixels (16px = 1 block) to world vector; model faces -Z in local rig space.
        // Allow natural weight-absorption step-downs up to -0.92px (leg stride shortening keeps boots cleanly above floor!).
        double side = -px[0] / 16.0;
        double up = Math.max(-0.92, px[1]) / 16.0;
        double back = px[2] / 16.0;
        double rad = Math.toRadians(yawDeg);
        // Forward along facing yaw is (-sin, 0, cos), right is (-cos, 0, -sin)
        double wx = (-Math.cos(rad)) * side + (Math.sin(rad)) * back;
        double wz = (-Math.sin(rad)) * side + (-Math.cos(rad)) * back;
        return new Vec3(wx, up, wz);
    }

    /** Subtle visual pose hit-stop (2-3 frames held at exact peak impact — zero audio/music desync!). */
    private static double applyHitStop(double t) {
        double[][] stops = {
            { 5.92, 0.045 }, // roundhouse high-block
            { 8.12, 0.040 }, // flying knee
            { 8.50, 0.055 }, // twin-palm shockwave
            {18.82, 0.045 }, // grapple chest pierce
            {19.80, 0.060 }, // red execution beam blast
            {21.15, 0.065 }, // flying kick finisher
        };
        for (double[] s : stops) {
            if (t >= s[0] && t < s[0] + s[1]) return s[0];
        }
        return t;
    }

    /** Applies blended Blockbench player pose directly onto vanilla HumanoidModel parts! */
    static boolean applyPose(double rawT, float headCounterYawDeg, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        double t = applyHitStop(rawT);
        Map<String, Clip> map = ensureLoaded();
        if (map == null || map.isEmpty()) return false;
        float[] w = new float[3], v = new float[3];

        sampleBlended(t, "Waist", true, w);
        sampleBlended(t, "Body", true, v);
        // Subtle athletic breathing + smooth single-wave impact recoil (zero high-frequency jitter!)
        float breathPitch = (float) Math.sin(t * 2.6) * 0.036f;
        float breathRoll = (float) Math.sin(t * 1.35) * 0.024f;
        float recoilPitch = hitImpulse(t, 2.45, 0.28) * -0.12f   // inch-punch forearm-block absorb
                          + hitImpulse(t, 5.92, 0.36) * -0.22f   // roundhouse high-block heavy absorb
                          + hitImpulse(t, 8.12, 0.36) *  0.28f   // flying knee midsection recoil
                          + hitImpulse(t, 8.50, 0.44) * -0.26f   // twin-palm shockwave pushback
                          + hitImpulse(t, 18.82, 0.38) * 0.34f   // grapple hook chest-yank
                          + hitImpulse(t, 19.80, 0.42) * -0.28f  // red execution beam blast
                          + hitImpulse(t, 21.15, 0.48) * -0.34f; // flying kick spine snap-back
        float recoilTwist = hitImpulse(t, 2.45, 0.28) *  0.10f
                          + hitImpulse(t, 5.92, 0.36) *  0.18f
                          + hitImpulse(t, 18.82, 0.38) * -0.18f
                          + hitImpulse(t, 19.80, 0.42) * 0.20f;

        body.xRot = (w[0] + v[0]) * DEG_TO_RAD + breathPitch + recoilPitch;
        body.yRot = (w[1] + v[1]) * DEG_TO_RAD + recoilTwist;
        body.zRot = (w[2] + v[2]) * DEG_TO_RAD + breathRoll;

        // Anchor torso rotation at the anatomical WAIST / HIPS (0, 12, 0) instead of vanilla neck (0, 0, 0)!
        // Fixes detached protruding butt, stepped torso, and floating shoulders on every leaning/twisting pose!
        org.joml.Quaternionf bodyQ = new org.joml.Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot);
        org.joml.Vector3f neck = new org.joml.Vector3f(0.0f, -12.0f, 0.0f).rotate(bodyQ);
        body.x = neck.x;
        body.y = 12.0f + neck.y;
        body.z = neck.z;

        // Keep head cleanly seated on the rotated neck socket with exact Blockbench parent-child Waist * Head inheritance!
        head.x = body.x;
        head.y = body.y;
        head.z = body.z;
        sampleBlended(t, "Head", true, v);
        org.joml.Quaternionf headQ = new org.joml.Quaternionf(bodyQ)
                .mul(new org.joml.Quaternionf().rotationZYX(v[2] * DEG_TO_RAD, v[1] * DEG_TO_RAD, v[0] * DEG_TO_RAD));
        org.joml.Vector3f headEuler = headQ.getEulerAnglesZYX(new org.joml.Vector3f());
        head.xRot = headEuler.x - recoilPitch * 0.42f;
        head.yRot = headEuler.y + Mth.clamp(headCounterYawDeg, -55.0f, 55.0f) * DEG_TO_RAD;
        head.zRot = headEuler.z;

        // Keep shoulders firmly locked onto the tilted & twisting upper torso
        org.joml.Vector3f rSh = new org.joml.Vector3f(-5.0f, -10.0f, 0.0f).rotate(bodyQ);
        rightArm.x = rSh.x;
        rightArm.y = 12.0f + rSh.y;
        rightArm.z = rSh.z;
        org.joml.Vector3f lSh = new org.joml.Vector3f(5.0f, -10.0f, 0.0f).rotate(bodyQ);
        leftArm.x = lSh.x;
        leftArm.y = 12.0f + lSh.y;
        leftArm.z = lSh.z;

        // Legs stay firmly attached flush beneath the rotated pelvis at y = 12 + apply per-leg knee-lift position!
        float sinY = Mth.sin(body.yRot);
        float cosY = Mth.cos(body.yRot);
        float[] lp = new float[3];
        sampleBlended(t, "Right Leg", false, lp);
        rightLeg.x = -1.9f * cosY - lp[0];
        rightLeg.y = 12.0f - lp[1];
        rightLeg.z =  1.9f * sinY + lp[2];
        sampleBlended(t, "Left Leg", false, lp);
        leftLeg.x  =  1.9f * cosY - lp[0];
        leftLeg.y  = 12.0f - lp[1];
        leftLeg.z  = -1.9f * sinY + lp[2];

        // Subtle organic out-of-phase guard breathing on both arms during standoff / ready moments (zero welded-on stiffness!)
        float armBreathR = (float) Math.sin(t * 3.1 + 0.35) * 0.068f;
        float armBreathL = (float) Math.sin(t * 3.1 + 1.45) * 0.062f;
        float armSwayZ   = (float) Math.cos(t * 1.55) * 0.032f;

        // Exact Blockbench parent-child Waist * Arm inheritance so Blockbench Desktop and in-game poses match 1:1!
        sampleBlended(t, "Right Arm", true, v);
        org.joml.Quaternionf rArmQ = new org.joml.Quaternionf(bodyQ)
                .mul(new org.joml.Quaternionf().rotationZYX(v[2] * DEG_TO_RAD, v[1] * DEG_TO_RAD, v[0] * DEG_TO_RAD));
        org.joml.Vector3f rArmE = rArmQ.getEulerAnglesZYX(new org.joml.Vector3f());
        rightArm.xRot = rArmE.x + armBreathR - hitImpulse(t, 18.82, 0.38) * 0.32f - hitImpulse(t, 19.80, 0.42) * 0.28f - hitImpulse(t, 21.15, 0.48) * 0.34f;
        rightArm.yRot = rArmE.y + armSwayZ * 0.8f;
        rightArm.zRot = rArmE.z + armSwayZ + hitImpulse(t, 5.92, 0.34) * 0.12f + hitImpulse(t, 18.82, 0.38) * 0.20f + hitImpulse(t, 19.80, 0.42) * 0.20f + breathRoll * 0.6f;

        sampleBlended(t, "Left Arm", true, v);
        org.joml.Quaternionf lArmQ = new org.joml.Quaternionf(bodyQ)
                .mul(new org.joml.Quaternionf().rotationZYX(v[2] * DEG_TO_RAD, v[1] * DEG_TO_RAD, v[0] * DEG_TO_RAD));
        org.joml.Vector3f lArmE = lArmQ.getEulerAnglesZYX(new org.joml.Vector3f());
        leftArm.xRot = lArmE.x + armBreathL - hitImpulse(t, 18.82, 0.38) * 0.36f - hitImpulse(t, 19.80, 0.42) * 0.26f - hitImpulse(t, 21.15, 0.48) * 0.36f;
        leftArm.yRot = lArmE.y - armSwayZ * 0.8f;
        leftArm.zRot = lArmE.z - armSwayZ - hitImpulse(t, 5.92, 0.34) * 0.12f - hitImpulse(t, 18.82, 0.38) * 0.20f - hitImpulse(t, 19.80, 0.42) * 0.18f - breathRoll * 0.6f;

        // Smooth continuous softening of twin parallel straight-forward "zombie guard" angles (ZERO hard-snap popping!)
        float symDiff = Math.abs(rightArm.xRot - leftArm.xRot);
        float symW = Mth.clamp((0.28f - symDiff) / 0.16f, 0.0f, 1.0f);
        float highW = Mth.clamp((-0.98f - Math.max(rightArm.xRot, leftArm.xRot)) / 0.22f, 0.0f, 1.0f);
        float zombieFade = symW * symW * (3.0f - 2.0f * symW) * highW * highW * (3.0f - 2.0f * highW);
        if (zombieFade > 1e-4f) {
            rightArm.xRot += 0.24f * zombieFade;
            rightArm.yRot -= 0.18f * zombieFade;
            leftArm.yRot += 0.20f * zombieFade;
        }

        sampleBlended(t, "Right Leg", true, v);
        rightLeg.xRot = v[0] * DEG_TO_RAD + hitImpulse(t, 18.82, 0.36) * 0.20f;
        rightLeg.yRot = v[1] * DEG_TO_RAD + body.yRot * 0.22f;
        rightLeg.zRot = v[2] * DEG_TO_RAD;

        sampleBlended(t, "Left Leg", true, v);
        leftLeg.xRot = v[0] * DEG_TO_RAD - hitImpulse(t, 18.82, 0.36) * 0.18f;
        leftLeg.yRot = v[1] * DEG_TO_RAD + body.yRot * 0.22f;
        leftLeg.zRot = v[2] * DEG_TO_RAD;
        return true;
    }

    /** Smooth bell-ramp, damped settle impulse curve for organic impact recoil (zero hard snap!). */
    private static float hitImpulse(double t, double start, double dur) {
        if (t < start || t > start + dur) return 0.0f;
        double u = (t - start) / dur;
        double rise = Math.min(1.0, u / 0.24);
        double smoothRise = rise * rise * (3.0 - 2.0 * rise);
        return (float) (smoothRise * Math.pow(1.0 - u, 1.7));
    }
}
