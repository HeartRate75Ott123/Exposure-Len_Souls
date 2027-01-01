package com.plumejade.lensouls.client.photogallery;

import com.mojang.blaze3d.systems.RenderSystem;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.PhotoBadgeIcon;
import com.plumejade.lensouls.client.feather.CursorKeeper;
import com.plumejade.lensouls.client.feather.FeatherToast;
import com.plumejade.lensouls.client.photogallery.PhotoGalleryCatalog.Archetype;
import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.config.PhotoSetDefs;
import com.plumejade.lensouls.gui.PhotoGalleryMenu;
import com.plumejade.lensouls.integration.PhotoSetRegistry;
import com.plumejade.lensouls.integration.PhotoSpecialEffects;
import com.plumejade.lensouls.integration.PhotographEffectRegistry;
import com.plumejade.lensouls.network.PhotoGalleryActionPacket;
import com.plumejade.lensouls.network.PhotoGalleryShortcutPacket;
import com.plumejade.lensouls.photogallery.PhotoGalleryData;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 照片图鉴界面（白雾测绘风，纯色平涂，零 GlassPanel / 零渐变 / 零光晕）。
 * <p>
 * <ul>
 *   <li>顶栏第 1 行：标题 + 生物/套装页签 + 搜索框 + 含未解锁/仅收藏/快捷功能/关闭</li>
 *   <li>顶栏第 2 行：阶段筛选条（全部 / S0 / S1 / S2 / S3 / S4–S5）+ 定位当前阶段</li>
 *   <li>三栏主体：左侧无框流派多选（00..09） + 中间真实 3D 实体裁剪网格 + 右侧无框真实数据详情栏</li>
 * </ul>
 */
public class PhotoGalleryScreen extends Screen implements MenuAccess<PhotoGalleryMenu> {

    private static final int NAME_STRIP_H = 12;
    private static final int DOUBLE_CLICK_MS = 320;
    private static final int[] STAGE_VALUES = {-1, 0, 1, 2, 3, 4};

    private final PhotoGalleryMenu menu;
    private final Player player;

    // ===== 界面状态 =====
    /** 0 = 生物照片，1 = 推荐套装 */
    private int page = 0;
    private final boolean[] showLocked = {true, true};
    private final boolean[] favoritesOnly = {false, false};
    private final String[] searchText = {"", ""};
    /** -1 = 全部，0..3 = S0..S3，4 = S4–S5 */
    private int stageFilter = -1;
    private int prevStageFilter = -1;
    private long stageAnimMs = 0L;
    private int stageDir = 1;
    private static final float STAGE_ANIM_DURATION_MS = 180f;
    private final EnumSet<Archetype> selectedArchetypes = EnumSet.noneOf(Archetype.class);

    private List<GalleryEntry> entries = List.of();
    private String selectedId = null;
    private String lastClickId = null;
    private long lastClickMs = 0L;

    private record MemberHit(String entityId, int x, int y, int w, int h) {}

    private float scroll = 0f;
    private boolean scrollDragging = false;
    private double scrollGrabOffset = 0;
    private int hoveredIndex = -1;
    private float footerProgHover = 0f;
    private long lastFrameMs = 0L;
    private final Set<String> crashedModels = new HashSet<>();
    private final List<MemberHit> detailMemberHits = new ArrayList<>();
    private int lastSeenRevision = Integer.MIN_VALUE;

    // ===== 布局矩形 =====
    private int marginX;
    private int headerY, headerH;
    private int headerBottomY;
    private int bodyY, bodyH;
    private int footerY, footerH;

    // Single top bar controls
    private int searchX, searchY, searchW, searchH;
    private int chkLockedX, chkLockedW;
    private int chkFavX, chkFavW;
    private int stageBtnX, stageBtnW;
    private int locateStageX, locateStageW;
    private int quickX, quickY, quickW, quickH;
    private int closeX, closeY, closeSize;

    // Left rail: [生物|套装] + archetype list
    private int tabPhotoX, tabPhotoW, tabSetX, tabSetW, tabY, tabH;
    private int archX, archW, archRowH, archStartY;

    // Center grid
    private int cols = 4;
    private int gridX, gridY, gridW, gridH;
    private int cellW, cellH, colGap, rowGap, colPitch, rowPitch;
    private int scrollbarX;

    // Right inspector
    private int detailSepX, detailX, detailW;
    private int actBtnX, actBtnY, actBtnW, actBtnH;
    private int favBtnX, favBtnY, favBtnW, favBtnH;

    // Footer
    private int backBtnX, backBtnY, backBtnW, backBtnH;

    private PhotoGallerySearchWidget search;
    private PhotoGalleryShortcutPanel shortcuts;

    public PhotoGalleryScreen(PhotoGalleryMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        this.player = inventory.player;
    }

    @Override
    public PhotoGalleryMenu getMenu() {
        return this.menu;
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();

        int inputY = searchY + (searchH - 8) / 2;
        this.search = new PhotoGallerySearchWidget(searchX + 14, inputY, Math.max(40, searchW - 18), Math.max(10, searchH - 4));
        this.search.setSuggestionAnchor(searchX, searchY + searchH + 1, searchW);
        this.search.setCornerRadius(2);
        this.search.setTextColor(SurveyUiKit.INK);
        this.search.setTextColorUneditable(SurveyUiKit.MUTED);
        this.search.setValue(searchText[page]);
        this.search.setResponder(text -> {
            searchText[page] = text;
            scroll = 0f;
            repopulate();
            if (!this.search.isApplyingSuggestion()) refreshSuggestions();
        });
        this.search.setOnAccept(s -> {
            repopulate();
            if (s.keepOpen()) refreshSuggestions();
        });
        updateSearchHint();

        int shortcutW = Math.max(176, Math.min(240, this.width / 2));
        int shortcutX = Math.max(marginX, quickX + quickW - shortcutW);
        this.shortcuts = new PhotoGalleryShortcutPanel(shortcutX, quickY + quickH + 2, shortcutW, 18, 2);

        CursorKeeper.center();
        PacketDistributor.sendToServer(PhotoGalleryActionPacket.requestSync());
        PhotoGalleryCatalog.warmUp();
        repopulate();
        this.lastSeenRevision = PhotoGalleryClientCache.revision();
    }

    private void computeLayout() {
        this.marginX = SurveyUiKit.contentMarginX(this.width);
        this.headerY = 10;
        this.headerH = 20;
        this.headerBottomY = headerY + headerH + 6;

        this.footerH = 18;
        this.footerY = this.height - footerH - 8;
        this.bodyY = headerBottomY + 8;
        this.bodyH = Math.max(60, footerY - 8 - bodyY);

        // 先确定三栏竖线基准，单行顶栏严格对齐这三条栏线
        this.archX = marginX;
        this.archW = Math.max(76, Math.min(96, this.width / 7));

        int halfArch = archW / 2;
        this.tabY = bodyY;
        this.tabH = 18;
        this.tabPhotoX = archX;
        this.tabPhotoW = halfArch;
        this.tabSetX = archX + halfArch;
        this.tabSetW = archW - halfArch;

        this.archStartY = tabY + tabH + 8;
        Archetype[] allArch = Archetype.values();
        this.archRowH = Math.max(14, Math.min(20, (bodyY + bodyH - archStartY) / allArch.length));

        this.detailW = Math.max(132, Math.min(182, Math.round(this.width * 0.27f)));
        this.detailX = this.width - marginX - detailW;

        this.gridX = archX + archW + 16;
        // 右侧留白：8px（卡片到滚动条）+ 5px（滚动条）+ 10px（滚动条到详情）= 23px
        int availGridW = Math.max(120, (detailX - 23) - gridX);
        this.cols = availGridW >= 290 ? 4 : (availGridW >= 200 ? 3 : 2);
        this.colGap = 8;
        this.rowGap = 8;
        this.cellW = Math.max(52, (availGridW - (cols - 1) * colGap) / cols);
        this.cellH = Math.max(54, Math.min(88, Math.round(cellW * 1.02f)));
        this.colPitch = cellW + colGap;
        this.rowPitch = cellH + rowGap;
        this.gridW = cols * cellW + (cols - 1) * colGap;
        this.gridY = bodyY;
        this.gridH = bodyH;
        this.scrollbarX = gridX + gridW + 8;
        this.detailSepX = scrollbarX + 2;

        // 单行顶栏右栏：快捷 + 关闭（右缘严格对齐 detailX + detailW）
        this.closeSize = 18;
        this.closeX = this.width - marginX - closeSize;
        this.closeY = headerY + (headerH - closeSize) / 2;

        Component quickLabel = Component.translatable("gui.lensouls.photos.shortcut.short");
        this.quickW = this.font.width(quickLabel) + 20;
        this.quickH = 18;
        this.quickX = closeX - 6 - quickW;
        this.quickY = headerY + (headerH - quickH) / 2;

        // 单行顶栏中栏：搜索框 + [含未解锁] [仅收藏] + 一体分段 [ 阶段：X │ 当前 S? ]
        Component locateLabel = Component.translatable("gui.lensouls.photos.stage.locate_short", menu.unlockedStage());
        this.locateStageW = this.font.width(locateLabel) + 10;
        this.locateStageX = gridX + gridW - locateStageW;

        // 单个阶段切换按钮宽度取所有阶段文案最大值，切换时不抖动
        int maxStageW = 0;
        for (int sv : STAGE_VALUES) {
            Component txt = Component.translatable("gui.lensouls.photos.stage.cycle", stageLabel(sv));
            maxStageW = Math.max(maxStageW, this.font.width(txt));
        }
        this.stageBtnW = maxStageW + 12;
        this.stageBtnX = locateStageX - stageBtnW;

        Component favLabel = Component.translatable("gui.lensouls.photos.filter.favorites_short");
        this.chkFavW = 10 + 5 + this.font.width(favLabel);
        this.chkFavX = stageBtnX - 8 - chkFavW;

        Component lockedLabel = Component.translatable(page == 0
                ? "gui.lensouls.photos.filter.locked_short"
                : "gui.lensouls.photos.filter.locked_set_short");
        this.chkLockedW = 10 + 5 + this.font.width(lockedLabel);
        this.chkLockedX = chkFavX - 8 - chkLockedW;

        this.searchX = gridX;
        this.searchY = headerY + 1;
        this.searchW = Math.max(58, (chkLockedX - 8) - gridX);
        this.searchH = 18;

        // Detail action buttons at bottom of right column
        this.actBtnH = 22;
        this.actBtnY = bodyY + bodyH - actBtnH;
        this.favBtnW = 46;
        this.favBtnH = actBtnH;
        this.favBtnX = detailX + detailW - favBtnW;
        this.favBtnY = actBtnY;
        this.actBtnX = detailX;
        this.actBtnW = Math.max(60, favBtnX - 6 - actBtnX);

        // Footer back button
        this.backBtnX = marginX;
        this.backBtnY = footerY;
        this.backBtnH = footerH;
        this.backBtnW = footerH + 8 + this.font.width(Component.translatable("gui.lensouls.ui.back")) + 4;
    }

    private void setStageFilter(int nextVal, int dir) {
        if (nextVal == stageFilter) return;
        this.prevStageFilter = this.stageFilter;
        this.stageFilter = nextVal;
        this.stageDir = dir;
        this.stageAnimMs = Util.getMillis();
        scroll = 0f;
        repopulate();
    }

    private void cycleStageFilter(int dir) {
        int curIdx = 0;
        for (int i = 0; i < STAGE_VALUES.length; i++) {
            if (STAGE_VALUES[i] == stageFilter) {
                curIdx = i;
                break;
            }
        }
        int nextIdx = (curIdx + dir + STAGE_VALUES.length) % STAGE_VALUES.length;
        setStageFilter(STAGE_VALUES[nextIdx], dir);
    }

    private Component stageLabel(int stageVal) {
        if (stageVal < 0) return Component.translatable("gui.lensouls.photos.stage.all");
        if (stageVal == 4) return Component.literal("S4-S5");
        return Component.literal("S" + stageVal);
    }

    private void updateSearchHint() {
        if (this.search != null) {
            this.search.setHint(Component.translatable(page == 0
                    ? "gui.lensouls.photos.search"
                    : "gui.lensouls.photos.search.set"));
        }
    }

    private void repopulate() {
        String query = this.search == null ? searchText[page] : this.search.getValue();
        searchText[page] = query;
        if (page == 0) {
            entries = PhotoGalleryCatalog.photoEntries(query, showLocked[0], favoritesOnly[0], stageFilter, selectedArchetypes);
        } else {
            entries = PhotoGalleryCatalog.setEntries(player, query, showLocked[1], favoritesOnly[1], stageFilter, selectedArchetypes);
        }
        float max = maxScroll();
        if (scroll > max) scroll = max;
        if (scroll < 0f) scroll = 0f;
        hoveredIndex = -1;

        if (entries.isEmpty()) {
            selectedId = null;
        } else if (selectedId == null || findEntryById(selectedId) == null) {
            selectedId = entries.get(0).id();
        }
    }

    private GalleryEntry findEntryById(String id) {
        if (id == null) return null;
        for (GalleryEntry e : entries) {
            if (id.equals(e.id())) return e;
        }
        return null;
    }

    private void refreshSuggestions() {
        List<PhotoGallerySearchWidget.Suggestion> out = new ArrayList<>();
        if (page == 0) {
            out.add(PhotoGallerySearchWidget.Suggestion.prefix(
                    Component.translatable("gui.lensouls.photos.search.mode.name").getString() + ":", "名称:"));
            out.add(PhotoGallerySearchWidget.Suggestion.prefix("tooltip:", "tooltip:"));
            for (String kw : new String[]{"近战", "远程", "法术", "浪人", "火器", "次元枪", "无人机", "移速", "护甲"}) {
                out.add(PhotoGallerySearchWidget.Suggestion.prefix("tooltip:" + kw, "tooltip:" + kw));
            }
            int added = 0;
            for (GalleryEntry entry : PhotoGalleryCatalog.photoEntries("", true, false)) {
                out.add(PhotoGallerySearchWidget.Suggestion.text(entry.name().getString(), entry.name().getString()));
                if (++added >= 40) break;
            }
        } else {
            out.add(PhotoGallerySearchWidget.Suggestion.prefix(
                    Component.translatable("gui.lensouls.photos.search.mode.set").getString() + ":", "套装:"));
            out.add(PhotoGallerySearchWidget.Suggestion.prefix("tooltip:", "tooltip:"));
            int added = 0;
            for (PhotoGalleryNameIndex.SetEntry set : PhotoGalleryCatalog.setEntries()) {
                out.add(PhotoGallerySearchWidget.Suggestion.text(set.name(), set.name()));
                if (++added >= 40) break;
            }
        }
        this.search.setSuggestions(out);
    }

    private int totalRows() {
        return (entries.size() + cols - 1) / cols;
    }

    private float contentHeight() {
        return totalRows() <= 0 ? 0f : (totalRows() - 1) * (float) rowPitch + cellH;
    }

    private float maxScroll() {
        return Math.max(0f, contentHeight() - gridH);
    }

    private int cellX(int index) {
        return gridX + (index % cols) * colPitch;
    }

    private int cellY(int index) {
        return Math.round(gridY + (index / cols) * (float) rowPitch - scroll);
    }

    private int firstCellAtY(int y) {
        int lo = 0, hi = totalRows();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (cellY(mid * cols) < y) lo = mid + 1;
            else hi = mid;
        }
        return Math.min(lo * cols, entries.size());
    }

    private int indexAt(double mouseX, double mouseY) {
        if (!SurveyUiKit.isOver(mouseX, mouseY, gridX, gridY, gridW, gridH)) return -1;
        int col = ((int) mouseX - gridX) / colPitch;
        if (col < 0 || col >= cols) return -1;
        float local = (float) mouseY - gridY + scroll;
        int row = (int) (local / rowPitch);
        if (row < 0) return -1;
        int idx = row * cols + col;
        if (idx < 0 || idx >= entries.size()) return -1;
        int cx = cellX(idx);
        int cy = cellY(idx);
        if (cy + cellH <= gridY || cy >= gridY + gridH) return -1;
        if (mouseX < cx || mouseX >= cx + cellW || mouseY < cy || mouseY >= cy + cellH) return -1;
        return idx;
    }

    private boolean isOverStar(double mouseX, double mouseY, int cx, int cy) {
        return SurveyUiKit.isOver(mouseX, mouseY, cx + cellW - 14, cy, 14, 14);
    }

    private boolean mouseOverPopup(int mx, int my) {
        if (this.shortcuts != null && this.shortcuts.isOpen() && this.shortcuts.isOver(mx, my)) return true;
        return this.search != null && this.search.mouseOverSuggestions(mx, my);
    }

    private boolean coveredByPopup(int x, int y, int w, int h) {
        if (this.search != null && this.search.isSuggestionsVisible()) {
            int[] p = this.search.suggestionPanelRect();
            if (x < p[0] + p[2] && x + w > p[0] && y < p[1] + p[3] && y + h > p[1]) return true;
        }
        return false;
    }

    // ========== 渲染 ==========

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (PhotoGalleryClientCache.revision() != lastSeenRevision) {
            lastSeenRevision = PhotoGalleryClientCache.revision();
            repopulate();
        }
        if (PhotoGalleryEntityCache.isLoading() || PhotoGalleryEntityCache.readyCount() == 0) {
            PhotoGalleryCatalog.warmUp();
        }
        hoveredIndex = mouseOverPopup(mouseX, mouseY) ? -1 : indexAt(mouseX, mouseY);

        // 1) 纯色平涂浅雾底（零渐变、零毛玻璃、零背景图）
        SurveyUiKit.fillBackdrop(g, this.width, this.height);

        // 2) 单行对齐顶栏（含平滑动画阶段切换钮 + 定位当前）
        renderTopBar(g, mouseX, mouseY);
        SurveyUiKit.hLine(g, marginX, this.width - marginX, headerBottomY, SurveyUiKit.HAIRLINE);

        // 3) 左侧无框流派多选
        renderArchetypeRail(g, mouseX, mouseY);

        // 4) 中间真实 3D 实体裁剪网格
        g.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        int first = firstCellAtY(gridY - cellH + 1);
        int end = firstCellAtY(gridY + gridH);
        if (PhotoGalleryEntityCache.isLoading() && !entries.isEmpty()) {
            int pStart = Math.max(0, first - cols);
            int pEnd = Math.min(entries.size(), end + 2 * cols);
            List<String> priorityIds = new ArrayList<>(pEnd - pStart);
            for (int i = pStart; i < pEnd; i++) {
                GalleryEntry e = entries.get(i);
                if (!e.isSet()) priorityIds.add(e.id());
            }
            PhotoGalleryEntityCache.prioritize(priorityIds);
            PhotoGalleryEntityCache.step(3_000_000L, 8);
        }

        for (int i = first; i < end; i++) {
            renderCellBackground(g, entries.get(i), cellX(i), cellY(i), i == hoveredIndex);
        }
        g.flush();

        // 严格裁剪在每格模型区域内的真实 3D 实体渲染
        for (int i = first; i < end; i++) {
            renderCellEntity(g, entries.get(i), cellX(i), cellY(i));
        }
        g.disableScissor();

        // 清深度并关闭深度测试，确保之后所有文字与覆盖层清晰可见
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, false);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        g.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = first; i < end; i++) {
            GalleryEntry e = entries.get(i);
            int cx = cellX(i);
            int cy = cellY(i);
            if (!coveredByPopup(cx, cy, cellW, cellH)) {
                renderCellOverlay(g, e, cx, cy, i == hoveredIndex, mouseX, mouseY);
            }
        }
        g.disableScissor();

        if (entries.isEmpty()) {
            Component empty = Component.translatable("gui.lensouls.photos.empty");
            g.drawString(this.font, empty, gridX + (gridW - this.font.width(empty)) / 2,
                    gridY + gridH / 2 - 4, SurveyUiKit.MUTED, false);
        }

        float maxScr = maxScroll();
        float vpRatio = contentHeight() > 0f ? gridH / contentHeight() : 1f;
        boolean sbHover = scrollDragging || SurveyUiKit.isOver(mouseX, mouseY, scrollbarX - 2, gridY, 9, gridH);
        SurveyUiKit.drawScrollbar(g, scrollbarX, gridY, gridH, 5, scroll, maxScr, vpRatio, sbHover);

        // 5) 右侧无框真实数据详情栏（仅在无滚动条时显示单条 1px 淡竖线，避免双竖线打架）
        if (maxScr <= 0f) {
            SurveyUiKit.vLine(g, detailSepX, bodyY, bodyY + bodyH, SurveyUiKit.HAIRLINE);
        }
        renderDetailColumn(g, mouseX, mouseY);

        // 6) 底部返回锚点与刻度尺
        renderFooter(g, mouseX, mouseY);

        // 7) 搜索框文本（快捷菜单打开时不绘制，避免文字透到浮层上）
        if (!this.shortcuts.isOpen()) {
            this.search.render(g, mouseX, mouseY, partialTick);
        }
        FeatherToast.render(g, this.width, this.height);

        // 8) 浮层严格最后绘制，且两者互斥（禁止弹窗套弹窗）
        g.flush();
        this.search.renderSuggestions(g, mouseX, mouseY);
        g.flush();
        this.shortcuts.render(g, mouseX, mouseY, ruleLabel());

        RenderSystem.enableDepthTest();
    }

    private void renderTopBar(GuiGraphics g, int mouseX, int mouseY) {
        // 左栏上方：主标题
        Component titleText = Component.translatable("gui.lensouls.photos.title");
        SurveyUiKit.drawScaledString(g, this.font, titleText, archX, headerY + 5, 1.15f, SurveyUiKit.INK);

        // 中栏上方：统一平面矩形搜索框
        boolean focused = this.search != null && this.search.isFocused();
        g.fill(searchX, searchY, searchX + searchW, searchY + searchH, SurveyUiKit.MATTE);
        g.renderOutline(searchX, searchY, searchW, searchH, focused ? SurveyUiKit.COBALT : SurveyUiKit.HAIRLINE);
        SurveyUiKit.drawSearchIcon(g, searchX + 7, searchY + (searchH - 1) / 2, focused ? SurveyUiKit.COBALT : SurveyUiKit.MUTED);

        // 含未解锁 / 仅收藏
        Component lockedLabel = Component.translatable(page == 0
                ? "gui.lensouls.photos.filter.locked_short"
                : "gui.lensouls.photos.filter.locked_set_short");
        boolean hovLocked = SurveyUiKit.isOver(mouseX, mouseY, chkLockedX, headerY, chkLockedW, headerH);
        SurveyUiKit.drawCheckbox(g, this.font, chkLockedX, headerY, headerH, lockedLabel, showLocked[page], hovLocked);

        Component favLabel = Component.translatable("gui.lensouls.photos.filter.favorites_short");
        boolean hovFav = SurveyUiKit.isOver(mouseX, mouseY, chkFavX, headerY, chkFavW, headerH);
        SurveyUiKit.drawCheckbox(g, this.font, chkFavX, headerY, headerH, favLabel, favoritesOnly[page], hovFav);

        // 一体白底分段控件 [ 阶段：S2 │ 当前 S2 ]（与搜索框同色同高，消除割裂感）
        int by = headerY + 1;
        int bh = 18;
        int segRight = locateStageX + locateStageW;
        boolean filtered = stageFilter >= 0;
        boolean hovStage = SurveyUiKit.isOver(mouseX, mouseY, stageBtnX, by, stageBtnW, bh);
        int current = menu.unlockedStage();
        int targetVal = current >= 4 ? 4 : current;
        boolean alreadyAtCurrent = stageFilter == targetVal;
        boolean hovLoc = SurveyUiKit.isOver(mouseX, mouseY, locateStageX, by, locateStageW, bh);

        g.fill(stageBtnX, by, segRight, by + bh, SurveyUiKit.RECESS);
        if (hovStage) {
            g.fill(stageBtnX, by, locateStageX, by + bh, SurveyUiKit.HAIRLINE);
        }
        if (hovLoc) {
            g.fill(locateStageX, by, segRight, by + bh, SurveyUiKit.HAIRLINE);
        }
        SurveyUiKit.vLine(g, locateStageX, by + 4, by + bh - 4, 0xFFC3CFE0);

        int stageTextCol = filtered ? SurveyUiKit.INK : SurveyUiKit.MUTED;
        long now = Util.getMillis();
        float animT = stageAnimMs == 0L ? 1f : SurveyUiKit.clamp01((now - stageAnimMs) / STAGE_ANIM_DURATION_MS);
        float ease = SurveyUiKit.easeOutCubic(animT);
        Component curTxt = Component.translatable("gui.lensouls.photos.stage.cycle", stageLabel(stageFilter));
        int baseTextY = by + (bh - 8) / 2;
        if (animT < 1f && prevStageFilter != stageFilter) {
            Component oldTxt = Component.translatable("gui.lensouls.photos.stage.cycle", stageLabel(prevStageFilter));
            int slideDist = 11;
            int oldY = baseTextY - Math.round(ease * slideDist * stageDir);
            int newY = baseTextY + Math.round((1f - ease) * slideDist * stageDir);
            g.enableScissor(stageBtnX + 1, by + 1, locateStageX - 1, by + bh - 1);
            SurveyUiKit.drawTextAlpha(g, this.font, oldTxt,
                    stageBtnX + (stageBtnW - this.font.width(oldTxt)) / 2, oldY,
                    SurveyUiKit.withAlpha(stageTextCol, 1f - ease));
            SurveyUiKit.drawTextAlpha(g, this.font, curTxt,
                    stageBtnX + (stageBtnW - this.font.width(curTxt)) / 2, newY,
                    SurveyUiKit.withAlpha(stageTextCol, ease));
            g.disableScissor();
        } else {
            g.drawString(this.font, curTxt, stageBtnX + (stageBtnW - this.font.width(curTxt)) / 2,
                    baseTextY, stageTextCol, false);
        }

        Component locateLabel = Component.translatable("gui.lensouls.photos.stage.locate_short", current);
        int locTextCol = alreadyAtCurrent ? SurveyUiKit.SOFT : (hovLoc ? SurveyUiKit.COBALT : SurveyUiKit.INK);
        g.drawString(this.font, locateLabel,
                locateStageX + (locateStageW - this.font.width(locateLabel)) / 2,
                baseTextY, locTextCol, false);

        // 右栏上方：RECESS 浅灰底快捷按钮（附下拉三角）+ 无框关闭（右缘与 detailX+detailW 齐平）
        boolean quickOpen = this.shortcuts.isOpen();
        boolean hovQuick = SurveyUiKit.isOver(mouseX, mouseY, quickX, quickY, quickW, quickH);
        int quickBg = quickOpen ? SurveyUiKit.INK : (hovQuick ? SurveyUiKit.HAIRLINE : SurveyUiKit.RECESS);
        int quickFg = quickOpen ? SurveyUiKit.WHITE : SurveyUiKit.INK;
        g.fill(quickX, quickY, quickX + quickW, quickY + quickH, quickBg);
        Component quickText = Component.translatable("gui.lensouls.photos.shortcut.short");
        int qtW = this.font.width(quickText);
        int groupW = qtW + 4 + 5;
        int qtX = quickX + (quickW - groupW) / 2;
        g.drawString(this.font, quickText, qtX, quickY + (quickH - 8) / 2, quickFg, false);
        SurveyUiKit.drawDownCaret(g, qtX + qtW + 6, quickY + quickH / 2, quickFg);

        boolean hovClose = SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize);
        if (hovClose) g.fill(closeX, closeY, closeX + closeSize, closeY + closeSize, SurveyUiKit.RECESS);
        SurveyUiKit.drawCloseX(g, closeX + closeSize / 2, closeY + closeSize / 2, hovClose ? SurveyUiKit.CRIMSON : SurveyUiKit.INK);
    }

    private void renderArchetypeRail(GuiGraphics g, int mouseX, int mouseY) {
        // 顶部无框 [生物 | 套装] 分段切换：激活态深墨底白字，静默态浅灰底
        boolean hoverPhoto = SurveyUiKit.isOver(mouseX, mouseY, tabPhotoX, tabY, tabPhotoW, tabH);
        boolean hoverSet = SurveyUiKit.isOver(mouseX, mouseY, tabSetX, tabY, tabSetW, tabH);
        g.fill(tabPhotoX, tabY, tabPhotoX + tabPhotoW, tabY + tabH,
                page == 0 ? SurveyUiKit.INK : (hoverPhoto ? SurveyUiKit.HAIRLINE : SurveyUiKit.RECESS));
        g.fill(tabSetX, tabY, tabSetX + tabSetW, tabY + tabH,
                page == 1 ? SurveyUiKit.INK : (hoverSet ? SurveyUiKit.HAIRLINE : SurveyUiKit.RECESS));
        Component photoTab = Component.translatable("gui.lensouls.photos.tab.short.photo");
        Component setTab = Component.translatable("gui.lensouls.photos.tab.short.set");
        g.drawString(this.font, photoTab, tabPhotoX + (tabPhotoW - this.font.width(photoTab)) / 2,
                tabY + (tabH - 8) / 2, page == 0 ? SurveyUiKit.WHITE : (hoverPhoto ? SurveyUiKit.INK : SurveyUiKit.MUTED), false);
        g.drawString(this.font, setTab, tabSetX + (tabSetW - this.font.width(setTab)) / 2,
                tabY + (tabH - 8) / 2, page == 1 ? SurveyUiKit.WHITE : (hoverSet ? SurveyUiKit.INK : SurveyUiKit.MUTED), false);

        Archetype[] all = Archetype.values();
        for (int i = 0; i < all.length; i++) {
            Archetype a = all[i];
            int ry = archStartY + i * archRowH;
            boolean active = (a == Archetype.ALL) ? selectedArchetypes.isEmpty() : selectedArchetypes.contains(a);
            boolean hov = !mouseOverPopup(mouseX, mouseY) && SurveyUiKit.isOver(mouseX, mouseY, archX, ry, archW, archRowH);
            if (active) {
                g.fill(archX, ry + 1, archX + archW, ry + archRowH - 1, SurveyUiKit.COBALT);
            } else if (hov) {
                g.fill(archX, ry + 1, archX + archW, ry + archRowH - 1, SurveyUiKit.RECESS);
            }
            String num = String.format("%02d", i);
            g.drawString(this.font, num, archX + 4, ry + (archRowH - 8) / 2,
                    active ? 0xFFCDE0FF : SurveyUiKit.SOFT, false);
            String label = SurveyUiKit.ellipsize(this.font, Component.translatable(a.langKey()).getString(), archW - 22);
            g.drawString(this.font, label, archX + 20, ry + (archRowH - 8) / 2,
                    active ? SurveyUiKit.WHITE : SurveyUiKit.INK, false);
        }
    }

    private void renderCellBackground(GuiGraphics g, GalleryEntry entry, int x, int y, boolean hover) {
        boolean sel = entry.id().equals(selectedId);
        int bg = entry.unlocked() ? SurveyUiKit.MATTE : SurveyUiKit.RECESS;
        SurveyUiKit.fillChamfer(g, x, y, cellW, cellH, 6, bg);
        if (sel) {
            SurveyUiKit.outlineChamfer(g, x, y, cellW, cellH, 6, SurveyUiKit.COBALT, 2);
        } else if (hover) {
            SurveyUiKit.outlineChamfer(g, x, y, cellW, cellH, 6, SurveyUiKit.HAIRLINE, 1);
        }
    }

    /**
     * 格子内的真实 3D 实体渲染（严格限制在模型裁剪区内，永不越界到名称条或邻格）。
     * 模型异步加载期间显示与真实尺寸对齐的占位图标，防止页面乱跳。
     */
    private void renderCellEntity(GuiGraphics g, GalleryEntry entry, int x, int y) {
        if (entry.isSet()) return;

        int sx = x + 2;
        int sy = y + 2;
        int ex = x + cellW - 2;
        int ey = y + cellH - NAME_STRIP_H - 2;
        if (sx >= ex || sy >= ey) return;

        Mob mob = crashedModels.contains(entry.id()) ? null : PhotoGalleryEntityCache.get(entry.id());
        if (mob == null) {
            // 仅渲染居中的刷怪蛋真实物品图标（#1 不画占位灰方块）
            try {
                ItemStack icon = PhotoBadgeIcon.getEggStack(ResourceLocation.tryParse(entry.id()));
                if (icon != null && !icon.isEmpty()) {
                    g.renderItem(icon, sx + (ex - sx - 16) / 2, sy + (ey - sy - 16) / 2);
                }
            } catch (Throwable ignored) {
            }
            return;
        }

        g.enableScissor(sx, sy, ex, ey);
        var pose = g.pose();
        Matrix4f saved = new Matrix4f(pose.last().pose());
        pose.pushPose();
        try {
            float baselineY = ey - 1.0F;
            float availH = Math.max(8.0F, (ey - sy) - 4.0F);
            float availW = Math.max(8.0F, (ex - sx) - 6.0F);
            float bbH = Math.max(0.05F, mob.getBbHeight());
            float bbW = Math.max(0.05F, mob.getBbWidth());
            float size = Math.min(availW / bbW, availH / bbH);
            InventoryScreen.renderEntityInInventory(g,
                    sx + (ex - sx) / 2.0F, baselineY, size,
                    new Vector3f(),
                    new Quaternionf().rotationXYZ(0.43633232F, (float) Math.PI, (float) Math.PI),
                    null, mob);
        } catch (Throwable t) {
            crashedModels.add(entry.id());
            LenSouls.LOGGER.error("[PhotoGallery] 渲染生物模型失败: {}", entry.id(), t);
            pose.last().pose().set(saved);
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }

    private void renderCellOverlay(GuiGraphics g, GalleryEntry entry, int x, int y,
                                   boolean cardHover, int mouseX, int mouseY) {
        if (entry.isSet()) {
            String title = SurveyUiKit.ellipsize(this.font, entry.name().getString(), cellW - 16);
            g.drawString(this.font, title, x + 7, y + Math.round(cellH * 0.30f),
                    entry.unlocked() ? SurveyUiKit.INK : SurveyUiKit.MUTED, false);
            String prog = entry.collected() + " / " + entry.collectedTotal();
            g.drawString(this.font, prog, x + 7, y + Math.round(cellH * 0.56f),
                    entry.complete() ? SurveyUiKit.EMERALD : SurveyUiKit.COBALT, false);
            if (entry.complete()) {
                SurveyUiKit.drawCheck(g, x + cellW - 10, y + cellH - 10, SurveyUiKit.EMERALD);
            }
        } else {
            String name = SurveyUiKit.ellipsize(this.font, entry.name().getString(), cellW - 10);
            int nx = x + (cellW - this.font.width(name)) / 2;
            int ny = y + cellH - NAME_STRIP_H + 1;
            g.drawString(this.font, name, nx, ny, entry.unlocked() ? SurveyUiKit.INK : SurveyUiKit.MUTED, false);
        }

        // 贴角 45° 三角标（呼应右下切角；收藏右上角平时淡化提示可点，新解锁左上角猩红）
        boolean sel = entry.id().equals(selectedId);
        int inset = sel ? 2 : 0;
        int tri = 9;
        boolean cornerHover = cardHover && isOverStar(mouseX, mouseY, x, y);
        int favCornerCol;
        if (entry.favorite()) {
            favCornerCol = SurveyUiKit.GOLD;
        } else if (cornerHover) {
            favCornerCol = 0xFFE0BA6E;
        } else if (cardHover || sel) {
            favCornerCol = 0xFFC0CEDF;
        } else {
            favCornerCol = entry.unlocked() ? 0xFFE3E9F2 : 0xFFD4DDE8;
        }
        SurveyUiKit.fillTopRightTriangle(g, x + cellW - inset, y + inset, tri, favCornerCol);

        if (!entry.isSet() && PhotoGalleryClientCache.isNewlyUnlocked(entry.id())) {
            SurveyUiKit.fillTopLeftTriangle(g, x + inset, y + inset, tri, SurveyUiKit.CRIMSON);
        }
    }

    private void renderDetailColumn(GuiGraphics g, int mouseX, int mouseY) {
        detailMemberHits.clear();
        GalleryEntry entry = findEntryById(selectedId);
        if (entry == null) {
            Component none = Component.translatable("gui.lensouls.photos.detail.none");
            g.drawString(this.font, none, detailX, bodyY + 12, SurveyUiKit.MUTED, false);
            return;
        }

        int y = bodyY + 2;
        int playerStage = menu.unlockedStage();
        int maxContentY = actBtnY - 8;

        if (!entry.isSet()) {
            int st = PhotoGalleryCatalog.entityStage(entry.id());
            String stTag = st >= 4 ? "S4-S5" : "S" + st;
            String modName = PhotoGalleryCatalog.sourceModName(entry.id());
            g.drawString(this.font, stTag + " · " + SurveyUiKit.ellipsize(this.font, modName, detailW - 36),
                    detailX, y, SurveyUiKit.MUTED, false);
            y += 12;

            // 异常状态标签（只给异常状态贴标，正常可遇不贴绿标）
            if (!entry.unlocked()) {
                String lbl = Component.translatable("gui.lensouls.photos.status.locked").getString();
                g.fill(detailX, y, detailX + this.font.width(lbl) + 8, y + 12, SurveyUiKit.RECESS);
                g.drawString(this.font, lbl, detailX + 4, y + 2, SurveyUiKit.MUTED, false);
                y += 16;
            } else if (st > playerStage) {
                String lbl = Component.translatable("gui.lensouls.photos.status.above_stage", st).getString();
                g.fill(detailX, y, detailX + this.font.width(lbl) + 8, y + 12, SurveyUiKit.CRIMSON_SOFT);
                g.drawString(this.font, lbl, detailX + 4, y + 2, SurveyUiKit.CRIMSON, false);
                y += 16;
            }

            // 实体名称
            String mobName = SurveyUiKit.ellipsize(this.font, entry.name().getString(), Math.round(detailW / 1.2f));
            SurveyUiKit.drawScaledString(g, this.font, mobName, detailX, y, 1.2f, SurveyUiKit.INK);
            y += 16;

            SurveyUiKit.hLine(g, detailX, detailX + detailW, y, SurveyUiKit.HAIRLINE);
            y += 7;

            // 真实佩戴属性（来自 PhotoSpecialEffects）
            List<Component> worn = PhotoSpecialEffects.describeWornAttributes(
                    entry.id(), PhotographEffectRegistry.descriptionText(entry.id()));
            if (worn.isEmpty()) {
                String fallback = PhotographEffectRegistry.descriptionText(entry.id());
                if (fallback != null && !fallback.isEmpty()) {
                    for (FormattedCharSequence line : this.font.split(Component.literal(fallback), detailW)) {
                        if (y + 10 > maxContentY - 40) break;
                        g.drawString(this.font, line, detailX, y, SurveyUiKit.INK, false);
                        y += 10;
                    }
                }
            } else {
                for (Component c : worn) {
                    if (y + 10 > maxContentY - 46) break;
                    String plain = c.getString().replaceAll("§[0-9a-fk-or]", "");
                    for (FormattedCharSequence line : this.font.split(Component.literal(plain), detailW)) {
                        if (y + 10 > maxContentY - 46) break;
                        g.drawString(this.font, line, detailX, y, SurveyUiKit.INK, false);
                        y += 10;
                    }
                }
            }

            // 所属真实套装进度与缺卡标记（只标缺卡，不画假在线绿点）
            List<String> sets = PhotoSetRegistry.getSets(entry.id());
            if (!sets.isEmpty() && y + 28 < maxContentY) {
                y += 6;
                SurveyUiKit.hLine(g, detailX, detailX + detailW, y, SurveyUiKit.HAIRLINE);
                y += 7;
                String setId = sets.get(0);
                PhotoSetDefs.SetDef def = PhotoSetDefs.get(setId);
                String setName = def != null ? def.name() : setId;
                List<String> members = PhotoSetRegistry.getMembers(setId);
                int have = 0;
                for (String m : members) {
                    if (PhotoGalleryClientCache.isUnlocked(m)) have++;
                }
                String prog = have + " / " + members.size();
                g.drawString(this.font, SurveyUiKit.ellipsize(this.font, setName, detailW - this.font.width(prog) - 6),
                        detailX, y, SurveyUiKit.INK, false);
                g.drawString(this.font, prog, detailX + detailW - this.font.width(prog), y, SurveyUiKit.COBALT, false);
                y += 12;

                int shown = 0;
                for (String m : members) {
                    if (shown >= 4 || y + 10 > maxContentY) break;
                    boolean ok = PhotoGalleryClientCache.isUnlocked(m);
                    int rx = detailX - 4;
                    int ry = y - 1;
                    int rw = detailW + 8;
                    int rh = 10;
                    boolean rowHov = !mouseOverPopup(mouseX, mouseY) && SurveyUiKit.isOver(mouseX, mouseY, rx, ry, rw, rh);
                    if (rowHov) g.fill(rx, ry, rx + rw, ry + rh, SurveyUiKit.RECESS);
                    detailMemberHits.add(new MemberHit(m, rx, ry, rw, rh));
                    String mName = SurveyUiKit.ellipsize(this.font, PhotoGalleryNameIndex.displayName(m), detailW - (ok ? 4 : 40));
                    g.drawString(this.font, mName, detailX, y, ok ? SurveyUiKit.INK : SurveyUiKit.MUTED, false);
                    if (!ok) {
                        String miss = Component.translatable("gui.lensouls.photos.detail.missing").getString();
                        g.drawString(this.font, miss, detailX + detailW - this.font.width(miss), y, SurveyUiKit.CRIMSON, false);
                    }
                    y += 10;
                    shown++;
                }
            }
        } else {
            // 套装详情
            int st = PhotoGalleryCatalog.setStage(entry.id());
            String stTag = st >= 4 ? "S4-S5" : "S" + st;
            g.drawString(this.font, stTag + " · " + entry.collected() + " / " + entry.collectedTotal(),
                    detailX, y, SurveyUiKit.MUTED, false);
            y += 12;
            String setTitle = SurveyUiKit.ellipsize(this.font, entry.name().getString(), Math.round(detailW / 1.15f));
            SurveyUiKit.drawScaledString(g, this.font, setTitle, detailX, y, 1.15f, SurveyUiKit.INK);
            y += 15;
            SurveyUiKit.hLine(g, detailX, detailX + detailW, y, SurveyUiKit.HAIRLINE);
            y += 7;

            PhotoSetDefs.SetDef def = PhotoSetDefs.get(entry.id());
            if (def != null) {
                for (PhotoSetDefs.Tier tier : def.tiers()) {
                    for (Component line : PhotoSetRegistry.formatTier(tier)) {
                        if (y + 10 > maxContentY - 40) break;
                        String plain = line.getString().replaceAll("§[0-9a-fk-or]", "");
                        for (FormattedCharSequence wrapped : this.font.split(Component.literal(plain), detailW)) {
                            if (y + 10 > maxContentY - 40) break;
                            g.drawString(this.font, wrapped, detailX, y, SurveyUiKit.INK, false);
                            y += 10;
                        }
                    }
                }
            }
            if (y + 20 < maxContentY && !"boss_barrage".equals(entry.id())) {
                y += 5;
                SurveyUiKit.hLine(g, detailX, detailX + detailW, y, SurveyUiKit.HAIRLINE);
                y += 6;
                int shown = 0;
                for (String m : PhotoSetRegistry.getMembers(entry.id())) {
                    if (shown >= 5 || y + 10 > maxContentY) break;
                    boolean ok = PhotoGalleryClientCache.isUnlocked(m);
                    int rx = detailX - 4;
                    int ry = y - 1;
                    int rw = detailW + 8;
                    int rh = 10;
                    boolean rowHov = !mouseOverPopup(mouseX, mouseY) && SurveyUiKit.isOver(mouseX, mouseY, rx, ry, rw, rh);
                    if (rowHov) g.fill(rx, ry, rx + rw, ry + rh, SurveyUiKit.RECESS);
                    detailMemberHits.add(new MemberHit(m, rx, ry, rw, rh));
                    String mName = SurveyUiKit.ellipsize(this.font, PhotoGalleryNameIndex.displayName(m), detailW - (ok ? 4 : 40));
                    g.drawString(this.font, mName, detailX, y, ok ? SurveyUiKit.INK : SurveyUiKit.MUTED, false);
                    if (!ok) {
                        String miss = Component.translatable("gui.lensouls.photos.detail.missing").getString();
                        g.drawString(this.font, miss, detailX + detailW - this.font.width(miss), y, SurveyUiKit.CRIMSON, false);
                    }
                    y += 10;
                    shown++;
                }
            }
        }

        // 底部具体动作按钮（按规则写清：发放到物品栏 / 直接装备）
        boolean canAct = entry.isSet() ? entry.collected() > 0 : entry.unlocked();
        PhotoGalleryData.ClickRule rule = this.menu == null ? PhotoGalleryData.ClickRule.GRANT : this.menu.clickRule();
        Component actLabel = !canAct
                ? Component.translatable("gui.lensouls.photos.status.locked")
                : Component.translatable(rule == PhotoGalleryData.ClickRule.EQUIP
                        ? "gui.lensouls.photos.action.equip"
                        : "gui.lensouls.photos.action.grant");
        boolean hovAct = canAct && SurveyUiKit.isOver(mouseX, mouseY, actBtnX, actBtnY, actBtnW, actBtnH);
        SurveyUiKit.fillChamfer(g, actBtnX, actBtnY, actBtnW, actBtnH, 6,
                !canAct ? SurveyUiKit.RECESS : (hovAct ? SurveyUiKit.COBALT_HOVER : SurveyUiKit.COBALT));
        g.drawString(this.font, actLabel,
                actBtnX + (actBtnW - this.font.width(actLabel)) / 2,
                actBtnY + (actBtnH - 8) / 2, canAct ? SurveyUiKit.WHITE : SurveyUiKit.MUTED, false);

        Component favLbl = Component.translatable(entry.favorite()
                ? "gui.lensouls.photos.action.unfav"
                : "gui.lensouls.photos.action.fav");
        boolean hovFavBtn = SurveyUiKit.isOver(mouseX, mouseY, favBtnX, favBtnY, favBtnW, favBtnH);
        g.fill(favBtnX, favBtnY, favBtnX + favBtnW, favBtnY + favBtnH, hovFavBtn ? SurveyUiKit.HAIRLINE : SurveyUiKit.RECESS);
        g.drawString(this.font, favLbl,
                favBtnX + (favBtnW - this.font.width(favLbl)) / 2,
                favBtnY + (favBtnH - 8) / 2, entry.favorite() ? SurveyUiKit.GOLD : SurveyUiKit.INK, false);
    }

    private void renderFooter(GuiGraphics g, int mouseX, int mouseY) {
        boolean hovBack = SurveyUiKit.isOver(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);
        SurveyUiKit.drawBackAnchor(g, this.font, backBtnX, backBtnY, backBtnH,
                Component.translatable("gui.lensouls.ui.back"), hovBack, true);

        int unlocked = PhotoGalleryClientCache.unlockedCount();
        int total = PhotoGalleryCatalog.photoIds().size();
        String countText = total > 0
                ? Component.translatable("gui.lensouls.photos.footer.count", unlocked, total).getString()
                : "";
        int countW = this.font.width(countText);
        int rightEdge = detailX + detailW;
        int barX = gridX;
        int barW = Math.max(40, (rightEdge - countW - 12) - barX);

        long now = Util.getMillis();
        float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;
        boolean hovProg = SurveyUiKit.isOver(mouseX, mouseY, barX, footerY, rightEdge - barX, footerH);
        footerProgHover = SurveyUiKit.approach(footerProgHover, hovProg ? 1f : 0f, 10f, dt);

        int trackCol = SurveyUiKit.lerpColor(0xFFDCE3EE, SurveyUiKit.HAIRLINE, footerProgHover);
        int fillCol = SurveyUiKit.lerpColor(0xFFA9BCD8, SurveyUiKit.COBALT, footerProgHover);
        int textCol = SurveyUiKit.lerpColor(0xFF9AA8BC, SurveyUiKit.MUTED, footerProgHover);

        if (!countText.isEmpty()) {
            g.drawString(this.font, countText, rightEdge - countW, footerY + (footerH - 8) / 2, textCol, false);
        }
        float ratio = total > 0 ? unlocked / (float) total : 0f;
        SurveyUiKit.drawProgressBar(g, barX, footerY + footerH / 2 - 1, barW, 3, ratio, trackCol, fillCol);
    }

    private Component ruleLabel() {
        PhotoGalleryData.ClickRule rule = this.menu == null ? PhotoGalleryData.ClickRule.GRANT : this.menu.clickRule();
        return Component.translatable(rule == PhotoGalleryData.ClickRule.GRANT
                ? "gui.lensouls.photos.rule.grant"
                : "gui.lensouls.photos.rule.equip");
    }

    // ========== 交互 ==========

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 1) 右上关闭 & 左下返回
        if (SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize)
                || SurveyUiKit.isOver(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH)) {
            this.onClose();
            return true;
        }

        // 2) 搜索框聚焦时右键清空
        if (button == 1 && this.search.isFocused()) {
            this.search.setValue("");
            scroll = 0f;
            repopulate();
            return true;
        }

        // 3) 快捷功能按钮与浮层（与搜索补全严格互斥，绝不弹窗套弹窗）
        if (SurveyUiKit.isOver(mouseX, mouseY, quickX, quickY, quickW, quickH)) {
            this.shortcuts.toggle();
            if (this.shortcuts.isOpen()) {
                this.search.setFocused(false);
                this.search.setSuggestions(List.of());
            }
            return true;
        }
        if (this.shortcuts.mouseClicked(mouseX, mouseY, this::onShortcutRow)) {
            return true;
        }
        if (this.shortcuts.isOpen()) {
            this.shortcuts.close();
        }

        // 4) 搜索补全点击
        if (this.search.isFocused() && this.search.mouseClickedSuggestions(mouseX, mouseY)) {
            return true;
        }

        // 5) 搜索框点击
        if (SurveyUiKit.isOver(mouseX, mouseY, searchX, searchY, searchW, searchH)) {
            this.shortcuts.close();
            this.setFocused(this.search);
            this.search.mouseClicked(mouseX, mouseY, button);
            refreshSuggestions();
            return true;
        }
        this.search.setFocused(false);

        // 6) 左栏顶 [生物 | 套装]
        if (SurveyUiKit.isOver(mouseX, mouseY, tabPhotoX, tabY, tabPhotoW, tabH)) {
            switchPage(0);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, tabSetX, tabY, tabSetW, tabH)) {
            switchPage(1);
            return true;
        }

        // 7) 含未解锁 / 仅收藏复选框
        if (SurveyUiKit.isOver(mouseX, mouseY, chkLockedX, headerY, chkLockedW, headerH)) {
            showLocked[page] = !showLocked[page];
            scroll = 0f;
            repopulate();
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, chkFavX, headerY, chkFavW, headerH)) {
            favoritesOnly[page] = !favoritesOnly[page];
            scroll = 0f;
            repopulate();
            return true;
        }

        // 8) 单一阶段循环按钮（左键向前 / 右键向后）& 定位当前阶段
        if (SurveyUiKit.isOver(mouseX, mouseY, stageBtnX, headerY + 1, stageBtnW, 18)) {
            cycleStageFilter(button == 1 ? -1 : 1);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, locateStageX, headerY + 1, locateStageW, 18)) {
            int cur = menu.unlockedStage();
            int targetVal = cur >= 4 ? 4 : cur;
            setStageFilter(targetVal, targetVal >= stageFilter ? 1 : -1);
            return true;
        }

        // 9) 左侧流派多选
        Archetype[] allArch = Archetype.values();
        for (int i = 0; i < allArch.length; i++) {
            int ry = archStartY + i * archRowH;
            if (SurveyUiKit.isOver(mouseX, mouseY, archX, ry, archW, archRowH)) {
                Archetype a = allArch[i];
                if (a == Archetype.ALL) {
                    selectedArchetypes.clear();
                } else if (selectedArchetypes.contains(a)) {
                    selectedArchetypes.remove(a);
                } else {
                    selectedArchetypes.add(a);
                }
                scroll = 0f;
                repopulate();
                return true;
            }
        }

        // 10) 右侧详情栏动作按钮与套装成员整行点击跳转
        for (MemberHit hit : detailMemberHits) {
            if (SurveyUiKit.isOver(mouseX, mouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                jumpToMob(hit.entityId());
                return true;
            }
        }
        GalleryEntry sel = findEntryById(selectedId);
        if (sel != null) {
            if (SurveyUiKit.isOver(mouseX, mouseY, actBtnX, actBtnY, actBtnW, actBtnH)) {
                boolean canAct = sel.isSet() ? sel.collected() > 0 : sel.unlocked();
                if (canAct) triggerEntryAction(sel);
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, favBtnX, favBtnY, favBtnW, favBtnH)) {
                PacketDistributor.sendToServer(PhotoGalleryActionPacket.toggleFavorite(sel.favoriteKey()));
                return true;
            }
        }

        // 11) 滚动条拖动/跳转
        if (SurveyUiKit.isOver(mouseX, mouseY, scrollbarX - 2, gridY, 9, gridH) && maxScroll() > 0f) {
            float vpRatio = contentHeight() > 0f ? gridH / contentHeight() : 1f;
            int thumbH = Math.max(16, Math.min(gridH, Math.round(gridH * vpRatio)));
            int travel = Math.max(1, gridH - thumbH);
            int thumbY = gridY + Math.round((scroll / maxScroll()) * travel);
            if (mouseY >= thumbY && mouseY <= thumbY + thumbH) {
                scrollDragging = true;
                scrollGrabOffset = mouseY - thumbY;
            } else {
                float ratio = (float) ((mouseY - gridY - thumbH / 2.0) / travel);
                scroll = Math.max(0f, Math.min(maxScroll(), ratio * maxScroll()));
            }
            return true;
        }

        // 12) 网格卡片：单击选中看详情，双击直接发放/装备，点星标切收藏
        int idx = indexAt(mouseX, mouseY);
        if (idx >= 0) {
            GalleryEntry entry = entries.get(idx);
            if (isOverStar(mouseX, mouseY, cellX(idx), cellY(idx))) {
                PacketDistributor.sendToServer(PhotoGalleryActionPacket.toggleFavorite(entry.favoriteKey()));
                return true;
            }
            selectedId = entry.id();
            if (!entry.isSet()) {
                PhotoGalleryClientCache.markSeen(entry.id());
            }
            long now = System.currentTimeMillis();
            if (entry.id().equals(lastClickId) && (now - lastClickMs) <= DOUBLE_CLICK_MS) {
                triggerEntryAction(entry);
                lastClickId = null;
            } else {
                lastClickId = entry.id();
                lastClickMs = now;
            }
            return true;
        }

        return true;
    }

    private void jumpToMob(String entityId) {
        if (entityId == null || entityId.isEmpty()) return;
        if (page != 0) {
            switchPage(0);
        }
        if (findEntryById(entityId) == null) {
            stageFilter = -1;
            selectedArchetypes.clear();
            showLocked[0] = true;
            favoritesOnly[0] = false;
            if (this.search != null) this.search.setValue("");
            searchText[0] = "";
            repopulate();
        }
        selectedId = entityId;
        PhotoGalleryClientCache.markSeen(entityId);
        for (int i = 0; i < entries.size(); i++) {
            if (entityId.equals(entries.get(i).id())) {
                int row = i / cols;
                float top = row * (float) rowPitch;
                if (top < scroll) scroll = top;
                else if (top + cellH > scroll + gridH) scroll = top + cellH - gridH;
                scroll = Math.max(0f, Math.min(maxScroll(), scroll));
                break;
            }
        }
    }

    private void triggerEntryAction(GalleryEntry entry) {
        if (entry.isSet()) {
            PacketDistributor.sendToServer(PhotoGalleryActionPacket.clickSet(entry.id()));
        } else {
            PacketDistributor.sendToServer(PhotoGalleryActionPacket.clickCell(entry.id()));
        }
    }

    private void onShortcutRow(int row) {
        if (row == PhotoGalleryShortcutPanel.ROW_CLEAR) {
            PacketDistributor.sendToServer(new PhotoGalleryShortcutPacket(PhotoGalleryShortcutPacket.ACTION_CLEAR_EQUIPPED));
        } else if (row == PhotoGalleryShortcutPanel.ROW_DEDUPE) {
            PacketDistributor.sendToServer(new PhotoGalleryShortcutPacket(PhotoGalleryShortcutPacket.ACTION_DEDUPE));
        } else if (row == PhotoGalleryShortcutPanel.ROW_RULE) {
            PhotoGalleryData.ClickRule next = (this.menu == null
                    ? PhotoGalleryData.ClickRule.GRANT : this.menu.clickRule()).next();
            PacketDistributor.sendToServer(PhotoGalleryActionPacket.setRule(next));
        }
    }

    private void switchPage(int newPage) {
        if (newPage == page) return;
        page = newPage;
        this.search.setValue(searchText[page]);
        updateSearchHint();
        this.search.setSuggestions(List.of());
        selectedId = null;
        scroll = 0f;
        computeLayout();
        repopulate();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.scrollDragging && maxScroll() > 0f) {
            float vpRatio = contentHeight() > 0f ? gridH / contentHeight() : 1f;
            int thumbH = Math.max(16, Math.min(gridH, Math.round(gridH * vpRatio)));
            int travel = Math.max(1, gridH - thumbH);
            float ratio = (float) ((mouseY - scrollGrabOffset - gridY) / travel);
            scroll = Math.max(0f, Math.min(maxScroll(), ratio * maxScroll()));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.scrollDragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.search.isFocused() && this.search.mouseScrolledSuggestions(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, gridX, gridY, gridW + 14, gridH)) {
            scroll = Math.max(0f, Math.min(maxScroll(), scroll + (float) (-scrollY * rowPitch * 0.6f)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (this.shortcuts.isOpen()) {
                this.shortcuts.close();
                return true;
            }
            if (this.search.isSuggestionsVisible()) {
                this.search.setSuggestions(List.of());
                return true;
            }
            this.onClose();
            return true;
        }
        if (this.search.isFocused() && this.search.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (!this.search.isFocused() && keyCode == GLFW.GLFW_KEY_E) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.search.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft mc = this.minecraft;
        if (mc == null || mc.player == null) {
            super.onClose();
            return;
        }
        CursorKeeper.remember();
        mc.player.closeContainer();
        super.onClose();
        CursorKeeper.restore();
    }
}
