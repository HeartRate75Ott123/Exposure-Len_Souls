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
import net.minecraft.world.effect.MobEffectCategory;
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
import java.util.Locale;
import java.util.Map;

/**
 * 镜魂整合包特化版实体信息显示区（方案 A：终末地 × 终焉莉莉「折角战术玻璃」）。
 * <p>
 * 位置严格贴合左上角预留区域（下边界延伸至药水栏下界，超出后开启简谐上下循环滚动）。
 * 全部文字均走原版 {@link Font}（完全兼容 Modern UI 字体替换）；护甲使用原版 {@code hud/armor_full}，
 * 盔甲韧性使用同源 9×9 原版像素风 {@code lensouls:hud/armor_toughness}。
 */
public final class EntityInfoHudOverlay {

    private static final double MAX_RAY_RANGE = 32.0;
    private static final float LINGER_SECONDS = 0.80f;
    private static final float FADE_IN_SPEED = 8.0f;
    private static final float FADE_OUT_SPEED = 3.2f;

    /** 原版护甲图标 sprite */
    private static final ResourceLocation VANILLA_ARMOR_SPRITE =
            ResourceLocation.withDefaultNamespace("hud/armor_full");
    /** 原版像素风盔甲韧性图标 sprite（9×9） */
    private static final ResourceLocation ARMOR_TOUGHNESS_SPRITE =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "hud/armor_toughness");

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
    private static float scrollClock = 0f;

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
        scrollClock = 0f;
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
            } else {
                trackedRef = new WeakReference<>(looked);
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
        scrollClock += dt;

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

        // 活性（实体固有元素）与弱点（显式配置，已排除弹射物）
        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        List<ActivityItem> activities = collectActivities(entityId);
        List<ElementDamage> weaknesses = collectWeaknesses(entityId);

        // 药水列表（服务端同步，客户端帧间平滑倒计时）
        List<RenderedEffect> effects = collectEffects(snap, now);

        // 3. 布局计算（严格对齐图 1 红色预留区域）
        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int guiW = g.guiWidth();
        int guiH = g.guiHeight();

        // 平滑缓出微移（形态推进 + 透明度淡入双手法）
        float easedSlide = 1f - (1f - slideProgress) * (1f - slideProgress);
        int baseX = 8 - Math.round((1f - easedSlide) * 6f);
        int baseY = 8;
        int hudW = Mth.clamp(Math.round(guiW * 0.272f), 168, 240);
        // 图 1 预留区下界：约 41.5% 屏幕高度（紧邻左侧玩家药水栏上方），药水列表最长可撑满至此才滚动
        int maxBottomY = Math.round(guiH * 0.415f);

        boolean hasRow3 = hasBossTough || armor > 0.05f || armorTough > 0.05f;
        boolean hasSquare = !activities.isEmpty() || !weaknesses.isEmpty();
        int topH = (hasSquare || hasRow3) ? 42 : 32;
        int gapMod = 4;
        int sqSize = topH;

        int panelX = hasSquare ? (baseX + sqSize + gapMod) : baseX;
        int panelW = hasSquare ? (hudW - sqSize - gapMod) : hudW;

        float timeSec = (now % 1_000_000_000_000L) / 1.0e9f;
        int alphaByte = Mth.clamp(Math.round(hudAlpha * 255f), 0, 255);
        // MC Font.adjustColor 对 alpha < 4 会强制改成不透明 255，阈值设 5 避免淡出尾帧闪字
        if (alphaByte < 5) return;

        // ── 4. 上半区域绘制 ──
        g.flush();
        if (hasSquare) {
            drawElementSquare(g, baseX, baseY, sqSize, timeSec, activities, weaknesses, hudAlpha);
            // 元素方块与右侧信息框之间的 1px 战术连接细线
            int lineColor = (Math.round(hudAlpha * 165f) << 24) | 0xC6D4E6;
            g.fill(baseX + sqSize, baseY + topH / 2, panelX, baseY + topH / 2 + 1, lineColor);
        }

        // 右侧信息长方形底板（方案 A 折角战术玻璃）
        g.flush();
        drawPanelQuad(g, panelX, baseY, panelW, topH, 5.0f, timeSec, hudAlpha);

        // 左侧方块上的活性阿拉伯数字等级（原版 mc.font，兼容 Modern UI）
        if (!activities.isEmpty()) {
            drawActivityLevels(g, font, baseX, baseY, sqSize, activities, !weaknesses.isEmpty(), alphaByte);
        }

        // 右侧三行信息内容
        int rx = panelX + 6;
        int rw = panelW - 12;

        // 第 1 行：生物名称（超宽自动左右简谐缓动；无第 3 行且带左侧方块时自动居中对齐更匀称）
        int nameY = (!hasRow3 && hasSquare) ? (baseY + 8) : (baseY + 4);
        Component displayName = target.getDisplayName();
        drawHarmonicText(g, font, displayName, rx, nameY, rw, 10, 1.0f,
                (alphaByte << 24) | 0xF4F7FC, scrollClock);

        // 第 2 行：红色液态血条 + 中央 s/x 数字（精确 1 位小数，整数省略 .0，无标签字）
        int hpY = (!hasRow3 && hasSquare) ? (baseY + 21) : (baseY + 16);
        int hpH = 11;
        g.flush();
        drawBarQuad(g, rx, hpY, rw, hpH, timeSec, displayHpRatio, ghostHpRatio, 0.0f, hpHurtFlash, hudAlpha);
        String hpText = formatPair(hp, maxHp);
        drawCenteredScaledText(g, font, hpText, rx, hpY, rw, hpH, 0.78f, (alphaByte << 24) | 0xFFFFFF);

        // 第 3 行：生物韧性条（固定为血条一半）+ 护甲 / 原版韧性（原版图标 + 数字，0 时不显示）
        int row3Y = baseY + 30;
        int row3H = 9;
        int statX = rx;

        if (hasBossTough) {
            int tbW = rw / 2;
            float toughMode = bossTough.broken() ? 2.0f : (bossTough.invincible() ? 3.0f : 1.0f);
            g.flush();
            drawBarQuad(g, rx, row3Y, tbW, row3H, timeSec,
                    displayToughRatio, ghostToughRatio, toughMode, toughHurtFlash, hudAlpha);
            String toughText = formatPair(toughCur, toughMax);
            drawCenteredScaledText(g, font, toughText, rx, row3Y, tbW, row3H, 0.72f, (alphaByte << 24) | 0xFFFBF0);
            statX = rx + tbW + 5;
        }

        // 护甲 & 原版盔甲韧性（缺失生物韧性时自动左对齐到血条左端；为 0 不显示）
        if (armor > 0.05f) {
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, hudAlpha);
            g.blitSprite(VANILLA_ARMOR_SPRITE, statX, row3Y, 9, 9);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            statX += 11;

            String armorStr = formatNumber(armor);
            statX += drawScaledString(g, font, armorStr, statX, row3Y + 1.2f, 0.80f,
                    (alphaByte << 24) | 0xD8E8FA) + 6;
        }
        if (armorTough > 0.05f) {
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, hudAlpha);
            g.blitSprite(ARMOR_TOUGHNESS_SPRITE, statX, row3Y, 9, 9);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            statX += 11;

            String toughStatStr = formatNumber(armorTough);
            drawScaledString(g, font, toughStatStr, statX, row3Y + 1.2f, 0.80f,
                    (alphaByte << 24) | 0xC6F2FA);
        }

        // ── 5. 下半区域：两栏紧凑药水框（无药水不显示；最长可走到底部预留界，超出才上下循环滚动） ──
        if (!effects.isEmpty()) {
            int potY = baseY + topH + 3;
            int availMaxH = maxBottomY - potY;
            if (availMaxH >= 18) {
                drawPotionBox(g, font, baseX, potY, hudW, availMaxH, timeSec, effects, hudAlpha, alphaByte);
            }
        }
    }

    // ==================== 药水栏（两栏紧凑 + 左右/上下简谐运动） ====================

    private static void drawPotionBox(GuiGraphics g, Font font, int x, int y, int width, int maxH,
                                      float timeSec, List<RenderedEffect> effects,
                                      float alpha, int alphaByte) {
        int padX = 6;
        int padY = 5;
        int colGap = 7;
        int rowH = 10;
        float textScale = 0.72f;

        int rowCount = (effects.size() + 1) / 2;
        int contentH = rowCount * rowH;
        int naturalH = padY * 2 + contentH;
        int boxH = Math.min(naturalH, maxH);
        int innerH = Math.max(rowH, boxH - padY * 2);
        int overflowY = Math.max(0, contentH - innerH);

        // 底板（方案 A 折角战术玻璃）
        g.flush();
        drawPanelQuad(g, x, y, width, boxH, 4.5f, timeSec, alpha);

        // 两栏中央极细分割线
        int midX = x + width / 2;
        int divCol = (Math.round(alpha * 58f) << 24) | 0xB8C6DA;
        g.fill(midX, y + padY, midX + 1, y + boxH - padY, divCol);

        // 垂直简谐滚动（从上缓动滚到底，再缓动回到上）
        float scrollY = 0f;
        if (overflowY > 0) {
            float omegaY = Mth.clamp(22.0f / (overflowY + 18.0f), 0.35f, 1.15f);
            scrollY = overflowY * (0.5f - 0.5f * (float) Math.cos(scrollClock * omegaY));
        }

        int colW = (width - padX * 2 - colGap - (overflowY > 0 ? 3 : 0)) / 2;
        int clipTop = y + padY;
        int clipBot = y + boxH - padY;

        for (int i = 0; i < effects.size(); i++) {
            int col = i & 1;
            int row = i >> 1;
            int cellX = x + padX + col * (colW + colGap);
            float cellY = clipTop + row * rowH - scrollY;

            // 快速剔除完全在可见框之外的行
            if (cellY + rowH < clipTop - 1 || cellY > clipBot + 1) continue;

            RenderedEffect eff = effects.get(i);
            int dotCol = (alphaByte << 24) | eff.dotRgb();
            int txtCol = (alphaByte << 24) | eff.textRgb();

            // 单元格水平与垂直联合裁切（既不串栏也不越出药水框上下边界）
            int scX0 = cellX;
            int scX1 = cellX + colW;
            int scY0 = Math.max(clipTop, (int) Math.floor(cellY) - 1);
            int scY1 = Math.min(clipBot, (int) Math.ceil(cellY + rowH) + 1);
            if (scX1 <= scX0 || scY1 <= scY0) continue;

            g.enableScissor(scX0, scY0, scX1, scY1);

            // 左侧 2×5 状态色标点
            int dotY = Math.round(cellY) + 2;
            g.fill(cellX, dotY, cellX + 2, dotY + 5, dotCol);

            int textX = cellX + 4;
            int availTextW = Math.max(10, colW - 4);
            float rawTextW = font.width(eff.label()) * textScale;
            float offsetX = 0f;
            if (rawTextW > availTextW) {
                float overflowX = rawTextW - availTextW;
                // 单格超长自动左右简谐运动缓动
                float omegaX = Mth.clamp(28.0f / (overflowX + 16.0f), 0.55f, 1.55f);
                offsetX = overflowX * (0.5f - 0.5f * (float) Math.cos(scrollClock * omegaX + i * 0.7f));
            }

            // 在单元格文本区再做一次更精准的左边界裁切，避免滚过左端色标点
            g.disableScissor();
            g.enableScissor(textX, scY0, scX1, scY1);
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(textX - offsetX, cellY + 1.5f, 0f);
            pose.scale(textScale, textScale, 1f);
            g.drawString(font, eff.label(), 0, 0, txtCol, true);
            pose.popPose();
            g.disableScissor();
        }

        // 若触发上下滚动，在右侧内缘画 1px 极细战术滚动进度条
        if (overflowY > 0) {
            int trackX = x + width - 3;
            int trackH = Math.max(8, clipBot - clipTop);
            int thumbH = Math.max(6, Math.round(trackH * (innerH / (float) contentH)));
            int thumbY = clipTop + Math.round((trackH - thumbH) * (scrollY / overflowY));
            int trackCol = (Math.round(alpha * 60f) << 24) | 0x98AAC0;
            int thumbCol = (Math.round(alpha * 215f) << 24) | 0xECF4FF;
            g.fill(trackX, clipTop, trackX + 1, clipBot, trackCol);
            g.fill(trackX, thumbY, trackX + 1, thumbY + thumbH, thumbCol);
        }
    }

    // ==================== 左侧方块活性阿拉伯数字等级 ====================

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

            String num = String.valueOf(activities.get(i).level());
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
                                      float chamfer, float timeSec, float alpha) {
        ShaderInstance shader = EntityHudShaders.panelShader;
        if (shader == null) {
            int bg = (Math.round(alpha * 200f) << 24) | 0x0E121A;
            g.fill((int) x, (int) y, (int) (x + w), (int) (y + h), bg);
            return;
        }
        EntityHudShaders.setFloat(shader, "HudTime", timeSec);
        EntityHudShaders.setVec2(shader, "HudPanelSize", w, h);
        EntityHudShaders.setFloat(shader, "HudChamfer", chamfer);
        EntityHudShaders.setFloat(shader, "HudAlpha", alpha);
        drawTexturedShaderQuad(g, shader, x, y, x + w, y + h);
    }

    private static void drawBarQuad(GuiGraphics g, float x, float y, float w, float h,
                                    float timeSec, float fillRatio, float ghostRatio,
                                    float mode, float hurtFlash, float alpha) {
        ShaderInstance shader = EntityHudShaders.barShader;
        if (shader == null) {
            int bg = (Math.round(alpha * 200f) << 24) | 0x101218;
            int fg = (Math.round(alpha * 235f) << 24) | (mode < 0.5f ? 0xD82030 : 0xE8AE30);
            g.fill((int) x, (int) y, (int) (x + w), (int) (y + h), bg);
            g.fill((int) x, (int) y, (int) (x + w * fillRatio), (int) (y + h), fg);
            return;
        }
        EntityHudShaders.setFloat(shader, "HudTime", timeSec);
        EntityHudShaders.setFloat(shader, "HudFillRatio", Mth.clamp(fillRatio, 0f, 1f));
        EntityHudShaders.setFloat(shader, "HudGhostRatio", Mth.clamp(ghostRatio, 0f, 1f));
        EntityHudShaders.setFloat(shader, "HudBarMode", mode);
        EntityHudShaders.setFloat(shader, "HudHurtFlash", Mth.clamp(hurtFlash, 0f, 1f));
        EntityHudShaders.setVec2(shader, "HudBarSize", w, h);
        EntityHudShaders.setFloat(shader, "HudAlpha", alpha);
        drawTexturedShaderQuad(g, shader, x, y, x + w, y + h);
    }

    private static void drawElementSquare(GuiGraphics g, float x, float y, float size, float timeSec,
                                          List<ActivityItem> acts, List<ElementDamage> weaks, float alpha) {
        ShaderInstance shader = EntityHudShaders.elementShader;
        if (shader == null) {
            int bg = (Math.round(alpha * 210f) << 24) | 0x1A202C;
            g.fill((int) x, (int) y, (int) (x + size), (int) (y + size), bg);
            return;
        }
        float[] aArr = new float[4];
        for (int i = 0; i < Math.min(4, acts.size()); i++) aArr[i] = elemCode(acts.get(i).element());
        float[] wArr = new float[4];
        for (int i = 0; i < Math.min(4, weaks.size()); i++) wArr[i] = elemCode(weaks.get(i));

        EntityHudShaders.setFloat(shader, "HudTime", timeSec);
        EntityHudShaders.setVec2(shader, "HudBoxSize", size, size);
        EntityHudShaders.setFloat(shader, "HudActCount", Math.min(4, acts.size()));
        EntityHudShaders.setFloat(shader, "HudWeakCount", Math.min(4, weaks.size()));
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
            g.enableScissor(x, y - 1, x + maxW, y + clipH);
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
        scrollClock = 0f;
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
            ghostHpRatio = Math.max(displayHpRatio, ghostHpRatio - dt * 0.34f);
        }
        hpHurtFlash = Math.max(0f, hpHurtFlash - dt * 4.5f);

        if (hasTough) {
            float targetToughRatio = Mth.clamp(toughCur / Math.max(0.001f, toughMax), 0f, 1f);
            if (lastRawTough >= 0f && targetToughRatio < lastRawTough - 0.005f) {
                toughHurtFlash = 1.0f;
            }
            lastRawTough = targetToughRatio;
            float tLerp = 1f - (float) Math.exp(-dt * 12.0f);
            displayToughRatio += (targetToughRatio - displayToughRatio) * tLerp;
            if (ghostToughRatio < displayToughRatio) {
                ghostToughRatio = displayToughRatio;
            } else {
                ghostToughRatio = Math.max(displayToughRatio, ghostToughRatio - dt * 0.32f);
            }
            toughHurtFlash = Math.max(0f, toughHurtFlash - dt * 4.5f);
        }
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

    private record ActivityItem(ElementDamage element, int level) {}

    private record RenderedEffect(Component label, int dotRgb, int textRgb) {}

    private static List<ActivityItem> collectActivities(ResourceLocation entityId) {
        Map<ElementDamage, Integer> levels = AttackerElementLoader.getLevels(entityId);
        if (levels.isEmpty()) return List.of();
        List<ActivityItem> out = new ArrayList<>(4);
        for (ElementDamage el : DISPLAY_ELEMENTS) {
            Integer lv = levels.get(el);
            if (lv != null && lv > 0) {
                out.add(new ActivityItem(el, lv));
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

    private static List<RenderedEffect> collectEffects(@Nullable TargetHudClientCache.Snapshot snap, long nowNanos) {
        if (snap == null || snap.effects().isEmpty()) return List.of();
        int elapsedTicks = (int) Math.max(0L, (nowNanos - snap.receivedNanos()) / 50_000_000L);
        List<RenderedEffect> out = new ArrayList<>(snap.effects().size());
        for (TargetHudSyncPacket.EffectEntry entry : snap.effects()) {
            MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(entry.effectId());
            if (effect == null) continue;

            int remTicks = entry.durationTicks() < 0 ? -1 : Math.max(0, entry.durationTicks() - elapsedTicks);
            String roman = toRoman(entry.amplifier() + 1);
            String timeStr = formatDuration(remTicks);
            Component label = Component.translatable(effect.getDescriptionId())
                    .append(" " + roman + " (" + timeStr + ")");

            MobEffectCategory cat = effect.getCategory();
            int dotRgb;
            int textRgb;
            if (cat == MobEffectCategory.HARMFUL) {
                dotRgb = 0xF05C64;
                textRgb = 0xF88288;
            } else if (cat == MobEffectCategory.BENEFICIAL) {
                dotRgb = 0x62DC8A;
                textRgb = 0x8CEAA8;
            } else {
                dotRgb = 0x7EC8F5;
                textRgb = 0xB8E0FA;
            }
            out.add(new RenderedEffect(label, dotRgb, textRgb));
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
