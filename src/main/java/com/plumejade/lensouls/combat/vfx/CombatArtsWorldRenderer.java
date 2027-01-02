package com.plumejade.lensouls.combat.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.client.fx.ElementGpuParticles;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiShaders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.util.FastColor;
import static com.plumejade.lensouls.combat.vfx.CombatMotion.ease;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

import com.plumejade.lensouls.combat.xuyushi.GuardTimerPacket;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import java.util.HashMap;
import java.util.Map;
import static com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket.*;
import static com.plumejade.lensouls.combat.vfx.CombatFlow.*;

@OnlyIn(Dist.CLIENT)
public final class CombatArtsWorldRenderer {
    private static final int RED = 0xFF2449, ICE = 0x53CCFF, GOLD = 0xFFB842, STEEL = 0xA6D4EF, WIND = 0x40F3EA;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final List<Burst> bursts = new ArrayList<>();
    private static final Map<Integer, Aura> auras = new HashMap<>();
    private static final Map<Integer, Trail> trails = new HashMap<>();

    private CombatArtsWorldRenderer() {}

    private record Burst(CombatArtsFxPacket event, Vec3 origin, Vec3 dir, double born, float duration) {}

    private static final class Aura {
        final GuardTimerPacket[] timers = new GuardTimerPacket[4];
        CombatArtsFxPacket stance;
        double released = Double.POSITIVE_INFINITY;
        float charge, gold;
        double lastSwitch = -100;
        double parry = -100;
        double opened = -100;
        double activated = -100;

        float remaining(int kind, double tick) {
            GuardTimerPacket timer = timers[kind];
            if (timer == null || timer.duration() <= 0) return 0;
            return Mth.clamp((float)((timer.endTick() - tick) / timer.duration()), 0, 1);
        }

        float envelope(int kind, double tick) {
            GuardTimerPacket timer = timers[kind];
            if (timer == null || timer.duration() <= 0) return 0;
            double left = timer.endTick() - tick;
            return ease((float)Math.min(left / 3, (timer.duration() - left) / 1.5));
        }

        boolean expired(double tick) {
            if (tick - released >= 4.5) stance = null;
            if (stance != null || tick - Math.max(lastSwitch, Math.max(parry, activated)) < 12) return false;
            for (GuardTimerPacket timer : timers) if (timer != null && timer.endTick() + 8 > tick) return false;
            return true;
        }
    }

    public static void clear() {
        bursts.clear();
        auras.clear();
        trails.clear();
    }

    public static boolean wantsRender() {
        return !bursts.isEmpty() || !auras.isEmpty() || !trails.isEmpty();
    }

    public static void timer(GuardTimerPacket timer) {
        Aura aura = auras.computeIfAbsent(timer.actorId(), key -> new Aura());
        aura.timers[timer.kind()] = timer;
    }

    public static float remaining(int actor, int kind, double tick) {
        Aura aura = auras.get(actor);
        return aura == null ? 0 : aura.remaining(kind, tick);
    }

    public static float pulse(int actor, int kind, double tick) {
        Aura aura = auras.get(actor);
        if (aura == null) return 0;
        double start = switch (kind) {
            case KIND_SWITCH -> aura.lastSwitch;
            case KIND_XYS_BLUE_PARRY_SUCCESS -> aura.parry;
            default -> aura.activated;
        };
        float age = (float)(tick - start);
        return ease(age / 0.75f) * ease(1 - age / 7);
    }

    public static void accept(CombatArtsFxPacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double now = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        boolean self = mc.player != null && p.actorId() == mc.player.getId();
        Vec3 pos = new Vec3(p.x(), p.y(), p.z());
        Vec3 dir = new Vec3(p.dx(), p.dy(), p.dz()).normalize();
        if (dir.lengthSqr() < 0.01) dir = new Vec3(0,0,1);
        Aura aura = auras.computeIfAbsent(p.actorId(), key -> new Aura());
        float duration;
        switch (p.kind()) {
            case KIND_RONIN_STANCE_ENTER, KIND_RONIN_RESUME -> {
                aura.stance = p;
                aura.released = Double.POSITIVE_INFINITY;
                return;
            }
            case KIND_RONIN_EXIT -> {
                aura.released = now;
                return;
            }
            case KIND_SWITCH -> {
                aura.lastSwitch = now;
                duration = 0.23f;
            }
            case KIND_XYS_BLUE_PARRY_STANCE -> {
                aura.opened = now;
                return;
            }
            case KIND_XYS_BLUE_PARRY_SUCCESS -> {
                aura.parry = now;
                aura.activated = now;
                duration = 0.44f;
            }
            case KIND_XYS_RED_BUFF_ACTIVATE, KIND_XYS_BLUE_RANGED_GUARD -> {
                aura.activated = now;
                return;
            }
            case KIND_XYS_RED_MELEE_WAVE -> duration = 0.56f;
            case KIND_XYS_RED_GUN_LAUNCH -> duration = 0.68f;
            case KIND_XYS_RED_GUN_EXPLODE -> {
                bursts.removeIf(b -> b.event.kind() == KIND_XYS_RED_GUN_LAUNCH && b.event.actorId() == p.actorId());
                duration = 0.46f;
            }
            case KIND_XYS_RED_BOW_BEAM -> duration = 0.31f;
            case KIND_RONIN_POWER_SLASH, KIND_RONIN_SWIFT_SLASH -> {
                boolean swift = p.kind() == KIND_RONIN_SWIFT_SLASH;
                duration = swift ? 0.41f : p.extra() > 0 ? 0.56f : 0.46f;
                if (self || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(pos) < 400) {
                    Vector3f fwd = dir.toVector3f();
                    ElementGpuParticles.spawnBladeSwingSparks(pos, computeRight(fwd), fwd,
                            p.extra() > 0 ? 2 : 1, swift ? 1.5f : p.extra() > 0 ? 1.8f : 1.15f);
                }
            }
            case KIND_RONIN_HIT -> duration = p.extra() == 1 ? 0.53f : 0.29f;
            case KIND_XYS_HIT, KIND_XYS_RED_BUFF_HIT -> duration = 0.29f;
            case KIND_COUNTER -> duration = 0.25f;
            case KIND_RONIN_POWER_PERFECT_PING -> duration = 0.16f;
            case KIND_RONIN_STANCE_BREAK, KIND_XYS_BLUE_DR_HIT -> duration = 0.28f;
            default -> { return; }
        }
        if (bursts.size() >= 128) bursts.remove(0);
        boolean moving = p.kind() == KIND_XYS_RED_MELEE_WAVE || p.kind() == KIND_XYS_RED_GUN_LAUNCH;
        double born = moving ? Mth.clamp((double)p.startTick(), now - 4, now) : now;
        bursts.add(new Burst(p, pos, dir, born, duration));
    }

    public static void render(Minecraft mc, Vec3 eye, Matrix4f pose, float time, float partial, Frustum frustum) {
        if (mc.level == null || mc.player == null) return;
        double tick = mc.level.getGameTime() + partial;
        CombatFlow flow = new CombatFlow(eye, pose);
        var actors = auras.entrySet().iterator();
        while (actors.hasNext()) {
            var entry = actors.next();
            Aura aura = entry.getValue();
            Entity actor = mc.level.getEntity(entry.getKey());
            if (aura.expired(tick) || actor == null || !actor.isAlive()) {
                if (actor == null || !actor.isAlive()) trails.remove(entry.getKey());
                actors.remove();
                continue;
            }
            if (actor != mc.player && (actor.distanceToSqr(eye) > 48*48
                    || !frustum.isVisible(actor.getBoundingBox().inflate(2)))) continue;
            drawAura(mc, actor, aura, flow, tick, partial, time);
        }
        var paths = trails.values().iterator();
        while (paths.hasNext()) if (!paths.next().draw(flow, tick)) paths.remove();

        var it = bursts.iterator();
        while (it.hasNext()) {
            Burst b = it.next();
            float age = Math.max(0, (float)((tick - b.born) / 20));
            if (age >= b.duration) {
                it.remove();
                continue;
            }
            if (b.event.actorId() != mc.player.getId()) {
                double span = Math.max(6, Math.min(48, b.event.scale()));
                if (eye.distanceToSqr(b.origin) > 80*80
                        || !frustum.isVisible(new AABB(b.origin, b.origin.add(b.dir.scale(span))).inflate(6))) continue;
            }
            drawBurst(mc, flow, b, age, time, pose, eye, partial);
        }
        flow.finish(time);
    }

    private static Vec3 side(Vec3 dir) {
        Vec3 right = dir.cross(UP);
        return right.lengthSqr() < 0.0001 ? new Vec3(1,0,0) : right.normalize();
    }

    private static void drawAura(Minecraft mc, Entity actor, Aura aura, CombatFlow flow,
                                 double tick, float partial, float time) {
        boolean self = actor == mc.player;
        boolean first = self && mc.options.getCameraType().isFirstPerson();
        Vec3 base = actor.getPosition(partial);
        Vec3 aim = first ? new Vec3(mc.gameRenderer.getMainCamera().getLookVector()) : actor.getViewVector(partial);
        Vec3 right = side(aim);
        if (first) right = new Vec3(mc.gameRenderer.getMainCamera().getLeftVector()).scale(-1);
        Vec3 front = UP.cross(right);
        Vec3 eye = first ? mc.gameRenderer.getMainCamera().getPosition() : actor.getEyePosition(partial);
        Vec3 anchor = first ? eye.add(aim.scale(0.86)).subtract(0,0.37,0) : base.add(0,1.02,0);
        boolean near = self || mc.player.distanceToSqr(base) < 18*18;
        float guard = aura.envelope(GuardTimerPacket.PARRY, tick);
        // Continue the last frame of the guard into the impact, even after its timer is consumed.
        if (aura.parry >= aura.opened && tick-aura.parry < 3.5)
            guard = Math.max(guard, ease(1-(float)(tick-aura.parry)/3.5f));
        if (guard > 0) {
            Vec3 center = eye.add(aim.scale(1.05)).subtract(0,0.18,0);
            Vec3 up = right.cross(aim);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 outward = right.scale(sign);
                flow.strip(center.add(outward.scale(0.22)).subtract(up.scale(0.29)),
                        center.add(outward.scale(0.76)).add(up.scale(0.49)),
                        outward.scale(0.26).add(aim.scale(0.17)), outward.scale(0.115),
                        SILK, ICE, guard*0.75f, 12);
                if (near) {
                    Vec3 rim = center.add(outward.scale(0.72 + 0.06 * guard));
                    flow.strip(rim.subtract(up.scale(0.36)),rim.add(up.scale(0.48)),
                            aim.scale(0.33).add(outward.scale(0.11)),outward.scale(0.075),
                            EDGE,ICE,guard*0.82f,14);
                    flow.crystal(rim.add(aim.scale(0.2)), up.scale(0.115), outward.scale(0.032),
                            aim.scale(0.058), ICE, guard*0.75f);
                }
            }
        }
        for (int kind = GuardTimerPacket.RED; kind <= GuardTimerPacket.GUARD; kind++) {
            float strength = aura.envelope(kind, tick);
            if (strength <= 0) continue;
            boolean red = kind == GuardTimerPacket.RED;
            int color = red ? RED : ICE;
            float activation = pulse(actor.getId(), KIND_XYS_RED_BUFF_ACTIVATE, tick);
            float opacity = strength*(0.44f+activation*0.48f);
            for (int i = 0; i < (near ? 3 : 1); i++) {
                double phase = time*2.8 + i*2.1;
                double sign = red ? 1 : -1;
                if (actor instanceof Player player && player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT)
                    sign = -sign;
                Vec3 offset = right.scale(sign*(0.35+0.055*Math.sin(phase)));
                Vec3 a = anchor.add(offset).add(0,-0.35+i*0.085,0);
                Vec3 b = anchor.add(offset.scale(1.42)).add(0,first ? 0.21 : 0.54,0);
                Vec3 bow = front.scale(0.23*Math.sin(phase)).add(right.scale(sign*0.13));
                flow.strip(a,b,bow,right.scale(i == 0 ? 0.11 : 0.035),i == 0 ? SILK : THREAD,
                        color,opacity,near ? 9 : 4);
            }
        }
        var stance = aura.stance;
        if (stance == null) return;
        boolean swift = stance.extra() > 0.5f;
        float seconds = Math.max(0, (float)(tick-stance.startTick())*stance.scale()/20);
        float tail = ease(1 - (float)(tick-aura.released)/4.5f);
        if (swift) {
            if (tick < aura.released && seconds > 0.075f) trails.computeIfAbsent(actor.getId(), id -> new Trail())
                    .sample(base.add(0,0.81,0), right, tick);
            return;
        }
        if (tick < aura.released) {
            aura.charge = self ? RoninClientHud.smoothChargeProgress() : Math.min(1, seconds/1.15f);
            aura.gold = self ? RoninClientHud.perfectGlow()
                    : ease((seconds-0.55f)/0.07f)*ease((0.99f-seconds)/0.09f);
        }
        int steel = FastColor.ARGB32.lerp(ease((aura.charge-0.783f)/0.08f), STEEL, 0xC58B57);
        int color = FastColor.ARGB32.lerp(aura.gold, steel, GOLD);
        float energy = Math.min(1, aura.charge*2.1f) * tail;
        // Converging pressure fronts rise from the ground, leaving the sight line open.
        for (int i = 0; i < (near ? 8 : 3); i++) {
            int sign = (i & 1) == 0 ? -1 : 1;
            double phase = time*1.8 + (i/2)*0.27;
            double u = phase-Math.floor(phase);
            double radius = (1-u)*(1-u)*(1.18-0.54*energy)+0.46;
            Vec3 foot = base.add(front.scale((first ? 1.35 : 0.1)+0.33*Math.sin(i*4.2)))
                    .add(right.scale(sign*radius)).add(0,0.07,0);
            Vec3 top = anchor.add(right.scale(sign*(0.33+0.17*(1-u)))).add(0,0.14*u,0);
            float alpha = (float)Math.sin(Math.PI*u)*energy*(0.58f+0.33f*aura.gold);
            flow.strip(foot,top,right.scale(-sign*0.23).add(0,-0.32,0),
                    right.scale(0.046+0.042*energy),i%3 == 0 ? SILK : THREAD,color,alpha,near ? 9 : 4);
            if (near) flow.line(foot,foot.add(right.scale(-sign*0.45)),0.038,color,alpha);
        }
    }

    /** Fixed-distance history. The head moves every frame, even before another sample is due. */
    private static final class Trail {
        final Vec3[] points = new Vec3[24];
        final Vec3[] axes = new Vec3[24];
        final double[] birth = new double[24];
        Vec3 head, axis;
        double updated;
        int index, count;

        void sample(Vec3 pos, Vec3 right, double now) {
            if (head == null || head.distanceToSqr(pos) > 9 || now-updated > 2) count = 0;
            head = pos;
            axis = right;
            updated = now;
            if (count == 0) {
                add(pos,right,now);
                return;
            }
            Vec3 last = points[index];
            Vec3 oldAxis = axes[index];
            double start = birth[index];
            double distance = last.distanceTo(pos);
            if (distance < 0.085) return;
            int steps = Math.min(12,(int)(distance/0.085));
            for (int i = 1; i <= steps; i++) {
                double f = (double)i/steps;
                add(last.lerp(pos,f),oldAxis.lerp(right,f),start+(now-start)*f);
            }
        }

        void add(Vec3 pos, Vec3 right, double now) {
            index = (index+1)%points.length;
            count = Math.min(points.length,count+1);
            points[index] = pos;
            axes[index] = right;
            birth[index] = now;
        }

        boolean draw(CombatFlow flow, double now) {
            if (now-updated > 5.5) return false;
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 prev = head.add(axis.scale(sign*0.46));
                for (int i = 0; i < count; i++) {
                    int j = (index-i+points.length)%points.length;
                    double age = now-birth[j];
                    if (age > 5.5) break;
                    float strength = ease(1-(float)age/5.5f) * ease((points.length-i)/6f);
                    Vec3 next = points[j].add(axes[j].scale(sign*0.46));
                    if (next.distanceToSqr(prev) > 0.00001)
                        flow.segment(prev,next,0.15*strength,0.74f*strength,i/(float)points.length,WIND);
                    prev = next;
                }
            }
            return true;
        }
    }

    private static void drawBurst(Minecraft mc, CombatFlow flow, Burst b, float age, float time,
                                  Matrix4f pose, Vec3 eye, float partial) {
        var p = b.event;
        float t = age/b.duration;
        float fade = ease(1-t);
        float ease = 1-(1-t)*(1-t);
        Vec3 pos = b.origin;
        Vec3 dir = b.dir;
        Vec3 right = side(dir);
        Vec3 up = right.cross(dir);
        boolean near = eye.distanceToSqr(pos) < 24*24;
        int steps = near ? 22 : 10;
        switch (p.kind()) {
            case KIND_SWITCH, KIND_RONIN_POWER_PERFECT_PING, KIND_RONIN_STANCE_BREAK -> {
                Entity actor = mc.level.getEntity(p.actorId());
                if (actor == null) return;
                boolean first = actor == mc.player && mc.options.getCameraType().isFirstPerson();
                Vec3 look = first ? new Vec3(mc.gameRenderer.getMainCamera().getLookVector()) : actor.getViewVector(partial);
                Vec3 axis = side(look);
                Vec3 center = first ? eye.add(look.scale(0.92)).subtract(0,0.33,0)
                        : actor.getPosition(partial).add(0,1.12,0);
                if (p.kind() == KIND_SWITCH) {
                    double sign = p.extra() < 0 ? -1 : 1;
                    double hand = actor instanceof Player player && player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
                    Vec3 pivot = center.add(axis.scale(hand*(0.34+0.17*ease)));
                    for (int i = 0; i < 3; i++) {
                        Vec3 tip = pivot.add(axis.scale(hand*(0.12+0.07*i+0.14*ease))).add(0,0.49-0.13*i,0);
                        flow.strip(pivot.subtract(0,0.22,0),tip,axis.scale(sign*0.12*fade),axis.scale(0.085),
                                EDGE,i == 2 ? STEEL : sign < 0 ? ICE : RED,fade*0.85f,8);
                    }
                } else if (p.kind() == KIND_RONIN_POWER_PERFECT_PING) {
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 pin = center.add(axis.scale(sign*0.34)).add(0,0.15,0);
                        flow.line(pin,pin.add(axis.scale(sign*(0.18+0.51*ease))),0.044,GOLD,fade);
                        flow.line(pin.subtract(0,0.19,0),pin.add(0,0.19,0),0.045,GOLD,fade);
                    }
                } else spray(flow,center,axis,UP,ease,fade,0xFF7854,8);
            }
            case KIND_XYS_RED_MELEE_WAVE -> {
                Vec3 head = pos.add(dir.scale(Math.min(p.scale(),age*24)));
                Vec3 span = right.scale(1.92).add(up.scale(0.51));
                Vec3 bow = dir.scale(0.94).add(up.scale(-0.19));
                Vec3 middle = head.subtract(bow);
                Vec3 width = up.scale(0.39).add(dir.scale(-0.52));
                float alpha = ease((b.duration-age)/0.15f)*ease(age/0.04f);
                // Anchor the convex red bevel to the travelling hit front throughout its flight.
                float sweepAge = 0.34f*ease(age/0.09f) + 0.66f*ease((age-0.39f)/0.17f);
                drawCurvedArcSlash(flow,pose,eye,head.subtract(dir.scale(2.48)),dir.toVector3f(),
                        right.toVector3f(),up.toVector3f(),2.55f,0.76f,97,15,0,sweepAge,time,1.28f,alpha);
                flow.strip(middle.subtract(span),middle.add(span),bow,width,EDGE,RED,alpha,steps);
                for (int i=1; i <= (near ? 4 : 1); i++) {
                    Vec3 offset = dir.scale(-i*0.22).add(up.scale(0.18*Math.sin(i*1.7+age*12)));
                    flow.strip(middle.subtract(span).add(offset.scale(2)),middle.add(span).add(offset),
                            bow.add(up.scale(i*0.069)),width.scale(0.42/i),SILK,RED,alpha*0.66f,steps);
                }
            }
            case KIND_XYS_RED_BOW_BEAM -> {
                Vec3 tip = pos.add(dir.scale(p.scale()));
                // Offset only the near end, leaving the server's piercing line legible when looking down it.
                Vec3 start = pos.add(right.scale(0.24*fade)).subtract(up.scale(0.18));
                flow.line(start,tip,0.105*fade,RED,fade);
                if (near) for (int i=0; i<2; i++)
                    flow.helix(start,tip,right,up,i*Math.PI+age*10,1.55,0.24*fade,0.063,RED,fade*0.83f,36);
                for (int i=0; i<(near ? 4 : 2); i++) {
                    Vec3 point = pos.add(dir.scale(p.scale()*(0.18+i*0.21+0.08*ease)));
                    Vec3 tail = point.subtract(dir.scale(1.15));
                    for (int sign=-1; sign<=1; sign+=2)
                        flow.strip(tail.add(right.scale(sign*0.25)),point,up.scale(0.05),
                                up.scale(0.105),EDGE,RED,fade*fade,5);
                }
            }
            case KIND_XYS_RED_GUN_LAUNCH -> {
                Vec3 head = pos.add(dir.scale(Math.min(age,0.55f)*p.scale()));
                Vec3 tail = head.subtract(dir.scale(Math.min(3.8,age*p.scale())));
                float glow = ease((b.duration-age)/0.13f);
                flow.line(head.subtract(right.scale(0.28)),head.add(right.scale(0.28)),0.18,RED,glow);
                flow.line(head.subtract(up.scale(0.27)),head.add(up.scale(0.27)),0.14,GOLD,glow);
                for (int i=0; i<2; i++)
                    flow.helix(tail,head,right,up,i*Math.PI-age*17,0.9,0.18,0.095,RED,glow,near ? 20 : 10);
            }
            case KIND_XYS_RED_GUN_EXPLODE -> {
                // Collapse the last few metres of the missile trail into the impact.
                float ember = ease(1-age/0.145f);
                if (ember > 0) flow.helix(pos.add(dir.scale(2.1*ember)), pos, right, up,
                        age*12,0.67,0.12,0.085,RED,ember*0.8f,12);
                float impulse = Mth.clamp((age-0.045f)/0.31f,0,1);
                float spread = 1-(1-impulse)*(1-impulse);
                Vec3 core = pos.add(dir.scale(0.09));
                spray(flow,core,right,up,0.13+spread,fade,RED,near ? 15 : 6);
                if (near) splinters(flow,core,right,up,dir,t,RED,10,1.65);
                int petals = near ? 13 : 6;
                for (int i=0;i<petals;i++) {
                    double angle = i*2*Math.PI/petals;
                    Vec3 axis = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                    Vec3 tangent = axis.cross(dir);
                    double length = age < 0.045 ? 0.72-age*12 : 0.18+spread*p.scale()*(0.80+0.17*Math.sin(i*7));
                    Vec3 tip = core.add(axis.scale(length)).add(dir.scale(length*(i%3)*0.16));
                    flow.strip(core,tip,dir.scale(length*0.28).add(tangent.scale(0.26*spread)),
                            tangent.add(dir).scale(0.48*fade),i%2 == 0 ? SILK : EDGE,RED,fade,near ? 10 : 5);
                }
            }
            case KIND_XYS_BLUE_PARRY_SUCCESS, KIND_XYS_BLUE_DR_HIT -> {
                boolean parry = p.kind() == KIND_XYS_BLUE_PARRY_SUCCESS;
                if (parry) {
                    drawCurvedArcSlash(flow,pose,eye,pos.subtract(dir.scale(1.16)),dir.toVector3f(),
                            right.toVector3f(),up.toVector3f(),1.74f,0.48f,118,-26,1,t,time,1.21f,0.84f);
                }
                double width = parry ? 0.72+ease*0.8 : 0.52;
                Vec3 start = pos.subtract(right.scale(width)).add(up.scale(-0.24));
                Vec3 end = pos.add(right.scale(width)).add(up.scale(0.51));
                flow.strip(start,end,dir.scale(0.24+ease*0.37).add(up.scale(-0.26)),
                        up.scale(0.32),SILK,ICE,fade,steps);
                spray(flow,pos,right,up,ease*0.7,fade,ICE,parry ? 11 : 5);
                if (parry) {
                    splinters(flow,pos,right,up,dir,t,ICE,near ? 16 : 5,0.95);
                    Vec3 lift = up.scale(0.38 + 0.34 * ease);
                    Vec3 span = right.scale(width * 0.86).subtract(lift);
                    flow.strip(pos.subtract(span),pos.add(span),dir.scale(0.58*ease),up.scale(0.21),
                            EDGE, ICE, ease(t*7)*fade, steps);
                }
            }
            case KIND_COUNTER -> {
                Vec3 end = pos.add(dir.scale(p.scale()));
                if (p.extra() > 0) flow.strip(pos,end,up.scale(0.16),right.scale(0.18),SILK,ICE,fade,12);
                Vec3 reach = right.scale(0.81*ease).add(up.scale(0.44));
                flow.strip(end.subtract(reach),end.add(reach),dir.scale(0.41),
                        up.scale(0.34),EDGE,ICE,fade,steps);
                spray(flow,end,right,up,ease,fade,ICE,7);
            }
            case KIND_RONIN_HIT, KIND_XYS_HIT, KIND_XYS_RED_BUFF_HIT -> {
                int color = p.kind() != KIND_RONIN_HIT ? RED : p.extra() == 1 ? GOLD : p.extra() == 2 ? WIND : STEEL;
                Vec3 axis = right.scale(0.37+ease*0.62).add(up.scale(p.extra() == 2 ? 0.09 : -0.58));
                flow.line(pos.subtract(axis),pos.add(axis),0.11*fade,color,fade);
                spray(flow,pos,right,up,ease,fade,color,near ? 9 : 3);
                if (p.kind() == KIND_RONIN_HIT && p.extra() == 1) {
                    splinters(flow,pos,right,up,dir,t,GOLD,near ? 20 : 6,1.48);
                    Vec3 cut = right.scale(0.79+ease).add(up.scale(0.78));
                    flow.line(pos.subtract(cut),pos.add(cut),0.14*fade,GOLD,ease(t*8)*fade);
                }
            }
            case KIND_RONIN_POWER_SLASH, KIND_RONIN_SWIFT_SLASH -> {
                Vector3f fwd = dir.toVector3f();
                Vector3f r = computeRight(fwd);
                Vector3f u = new Vector3f(r).cross(fwd).normalize();
                if (p.kind() == KIND_RONIN_SWIFT_SLASH) {
                    Vec3 end = pos.add(dir.scale(p.scale()));
                    if (near) for (int i=0; i<2; i++)
                        flow.helix(pos,end,right,up,Math.PI*i+age*6,0.58,0.72,0.12,WIND,fade*0.69f,18);
                    drawCurvedArcSlash(flow,pose,eye,end,fwd,r,u,3.8f,1.15f,190,3,3,t,time,1.32f,0.96f);
                    for (int sign=-1; sign<=1; sign+=2) {
                        Vec3 off = right.scale(sign*0.52);
                        flow.strip(pos.add(off),end.add(off),off.scale(0.24),UP.scale(0.29*fade),SILK,WIND,fade,12);
                    }
                } else if (p.extra() > 0) {
                    drawCurvedArcSlash(flow,pose,eye,pos,fwd,r,u,5.1f,1.65f,198,9,2,t,time,1.4f,0.98f);
                    float echo = (age-0.062f)/(b.duration-0.062f);
                    if (echo > 0) drawCurvedArcSlash(flow,pose,eye,pos.add(0,0.25,0),fwd,r,u,
                            4.45f,1.32f,178,-19,2,echo,time+0.5f,1.25f,0.88f);
                    Vec3 base = pos.subtract(0,1.13,0);
                    for (int i=-2;i<=2;i++) {
                        Vec3 end = base.add(dir.scale(4.8*ease)).add(right.scale(i*1.45*ease));
                        flow.strip(base,end,UP.scale(0.29),UP.scale(0.16),SILK,GOLD,fade*fade,9);
                    }
                } else {
                    drawCurvedArcSlash(flow,pose,eye,pos,fwd,r,u,3.85f,1.24f,170,8,4,t,time,1.22f,0.94f);
                }
            }
        }
    }

    private static void splinters(CombatFlow flow, Vec3 center, Vec3 right, Vec3 up, Vec3 dir,
                                  float t, int color, int count, double radius) {
        for (int i = 0; i < count; i++) {
            float age = (t - (i % 4)*0.026f) * (1.1f + (i % 5)*0.06f);
            if (age <= 0 || age >= 1) continue;
            double angle = i*2.399963;
            Vec3 radial = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 tangent = radial.cross(dir);
            Vec3 path = radial.add(dir.scale(0.46*Math.sin(7.7*i)+0.18));
            double travel = radius*(0.18+age*(2-age))*(0.64+0.085*(i%7));
            Vec3 mid = center.add(path.scale(travel)).add(0,-age*age*radius*0.53,0);
            double spin = angle+age*(5.0+i%6);
            double size = radius*(0.058+0.011*(i%5))*(1-0.52*age);
            Vec3 tip = radial.scale(Math.cos(spin)).add(dir.scale(Math.sin(spin)));
            float alpha = ease(age*9)*ease((1-age)*1.75f);
            flow.crystal(mid,tip.scale(size),tangent.scale(size*0.28),
                    tip.cross(tangent).scale(size*0.42),color,alpha);
            if ((i & 1) == 0) flow.line(mid.subtract(path.scale(0.24*(1-age))),mid,
                    size*0.28,color,alpha*0.72f);
        }
    }

    private static void spray(CombatFlow flow, Vec3 center, Vec3 right, Vec3 up, double progress,
                              float fade, int color, int count) {
        for (int i=0; i<count; i++) {
            double angle = i*2.39996;
            Vec3 axis = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            double len = (0.12+progress)*(0.42+0.09*(i%7));
            flow.line(center.add(axis.scale(len*progress*0.67)),center.add(axis.scale(len)),
                    (0.025+0.012*(i%4))*fade,color,fade);
        }
    }

    private static void drawCurvedArcSlash(CombatFlow flow, Matrix4f pose, Vec3 cam, Vec3 center,
                                           Vector3f fwd, Vector3f right, Vector3f up,
                                           float radius, float thickness, float arcSpanDeg, float tiltDeg,
                                           float palette, float prog, float time, float intensity, float alpha) {
        ShaderInstance shader = XuYuShiShaders.slash();
        if (shader == null || alpha < 0.005f) return;
        // Tesselator shares one byte buffer. Flush before opening a mesh with another format.
        flow.finish(time);

        float tilt = (float) Math.toRadians(tiltDeg);
        float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt);
        Vector3f rT = new Vector3f(right).mul(ct).add(new Vector3f(up).mul(st));
        Vector3f uT = new Vector3f(right).mul(-st).add(new Vector3f(up).mul(ct));

        int segs = center.distanceToSqr(cam) < 24*24 ? 48 : 24;
        float halfSpan = (float) Math.toRadians(arcSpanDeg * 0.5f);
        float sweep = ease(prog / 0.36f);
        float direction = tiltDeg < 0 ? -1 : 1;
        float reach = radius * (0.82f + 0.15f*sweep + 0.03f*prog);
        float depth = thickness * (1 - 0.38f*ease(prog));

        RenderSystem.setShader(() -> shader);
        var uTime = shader.getUniform("CsTime");
        if (uTime != null) uTime.set(time);
        var uProg = shader.getUniform("CsProgress");
        if (uProg != null) uProg.set(prog);
        var uPal = shader.getUniform("CsPalette");
        if (uPal != null) uPal.set(palette);
        var uInt = shader.getUniform("CsIntensity");
        if (uInt != null) uInt.set(intensity);

        float cx = (float) (center.x - cam.x);
        float cy = (float) (center.y - cam.y);
        float cz = (float) (center.z - cam.z);

        // Two bevels meet at a shared cutting edge. The spine twists and narrows at both ends.
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3f edge = new Vector3f(), back = new Vector3f(), ridge = new Vector3f();
        Vector3f lastEdge = new Vector3f(), lastBack = new Vector3f(), lastRidge = new Vector3f();
        Vector3f radial = new Vector3f();
        for (int i = 0; i <= segs; i++) {
            float u = i / (float) segs;
            float angle = direction*((2*u-1)*halfSpan - 0.19f*(1-sweep) + 0.10f*prog);
            float taper = Mth.sin(u * Mth.PI);
            float breadth = depth * (0.06f + 0.94f*taper);
            float lift = breadth * (0.16f + 0.27f*(u-0.5f) - 0.14f*prog);
            radial.set(fwd).mul(Mth.cos(angle)).fma(Mth.sin(angle), rT);
            edge.set(cx,cy,cz).fma(reach,radial).fma(lift,uT);
            back.set(edge).fma(-breadth,radial).fma(-0.34f*breadth,uT);
            ridge.set(edge).fma(-0.72f*breadth,radial).fma(0.18f*breadth,uT);
            if (i > 0) {
                float prev = (i-1)/(float)segs;
                bladeFace(buf,pose,lastEdge,lastRidge,edge,ridge,prev,u,alpha*0.56f,0.68f);
                bladeFace(buf,pose,lastEdge,lastBack,edge,back,prev,u,alpha,1f);
            }
            lastEdge.set(edge);
            lastBack.set(back);
            lastRidge.set(ridge);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void bladeFace(BufferBuilder buf, Matrix4f pose, Vector3f a, Vector3f b,
                                  Vector3f c, Vector3f d, float prev, float u, float alpha, float light) {
        buf.addVertex(pose,a.x,a.y,a.z).setUv(prev,1).setColor(light,1f,1f,alpha);
        buf.addVertex(pose,b.x,b.y,b.z).setUv(prev,0).setColor(light,1f,1f,alpha);
        buf.addVertex(pose,d.x,d.y,d.z).setUv(u,0).setColor(light,1f,1f,alpha);
        buf.addVertex(pose,c.x,c.y,c.z).setUv(u,1).setColor(light,1f,1f,alpha);
    }

    private static Vector3f computeRight(Vector3f fwd) {
        Vector3f r = new Vector3f(fwd).cross(new Vector3f(0f, 1f, 0f));
        if (r.lengthSquared() < 1e-4f) {
            r.set(1f, 0f, 0f);
        } else {
            r.normalize();
        }
        return r;
    }
}
