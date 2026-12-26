package com.plumejade.lensouls.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.boss.BossToughnessClientCache;
import com.plumejade.lensouls.boss.ToughnessEntry;
import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.DataPackLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.network.TargetHudSubscribePacket;
import com.plumejade.lensouls.network.TargetHudSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Target readout and separately clipped effect tray. */
public final class EntityInfoHudOverlay {

    private static final double MAX_RAY_RANGE = 32.0;
    private static final float LINGER_SECONDS = 0.80f;
    private static final float FADE_IN_SPEED = 8.0f;
    private static final float FADE_OUT_SPEED = 3.2f;

    private static final ResourceLocation ARMOR_SPRITE =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "hud/target_shield");
    private static final ResourceLocation ARMOR_TOUGHNESS_SPRITE =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "hud/target_diamond");

    private static final ElementDamage[] DISPLAY_ELEMENTS = {
            ElementDamage.FIRE, ElementDamage.WATER, ElementDamage.EARTH, ElementDamage.ENDER
    };

    // ── 运行时动画与目标状态 ──
    @Nullable
    private static WeakReference<LivingEntity> trackedRef;
    private static int trackedEntityId = -1;
    private static int subscribedEntityId = -1;
    private static float lingerRemaining = 0f;
    private static float hudAlpha = 0f;
    private static float slideProgress = 0f;

    private static float displayHpRatio = 1f;
    private static float ghostHpRatio = 1f;
    private static float ghostHpHold = 0f;
    private static float lastRawHp = -1f;
    private static float hpHurtFlash = 0f;

    private static float displayToughRatio = 1f;
    private static float ghostToughRatio = 1f;
    private static float lastRawTough = -1f;
    private static float toughHurtFlash = 0f;

    private static long lastFrameNanos = 0L;
    private static Readout current = new Readout();
    private static Readout previous;
    private static float frameDt, rowProgress;
    private static double animationTime;

    private EntityInfoHudOverlay() {}

    public static void reset() {
        trackedRef = null;
        trackedEntityId = -1;
        subscribedEntityId = -1;
        lingerRemaining = 0f;
        hudAlpha = 0f;
        slideProgress = 0f;
        lastRawHp = -1f;
        lastRawTough = -1f;
        lastFrameNanos = 0L;
        current = new Readout();
        previous = null;
        rowProgress = 0;
        animationTime = 0;
        TargetHudClientCache.clear();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui
                || mc.getDebugOverlay().showDebugScreen()
                || com.plumejade.lensouls.jicanggui.client.arena.ArenaCutsceneClient.isCutsceneActive()
                || com.plumejade.lensouls.wenjing.mirage.client.MirageClient.isCinematicHudHidden()) {
            updateSubscription(-1);
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Mth.clamp((now - lastFrameNanos) / 1.0e9f, 0.001f, 0.1f);
        lastFrameNanos = now;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);

        // 1. 射线拾取当前注视的生物
        LivingEntity looked = pickLookedEntity(mc, partialTick);
        if (looked != null) {
            if (looked.getId() != trackedEntityId) {
                switchTarget(looked);
            } else if (trackedRef == null || trackedRef.get() != looked) {
                switchTarget(looked);
            }
            lingerRemaining = LINGER_SECONDS;
        } else {
            lingerRemaining = Math.max(0f, lingerRemaining - dt);
        }

        LivingEntity target = trackedRef != null ? trackedRef.get() : null;
        boolean targetAlive = target != null && !target.isRemoved() && target.isAlive()
                && target.level() == mc.level;
        boolean shouldShow = targetAlive && (looked != null || lingerRemaining > 0f);

        if (shouldShow) {
            hudAlpha = Math.min(1f, hudAlpha + dt * FADE_IN_SPEED);
            slideProgress = Math.min(1f, slideProgress + dt * FADE_IN_SPEED);
            updateSubscription(target.getId());
        } else {
            // 目标死亡时略快收起，视线移开时柔和淡出
            float speed = targetAlive ? FADE_OUT_SPEED : FADE_OUT_SPEED * 1.6f;
            hudAlpha = Math.max(0f, hudAlpha - dt * speed);
            slideProgress = Math.max(0f, slideProgress - dt * speed);
            if (hudAlpha <= 0.004f) {
                trackedRef = null;
                trackedEntityId = -1;
                updateSubscription(-1);
                return;
            }
        }

        if (target == null) return;
        frameDt = dt;
        animationTime += dt;

        // 2. 收集数据（优先使用服务端单目标快照，未到达前平滑兜底客户端实体属性）
        TargetHudClientCache.Snapshot snap = TargetHudClientCache.getForEntity(target.getId());
        float hp = snap != null ? snap.health() : target.getHealth();
        float maxHp = Math.max(0.001f, snap != null ? snap.maxHealth() : target.getMaxHealth());
        hp = Mth.clamp(hp, 0f, maxHp);

        float armor = snap != null ? snap.armor() : (float) target.getAttributeValue(Attributes.ARMOR);
        float armorTough = snap != null ? snap.armorToughness()
                : (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);

        ToughnessEntry bossTough = BossToughnessClientCache.find(target.getId());
        boolean hasBossTough = bossTough != null && bossTough.requiredHits() > 0;
        float toughMax = hasBossTough ? bossTough.requiredHits() : 0f;
        float toughCur = hasBossTough
                ? Mth.clamp(toughMax * (1f - bossTough.progress()), 0f, toughMax)
                : 0f;

        // 血条与韧性条丝滑动画更新
        updateBarAnimations(dt, hp, maxHp, hasBossTough, toughCur, toughMax);

        boolean newTarget = current.name == null;
        current.update(target, snap, hp, maxHp, armor, armorTough, toughCur, toughMax,
                hasBossTough && bossTough.invincible(), dt);
        float blend = previous == null ? 1 : smooth(current.age / 0.11f);
        if (blend >= 1) previous = null;
        float goal = hasBossTough || armor > 0.05f || armorTough > 0.05f ? 1 : 0;
        rowProgress = newTarget && previous == null ? goal : stepTo(rowProgress, goal, dt / 0.15f);
        float topH = 30 + smooth(rowProgress) * 10;
        GuiGraphics g = event.getGuiGraphics();
        int inset = Math.min(8, g.guiWidth() / 80);
        int budget = Math.min(228, (int) (g.guiWidth() * 0.265) - inset);
        int width = Math.max(176, budget);
        float scale = Math.min(budget / (float) width, g.guiHeight() / 378f);
        float alpha = smooth(hudAlpha);
        if (scale <= 0 || alpha < 0.02f) return;
        float bottom = (g.guiHeight() * 0.415f - inset) / scale;
        g.flush();
        g.pose().pushPose();
        try {
            g.pose().translate(inset * smooth(slideProgress), inset, 0);
            g.pose().scale(scale, scale, 1);
            drawPanelQuad(g, 0, 0, width, topH, 6, alpha, 1 - smooth(current.age / 0.32f));
            if (previous != null) previous.draw(g, mc.font, width, topH, bottom,
                    (float) animationTime, alpha * (1 - blend));
            current.draw(g, mc.font, width, topH, bottom, (float) animationTime, alpha * blend);
        } finally {
            g.pose().popPose();
        }
    }

    private static final class Readout {
        Component name;
        final float[] activityCodes = new float[4], weaknessCodes = new float[4];
        List<ActivityItem> activities = List.of();
        List<ElementDamage> weaknesses = List.of();
        final EffectTray tray = new EffectTray();
        float hp, hpTrail, hit, poise, poiseTrail, impact, immunity, emptyAge = -1, rim;
        float armorAlpha, resistAlpha, poiseAlpha, age;
        float lastHp = -1, lastMax, lastPoise = -1, lastLimit, lastArmor, lastResist;
        String health = "", toughness = "", defense = "", resistance = "";
        boolean blindHp;
        int nextRefresh;

        private static final String[] GLITCH_HP_TEXTS = {
                "??? / ???", "ERR / ???", "##? / ?##", "??# / ???", "N-02 / ???", "??? / ##?"
        };

        private static boolean isBlindTarget(LivingEntity target) {
            if (target instanceof com.plumejade.lensouls.entity.Level2StaffBossEntity staff) {
                return staff.getPhase() >= 2;
            }
            return target instanceof com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity;
        }

        void update(LivingEntity target, TargetHudClientCache.Snapshot snap, float value, float max,
                    float armor, float resist, float remaining, float limit, boolean immune, float dt) {
            boolean first = name == null;
            age += dt;
            if (first || target.tickCount >= nextRefresh) {
                nextRefresh = target.tickCount + 10;
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
                activities = collectActivities(id);
                weaknesses = collectWeaknesses(id);
                for (int i = 0; i < 4; i++) {
                    activityCodes[i] = i < activities.size() ? elemCode(activities.get(i).element()) : 0;
                    weaknessCodes[i] = i < weaknesses.size() ? elemCode(weaknesses.get(i)) : 0;
                }
            }
            name = target.getDisplayName();
            blindHp = isBlindTarget(target);
            if (blindHp) {
                int idx = Math.floorMod((int) Math.floor(animationTime * 14.0), GLITCH_HP_TEXTS.length);
                health = GLITCH_HP_TEXTS[idx];
                lastHp = -1f;
                lastMax = -1f;
            } else if (lastHp != value || lastMax != max) {
                health = formatPair(value, max);
                lastHp = value;
                lastMax = max;
            }
            hp = displayHpRatio;
            hpTrail = ghostHpRatio;
            hit = hpHurtFlash;
            boolean hasPoise = limit > 0;
            if (hasPoise) {
                if (remaining != lastPoise || limit != lastLimit) toughness = formatPair(remaining, limit);
                if (remaining <= 0 && lastPoise != 0) {
                    // Never replay a breaking hit on acquisition.
                    emptyAge = lastPoise > 0 ? 0 : 1.6f;
                } else if (emptyAge >= 0) {
                    emptyAge += dt;
                }
                rim = remaining <= 0 ? 1 : Math.max(0, rim - dt / 0.18f);
                if (rim == 0) emptyAge = -1;
                float goal = immune && remaining > 0 ? 1f : 0f;
                immunity = lastPoise < 0 || remaining <= 0 ? goal : stepTo(immunity, goal, dt / 0.12f);
                lastPoise = remaining;
                lastLimit = limit;
                poise = displayToughRatio;
                poiseTrail = ghostToughRatio;
                impact = toughHurtFlash;
            } else {
                lastPoise = -1;
            }
            if (armor > 0.05f && armor != lastArmor) defense = formatNumber(armor);
            if (resist > 0.05f && resist != lastResist) resistance = formatNumber(resist);
            lastArmor = armor;
            lastResist = resist;
            float step = first ? 1f : dt / 0.15f;
            armorAlpha = stepTo(armorAlpha, armor > 0.05f ? 1 : 0, step);
            resistAlpha = stepTo(resistAlpha, resist > 0.05f ? 1 : 0, step);
            poiseAlpha = stepTo(poiseAlpha, hasPoise ? 1 : 0, step);
            tray.update(snap, dt);
        }

        void draw(GuiGraphics g, Font font, int width, float topH, float bottom, float time, float alpha) {
            int opacity = Math.round(alpha * 255);
            if (opacity < 5) return;
            boolean square = !activities.isEmpty() || !weaknesses.isEmpty();
            float size = topH - 10;
            if (square) {
                g.flush();
                drawElementSquare(g, 5, 5, size, time, activityCodes, weaknessCodes, activities.size(), weaknesses.size(), alpha);
                g.pose().pushPose();
                g.pose().translate(5, 5, 0);
                g.pose().scale(size / 30, size / 30, 1);
                drawActivityLevels(g, font, 0, 0, 30, activities, !weaknesses.isEmpty(), opacity);
                g.pose().popPose();
            }
            float left = square ? size + 11 : 6;
            int w = width - (square ? 41 : 6) - 7;
            g.pose().pushPose();
            g.pose().translate(left, 0, 0);
            g.pose().scale((width - left - 7) / w, 1, 1);
            drawHarmonicText(g, font, name, 0, 4, w, 10, 1, (opacity << 24) | 0xF4F7FC, age);
            g.flush();
            if (blindHp) {
                // 二阶段真身与假身盲打伪装：血条进度乱跳 + 微幅抖动，无法读出真实血量或区分真假身
                double tick = Math.floor(time * 16.0);
                float fakeHp = 0.14f + 0.80f * (float) Math.abs(Math.sin(tick * 12.9898 + 1.37) * 43758.5453 % 1.0);
                float fakeTrail = Mth.clamp(fakeHp + 0.16f * (float) Math.abs(Math.cos(tick * 7.13)), 0.0f, 1.0f);
                float gx = (float) Math.sin(time * 63.0) * 1.4f;
                float gy = (float) Math.cos(time * 47.0) * 0.7f;
                drawBarQuad(g, gx, 15 + gy, w, 10, time, fakeHp, fakeTrail, 0, hit * 0.35f, alpha, -1, 0);
                drawCenteredScaledText(g, font, health, Math.round(gx), 15 + Math.round(gy), w, 10, 0.78f, (opacity << 24) | 0xFF9EA8);
            } else {
                drawBarQuad(g, 0, 15, w, 10, time, hp, hpTrail, 0, hit, alpha, -1, 0);
                drawCenteredScaledText(g, font, health, 0, 15, w, 10, 0.78f, (opacity << 24) | 0xFFFFFF);
            }

            float row = smooth((topH - 30) / 10);
            float poiseShow = smooth(poiseAlpha);
            float barAlpha = alpha * row * poiseShow;
            int barWidth = w / 2;
            g.pose().pushPose();
            g.pose().translate(0, 28 - 3 * (1 - row), 0);
            if (barAlpha >= 0.02f) {
                g.flush();
                drawBarQuad(g, 0, 0, barWidth, 8, time, poise, poiseTrail,
                        1 + 2 * smooth(immunity), impact, barAlpha, emptyAge, smooth(rim));
                drawCenteredScaledText(g, font, toughness, 0, 0, barWidth, 8, 0.72f,
                        (Math.round(barAlpha * 255) << 24) | 0xF1F4FB);
            }
            float statX = (barWidth + 5) * poiseShow;
            float armorShow = smooth(armorAlpha), resistShow = smooth(resistAlpha);
            float secondX = statWidth(font, defense) * armorShow;
            float total = Math.max(armorShow > 0 ? statWidth(font, defense) : 0,
                    secondX + (resistShow > 0 ? statWidth(font, resistance) : 0));
            if (total > 0 && row > 0) {
                float fit = Math.min(1f, (w - statX) / total);
                g.pose().translate(statX, (1 - fit) * 4, 0);
                g.pose().scale(fit, fit, 1);
                drawStat(g, font, defense, ARMOR_SPRITE, 0, alpha * row, armorShow, 0xCCDCEB);
                drawStat(g, font, resistance, ARMOR_TOUGHNESS_SPRITE, secondX, alpha * row, resistShow, 0xD4CDEA);
            }
            g.pose().popPose();
            g.pose().popPose();
            tray.draw(g, font, width, topH + 5, bottom, alpha);
        }
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float stepTo(float from, float to, float step) {
        return from + Mth.clamp(to - from, -step, step);
    }

    private static int statWidth(Font font, String text) {
        return text.isEmpty() ? 0 : 14 + (int) Math.ceil(font.width(text) * 0.8f);
    }

    private static void drawStat(GuiGraphics g, Font font, String text, ResourceLocation sprite,
                                 float x, float alpha, float show, int rgb) {
        int opacity = Math.round(255 * alpha * show);
        if (text.isEmpty() || opacity < 5) return;
        g.flush();
        g.pose().pushPose();
        g.pose().translate(x, 2 * (1 - show), 0);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, opacity / 255f);
        g.blitSprite(sprite, 0, 0, 8, 8);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        drawScaledString(g, font, text, 10, 0.8f, 0.8f, (opacity << 24) | rgb);
        g.pose().popPose();
    }

    // GuiGraphics in 1.21.1 takes absolute GUI coordinates for scissors.
    private static void clip(GuiGraphics g, int x, int y, int right, int bottom) {
        Matrix4f m = g.pose().last().pose();
        g.enableScissor(Mth.floor(m.m30() + m.m00() * x), Mth.floor(m.m31() + m.m11() * y),
                Mth.ceil(m.m30() + m.m00() * right), Mth.ceil(m.m31() + m.m11() * bottom));
    }

    private static final class EffectRow {
        Component label;
        String duration = "";
        int rgb, amplifier = -1, seconds = -2, slot = -1;
        float x, y, opacity, travel;
        double expires;
        boolean active;

        void assign(TargetHudSyncPacket.EffectEntry entry, MobEffect effect, int index, double now) {
            if (slot < 0) {
                x = index & 1;
                y = index / 2;
            }
            active = true;
            slot = index;
            if (label == null || amplifier != entry.amplifier()) {
                amplifier = entry.amplifier();
                label = Component.translatable(effect.getDescriptionId()).append(" " + toRoman(amplifier + 1));
                rgb = switch (effect.getCategory()) {
                    case HARMFUL -> 0xFF9385;
                    case BENEFICIAL -> 0xA4E7B9;
                    default -> 0xB8E0FA;
                };
            }
            expires = entry.durationTicks() < 0 ? -1 : now + entry.durationTicks() / 20.0;
        }
    }

    private static final class EffectTray {
        final Map<ResourceLocation, EffectRow> rows = new LinkedHashMap<>();
        TargetHudClientCache.Snapshot last;
        double clock;
        float visibility, height, scroll, phase;
        int count;

        void update(TargetHudClientCache.Snapshot snap, float dt) {
            clock += dt;
            if (last != snap) {
                last = snap;
                for (EffectRow r : rows.values()) r.active = false;
                count = 0;
                if (snap != null) {
                    double received = clock - (System.nanoTime() - snap.receivedNanos()) * 1e-9;
                    for (var entry : snap.effects()) {
                        MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(entry.effectId());
                        if (effect == null) continue;
                        rows.computeIfAbsent(entry.effectId(), id -> new EffectRow())
                                .assign(entry, effect, count++, received);
                    }
                }
            }
            visibility = stepTo(visibility, count > 0 ? 1 : 0, dt / 0.16f);
            float target = 8 + ((count + 1) / 2) * 10;
            float lerp = 1 - (float) Math.exp(-dt * 24);
            height = height == 0 ? target : Mth.lerp(lerp, height, target);
            if (Math.abs(height - target) < 0.01f) height = target;
            for (var it = rows.values().iterator(); it.hasNext();) {
                EffectRow r = it.next();
                r.opacity = stepTo(r.opacity, r.active ? 1 : 0, dt / 0.12f);
                if (!r.active && r.opacity == 0) {
                    it.remove();
                    continue;
                }
                r.x = Mth.lerp(lerp, r.x, r.slot & 1);
                r.y = Mth.lerp(lerp, r.y, r.slot / 2);
                int seconds = r.expires < 0 ? -1 : (int) Math.max(0, r.expires - clock);
                if (seconds != r.seconds) {
                    r.seconds = seconds;
                    r.duration = formatDuration(seconds * 20);
                }
            }
            if (visibility == 0) height = scroll = phase = 0;
        }

        void draw(GuiGraphics g, Font font, int width, float y, float bottom, float alpha) {
            float show = smooth(visibility);
            float h = Math.min(bottom - y, height * show);
            if (h <= 1 || alpha * show < 0.02f) return;
            g.flush();
            drawPanelQuad(g, 0, y, width, h, 0, alpha * show, 0);
            if (h <= 8) return;
            float content = ((count + 1) / 2) * 10;
            float overflow = Math.max(0, content - (h - 8));
            float dt = this == current.tray ? frameDt : 0;
            if (overflow > 0 && show == 1) phase += dt * Math.min(1.15f, 22 / (overflow + 18));
            scroll = Mth.lerp(1 - (float) Math.exp(-dt * 19), scroll,
                    overflow * (0.5f - 0.5f * (float) Math.cos(phase)));
            g.pose().pushPose();
            g.pose().translate(0, y + 4, 0);
            int colW = (width - 22) / 2;
            int clipH = Mth.ceil(h - 8);
            clip(g, 5, 0, width - 5, clipH);
            for (EffectRow r : rows.values()) {
                float opacity = smooth(r.opacity);
                float line = r.y * 10 - scroll + 1.5f + (1 - opacity) * 2;
                int a = Math.round(255 * alpha * show * opacity);
                if (line < -9 || line >= clipH || a < 5) continue;
                float left = 6 + r.x * (colW + 8);
                float durationW = font.width(r.duration) * 0.72f;
                float available = colW - durationW - 4;
                float excess = font.width(r.label) * 0.72f - available;
                drawScaledString(g, font, r.duration, left + colW - durationW, line,
                        0.72f, (a << 24) | 0xBCC7D3);
                float shift = 0;
                if (excess > 0) {
                    r.travel += dt * Math.min(1.55f, 28 / (excess + 16));
                    shift = excess * (0.5f - 0.5f * (float) Math.cos(r.travel));
                    clip(g, Mth.floor(left), 0, Mth.ceil(left + available), clipH);
                }
                g.pose().pushPose();
                g.pose().translate(left - shift, line, 0);
                g.pose().scale(0.72f, 0.72f, 1);
                g.drawString(font, r.label, 0, 0, (a << 24) | r.rgb, true);
                g.pose().popPose();
                if (excess > 0) g.disableScissor();
            }
            g.disableScissor();
            if (overflow > 0 && show == 1) {
                float track = h - 8;
                float thumb = Math.min(track, Math.max(6, track * track / content));
                float pixel = 1f / ((float) Minecraft.getInstance().getWindow().getGuiScale() * g.pose().last().pose().m00());
                g.pose().translate(width - 3, (track - thumb) * Mth.clamp(scroll / overflow, 0, 1), 0);
                g.pose().scale(pixel, thumb, 1);
                g.fill(0, 0, 1, 1, (Math.round(alpha * 165) << 24) | 0xCCD7E6);
            }
            g.pose().popPose();
        }
    }

    private static void drawActivityLevels(GuiGraphics g, Font font, int sqX, int sqY, int sqSize,
                                           List<ActivityItem> activities, boolean hasWeakness, int alphaByte) {
        int n = Math.min(4, activities.size());
        float scale;
        if (!hasWeakness) {
            scale = n == 1 ? 1.05f : (n == 2 ? 0.90f : 0.76f);
        } else {
            scale = n == 1 ? 0.92f : (n == 2 ? 0.76f : (n == 3 ? 0.66f : 0.60f));
        }

        int white = (alphaByte << 24) | 0xFFFFFF;
        int outlineAlpha = Math.max(4, Math.round((alphaByte / 255f) * 230f));
        int outline = (outlineAlpha << 24) | 0x0A0C12;

        for (int i = 0; i < n; i++) {
            float cx, cy;
            if (hasWeakness) {
                float tMid = (i + 0.5f) / n;
                float diagX = tMid;
                float diagY = 1.0f - tMid;
                float frac = n == 1 ? 0.54f : (n == 2 ? 0.62f : (n == 3 ? 0.69f : 0.73f));
                cx = sqX + sqSize * (diagX * frac);
                cy = sqY + sqSize * (diagY * frac);
            } else {
                if (n == 1) {
                    cx = sqX + sqSize * 0.50f;
                    cy = sqY + sqSize * 0.50f;
                } else if (n == 2) {
                    cx = sqX + sqSize * (i == 0 ? 0.25f : 0.75f);
                    cy = sqY + sqSize * 0.50f;
                } else if (n == 3) {
                    if (i == 0) {
                        cx = sqX + sqSize * 0.20f;
                        cy = sqY + sqSize * 0.30f;
                    } else if (i == 1) {
                        cx = sqX + sqSize * 0.50f;
                        cy = sqY + sqSize * 0.67f;
                    } else {
                        cx = sqX + sqSize * 0.80f;
                        cy = sqY + sqSize * 0.30f;
                    }
                } else {
                    cx = sqX + sqSize * ((i & 1) == 0 ? 0.25f : 0.75f);
                    cy = sqY + sqSize * ((i < 2) ? 0.25f : 0.75f);
                }
            }

            String num = activities.get(i).level();
            float w = font.width(num) * scale;
            float h = font.lineHeight * scale;
            float tx = cx - w * 0.5f;
            float ty = cy - h * 0.5f + 0.5f;

            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(tx, ty, 0f);
            pose.scale(scale, scale, 1f);
            // 4 向 1px 暗色描边，确保在炽亮火/土/水/末影着色器上依然清晰锐利
            g.drawString(font, num, -1, 0, outline, false);
            g.drawString(font, num, 1, 0, outline, false);
            g.drawString(font, num, 0, -1, outline, false);
            g.drawString(font, num, 0, 1, outline, false);
            g.drawString(font, num, 0, 0, white, false);
            pose.popPose();
        }
    }

    // ==================== 着色器 Quad 绘制 ====================

    private static void drawPanelQuad(GuiGraphics g, float x, float y, float w, float h,
                                      float chamfer, float alpha, float focus) {
        ShaderInstance shader = EntityHudShaders.panelShader;
        if (shader == null) {
            int bg = (Math.round(alpha * 200f) << 24) | 0x0E121A;
            g.fill((int) x, (int) y, (int) (x + w), (int) (y + h), bg);
            return;
        }
        EntityHudShaders.setVec2(shader, "HudPanelSize", w, h);
        EntityHudShaders.setFloat(shader, "HudFocus", focus);
        EntityHudShaders.setFloat(shader, "HudChamfer", chamfer);
        EntityHudShaders.setFloat(shader, "HudAlpha", alpha);
        drawTexturedShaderQuad(g, shader, x, y, x + w, y + h);
    }

    private static void drawBarQuad(GuiGraphics g, float x, float y, float w, float h,
                                    float timeSec, float fillRatio, float ghostRatio,
                                    float mode, float hurtFlash, float alpha, float emptyAge, float rim) {
        ShaderInstance shader = EntityHudShaders.barShader;
        if (shader == null) {
            int bg = (Math.round(alpha * 200f) << 24) | 0x101218;
            int fg = (Math.round(alpha * 235f) << 24) | (mode < 0.5f ? 0xD82030 : mode > 2.5f ? 0x994BEA : 0x168AE5);
            g.fill((int) x, (int) y, (int) (x + w), (int) (y + h), bg);
            g.fill((int) x, (int) y, (int) (x + w * fillRatio), (int) (y + h), fg);
            return;
        }
        EntityHudShaders.setFloat(shader, "HudTime", timeSec);
        EntityHudShaders.setFloat(shader, "HudFillRatio", Mth.clamp(fillRatio, 0f, 1f));
        EntityHudShaders.setFloat(shader, "HudGhostRatio", Mth.clamp(ghostRatio, 0f, 1f));
        EntityHudShaders.setFloat(shader, "HudEmptyAge", emptyAge);
        EntityHudShaders.setFloat(shader, "HudRim", rim);
        EntityHudShaders.setFloat(shader, "HudBarMode", mode);
        EntityHudShaders.setFloat(shader, "HudHurtFlash", Mth.clamp(hurtFlash, 0f, 1f));
        EntityHudShaders.setVec2(shader, "HudBarSize", w, h);
        EntityHudShaders.setFloat(shader, "HudAlpha", alpha);
        drawTexturedShaderQuad(g, shader, x, y, x + w, y + h);
    }

    private static void drawElementSquare(GuiGraphics g, float x, float y, float size, float timeSec,
                                          float[] aArr, float[] wArr, int acts, int weaks, float alpha) {
        ShaderInstance shader = EntityHudShaders.elementShader;
        if (shader == null) {
            int bg = (Math.round(alpha * 210f) << 24) | 0x1A202C;
            g.fill((int) x, (int) y, (int) (x + size), (int) (y + size), bg);
            return;
        }
        EntityHudShaders.setFloat(shader, "HudTime", timeSec);
        EntityHudShaders.setVec2(shader, "HudBoxSize", size, size);
        EntityHudShaders.setFloat(shader, "HudActCount", Math.min(4, acts));
        EntityHudShaders.setFloat(shader, "HudWeakCount", Math.min(4, weaks));
        EntityHudShaders.setVec4(shader, "HudActElems", aArr[0], aArr[1], aArr[2], aArr[3]);
        EntityHudShaders.setVec4(shader, "HudWeakElems", wArr[0], wArr[1], wArr[2], wArr[3]);
        EntityHudShaders.setFloat(shader, "HudAlpha", alpha);
        drawTexturedShaderQuad(g, shader, x, y, x + size, y + size);
    }

    private static void drawTexturedShaderQuad(GuiGraphics g, ShaderInstance shader,
                                               float x0, float y0, float x1, float y1) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f mat = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(mat, x0, y1, 0f).setUv(0f, 1f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, x1, y1, 0f).setUv(1f, 1f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, x1, y0, 0f).setUv(1f, 0f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, x0, y0, 0f).setUv(0f, 0f).setColor(1f, 1f, 1f, 1f);
        MeshData mesh = buf.build();
        if (mesh != null) {
            RenderSystem.setShader(() -> shader);
            BufferUploader.drawWithShader(mesh);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        RenderSystem.disableBlend();
    }

    // ==================== 原版文字排版与简谐滚动工具 ====================

    private static void drawHarmonicText(GuiGraphics g, Font font, Component text,
                                         int x, int y, int maxW, int clipH, float scale,
                                         int color, float clockSec) {
        float textW = font.width(text) * scale;
        float offsetX = 0f;
        boolean overflow = textW > maxW;
        if (overflow) {
            float excess = textW - maxW;
            float omega = Mth.clamp(26.0f / (excess + 18.0f), 0.45f, 1.45f);
            offsetX = excess * (0.5f - 0.5f * (float) Math.cos(clockSec * omega));
            clip(g, x, y - 1, x + maxW, y + clipH);
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x - offsetX, y, 0f);
        pose.scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, color, true);
        pose.popPose();
        if (overflow) {
            g.disableScissor();
        }
    }

    private static void drawCenteredScaledText(GuiGraphics g, Font font, String text,
                                               int x, int y, int w, int h, float scale, int color) {
        scale = Math.min(scale, (w - 2f) / Math.max(1, font.width(text)));
        float tw = font.width(text) * scale;
        float th = font.lineHeight * scale;
        float tx = x + (w - tw) * 0.5f;
        float ty = y + (h - th) * 0.5f + 0.5f;

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(tx, ty, 0f);
        pose.scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, color, true);
        pose.popPose();
    }

    private static int drawScaledString(GuiGraphics g, Font font, String text,
                                        float x, float y, float scale, int color) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0f);
        pose.scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, color, true);
        pose.popPose();
        return Math.round(font.width(text) * scale);
    }

    // ==================== 动画、目标拾取与数据整理 ====================

    private static void switchTarget(LivingEntity next) {
        trackedRef = new WeakReference<>(next);
        trackedEntityId = next.getId();
        float maxHp = Math.max(0.001f, next.getMaxHealth());
        float ratio = Mth.clamp(next.getHealth() / maxHp, 0f, 1f);
        displayHpRatio = ratio;
        ghostHpRatio = ratio;
        ghostHpHold = 0f;
        lastRawHp = next.getHealth();
        hpHurtFlash = 0f;

        ToughnessEntry te = BossToughnessClientCache.find(next.getId());
        if (te != null && te.requiredHits() > 0) {
            float tr = Mth.clamp(1f - te.progress(), 0f, 1f);
            displayToughRatio = tr;
            ghostToughRatio = tr;
            lastRawTough = tr;
        } else {
            displayToughRatio = 1f;
            ghostToughRatio = 1f;
            lastRawTough = -1f;
        }
        toughHurtFlash = 0f;
        if (current.name != null && hudAlpha > 0.02f && (previous == null || current.age >= 0.055f)) {
            previous = current;
        } else if (hudAlpha <= 0.02f) {
            previous = null;
        }
        current = new Readout();
    }

    private static void updateBarAnimations(float dt, float hp, float maxHp,
                                            boolean hasTough, float toughCur, float toughMax) {
        float targetHpRatio = Mth.clamp(hp / Math.max(0.001f, maxHp), 0f, 1f);
        if (lastRawHp >= 0f && hp < lastRawHp - 0.05f) {
            hpHurtFlash = 1.0f;
            ghostHpHold = 0.16f;
        }
        lastRawHp = hp;

        // 指数丝滑追赶（极其跟手且具液体流动惯性感）
        float hpLerp = 1f - (float) Math.exp(-dt * 14.0f);
        displayHpRatio += (targetHpRatio - displayHpRatio) * hpLerp;
        if (Math.abs(targetHpRatio - displayHpRatio) < 0.0008f) displayHpRatio = targetHpRatio;

        if (ghostHpRatio < displayHpRatio) {
            ghostHpRatio = displayHpRatio;
            ghostHpHold = 0f;
        } else if (ghostHpHold > 0f) {
            ghostHpHold = Math.max(0f, ghostHpHold - dt);
        } else {
            ghostHpRatio = decayTrail(ghostHpRatio, displayHpRatio, dt);
        }
        hpHurtFlash = Math.max(0f, hpHurtFlash - dt * 4.5f);

        if (hasTough) {
            float targetToughRatio = Mth.clamp(toughCur / Math.max(0.001f, toughMax), 0f, 1f);
            // A breaking hit can still carry the immunity flag. Empty the slot immediately.
            if (lastRawTough < 0) {
                displayToughRatio = ghostToughRatio = targetToughRatio;
                toughHurtFlash = 0;
            }
            if (targetToughRatio <= 0f) {
                lastRawTough = displayToughRatio = ghostToughRatio = toughHurtFlash = 0f;
                return;
            }
            if (lastRawTough >= 0f && targetToughRatio < lastRawTough - 0.005f) {
                toughHurtFlash = 1.0f;
            }
            lastRawTough = targetToughRatio;
            float tLerp = 1f - (float) Math.exp(-dt * 12.0f);
            displayToughRatio += (targetToughRatio - displayToughRatio) * tLerp;
            if (ghostToughRatio < displayToughRatio) {
                ghostToughRatio = displayToughRatio;
            } else {
                ghostToughRatio = decayTrail(ghostToughRatio, displayToughRatio, dt);
            }
            toughHurtFlash = Math.max(0f, toughHurtFlash - dt * 4.5f);
        } else {
            lastRawTough = -1;
        }
    }

    private static float decayTrail(float trail, float fill, float dt) {
        float gap = trail - fill;
        return gap < 0.0008f ? fill : trail - Math.min(dt * 0.40f, gap * (1 - (float) Math.exp(-dt * 9)));
    }

    private static void updateSubscription(int entityId) {
        if (subscribedEntityId == entityId) return;
        subscribedEntityId = entityId;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            PacketDistributor.sendToServer(new TargetHudSubscribePacket(entityId));
        }
    }

    @Nullable
    private static LivingEntity pickLookedEntity(Minecraft mc, float partialTick) {
        Entity cam = mc.getCameraEntity();
        if (cam == null || mc.level == null) return null;

        Vec3 eye = cam.getEyePosition(partialTick);
        Vec3 look = cam.getViewVector(partialTick);
        Vec3 end = eye.add(look.scale(MAX_RAY_RANGE));

        // 先按方块遮挡截断射线，不透墙显示
        HitResult blockHit = mc.level.clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, cam));
        double maxDistSqr = MAX_RAY_RANGE * MAX_RAY_RANGE;
        Vec3 rayEnd = end;
        if (blockHit.getType() != HitResult.Type.MISS) {
            rayEnd = blockHit.getLocation();
            maxDistSqr = eye.distanceToSqr(rayEnd);
        }

        AABB searchBox = cam.getBoundingBox().expandTowards(look.scale(MAX_RAY_RANGE)).inflate(1.2);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                mc.level, cam, eye, rayEnd, searchBox,
                e -> isValidTarget(mc, cam, e), 0.12f);

        if (entityHit == null) return null;
        if (eye.distanceToSqr(entityHit.getLocation()) > maxDistSqr + 0.05) return null;

        return unwrapLiving(entityHit.getEntity());
    }

    private static boolean isValidTarget(Minecraft mc, Entity cam, Entity e) {
        if (e == null || e == cam || e.isSpectator() || !e.isPickable()) return false;
        LivingEntity living = unwrapLiving(e);
        if (living == null || living == cam || living instanceof ArmorStand) return false;
        if (!living.isAlive() || living.isRemoved()) return false;
        return mc.player == null || !living.isInvisibleTo(mc.player);
    }

    @Nullable
    private static LivingEntity unwrapLiving(Entity e) {
        if (e instanceof LivingEntity le) return le;
        if (e instanceof PartEntity<?> part && part.getParent() instanceof LivingEntity parent) return parent;
        return null;
    }

    // ==================== 活性、弱点与药水格式化 ====================

    private record ActivityItem(ElementDamage element, String level) {}


    private static List<ActivityItem> collectActivities(ResourceLocation entityId) {
        Map<ElementDamage, Integer> levels = AttackerElementLoader.getLevels(entityId);
        if (levels.isEmpty()) return List.of();
        List<ActivityItem> out = new ArrayList<>(4);
        for (ElementDamage el : DISPLAY_ELEMENTS) {
            Integer lv = levels.get(el);
            if (lv != null && lv > 0) {
                out.add(new ActivityItem(el, lv.toString()));
            }
        }
        return out;
    }

    private static List<ElementDamage> collectWeaknesses(ResourceLocation entityId) {
        Map<ElementDamage, Float> map = DataPackLoader.getAllWeaknesses(entityId);
        if (map.isEmpty()) return List.of();
        List<ElementDamage> out = new ArrayList<>(4);
        // 保留数据包显式配置顺序，并严格跳过已移除的 PROJECTILE 与 0 倍率占位项
        for (Map.Entry<ElementDamage, Float> e : map.entrySet()) {
            ElementDamage el = e.getKey();
            if (el == null || el == ElementDamage.PROJECTILE) continue;
            Float mult = e.getValue();
            if (mult != null && mult > 0f) {
                out.add(el);
            }
        }
        return out;
    }

    private static float elemCode(ElementDamage el) {
        return switch (el) {
            case FIRE -> 0f;
            case WATER -> 1f;
            case EARTH -> 2f;
            case ENDER -> 3f;
            default -> 0f;
        };
    }

    /** 精确到 1 位小数，整数时显示为整数样式（如 120/200、7393.5/75750） */
    private static String formatNumber(float value) {
        float rounded = Math.round(value * 10f) / 10f;
        if (Math.abs(rounded - Math.round(rounded)) < 0.001f) {
            return String.valueOf(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.1f", rounded);
    }

    private static String formatPair(float cur, float max) {
        return formatNumber(cur) + "/" + formatNumber(max);
    }

    private static String formatDuration(int ticks) {
        if (ticks < 0) return "∞";
        int totalSec = ticks / 20;
        int min = totalSec / 60;
        int sec = totalSec % 60;
        if (min >= 60) {
            int hr = min / 60;
            return String.format(Locale.ROOT, "%d:%02d:%02d", hr, min % 60, sec);
        }
        return String.format(Locale.ROOT, "%02d:%02d", min, sec);
    }

    private static String toRoman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(level);
        };
    }
}
