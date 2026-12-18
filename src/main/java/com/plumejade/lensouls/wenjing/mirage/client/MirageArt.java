package com.plumejade.lensouls.wenjing.mirage.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.wenjing.client.shader.WenJingShaders;
import com.plumejade.lensouls.wenjing.mirage.Mirage;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;
import static com.plumejade.lensouls.wenjing.mirage.Mirage.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageClient.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageMesh.*;
import static com.plumejade.lensouls.wenjing.mirage.client.MirageDialogue.ink;

public final class MirageArt {
    private static ShaderInstance shader;
    private static ShaderInstance uiShader;
    static ShaderInstance uiShader() { return uiShader; }
    private static double ringStart = -1, captionStart = -1, arrival = -1;
    private static int caption = -1, seen, visited;
    private static Vector4f screen;
    private static double labelAlpha, labelAlphaSmooth, lastTextSession;
    private static double currentDarkness = 0.0;
    static Vec3 muzzle, book, thrusterL, thrusterR, grappleHand, backpackPos;
    private static final List<Shard> shards = new ArrayList<>();
    private static final double TAU = 2 * PI;

    private record Shard(double born, double x, double z, double vx, double vz, double vy, int life, double seed, boolean mark) {}

    private static double guideStart;
    static double guideTime() { return session - guideStart; }

    static void change(int old, int next) {
        if ((next == HALL || next == FOLD) && old != TALK && old != FOLD) guideStart = session;
        if (old == INTRO || next == INTRO) { muzzle = book = thrusterL = thrusterR = grappleHand = backpackPos = null; }
        if (next != FIGHT) shards.clear();
        if (next != ROAD) labelAlpha = 0.0;
        if (next == POEM) { ringStart = -1; arrival = -1; }
    }

    static void clear() {
        change(INTRO, 0);
        visited = seen = 0;
        ringStart = arrival = -1;
        screen = null;
        labelAlpha = labelAlphaSmooth = lastTextSession = 0.0;
        currentDarkness = 0.0;
    }

    static void register(RegisterShadersEvent e) {
        shader = null;
        uiShader = null;
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Mirage.id("wenjing_mirage"),
                    DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL), s -> shader = s);
        } catch (Exception error) {
            LenSouls.LOGGER.warn("Using simple mirage materials", error);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Mirage.id("wenjing_mirage_ui"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), s -> uiShader = s);
        } catch (Exception error) {
            LenSouls.LOGGER.warn("Using fallback mirage UI materials", error);
        }
    }

    static void dimension(RegisterDimensionSpecialEffectsEvent e) {
        e.register(KEY.location(), new DimensionSpecialEffects(Float.NaN, false, DimensionSpecialEffects.SkyType.NONE, true, true) {
            @Override
            public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
                double d = currentDarkness;
                return new Vec3(Mth.lerp(d, 0.955, 0.042), Mth.lerp(d, 0.968, 0.095), Mth.lerp(d, 0.963, 0.155));
            }
            @Override public boolean isFoggyAt(int x, int z) { return false; }
            @Override public boolean renderSky(ClientLevel level, int ticks, float pt, Matrix4f mv, Camera camera, Matrix4f proj, boolean fog, Runnable setup) {
                setup.run();
                return true;
            }
            @Override public boolean renderSnowAndRain(ClientLevel l, int ticks, float pt, LightTexture tex, double x, double y, double z) { return true; }
            @Override public boolean tickRain(ClientLevel l, int ticks, Camera camera) { return true; }
        });
    }

    public static boolean debris(ClientLevel level, Vec3 centre, boolean full) {
        if (!in(level)) return false;
        if (stage() != FIGHT || abs(centre.x - x()) > 64 || abs(centre.z - CENTRE) > 64) return true;
        var r = level.random;
        for (int j = 0; j < (full ? 2 : 1); j++) {
            boolean inner = j == 0;
            int count = (full ? inner ? 10 : 14 : 7) + r.nextInt(3);
            for (int i = 0; i < count; i++) {
                double ang = TAU * i / count + (r.nextDouble() - .5) * (full ? inner ? .42 : .36 : .48);
                double radius = full ? inner ? 1 + r.nextDouble() * 2.1 : 3.1 + r.nextDouble() * 3.5 : .8 + r.nextDouble() * 1.6;
                double speed = full ? inner ? .16 + r.nextDouble() * .18 : .26 + r.nextDouble() * .24 : .14 + r.nextDouble() * .14;
                double vy = full ? inner ? .46 + r.nextDouble() * .32 : .28 + r.nextDouble() * .24 : .26 + r.nextDouble() * .20;
                shards.add(new Shard(session, centre.x - x() + cos(ang) * radius, centre.z + sin(ang) * radius,
                        cos(ang) * speed, sin(ang) * speed, vy, (full ? inner ? 26 : 22 : 20) + r.nextInt(full ? 13 : 11),
                        r.nextDouble(), full && i % 4 == 0));
            }
        }
        return true;
    }

    private static void uniform(String key, double x, double y, double z, double w) {
        if (shader != null) {
            var u = shader.getUniform(key);
            if (u != null) u.set((float) x, (float) y, (float) z, (float) w);
        }
    }

    private final Vec3 eye;
    private final MirageMesh mesh;
    private final double px, pz, dark, freezeCue;
    private BufferBuilder buffer;
    private boolean reflected;

    private MirageArt(RenderLevelStageEvent event) {
        eye = event.getCamera().getPosition().subtract(x(), FLOOR, 0);
        var p = mc().player.getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(true));
        px = p.x - x();
        pz = p.z;
        // 100% seamless continuous spatial darkness progression across z = 175 -> 235 (exact 1.000 at HALL entry!)
        dark = stage() >= HALL ? 1.0 : smooth(175.0, 235.0, pz);
        currentDarkness = dark;
        // 100% continuous flowing atmosphere (NO awkward artificial freeze on "吾名文镜"!)
        freezeCue = 0.0;
        mesh = new MirageMesh(this::vertex, session, eye);
    }

    private void vertex(double x, double y, double z, int color, double alpha, int kind, double shade, float nx, float ny, float nz) {
        if (buffer == null) buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                shader == null ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        if (reflected && kind == MIRROR) {
            x += sin(y * 18 + z + session * 1.8) * 0.016 * y;
            y = -y;
            ny = -ny;
        }
        var v = buffer.addVertex((float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z));
        if (shader != null) {
            v.setUv(kind, (float) shade);
            v.setColor(ink(color, alpha));
            v.setNormal(nx, ny, nz);
        } else {
            v.setColor(ink(kind == TOP ? 0xf1f7ff : color, alpha));
        }
    }

    private void flush() {
        if (buffer == null) return;
        if (shader == null) RenderSystem.setShader(GameRenderer::getPositionColorShader);
        else RenderSystem.setShader(() -> shader);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        buffer = null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (!in(mc().level) || mc().player == null || IrisCompat.isRenderingShadowPass()) return;
        boolean later = e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!later && e.getStage() != (IrisCompat.isShadersActive() ? RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS : RenderLevelStageEvent.Stage.AFTER_SKY)) return;
        if (later && stage() != INTRO && shards.isEmpty()) return;
        RenderSystem.backupProjectionMatrix();
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        try {
            mv.set(e.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(e.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            MirageArt art = new MirageArt(e);
            art.prepare();
            if (later) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(false);
                if (stage() == INTRO) art.film();
                art.flush();
                art.porcelain();
            } else {
                art.world(e);
            }
            art.flush();
        } finally {
            GL11.glCullFace(GL11.GL_BACK);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private void prepare() {
        double edgeProx = stage() >= HALL
                ? smooth(42.0, 48.0, hypot(px, pz - CENTRE))
                : smooth(5.5, 7.5, abs(px));
        uniform("MirageEye", eye.x, eye.y, eye.z, session);
        uniform("MirageScene", dark, phase, smooth(180.0, 235.0, pz), edgeProx);
        uniform("MirageCue", freezeCue,
                stage() == POEM ? window(time, 12.0, 31.4, 2.5) : 0,
                stage() == POEM ? smooth(21.18, 24.3, time) : 0,
                stage() == LEAVE ? 1 - smooth(0, .45, time) : stage() == EXIT ? smooth(0, 1, time) : 0);
    }

    private void world(RenderLevelStageEvent e) {
        // 1. Sky dome (no depth test/write)
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        mesh.mode = SKY;
        mesh.box(at(eye.x, eye.y, eye.z), 0, 0, 0, 28, 28, 28, 0xe0eef1, 1);
        flush();

        // 2. Infinite mirror water floor
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        mesh.mode = WATER;
        mesh.plane(at(eye.x, 0, eye.z).rotateX((float) (PI / 2)), 0, 0, 0, 1024, 1024, 0xd9e7ee, 1, 1);
        flush();

        if (state == null) return;
        screen = null;

        // 3. Soft water reflections of Act 1 silhouettes
        if (shader != null) {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            reflected = true;
            mesh.mode = MIRROR;
            memories(e);
            reflected = false;
            flush();
            RenderSystem.enableDepthTest();
        }

        // 4. Always-camera-facing volumetric watercolor blooms + floor watercolor ink puddles (Act 1 + Post-fight Epilogue!)
        if (shader != null && (pz < 215 || stage() >= POEM)) {
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            if (pz < 215) volumetricInk();
            if (stage() >= POEM) epilogueInk(e);
            flush();
        }

        // 5. Inverted-hull calligraphic brushstroke outlines (front-face culled backfaces extruded slightly!)
        if (shader != null && pz < 215) {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            GL11.glCullFace(GL11.GL_FRONT);
            mesh.mode = OUTLINE;
            mesh.extrude = 0.022;
            memories(e);
            flush();
            mesh.extrude = 0.0;
            GL11.glCullFace(GL11.GL_BACK);
        }

        // 6. Clean painterly watercolor figures (backface culled -> ZERO internal glass-box bleed-through!)
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_BACK);
        mesh.mode = INK;
        memories(e);
        flush();

        // 7. Soft radial bokeh motes (NO floating rectangular splinters!) & Epilogue portal
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        atmosphere();
        if (stage() >= EXIT) gate();
    }

    private void volumetricInk() {
        for (int i = 0; i < MARKS.length; i++) {
            double dz = MARKS[i] - pz, d = abs(dz);
            if (d > 34 || i > state.memory()) continue;
            double a = (1 - smooth(18, 33, d)) * smooth(0, 0.72, session);
            mesh.sceneVolumetricInk(i, MARKS[i], a, pz);
        }
    }

    /** Surface watercolor ink rings ("墨圈") matching Scene 1 for post-fight reflections (Phase 1 Companions + Phase 2 Player). */
    private void epilogueInk(RenderLevelStageEvent e) {
        if (stage() == POEM) {
            mesh.groupPuddles(CENTRE, 1 - smooth(30.64, 31, time), 1, time);
        }
        if (stage() >= EXIT || time > 30.6) {
            float pt = e.getPartialTick().getGameTimeDeltaPartialTick(true);
            Vec3 pPos = mc().player.getPosition(pt);
            double pa = stage() == LEAVE ? 1 - smooth(0, .45, time)
                    : stage() == EXIT ? 1.0 : smooth(30.6, 31.0, time);
            mesh.puddle(pPos.x - x(), pPos.z, 1.72, 0x4b9ac2, pa * 0.92, 13.7);
        }
    }

    private void memories(RenderLevelStageEvent e) {
        if (pz < 215) {
            double best = 100;
            int nearest = -1;
            for (int i = 0; i < MARKS.length; i++) {
                double dz = MARKS[i] - pz, d = abs(dz);
                if (d > 34 || i > state.memory()) continue;
                double a = (1 - smooth(18, 33, d)) * smooth(0, .64, session);
                mesh.scene(i, MARKS[i], a, pz);
                if (!reflected && mesh.mode == INK && i < state.memory() && d < best) { best = d; nearest = i; }
            }
            if (!reflected && mesh.mode == INK && stage() == ROAD) {
                caption(e, nearest, best);
                if (state.memory() == 7 && pz >= 165.8 && ringStart < 0) ringStart = session;
            }
        }
        if (stage() >= POEM) {
            if (reflected) {
                if (stage() == POEM) mesh.group(CENTRE, 1 - smooth(30.64, 31, time), 1 - smooth(18.78, 21.08, time), 1, time);
                if (stage() >= EXIT || time > 30.6) {
                    var player = mc().player;
                    float pt = e.getPartialTick().getGameTimeDeltaPartialTick(true);
                    Vec3 pPos = player.getPosition(pt);
                    float bodyYaw = Mth.lerp(pt, player.yBodyRotO, player.yBodyRot);
                    float headYaw = Mth.lerp(pt, player.yRotO, player.getYRot());
                    double yaw = toRadians(180 - bodyYaw);
                    mesh.figure(at(pPos.x - x(), pPos.y - FLOOR, pPos.z).rotateY((float) yaw), 0x4b7ca6,
                            stage() == LEAVE ? 1 - smooth(0, .45, time) : stage() == EXIT ? 1 : smooth(30.6, 31, time),
                            -1, false, player.isCrouching() ? -.41 : 0, toRadians(bodyYaw - headYaw), 0,
                            .1, -.09, .08, -.08,
                            sin(player.walkAnimation.position(pt)) * player.walkAnimation.speed(pt) * .8);
                }
            } else if (stage() == POEM && mesh.mode == INK) {
                if (hypot(px, pz - CENTRE) < 1.6 && arrival < 0) arrival = session;
                if (arrival >= 0) mesh.puddle(0, CENTRE, 2.8, 0x4b9ac2, window(session - arrival, 0, 5, .6) * (1 - smooth(30, 31, time)), 9.1);
            }
        }
    }

    private void caption(RenderLevelStageEvent e, int i, double d) {
        if (i < 0 || d > 16) {
            labelAlpha = 0.0;
            if (labelAlphaSmooth < 0.01) caption = -1;
            return;
        }
        if (caption != i) {
            if (d > 10.5) return;
            caption = i;
            boolean read = (visited & (1 << i)) != 0;
            visited |= 1 << i;
            captionStart = session - (read ? 2 : 0);
            if (!read && state.memory() > seen) seen = state.memory();
        }
        labelAlpha = 1 - smooth(12, 15.8, d);
        Vector4f p = new Vector4f((float) (-eye.x), (float) (2.68 - eye.y), (float) (MARKS[i] - eye.z), 1);
        e.getModelViewMatrix().transform(p);
        e.getProjectionMatrix().transform(p);
        if (p.w > .05) screen = p;
    }

    static void text(GuiGraphics g) {
        double dt = Math.clamp(session - lastTextSession, 0.0, 0.1);
        lastTextSession = session;
        double targetAlpha = (stage() == ROAD && caption >= 0 && screen != null) ? labelAlpha : 0.0;
        labelAlphaSmooth += (targetAlpha - labelAlphaSmooth) * (1.0 - Math.exp(-7.5 * dt));
        if (labelAlphaSmooth < 0.01) {
            if (targetAlpha <= 0.0) caption = -1;
            return;
        }
        if (caption < 0 || screen == null) return;
        String line = MirageStory.MEMORIES[caption];
        var font = mc().font;
        float size = (float) clamp(g.guiHeight() / (screen.w * 28.0), .88, 1.62);
        var pose = g.pose();
        pose.pushPose();
        pose.translate((1 + screen.x / screen.w) * g.guiWidth() / 2, (1 - screen.y / screen.w) * g.guiHeight() / 2, 0);
        pose.scale(size, size, 1);
        float left = -MirageDialogue.measure(line, 0) * .5f;
        for (int i = 0; i < line.length(); i++) {
            String ch = line.substring(i, i + 1);
            int w = font.width(ch);
            double t = session - captionStart - .061 * (caption == 2 ? line.length() - 1 - i : i);
            double a = labelAlphaSmooth * smooth(0, .16, t);
            // Minecraft Font.adjustColor() treats alphaByte <= 3 (a < 0.016) as FULLY OPAQUE 0xFF!
            // Guard every ring independently so the white halo NEVER flashes opaque ahead of the glyph.
            if (a >= .024) {
                double strength = reduced() ? 0 : (ch.equals(".") || ch.equals("…")) ? .55 : 1;
                double phi = 3.2 * session - i * .54;
                double wave = sin(phi);
                double y = (.35 * (1 - smooth(0, .16, t)) - .14 * window(t, .065, .32, .11) + .11 * wave) * font.lineHeight * strength;
                float scaleY = (float) (1 + .09 * sin(phi + 0.55) * strength);
                float scaleX = (float) (1.0 / sqrt(scaleY));
                pose.pushPose();
                pose.translate(left + w * .5, y, 0);
                pose.scale(scaleX, scaleY, 1);
                // Render strictly back-to-front with explicit Z separation (outer halo z=0, inner halo z=0.5, core text z=2.0)
                // plus `a * a` soft ramp so overlapping white halo glyphs NEVER flash opaque ahead of the colored glyph!
                double haloWeight = a * a * smooth(0.18, 0.72, a);
                double outerA = haloWeight * 0.095;
                double innerA = haloWeight * 0.19;
                if (outerA >= .024) {
                    pose.pushPose();
                    pose.translate(0, 0, -0.5f);
                    for (int k = 0; k < 8; k++) {
                        double ang = k * PI / 4.0;
                        g.drawString(font, ch, -w * .5f + (float) (cos(ang) * 1.02), (float) (sin(ang) * 1.02), ink(0xffffff, outerA), false);
                    }
                    pose.popPose();
                }
                if (innerA >= .024) {
                    pose.pushPose();
                    pose.translate(0, 0, 0.25f);
                    for (int k = 0; k < 8; k++) {
                        double ang = (k + 0.5) * PI / 4.0;
                        g.drawString(font, ch, -w * .5f + (float) (cos(ang) * 0.58), (float) (sin(ang) * 0.58), ink(0xffffff, innerA), false);
                    }
                    pose.popPose();
                    // Flush halo passes before drawing the core glyph so alpha blending always composites halo BEHIND text!
                    g.flush();
                }
                pose.pushPose();
                pose.translate(0, 0, 2.0f);
                g.drawString(font, ch, -w * .5f, 0, ink(MirageStory.INKS[caption], a), false);
                pose.popPose();
                pose.popPose();
            }
            left += w;
        }
        pose.popPose();
    }

    /** AAA Arc Resonance kinetic diagonal ice/ink streaks + 3D floating prismatic crystal shards! */
    private void atmosphere() {
        double alpha = smooth(0, .72, session);
        double motionClock = freezeCue > 0.5 ? floor(session * 0.0) + 12.64 : session;

        // 1. 3D Faceted Prismatic Silver-Ice & Obsidian-Ink Crystal Shards around flanks & dark hall perimeter
        if (dark > 0.25) {
            // Act 3 Abyssal Hall: 24 grand faceted silver-ice & obsidian shards drifting around the sanctuary perimeter
            for (int i = 0; i < 24; i++) {
                double ang = TAU * i / 24.0 + motionClock * (0.014 * ((i % 2 == 0) ? 1 : -1));
                double dist = 19.5 + (i % 4) * 6.8 + sin(i * 2.7) * 2.2;
                double sx = cos(ang) * dist;
                double sz = CENTRE + sin(ang) * dist;
                double sy = 2.6 + (i % 5) * 3.1 + sin(motionClock * 0.65 + i * 1.3) * 0.55;
                double len = 1.15 + (i % 4) * 0.52;
                double rad = len * (0.20 + (i % 3) * 0.045);
                boolean obsidian = (i % 3 == 0);
                int c = obsidian ? 0x101c2c : (i % 2 == 0 ? 0xd8f4ff : 0x4cebff);
                Matrix4f sm = at(sx, sy, sz)
                        .rotateY((float) (i * 1.1 + motionClock * 0.24 * (obsidian ? -1 : 1)))
                        .rotateZ((float) (0.38 + sin(i * 3.1) * 0.45))
                        .rotateX((float) (0.22 * cos(motionClock * 0.35 + i)));
                mesh.crystalShard(sm, len, rad, c, alpha * dark * 0.88, obsidian);
            }
        }
        double corrShardFade = 1.0 - smooth(212.0, 246.0, pz);
        if (corrShardFade > 0.01) {
            // Act 1 & Act 2 outer corridor flanks: smoothly fade out before Act 3 (ZERO sudden pop-out!)
            for (int i = 0; i < 14; i++) {
                double side = (i % 2 == 0) ? 1.0 : -1.0;
                double zSlot = floor((pz - 28 + i * 4.5) / 56.0) * 56.0 + (i * 4.0);
                zSlot += 56.0 * round((pz - zSlot) / 56.0);
                double fade = (1.0 - smooth(18, 32, abs(zSlot - pz))) * corrShardFade;
                if (fade < 0.02) continue;
                double sx = side * (9.5 + (i % 3) * 3.2);
                double sy = 1.8 + (i % 4) * 1.4 + sin(motionClock * 0.7 + i) * 0.35;
                double len = 0.75 + (i % 3) * 0.32;
                boolean obsidian = (i % 3 == 0);
                Matrix4f sm = at(sx, sy, zSlot)
                        .rotateY((float) (i * 1.7 + motionClock * 0.3))
                        .rotateZ((float) (side * 0.42));
                mesh.crystalShard(sm, len, len * 0.22, obsidian ? 0x162432 : 0xeef8ff, alpha * fade * 0.72, obsidian);
            }
        }

        // 2. Kinetic diagonal wind-swept silver-ice & charcoal-ink streaks (Arc Resonance speed aesthetic!)
        int streakMain = dark > 0.5 ? 0xb4ecff : 0x264456;
        int streakAccent = dark > 0.5 ? 0x4cebff : 0xffffff;
        for (int i = 0; i < 40; i++) {
            double u = motionClock * 0.085 + i * 0.618;
            u -= floor(u);
            double x = sin(41.31 * i) * (dark * 18 + 8.5) - u * 3.5;
            double z = floor((pz - 24 + i * 1.13) / 48) * 48 + ((i * 3.71) % 48);
            z += 48 * round((pz - z) / 48);
            double a = alpha * sin(PI * u) * (1 - smooth(14, 28, abs(z - pz))) * (dark > 0.5 ? 0.45 : 0.32);
            if (stage() == FIGHT) a *= smooth(9, 22, hypot(x, z - CENTRE));
            double y = 0.5 + (1.0 - u) * (6.2 + dark * 11.0);
            if (i % 3 == 0) {
                mesh.mote(x, y, z, 0.055 + 0.025 * (i % 2), streakAccent, a * 0.85);
            } else {
                mesh.streak(x, y, z, 0.22 + 0.14 * (i % 3), 0.024, i % 4 == 1 ? streakAccent : streakMain, a);
            }
        }
        if (stage() == POEM) {
            for (int i = 0; i < 4; i++) {
                double t = time - .22 * i;
                for (int j = 0; j < 18; j++) {
                    double u = clamp((t - 15.65 - .11 * j) / 6.8, 0, 1);
                    double x = SLOTS[i] + sin(6 * u + i) * (.25 + u * 1.8), z = CENTRE + cos(7 * u + i) * u * 1.8;
                    mesh.mote(x, 0.2 + 16 * u, z, 0.14, COLORS[i], sin(PI * u) * .52);
                }
            }
        }
    }

    /** Plan B: Minimalist Watercolor Ink Rift portal (pure ink bleed + outer mist veil + surface ink puddle, ZERO pixel blocks!). */
    private void gate() {
        double a = stage() == LEAVE ? 1 - smooth(0, .45, time) : smooth(0, 1, time);
        if (a < 0.004) return;
        double openW = 2.05 * (0.16 + 0.84 * a);
        // Layered watercolor ink pools on mirror floor right beneath the rift
        mesh.puddle(0, GATE, 2.95 * (0.45 + 0.55 * a), 0x2e6f8c, a * 0.68, 11.4);
        mesh.puddle(0, GATE, 1.75 * (0.45 + 0.55 * a), 0x5cc6dc, a * 0.52, 14.9);
        // Soft back-layered ink mist veil for gentle parallax + main organic ink tear
        mesh.portalOval(0, 3.25, GATE + 0.18, openW * 1.28, 3.35, a * 0.85, 0.0);
        mesh.portalOval(0, 3.25, GATE, openW, 2.95, a, 1.0);
        // Delicate drifting soft bokeh ink-mist motes (NO sharp geometry, NO square pixels!)
        for (int i = 0; i < 8; i++) {
            double u = (session * 0.16 + i * 0.125) % 1.0;
            double ang = i * 2.399 + session * 0.28;
            double mx = cos(ang) * (0.65 + 0.85 * sin(u * PI)) * (0.4 + 0.6 * a);
            double my = 0.85 + u * 4.8;
            double mz = GATE + sin(ang) * 0.35;
            mesh.mote(mx, my, mz, 0.09 + 0.04 * (i % 2), i % 2 == 0 ? 0x8ce8ff : 0x3b8ca8, a * sin(PI * u) * 0.42);
        }
    }

    /**
     * 100% Real-Combat-Parity Cutscene Shader Effects:
     * 1. Dual Backpack Ion Thruster Plumes (plasmaBeamShader Mode 3, anchored to loc_thruster_L/R)
     * 2. Floating Grimoire & Ground Cast Sigils (arcaneSigilShader Mode 0, anchored to loc_book_center)
     * 3. Authentic Combat Barrage Orbs (barrageOrbShader Mode 1 Golden Rings + Mode 2 Cyan Rotating Crystals)
     * 4. High-Voltage Electric Grapple Cable (ribbonTrailShader Mode 1, anchored to loc_grapple_hand -> player)
     */
    private void film() {
        double t = time;
        float timeSec = (float) session;
        flush();

        Camera camObj = mc().gameRenderer.getMainCamera();
        Vec3 camPos = camObj.getPosition();
        Vec3 camRight = new Vec3(camObj.getLeftVector()).scale(-1.0D);
        Vec3 camUp = new Vec3(camObj.getUpVector());

        // 0. Rear Shot 1: Mechanical Backpack Holographic Assembly & Lock-In Ring (0.55s - 1.38s)
        double assembleFade = window(t, 0.52, 1.38, 0.16);
        if (assembleFade > 0.01) {
            setScreenBlend();
            ShaderInstance sigilSh = WenJingShaders.arcaneSigilShader;
            Vec3 bp = MirageCamera.actor(t);
            double equipU = smooth(0.55, 1.15, t);
            double yawRad = toRadians(MirageCamera.actorYaw(t));
            Vec3 backDir = new Vec3(sin(yawRad), 0.0, -cos(yawRad));
            Vec3 anchor = (backpackPos != null ? backpackPos : bp.add(0, 1.24, 0).add(backDir.scale(0.24)))
                    .add(backDir.scale((1.0 - equipU) * 0.68))
                    .subtract(camPos);
            drawSigilQuad(sigilSh, anchor, camRight, camUp,
                    (float) (Mth.lerp(equipU, 0.92, 0.54)), timeSec * 3.4f, 0.0f, 1.05f, 0.0f,
                    0.06f, 0.90f, 1.0f, (float) (0.86 * assembleFade));
            // Crisp cyan lock-in flash pulse at exact mechanical lock timestamp (1.12s)!
            if (t >= 1.10 && t <= 1.48) {
                float u = (float) clamp((t - 1.10) / 0.38, 0.0, 1.0);
                drawSigilQuad(sigilSh, anchor, camRight, camUp,
                        Mth.lerp(u, 0.38f, 1.35f), -timeSec * 4.5f, u, 1.15f, 2.0f,
                        0.45f, 0.96f, 1.0f, 0.92f * (1.0f - u));
            }
        }

        // 1. Dual Backpack Ion Thruster Plumes (exact real combat plasmaBeamShader Mode 3!)
        // Ignites right at 1.18s while the rear camera is framed directly on WenJing's back!
        double packOn = smooth(1.18, 1.36, t);
        if (packOn > 0.01 && thrusterL != null && thrusterR != null) {
            double yawRad = toRadians(MirageCamera.actorYaw(t));
            Vec3 backDir = new Vec3(sin(yawRad), 0.0, -cos(yawRad));
            // Boost afterburner during ignition flash, dashes, aerial hover, grapple vault, and flying kick!
            double thrust = 0.28
                    + 0.45 * window(t, 1.20, 1.56, 0.10)
                    + 0.58 * window(t, 8.25, 10.25, 0.25)
                    + 0.48 * window(t, 12.25, 18.20, 0.25)
                    + 0.72 * window(t, 18.85, 19.65, 0.12)
                    + 0.72 * window(t, 20.75, 22.15, 0.15);
            thrust = clamp(thrust, 0.24, 1.0);
            Vec3 jetDir = backDir.scale(0.50 + 0.24 * thrust).add(0.0, -0.82, 0.0).normalize();
            double len = (0.72 + 0.64 * thrust) * packOn;
            float halfW = (float) (0.16 + 0.11 * thrust);
            float afterburner = (float) clamp(0.24 + thrust * 0.74, 0.0, 1.0);

            setScreenBlend();
            ShaderInstance beamSh = WenJingShaders.plasmaBeamShader;
            drawCrossedBeam(beamSh, thrusterL.subtract(camPos), thrusterL.add(jetDir.scale(len)).subtract(camPos),
                    halfW, timeSec, afterburner, 1.22f, 3.0f, 0.04f, 0.88f, 1.0f, (float) (0.96 * packOn));
            drawCrossedBeam(beamSh, thrusterR.subtract(camPos), thrusterR.add(jetDir.scale(len)).subtract(camPos),
                    halfW, timeSec + 0.35f, afterburner, 1.22f, 3.0f, 0.04f, 0.88f, 1.0f, (float) (0.96 * packOn));
        }

        // 2. Real Combat Spellbook Arcane Sigils blooming gently as grimoire glides to center during "吾名文镜"!
        double castSigil = window(t, 13.55, 18.15, 0.72);
        if (castSigil > 0.01) {
            setScreenBlend();
            ShaderInstance sigilSh = WenJingShaders.arcaneSigilShader;
            Vec3 bp = MirageCamera.actor(t);
            Vec3 bPos = (book != null ? book : bp.add(-0.35, 1.38, -0.62)).subtract(camPos);
            // Book front floating cyan arcane sigil (radius 0.72, Mode 0)
            drawSigilQuad(sigilSh, bPos, camRight, camUp,
                    (float) (0.72 * Mth.lerp(castSigil, 0.45, 1.0)), timeSec * 1.8f, 0.0f, 0.96f, 0.0f,
                    0.02f, 0.88f, 1.0f, (float) (0.78 * castSigil));
            // Ground cast arcane circle beneath WenJing (radius 3.4, Mode 0)
            Vec3 gPos = new Vec3(bp.x, FLOOR + 0.08, bp.z).subtract(camPos);
            drawSigilQuad(sigilSh, gPos, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                    (float) (3.4 * Mth.lerp(castSigil, 0.45, 1.0)), timeSec * 1.2f, 0.0f, 0.96f, 0.0f,
                    0.02f, 0.88f, 1.0f, (float) (0.78 * castSigil));
        }

        // 3. Real Combat Mode 1 (Golden Concentric Ring Orbs) & Mode 2 (Cyan Rotating Geometric Crystals) Barrage!
        if (t > 14.45 && t < 18.55) {
            Vec3 source = book != null ? book : MirageCamera.actor(14.55).add(-0.35, 1.38, -0.62);
            setScreenBlend();
            ShaderInstance orbSh = WenJingShaders.barrageOrbShader;
            for (int mode = 1; mode <= 2; mode++) {
                BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
                boolean any = false;
                for (int k = 0; k < 28; k++) {
                    int orbMode = (k % 3 == 0) ? 1 : 2;
                    if (orbMode != mode) continue;
                    int wave = k / 14;
                    int idx = k % 14;
                    double fireT = (wave == 0 ? 14.55 : 15.45) + idx * 0.055;
                    double dur = 1.85;
                    double ageSec = t - fireT;
                    if (ageSec <= 0.0 || ageSec >= dur) continue;
                    double u = ageSec / dur;
                    float birthEnv = (float) smooth(0.0, 0.20, ageSec);
                    float deathEnv = (float) (1.0 - smooth(dur - 0.36, dur, ageSec));
                    float env = birthEnv * deathEnv;
                    float scaleEnv = Mth.lerp(birthEnv, 0.25f, 1.0f) * Mth.lerp(deathEnv, 0.35f, 1.0f);

                    double spreadAngle = ((idx - 6.5) / 6.5) * 0.78 + (wave == 1 ? 0.14 : -0.14);
                    double sideX = sin(spreadAngle) * (3.6 + (idx % 3) * 1.15);
                    double arcY = 0.45 + ((idx * 3 + wave) % 4) * 0.52;
                    Vec3 pTarget = MirageCamera.player(fireT + 0.95).add(sideX, arcY, -2.6);
                    Vec3 p = source.lerp(pTarget, u).add(
                            sin(u * PI) * sideX * 0.32,
                            sin(u * PI) * (0.85 + (idx % 3) * 0.32),
                            0.0);

                    float rad = (mode == 1 ? 0.46f : 0.38f) * scaleEnv;
                    float spin = mode == 1 ? (timeSec * 1.8f + idx * 0.35f) : (timeSec * 3.4f + idx * 0.48f);
                    float r = mode == 1 ? 1.00f : 0.14f;
                    float g = mode == 1 ? 0.84f : 0.88f;
                    float b = mode == 1 ? 0.32f : 1.00f;
                    emitRotatingBillboard(bb, p.subtract(camPos), camRight, camUp, rad, spin, r, g, b, 0.92f * env);
                    any = true;
                }
                if (any) {
                    if (orbSh != null) {
                        WenJingShaders.setUniform(orbSh, "Time", timeSec);
                        WenJingShaders.setUniform(orbSh, "Intensity", 0.96f);
                        WenJingShaders.setUniform(orbSh, "Mode", (float) mode);
                        RenderSystem.setShader(() -> orbSh);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    }
                    MeshData meshData = bb.build();
                    if (meshData != null) BufferUploader.drawWithShader(meshData);
                }
            }
        }

        // 4. Real Combat High-Voltage Cyan Electric Grapple Cable (`grapple_vault`, 18.65s - 19.28s)
        if (t >= 18.65 && t <= 19.28) {
            Vec3 fromW = grappleHand != null ? grappleHand : MirageCamera.actor(t).add(-0.35, 1.35, -0.55);
            Vec3 targetW = MirageCamera.player(t).add(0.0, 1.05, 0.0);
            double extend = smooth(18.65, 18.80, t);
            Vec3 toW = fromW.lerp(targetW, extend);
            float cableA = (float) (0.94 * (1.0 - smooth(19.20, 19.28, t)));
            setScreenBlend();
            ShaderInstance ribSh = WenJingShaders.ribbonTrailShader;
            drawCrossedBeam(ribSh, fromW.subtract(camPos), toW.subtract(camPos),
                    0.22f, timeSec, 0.0f, 1.10f, 1.0f, 0.02f, 0.88f, 1.0f, cableA);
        }

        // 5. Sleek narrow `wenjing_ribbon_trail.fsh` (Mode 2.0) arcs ONLY on the 5 largest sweeping moves!
        renderSlashArcs(t, timeSec, camPos);

        RenderSystem.defaultBlendFunc();
    }

    /** Restrained, narrow WenJing ribbon arcs (`wenjing_ribbon_trail.fsh` Mode 2.0) ONLY on the 5 major sweeping moves. */
    private static void renderSlashArcs(double t, float timeSec, Vec3 camPos) {
        ShaderInstance ribSh = WenJingShaders.ribbonTrailShader;
        if (ribSh == null) return;
        // {start, dur, yOff, radius, halfW, tiltDeg, startAngDeg, sweepDeg, intensity, alpha}
        double[][] arcs = {
                { 2.88, 0.24, 1.28, 0.96, 0.085,  12.0,  -85.0,  175.0, 1.10, 0.78 }, // 旋肘 wide spinning elbow
                { 5.58, 0.28, 1.26, 1.18, 0.110,  18.0, -100.0,  200.0, 1.18, 0.86 }, // 旋风回旋踢 soaring roundhouse
                { 7.10, 0.28, 0.26, 1.25, 0.095,   2.0,  -90.0,  190.0, 1.12, 0.82 }, // 贴地扫堂腿 low floor sweep
                {14.08, 0.34, 1.38, 0.92, 0.075,  46.0,  -85.0,  145.0, 1.05, 0.74 }, // 挥臂召书 upward book summon
                {20.90, 0.28, 1.18, 1.22, 0.115,  24.0,  -95.0,  195.0, 1.20, 0.88 }, // 终结飞踢 flying kick finisher
        };
        setScreenBlend();
        for (double[] a : arcs) {
            double ageSec = t - a[0];
            if (ageSec <= 0.0 || ageSec >= a[1]) continue;
            float prog = (float) clamp(ageSec / a[1], 0.0, 1.0);
            Vec3 bp = MirageCamera.actor(t);
            double yawRad = toRadians(MirageCamera.actorYaw(t));
            Vec3 fwd = new Vec3(-sin(yawRad), 0, cos(yawRad));
            Vec3 rgt = new Vec3(-cos(yawRad), 0, -sin(yawRad));
            Vec3 center = bp.add(0, a[2], 0).add(fwd.scale(0.24)).subtract(camPos);

            double tilt = toRadians(a[5]);
            Vec3 uAxis = rgt.scale(cos(tilt)).add(0, sin(tilt), 0).normalize();
            Vec3 vAxis = fwd;

            double headDeg = a[6] + a[7] * (1.0 - pow(1.0 - prog, 2.2));
            double spanDeg = a[7] * (0.45 + 0.25 * sin(prog * PI));
            double tailDeg = headDeg - spanDeg;
            float rad = (float) (a[3] * (0.94 + 0.10 * prog));
            float hw = (float) a[4];
            float alpha = (float) (a[9] * smooth(0.0, 0.16, prog) * (1.0 - smooth(0.55, 1.0, prog)));

            drawRibbonArc(ribSh, center, uAxis, vAxis, rad, hw, tailDeg, headDeg, timeSec, (float) a[8], alpha);
        }
    }

    /** Renders a sleek narrow curved energy trail using WenJing's own `wenjing_ribbon_trail.fsh` (Mode 2.0). */
    private static void drawRibbonArc(ShaderInstance sh, Vec3 center, Vec3 uAxis, Vec3 vAxis,
                                      float radius, float halfW, double tailDeg, double headDeg,
                                      float timeSec, float intensity, float alpha) {
        if (alpha <= 0.02f) return;
        int segs = 20;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vec3 prevIn = null, prevOut = null;
        float prevU = 0f;
        for (int i = 0; i <= segs; i++) {
            float u = (float) i / segs; // 0 = tail -> 1 = tip
            double ang = toRadians(Mth.lerp(u, (float) tailDeg, (float) headDeg));
            Vec3 dir = uAxis.scale(cos(ang)).add(vAxis.scale(sin(ang)));
            Vec3 pIn = center.add(dir.scale(radius - halfW));
            Vec3 pOut = center.add(dir.scale(radius + halfW));
            if (i > 0) {
                buf.addVertex((float) prevIn.x, (float) prevIn.y, (float) prevIn.z).setUv(prevU, 0f).setColor(0.28f, 0.90f, 1.0f, alpha);
                buf.addVertex((float) prevOut.x, (float) prevOut.y, (float) prevOut.z).setUv(prevU, 1f).setColor(0.28f, 0.90f, 1.0f, alpha);
                buf.addVertex((float) pOut.x, (float) pOut.y, (float) pOut.z).setUv(u, 1f).setColor(0.28f, 0.90f, 1.0f, alpha);
                buf.addVertex((float) prevIn.x, (float) prevIn.y, (float) prevIn.z).setUv(prevU, 0f).setColor(0.28f, 0.90f, 1.0f, alpha);
                buf.addVertex((float) pOut.x, (float) pOut.y, (float) pOut.z).setUv(u, 1f).setColor(0.28f, 0.90f, 1.0f, alpha);
                buf.addVertex((float) pIn.x, (float) pIn.y, (float) pIn.z).setUv(u, 0f).setColor(0.28f, 0.90f, 1.0f, alpha);
            }
            prevIn = pIn;
            prevOut = pOut;
            prevU = u;
        }
        MeshData md = buf.build();
        if (md == null) return;
        WenJingShaders.setUniform(sh, "Time", timeSec);
        WenJingShaders.setUniform(sh, "Intensity", intensity);
        WenJingShaders.setUniform(sh, "Mode", 2.0f);
        RenderSystem.setShader(() -> sh);
        BufferUploader.drawWithShader(md);
    }

    private static void setScreenBlend() {
        RenderSystem.blendFuncSeparate(
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static void emitRotatingBillboard(BufferBuilder buf, Vec3 center, Vec3 camRight, Vec3 camUp,
                                              float rad, float spinRad, float r, float g, float b, float a) {
        float c = Mth.cos(spinRad), s = Mth.sin(spinRad);
        Vec3 u = camRight.scale(c * rad).add(camUp.scale(s * rad));
        Vec3 v = camRight.scale(-s * rad).add(camUp.scale(c * rad));
        emitTriQuad(buf, center.subtract(u).subtract(v), center.add(u).subtract(v),
                center.add(u).add(v), center.subtract(u).add(v), r, g, b, a);
    }

    private static void drawSigilQuad(ShaderInstance sh, Vec3 center, Vec3 uAxis, Vec3 vAxis, float rad,
                                      float timeSec, float progress, float intensity, float mode,
                                      float r, float g, float b, float a) {
        if (a <= 0.01f) return;
        if (sh != null) {
            WenJingShaders.setUniform(sh, "Time", timeSec);
            WenJingShaders.setUniform(sh, "Progress", progress);
            WenJingShaders.setUniform(sh, "Intensity", intensity);
            WenJingShaders.setUniform(sh, "Mode", mode);
            RenderSystem.setShader(() -> sh);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        Vec3 u = uAxis.scale(rad), v = vAxis.scale(rad);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitTriQuad(buf, center.subtract(u).subtract(v), center.add(u).subtract(v),
                center.add(u).add(v), center.subtract(u).add(v), r, g, b, a);
        MeshData md = buf.build();
        if (md != null) BufferUploader.drawWithShader(md);
    }

    private static void drawCrossedBeam(ShaderInstance sh, Vec3 a, Vec3 b, float halfW,
                                        float timeSec, float progress, float intensity, float mode,
                                        float r, float g, float bl, float al) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1e-6 || al <= 0.01f) return;
        if (sh != null) {
            WenJingShaders.setUniform(sh, "Time", timeSec);
            WenJingShaders.setUniform(sh, "Progress", progress);
            WenJingShaders.setUniform(sh, "Intensity", intensity);
            WenJingShaders.setUniform(sh, "Mode", mode);
            RenderSystem.setShader(() -> sh);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        Vec3 n = dir.normalize();
        Vec3 ref = Math.abs(n.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u0 = n.cross(ref).normalize();
        Vec3 v0 = n.cross(u0).normalize();
        float planeA = al * 0.78f;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < 3; i++) {
            float ang = i * (Mth.PI / 3.0F);
            Vec3 side = u0.scale(Mth.cos(ang) * halfW).add(v0.scale(Mth.sin(ang) * halfW));
            emitTriQuad(buf, a.subtract(side), b.subtract(side), b.add(side), a.add(side), r, g, bl, planeA);
        }
        MeshData md = buf.build();
        if (md != null) BufferUploader.drawWithShader(md);
    }

    private static void emitTriQuad(BufferBuilder buf, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                                    float r, float g, float b, float a) {
        buf.addVertex((float) p0.x, (float) p0.y, (float) p0.z).setUv(0f, 0f).setColor(r, g, b, a);
        buf.addVertex((float) p1.x, (float) p1.y, (float) p1.z).setUv(1f, 0f).setColor(r, g, b, a);
        buf.addVertex((float) p2.x, (float) p2.y, (float) p2.z).setUv(1f, 1f).setColor(r, g, b, a);
        buf.addVertex((float) p0.x, (float) p0.y, (float) p0.z).setUv(0f, 0f).setColor(r, g, b, a);
        buf.addVertex((float) p2.x, (float) p2.y, (float) p2.z).setUv(1f, 1f).setColor(r, g, b, a);
        buf.addVertex((float) p3.x, (float) p3.y, (float) p3.z).setUv(0f, 1f).setColor(r, g, b, a);
    }

    private void porcelain() {
        shards.removeIf(s -> (session - s.born) * 20 > s.life);
        for (Shard s : shards) {
            double tick = (session - s.born) * 20;
            double travel = (1 - pow(.97, tick)) / .03;
            double height = .08 + (s.vy + .055 * .97 / .03) * travel - .055 * tick / .03;
            double a = window(tick, 0, s.life, 3);
            double u = clamp(-height * .64, 0, 1);
            if (u >= 1 || a <= 0) continue;
            double x = s.x + s.vx * travel * (1 - u), z = s.z + s.vz * travel * (1 - u);
            // Soft organic watercolor ice-bloom ripple instead of harsh flat rectangular floor slab!
            if (tick < 7) mesh.puddle(s.x, s.z, 0.78 * (0.45 + 0.55 * (tick / 7.0)), 0x76e8ff, window(tick, 0, 7, 1.5) * 0.42, s.seed * 13.0);
            uniform("MirageShard", s.x, s.z, s.seed * 17, s.mark ? 1 : 0);
            if (height > 0) {
                Matrix4f tile = at(x, height + .14, z).rotateY((float) (s.seed * TAU)).rotateX((float) (tick * .19)).rotateZ((float) (tick * .08));
                mesh.mode = EDGE;
                mesh.box(tile, 0, 0, 0, .63, .33, .59, 0xf0f6fe, a * .88);
                mesh.mode = LIGHT;
                for (int side : new int[]{-1, 1}) {
                    mesh.box(tile, 0, .158, side * .29, .65, .026, .023, 0xb9f7ff, a);
                    mesh.box(tile, side * .31, .158, 0, .023, .026, .59, 0xb9f7ff, a);
                }
            } else {
                mesh.mode = LIGHT;
                for (int j = 0; j < 4; j++) {
                    mesh.box(at(x + .31 * sin(j * 7) * (1 - u), .058 + .18 * sin(PI * u), z + .33 * cos(j * 7) * (1 - u)).rotateY(j).rotateZ((float) u),
                            0, 0, 0, .26, .043, .19, 0x73d4e8, a * (1 - u));
                }
            }
            flush();
        }
    }
}
