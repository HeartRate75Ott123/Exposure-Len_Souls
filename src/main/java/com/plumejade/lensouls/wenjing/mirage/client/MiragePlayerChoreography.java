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
    private static final double BLEND_SEC = 0.24;

    private record Key(double time, float x, float y, float z, int easing) {}
    private record BoneTrack(Key[] pos, Key[] rot) {}
    private record Clip(double length, boolean loop, Map<String, BoneTrack> bones) {}
    private record Cue(String name, double start, double speed) {}

    // Exact 1:1 mirrored timeline pairing every player move against WenJing's 23.85s cutscene!
    private static final Cue[] TIMELINE = {
        new Cue("player_ready_stance",       0.00, 1.00), // Wary low-center boxing guard
        new Cue("player_react_combo_a",      1.98, 1.00), // Block palm -> jab (parried) -> Matrix lean-back dodge under back-elbow!
        new Cue("player_shift_guard",        3.72, 1.00), // Flank pivot tracking blink
        new Cue("player_react_parry_counter",4.34, 1.08), // Drive thrust jab -> caught -> duck under backfist whip!
        new Cue("player_react_roundhouse",   5.26, 1.00), // Double-forearm high block absorbing booming roundhouse!
        new Cue("player_react_sweep",        6.72, 1.00), // Tuck-jump right over WenJing's low iron sweep!
        new Cue("player_react_knee_palm",    7.52, 1.00), // Stuff knee -> blasted backward by twin-palm shockwave!
        new Cue("player_dodge_gun",         10.70, 1.00), // Explosive side-slides dodging both 3-round gun bursts!
        new Cue("player_ready_stance",      13.15, 0.65), // Crisp breath during "吾名文镜"
        new Cue("player_weave_barrage",     14.20, 1.00), // Agile weave through Mode 1/2 barrage orbs!
        new Cue("player_react_grapple",     18.10, 1.00), // Chest yank stagger -> whip turn tracking vault flip!
        new Cue("player_kicked_skid",       20.78, 1.00), // Airborne kick impact -> low-center mirror-floor braking skid!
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
            case 1 -> u * u;
            case 3 -> 1.0f - (1.0f - u) * (1.0f - u) * (1.0f - u);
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

        if (idx > 0 && (t - cur.start) < BLEND_SEC) {
            Cue prev = TIMELINE[idx - 1];
            Clip pClip = map.get(prev.name);
            double prevLocal = (t - prev.start) * prev.speed;
            float[] pOut = new float[3];
            sampleBone(pClip, prevLocal, bone, rot, pOut);
            float w = (float) Mth.clamp((t - cur.start) / BLEND_SEC, 0.0, 1.0);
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
        // Convert Blockbench pixels (16px = 1 block) to world vector; model faces -Z in local rig space
        double side = -px[0] / 16.0;
        double up = px[1] / 16.0;
        double back = px[2] / 16.0;
        double rad = Math.toRadians(yawDeg);
        // Forward along facing yaw is (-sin, 0, cos), right is (-cos, 0, -sin)
        double wx = (-Math.cos(rad)) * side + (Math.sin(rad)) * back;
        double wz = (-Math.sin(rad)) * side + (-Math.cos(rad)) * back;
        return new Vec3(wx, up, wz);
    }

    /** Applies blended Blockbench player pose directly onto vanilla HumanoidModel parts! */
    static boolean applyPose(double t, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {
        Map<String, Clip> map = ensureLoaded();
        if (map == null || map.isEmpty()) return false;
        float[] w = new float[3], v = new float[3];

        sampleBlended(t, "Waist", true, w);
        sampleBlended(t, "Body", true, v);
        // Subtle athletic breathing + reactive spring recoil whip on every major hit (eliminates stiff mannequin feel!)
        float breathPitch = (float) Math.sin(t * 2.9) * 0.045f;
        float breathRoll = (float) Math.sin(t * 1.45) * 0.032f;
        float recoilPitch = hitImpulse(t, 5.72, 0.30) * -0.26f   // roundhouse high-block jolt back
                          + hitImpulse(t, 7.92, 0.32) *  0.42f   // knee to gut crunch forward
                          + hitImpulse(t, 8.30, 0.42) * -0.36f   // twin-palm shockwave throw back
                          + hitImpulse(t, 18.82, 0.36) * 0.48f   // grapple hook chest-yank snap!
                          + hitImpulse(t, 19.80, 0.36) * -0.40f  // red execution beam knock-back jolt!
                          + hitImpulse(t, 21.02, 0.48) * -0.44f; // flying kick spine snap-back
        float recoilTwist = hitImpulse(t, 5.72, 0.30) * 0.22f
                          + hitImpulse(t, 18.82, 0.36) * -0.24f
                          + hitImpulse(t, 19.80, 0.36) * 0.28f;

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

        // Keep head cleanly seated on the rotated neck socket
        head.x = body.x;
        head.y = body.y;
        head.z = body.z;
        sampleBlended(t, "Head", true, v);
        head.xRot = (w[0] * 0.45f + v[0]) * DEG_TO_RAD;
        head.yRot = (w[1] * 0.45f + v[1]) * DEG_TO_RAD;
        head.zRot = (w[2] * 0.35f + v[2]) * DEG_TO_RAD;

        // Keep shoulders firmly locked onto the tilted & twisting upper torso
        org.joml.Vector3f rSh = new org.joml.Vector3f(-5.0f, -10.0f, 0.0f).rotate(bodyQ);
        rightArm.x = rSh.x;
        rightArm.y = 12.0f + rSh.y;
        rightArm.z = rSh.z;
        org.joml.Vector3f lSh = new org.joml.Vector3f(5.0f, -10.0f, 0.0f).rotate(bodyQ);
        leftArm.x = lSh.x;
        leftArm.y = 12.0f + lSh.y;
        leftArm.z = lSh.z;

        // Legs stay firmly attached flush beneath the rotated pelvis at y = 12
        float sinY = Mth.sin(body.yRot);
        float cosY = Mth.cos(body.yRot);
        rightLeg.x = -1.9f * cosY;
        rightLeg.y = 12.0f;
        rightLeg.z =  1.9f * sinY;
        leftLeg.x  =  1.9f * cosY;
        leftLeg.y  = 12.0f;
        leftLeg.z  = -1.9f * sinY;

        sampleBlended(t, "Right Arm", true, v);
        rightArm.xRot = v[0] * DEG_TO_RAD - hitImpulse(t, 18.82, 0.36) * 0.55f - hitImpulse(t, 19.80, 0.36) * 0.38f - hitImpulse(t, 21.02, 0.48) * 0.42f;
        rightArm.yRot = v[1] * DEG_TO_RAD + body.yRot * 0.45f;
        rightArm.zRot = v[2] * DEG_TO_RAD + hitImpulse(t, 18.82, 0.36) * 0.35f + hitImpulse(t, 19.80, 0.36) * 0.30f + breathRoll * 0.8f;

        sampleBlended(t, "Left Arm", true, v);
        leftArm.xRot = v[0] * DEG_TO_RAD - hitImpulse(t, 18.82, 0.36) * 0.62f - hitImpulse(t, 19.80, 0.36) * 0.34f - hitImpulse(t, 21.02, 0.48) * 0.48f;
        leftArm.yRot = v[1] * DEG_TO_RAD + body.yRot * 0.45f;
        leftArm.zRot = v[2] * DEG_TO_RAD - hitImpulse(t, 18.82, 0.36) * 0.35f - hitImpulse(t, 19.80, 0.36) * 0.24f - breathRoll * 0.8f;

        // Soften twin parallel straight-forward "zombie guard" angles into natural asymmetric boxing silhouette
        if (Math.abs(rightArm.xRot - leftArm.xRot) < 0.24f && rightArm.xRot < -1.05f && leftArm.xRot < -1.05f) {
            rightArm.xRot += 0.30f;
            rightArm.yRot -= 0.24f;
            leftArm.yRot += 0.26f;
        }

        // Dynamic counter-head follow-through so player always looks alert and reacting to impact
        head.xRot -= recoilPitch * 0.42f;
        head.yRot += body.yRot * 0.25f;

        sampleBlended(t, "Right Leg", true, v);
        rightLeg.xRot = v[0] * DEG_TO_RAD + hitImpulse(t, 18.82, 0.36) * 0.22f;
        rightLeg.yRot = v[1] * DEG_TO_RAD + body.yRot * 0.30f;
        rightLeg.zRot = v[2] * DEG_TO_RAD;

        sampleBlended(t, "Left Leg", true, v);
        leftLeg.xRot = v[0] * DEG_TO_RAD - hitImpulse(t, 18.82, 0.36) * 0.20f;
        leftLeg.yRot = v[1] * DEG_TO_RAD + body.yRot * 0.30f;
        leftLeg.zRot = v[2] * DEG_TO_RAD;
        return true;
    }

    /** Fast snap-in, damped whip-out spring impulse curve for authentic hit-reaction recoil. */
    private static float hitImpulse(double t, double start, double dur) {
        if (t < start || t > start + dur) return 0.0f;
        double u = (t - start) / dur;
        return (float) (Math.sin(Math.min(1.0, u * 4.5) * Math.PI * 0.5) * Math.pow(1.0 - u, 1.8));
    }
}
