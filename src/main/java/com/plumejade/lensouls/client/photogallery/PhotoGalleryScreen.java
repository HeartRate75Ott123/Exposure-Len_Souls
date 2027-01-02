package com.plumejade.lensouls.client.photogallery;

import com.mojang.blaze3d.systems.RenderSystem;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.client.PhotoBadgeIcon;
import com.plumejade.lensouls.client.feather.CursorKeeper;
import com.plumejade.lensouls.client.feather.FeatherToast;
import com.plumejade.lensouls.client.photogallery.PhotoGalleryCatalog.Archetype;
import com.plumejade.lensouls.client.ui.SurveyUiKit;
import com.plumejade.lensouls.client.ui.SurveyUiKit.Spring;
import com.plumejade.lensouls.client.ui.SurveyUiSounds;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
    private static final float OPEN_MS = 160f;
    private static final float GRID_REFRESH_MS = 130f;
    private static final float DETAIL_FADE_MS = 135f;
    private static final float JUMP_PULSE_MS = 550f;

    private static final int PRESS_NONE = 0;
    private static final int PRESS_ACT = 1;
    private static final int PRESS_FAV = 2;
    private static final int PRESS_QUICK = 3;
    private static final int PRESS_CLOSE = 4;
    private static final int PRESS_BACK = 5;
    private static final int PRESS_STAGE = 6;
    private static final int PRESS_LOCATE = 7;

    private static final class CellAnim {
        float hover = 0f;
        float select = 0f;
        float favAnim = 0f;
        float favPop = 0f;
        float press = 0f;
        float yawOffset = 0f;
        boolean favInit = false;
    }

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

    // 惯性滚动与橡皮筋回弹
    private float targetScroll = 0f;
    private float visualScroll = 0f;
    private float overscroll = 0f;
    private boolean scrollDragging = false;
    private double scrollGrabOffset = 0;
    private int hoveredIndex = -1;
    private int lastHoveredIndex = -1;
    private float sbHoverAnim = 0f;

    // 动画状态
    private final long openMs;
    private long lastFrameNanos = 0L;
    private float footerProgHover = 0f;
    private float footerProgRatio = 0f;
    private float gridRefreshAnim = 1f;
    private float detailAnim = 1f;
    private String lastDetailId = null;

    private String jumpPulseId = null;
    private float jumpPulseAnim = 0f;

    private final Spring pageTabSpring = Spring.snappy(0f);
    private final Spring archHoverY = Spring.snappy(0f);
    private float archHoverAlpha = 0f;
    private int lastArchHoverIdx = -1;
    private boolean archHoverInit = false;
    private final float[] archSweep = new float[Archetype.values().length];

    private final Spring memberHoverY = Spring.snappy(0f);
    private float memberHoverAlpha = 0f;
    private int lastMemberHoverIdx = -1;
    private boolean memberHoverInit = false;

    private float chkLockedAnim = 1f;
    private float chkLockedHover = 0f;
    private float chkFavAnim = 0f;
    private float chkFavHover = 0f;

    private float actHover = 0f;
    private final Spring actPress = Spring.tactile(0f);
    private float favHover = 0f;
    private final Spring favPress = Spring.tactile(0f);
    private float quickHover = 0f;
    private final Spring quickPress = Spring.tactile(0f);
    private float closeHover = 0f;
    private final Spring closePress = Spring.tactile(0f);
    private float backHover = 0f;
    private final Spring backPress = Spring.tactile(0f);
    private float stageHover = 0f;
    private final Spring stagePress = Spring.tactile(0f);
    private float locateHover = 0f;
    private final Spring locatePress = Spring.tactile(0f);
    private int pressedControl = PRESS_NONE;
    private String pressedCellId = null;

    private final Map<String, CellAnim> cellAnims = new HashMap<>();
    private final Set<String> crashedModels = new HashSet<>();
    private final List<MemberHit> detailMemberHits = new ArrayList<>();
    private int lastSeenRevision = Integer.MIN_VALUE;

    // ===== 自适应高清逻辑视口 =====
    private SurveyUiKit.UiViewport vp;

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
        this.openMs = Util.getMillis();
        this.lastFrameNanos = System.nanoTime();
        this.archSweep[0] = 1f; // ALL 默认选中
        SurveyUiSounds.playOpen();
    }

    @Override
    public PhotoGalleryMenu getMenu() {
        return this.menu;
    }

    @Override
    protected void init() {
        super.init();
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        this.vp = SurveyUiKit.UiViewport.forScreen(mc);
        computeLayout();

        int inputY = searchY + (searchH - 8) / 2;
        this.search = new PhotoGallerySearchWidget(searchX + 14, inputY, Math.max(40, searchW - 18), Math.max(10, searchH - 4));
        this.search.setSuggestionAnchor(searchX, searchY + searchH + 1, searchW);
        this.search.setSuggestionBounds(vp.width - marginX, footerY - 6);
        this.search.setCornerRadius(2);
        this.search.setTextColor(SurveyUiKit.INK);
        this.search.setTextColorUneditable(SurveyUiKit.MUTED);
        this.search.setValue(searchText[page]);
        this.search.setResponder(text -> {
            searchText[page] = text;
            resetScroll();
            repopulate();
            if (!this.search.isApplyingSuggestion()) refreshSuggestions();
        });
        this.search.setOnAccept(s -> {
            repopulate();
            if (s.keepOpen()) refreshSuggestions();
        });
        updateSearchHint();

        int shortcutW = Math.max(176, Math.min(240, vp.width / 2));
        int shortcutX = Math.max(marginX, quickX + quickW - shortcutW);
        this.shortcuts = new PhotoGalleryShortcutPanel(shortcutX, quickY + quickH + 2, shortcutW, 18, 2);

        CursorKeeper.center();
        PacketDistributor.sendToServer(PhotoGalleryActionPacket.requestSync());
        PhotoGalleryCatalog.warmUp();
        repopulate();
        this.lastSeenRevision = PhotoGalleryClientCache.revision();
    }

    private SurveyUiKit.UiViewport ensureViewport() {
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (this.vp == null || !this.vp.matches(mc)) {
            this.vp = SurveyUiKit.UiViewport.forScreen(mc);
            computeLayout();
            syncSearchRect();
        }
        return this.vp;
    }

    private void syncSearchRect() {
        if (this.search == null) return;
        this.search.setX(searchX + 14);
        this.search.setY(searchY + (searchH - 8) / 2);
        this.search.setWidth(Math.max(40, searchW - 18));
        this.search.setSuggestionAnchor(searchX, searchY + searchH + 1, searchW);
        if (this.vp != null) {
            this.search.setSuggestionBounds(vp.width - marginX, footerY - 6);
        }
    }

    private void computeLayout() {
        int vw = vp != null ? vp.width : this.width;
        int vh = vp != null ? vp.height : this.height;
        this.marginX = SurveyUiKit.contentMarginX(vw);
        this.headerY = 10;
        this.headerH = 20;
        this.headerBottomY = headerY + headerH + 6;

        this.footerH = 18;
        this.footerY = vh - footerH - 8;
        this.bodyY = headerBottomY + 8;
        this.bodyH = Math.max(60, footerY - 8 - bodyY);

        // 先确定三栏竖线基准，单行顶栏严格对齐这三条栏线
        this.archX = marginX;
        this.archW = Math.max(76, Math.min(96, vw / 7));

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

        this.detailW = Math.max(132, Math.min(182, Math.round(vw * 0.27f)));
        this.detailX = vw - marginX - detailW;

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
        this.closeX = vw - marginX - closeSize;
        this.closeY = headerY + (headerH - closeSize) / 2;

        Component quickLabel = Component.translatable("gui.lensouls.photos.shortcut.short");
        this.quickW = this.font.width(quickLabel) + 20;
        this.quickH = 18;
        this.quickX = closeX - 6 - quickW;
        this.quickY = headerY + (headerH - quickH) / 2;

        // 单行顶栏中栏：搜索框 + [含未解锁] [仅收藏] + 一体分段 [ 阶段：X │ 当前 S? ]
        Component locateLabel = Component.translatable("gui.lensouls.photos.stage.locate_short", menu.unlockedStage());
        this.locateStageW = this.font.width(locateLabel) + 10;
        // 单个阶段切换按钮宽度取所有阶段文案最大值，切换时不抖动
        int maxStageW = 0;
        for (int sv : STAGE_VALUES) {
            Component txt = Component.translatable("gui.lensouls.photos.stage.cycle", stageLabel(sv));
            maxStageW = Math.max(maxStageW, this.font.width(txt));
        }
        this.stageBtnW = maxStageW + 12;

        Component favLabel = Component.translatable("gui.lensouls.photos.filter.favorites_short");
        this.chkFavW = 10 + 5 + this.font.width(favLabel);

        Component lockedLabel = Component.translatable(page == 0
                ? "gui.lensouls.photos.filter.locked_short"
                : "gui.lensouls.photos.filter.locked_set_short");
        this.chkLockedW = 10 + 5 + this.font.width(lockedLabel);

        int ctrlGap = 8;
        int minSearchW = 64;
        int controlsTotal = chkLockedW + ctrlGap + chkFavW + ctrlGap + stageBtnW + locateStageW;
        if (gridW - controlsTotal - ctrlGap < minSearchW) {
            ctrlGap = 4;
            controlsTotal = chkLockedW + ctrlGap + chkFavW + ctrlGap + stageBtnW + locateStageW;
        }
        this.locateStageX = gridX + gridW - locateStageW;
        this.stageBtnX = locateStageX - stageBtnW;
        this.chkFavX = stageBtnX - ctrlGap - chkFavW;
        this.chkLockedX = chkFavX - ctrlGap - chkLockedW;
        // 防重叠兜底：极窄窗口下宁可把搜索框紧贴左侧，也绝不盖到复选框上
        if (this.chkLockedX < gridX + minSearchW + 4) {
            int maxShift = Math.max(0, (quickX - 8) - (gridX + gridW));
            int need = (gridX + minSearchW + 4) - this.chkLockedX;
            int shift = Math.min(maxShift, need);
            this.locateStageX += shift;
            this.stageBtnX += shift;
            this.chkFavX += shift;
            this.chkLockedX += shift;
        }

        this.searchX = gridX;
        this.searchY = headerY + 1;
        this.searchW = Math.max(44, (chkLockedX - ctrlGap) - gridX);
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

    private void resetScroll() {
        targetScroll = 0f;
        visualScroll = 0f;
        overscroll = 0f;
    }

    private float renderScroll() {
        return visualScroll + overscroll;
    }

    private CellAnim cellAnim(String id) {
        return cellAnims.computeIfAbsent(id, k -> new CellAnim());
    }

    private void selectEntry(String id) {
        if (id == null) return;
        if (!id.equals(selectedId)) {
            selectedId = id;
            lastDetailId = id;
            detailAnim = 0f;
        }
    }

    private void setStageFilter(int nextVal, int dir) {
        if (nextVal == stageFilter) return;
        this.prevStageFilter = this.stageFilter;
        this.stageFilter = nextVal;
        this.stageDir = dir;
        this.stageAnimMs = Util.getMillis();
        resetScroll();
        repopulate();
        gridRefreshAnim = 0f;
        SurveyUiSounds.playTap();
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
        if (targetScroll > max) targetScroll = max;
        if (targetScroll < 0f) targetScroll = 0f;
        if (visualScroll > max) visualScroll = max;
        if (visualScroll < 0f) visualScroll = 0f;
        hoveredIndex = -1;

        if (entries.isEmpty()) {
            selectedId = null;
            lastDetailId = null;
        } else if (selectedId == null || findEntryById(selectedId) == null) {
            selectedId = entries.get(0).id();
            lastDetailId = selectedId;
            detailAnim = 0f;
        }
    }

    private GalleryEntry findEntryById(String id) {
        if (id == null) return null;
        for (GalleryEntry e : entries) {
            if (id.equals(e.id())) return e;
        }
        return null;
    }

    private static final String[] PHOTO_PRESET_KEYWORDS = new String[]{
            "火", "水", "木", "岩", "元素伤害", "元素抑制", "活性",
            "浪人", "机兵", "近战", "远程", "弓箭", "枪械", "火器", "次元枪", "法术", "无人机", "镜魂", "召唤", "虚与实",
            "弹幕", "削韧", "破韧", "穿透", "真伤", "暴击", "攻速", "移速", "护甲", "护盾", "回血", "精力", "冷却", "减伤", "反伤", "诅咒", "栏位",
            "首领", "S1", "S2", "S3", "S4", "S5", "暮色", "灾变", "星光", "汇流", "深暗", "传奇"
    };

    private static final String[] SET_PRESET_KEYWORDS = new String[]{
            "近战", "远程", "弓箭", "枪械", "法术", "镜魂", "召唤",
            "火", "水", "木", "岩", "弹幕", "削韧", "暴击", "攻速", "移速", "护甲", "回血", "精力", "减伤", "穿透", "真伤"
    };

    private void refreshSuggestions() {
        List<PhotoGallerySearchWidget.Suggestion> out = new ArrayList<>();
        String raw = this.search == null || this.search.getValue() == null ? "" : this.search.getValue().trim();
        String token = raw;
        int lastSpace = raw.lastIndexOf(' ');
        if (lastSpace >= 0) token = raw.substring(lastSpace + 1);
        String needle = token;
        String prefix = "";
        int colon = token.indexOf(':');
        if (colon >= 0) {
            prefix = token.substring(0, colon + 1);
            needle = token.substring(colon + 1);
        }
        String needleLower = needle.toLowerCase(java.util.Locale.ROOT);

        if (page == 0) {
            if (prefix.isEmpty()) {
                out.add(PhotoGallerySearchWidget.Suggestion.prefix(
                        Component.translatable("gui.lensouls.photos.search.mode.name").getString() + ":", "名称:"));
                out.add(PhotoGallerySearchWidget.Suggestion.prefix("tooltip:", "tooltip:"));
            }
            if (prefix.isEmpty() || prefix.equalsIgnoreCase("tooltip:") || prefix.equalsIgnoreCase("tip:")) {
                for (String kw : PHOTO_PRESET_KEYWORDS) {
                    if (needleLower.isEmpty() || kw.toLowerCase(java.util.Locale.ROOT).contains(needleLower)) {
                        out.add(PhotoGallerySearchWidget.Suggestion.prefix("tooltip:" + kw, "tooltip:" + kw));
                    }
                }
            }
            if (prefix.isEmpty() || prefix.equals("名称:") || prefix.equalsIgnoreCase("name:")
                    || prefix.equals("生物:") || prefix.equalsIgnoreCase("mob:")) {
                List<PhotoGallerySearchWidget.Suggestion> starts = new ArrayList<>();
                List<PhotoGallerySearchWidget.Suggestion> contains = new ArrayList<>();
                for (GalleryEntry entry : PhotoGalleryCatalog.photoEntries("", true, false)) {
                    String name = entry.name().getString();
                    if (needleLower.isEmpty()) {
                        contains.add(PhotoGallerySearchWidget.Suggestion.text(name, name));
                    } else if (name.toLowerCase(java.util.Locale.ROOT).startsWith(needleLower)) {
                        starts.add(PhotoGallerySearchWidget.Suggestion.text(name, name));
                    } else if (name.toLowerCase(java.util.Locale.ROOT).contains(needleLower)
                            || PhotoGalleryNameIndex.matchesEntity(entry.id(), needle)) {
                        contains.add(PhotoGallerySearchWidget.Suggestion.text(name, name));
                    }
                }
                out.addAll(starts);
                out.addAll(contains);
            }
        } else {
            if (prefix.isEmpty()) {
                out.add(PhotoGallerySearchWidget.Suggestion.prefix(
                        Component.translatable("gui.lensouls.photos.search.mode.set").getString() + ":", "套装:"));
                out.add(PhotoGallerySearchWidget.Suggestion.prefix("tooltip:", "tooltip:"));
            }
            if (prefix.isEmpty() || prefix.equalsIgnoreCase("tooltip:") || prefix.equalsIgnoreCase("tip:")) {
                for (String kw : SET_PRESET_KEYWORDS) {
                    if (needleLower.isEmpty() || kw.toLowerCase(java.util.Locale.ROOT).contains(needleLower)) {
                        out.add(PhotoGallerySearchWidget.Suggestion.prefix("tooltip:" + kw, "tooltip:" + kw));
                    }
                }
            }
            if (prefix.isEmpty() || prefix.equals("套装:") || prefix.equalsIgnoreCase("set:")) {
                List<PhotoGallerySearchWidget.Suggestion> starts = new ArrayList<>();
                List<PhotoGallerySearchWidget.Suggestion> contains = new ArrayList<>();
                for (PhotoGalleryNameIndex.SetEntry set : PhotoGalleryCatalog.setEntries()) {
                    String name = set.name();
                    if (needleLower.isEmpty()) {
                        contains.add(PhotoGallerySearchWidget.Suggestion.text(name, name));
                    } else if (name.toLowerCase(java.util.Locale.ROOT).startsWith(needleLower)) {
                        starts.add(PhotoGallerySearchWidget.Suggestion.text(name, name));
                    } else if (name.toLowerCase(java.util.Locale.ROOT).contains(needleLower)
                            || PhotoGalleryNameIndex.matchesSetName(set.setId(), name, needle)) {
                        contains.add(PhotoGallerySearchWidget.Suggestion.text(name, name));
                    }
                }
                out.addAll(starts);
                out.addAll(contains);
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

    private float cellFY(int index) {
        return gridY + (index / cols) * (float) rowPitch - renderScroll();
    }

    private int cellY(int index) {
        return (int) Math.floor(cellFY(index));
    }

    private float cellFracY(int index) {
        float fy = cellFY(index);
        return fy - (float) Math.floor(fy);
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
        float local = (float) mouseY - gridY + renderScroll();
        int row = (int) Math.floor(local / rowPitch);
        if (row < 0) return -1;
        int idx = row * cols + col;
        if (idx < 0 || idx >= entries.size()) return -1;
        int cx = cellX(idx);
        float fy = cellFY(idx);
        if (fy + cellH <= gridY || fy >= gridY + gridH) return -1;
        if (mouseX < cx || mouseX >= cx + cellW || mouseY < fy || mouseY >= fy + cellH) return -1;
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
    public void render(@NotNull GuiGraphics g, int rawMouseX, int rawMouseY, float partialTick) {
        SurveyUiKit.UiViewport view = ensureViewport();
        int mouseX = view.toVirtualIntX(rawMouseX);
        int mouseY = view.toVirtualIntY(rawMouseY);

        view.run(g, () -> renderInner(g, view, mouseX, mouseY, partialTick));
        FeatherToast.render(g, this.width, this.height);
    }

    private void renderInner(GuiGraphics g, SurveyUiKit.UiViewport view, int mouseX, int mouseY, float partialTick) {
        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Math.min(0.05f, Math.max(0.0005f, (nowNanos - lastFrameNanos) / 1.0e9f));
        lastFrameNanos = nowNanos;
        long now = Util.getMillis();

        if (PhotoGalleryClientCache.revision() != lastSeenRevision) {
            lastSeenRevision = PhotoGalleryClientCache.revision();
            repopulate();
        }
        if (PhotoGalleryEntityCache.isLoading() || PhotoGalleryEntityCache.readyCount() == 0) {
            PhotoGalleryCatalog.warmUp();
        }

        // 推进全局平滑动画与惯性滚动
        float openEase = SurveyUiKit.easeOutCubic(SurveyUiKit.clamp01((now - openMs) / OPEN_MS));
        gridRefreshAnim = Math.min(1f, gridRefreshAnim + (dt * 1000f) / GRID_REFRESH_MS);
        detailAnim = Math.min(1f, detailAnim + (dt * 1000f) / DETAIL_FADE_MS);
        if (jumpPulseAnim > 0f) {
            jumpPulseAnim = Math.max(0f, jumpPulseAnim - (dt * 1000f) / JUMP_PULSE_MS);
            if (jumpPulseAnim <= 0.001f) jumpPulseId = null;
        }

        float maxScr = maxScroll();
        targetScroll = Math.max(0f, Math.min(maxScr, targetScroll));
        if (scrollDragging) {
            visualScroll = targetScroll;
            overscroll = 0f;
        } else {
            visualScroll = SurveyUiKit.approach(visualScroll, targetScroll, 16f, dt);
            overscroll = SurveyUiKit.approach(overscroll, 0f, 14f, dt);
            if (Math.abs(overscroll) < 0.05f) overscroll = 0f;
        }

        pageTabSpring.setTarget(page);
        pageTabSpring.step(dt);

        hoveredIndex = (scrollDragging || mouseOverPopup(mouseX, mouseY)) ? -1 : indexAt(mouseX, mouseY);
        if (hoveredIndex != lastHoveredIndex) {
            if (hoveredIndex >= 0) SurveyUiSounds.playHover();
            lastHoveredIndex = hoveredIndex;
        }

        // 按钮与复选框平滑状态
        boolean hovLocked = SurveyUiKit.isOver(mouseX, mouseY, chkLockedX, headerY, chkLockedW, headerH);
        boolean hovFav = SurveyUiKit.isOver(mouseX, mouseY, chkFavX, headerY, chkFavW, headerH);
        chkLockedHover = SurveyUiKit.approach(chkLockedHover, hovLocked ? 1f : 0f, 16f, dt);
        chkFavHover = SurveyUiKit.approach(chkFavHover, hovFav ? 1f : 0f, 16f, dt);
        chkLockedAnim = SurveyUiKit.approach(chkLockedAnim, showLocked[page] ? 1f : 0f, 18f, dt);
        chkFavAnim = SurveyUiKit.approach(chkFavAnim, favoritesOnly[page] ? 1f : 0f, 18f, dt);

        boolean hovQuick = SurveyUiKit.isOver(mouseX, mouseY, quickX, quickY, quickW, quickH);
        boolean hovClose = SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize);
        boolean hovBack = SurveyUiKit.isOver(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);
        boolean hovStage = SurveyUiKit.isOver(mouseX, mouseY, stageBtnX, headerY + 1, stageBtnW, 18);
        boolean hovLoc = SurveyUiKit.isOver(mouseX, mouseY, locateStageX, headerY + 1, locateStageW, 18);
        quickHover = SurveyUiKit.approach(quickHover, hovQuick ? 1f : 0f, 15f, dt);
        closeHover = SurveyUiKit.approach(closeHover, hovClose ? 1f : 0f, 15f, dt);
        backHover = SurveyUiKit.approach(backHover, hovBack ? 1f : 0f, 15f, dt);
        stageHover = SurveyUiKit.approach(stageHover, hovStage ? 1f : 0f, 15f, dt);
        locateHover = SurveyUiKit.approach(locateHover, hovLoc ? 1f : 0f, 15f, dt);

        boolean hovAct = SurveyUiKit.isOver(mouseX, mouseY, actBtnX, actBtnY, actBtnW, actBtnH);
        boolean hovFavBtn = SurveyUiKit.isOver(mouseX, mouseY, favBtnX, favBtnY, favBtnW, favBtnH);
        actHover = SurveyUiKit.approach(actHover, hovAct ? 1f : 0f, 15f, dt);
        favHover = SurveyUiKit.approach(favHover, hovFavBtn ? 1f : 0f, 15f, dt);

        actPress.setTarget(pressedControl == PRESS_ACT ? 1f : 0f);
        favPress.setTarget(pressedControl == PRESS_FAV ? 1f : 0f);
        quickPress.setTarget(pressedControl == PRESS_QUICK ? 1f : 0f);
        closePress.setTarget(pressedControl == PRESS_CLOSE ? 1f : 0f);
        backPress.setTarget(pressedControl == PRESS_BACK ? 1f : 0f);
        stagePress.setTarget(pressedControl == PRESS_STAGE ? 1f : 0f);
        locatePress.setTarget(pressedControl == PRESS_LOCATE ? 1f : 0f);
        actPress.step(dt);
        favPress.step(dt);
        quickPress.step(dt);
        closePress.step(dt);
        backPress.step(dt);
        stagePress.step(dt);
        locatePress.step(dt);

        // 1) 纯色平涂浅雾底
        SurveyUiKit.fillBackdrop(g, view.width, view.height);

        // 2) 单行对齐顶栏
        renderTopBar(g, mouseX, mouseY, openEase);
        SurveyUiKit.hLine(g, marginX, view.width - marginX, headerBottomY,
                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openEase));

        // 3) 左侧无框流派多选
        renderArchetypeRail(g, dt, mouseX, mouseY, openEase);

        // 4) 中间真实 3D 实体裁剪网格（含刷新淡入微移与亚像素惯性滚动）
        float gridEase = SurveyUiKit.easeOutCubic(gridRefreshAnim);
        float gridAlpha = openEase * gridEase;
        float gridLift = (1f - gridEase) * 4f;

        SurveyUiKit.enableScissor(g, gridX, gridY, gridX + gridW, gridY + gridH);
        int first = firstCellAtY(gridY - cellH - 12);
        int end = firstCellAtY(gridY + gridH + 12);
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

        // 先推进可见格子的微动画状态
        for (int i = first; i < end; i++) {
            GalleryEntry e = entries.get(i);
            CellAnim ca = cellAnim(e.id());
            boolean isHov = i == hoveredIndex;
            boolean isSel = e.id().equals(selectedId);
            boolean isPressed = e.id().equals(pressedCellId);
            ca.hover = SurveyUiKit.approach(ca.hover, isHov ? 1f : 0f, 16f, dt);
            ca.select = SurveyUiKit.approach(ca.select, isSel ? 1f : 0f, 16f, dt);
            ca.press = SurveyUiKit.approach(ca.press, isPressed ? 1f : 0f, 22f, dt);
            if (!ca.favInit) {
                ca.favAnim = e.favorite() ? 1f : 0f;
                ca.favInit = true;
            } else {
                ca.favAnim = SurveyUiKit.approach(ca.favAnim, e.favorite() ? 1f : 0f, 16f, dt);
            }
            ca.favPop = SurveyUiKit.approach(ca.favPop, 0f, 14f, dt);
            float targetYaw = 0f;
            if (isHov) {
                int cx = cellX(i);
                float rel = ((mouseX - cx) / (float) Math.max(1, cellW)) - 0.5f;
                targetYaw = Math.max(-0.28f, Math.min(0.28f, rel * 0.56f));
            }
            ca.yawOffset = SurveyUiKit.approach(ca.yawOffset, targetYaw, 10f, dt);
        }

        for (int i = first; i < end; i++) {
            GalleryEntry e = entries.get(i);
            int cx = cellX(i);
            int cy = cellY(i);
            float fyOff = cellFracY(i) + gridLift;
            renderCellBackground(g, e, cx, cy, fyOff, cellAnim(e.id()), gridAlpha);
        }
        g.flush();

        // 严格裁剪在每格模型区域内的真实 3D 实体渲染（严禁包裹外层 translate）
        for (int i = first; i < end; i++) {
            GalleryEntry e = entries.get(i);
            renderCellEntity(g, e, cellX(i), cellY(i), cellFracY(i) + gridLift, cellAnim(e.id()));
        }
        g.disableScissor();

        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, false);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        SurveyUiKit.enableScissor(g, gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = first; i < end; i++) {
            GalleryEntry e = entries.get(i);
            int cx = cellX(i);
            int cy = cellY(i);
            if (!coveredByPopup(cx, cy, cellW, cellH)) {
                renderCellOverlay(g, e, cx, cy, cellFracY(i) + gridLift, cellAnim(e.id()),
                        i == hoveredIndex, mouseX, mouseY, gridAlpha);
            }
        }
        g.disableScissor();

        if (entries.isEmpty()) {
            Component empty = Component.translatable("gui.lensouls.photos.empty");
            SurveyUiKit.drawTextAlpha(g, this.font, empty, gridX + (gridW - this.font.width(empty)) / 2,
                    gridY + gridH / 2 - 4, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, gridAlpha));
        }

        float vpRatio = contentHeight() > 0f ? gridH / contentHeight() : 1f;
        boolean sbHover = scrollDragging || SurveyUiKit.isOver(mouseX, mouseY, scrollbarX - 5, gridY, 14, gridH);
        sbHoverAnim = SurveyUiKit.approach(sbHoverAnim, sbHover ? 1f : 0f, 16f, dt);
        SurveyUiKit.drawScrollbarSmooth(g, scrollbarX, gridY, gridH, 4f, sbHoverAnim,
                visualScroll, maxScr, overscroll, vpRatio, openEase);

        // 5) 右侧无框真实数据详情栏
        if (maxScr <= 0f) {
            SurveyUiKit.vLine(g, detailSepX, bodyY, bodyY + bodyH,
                    SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, openEase));
        }
        renderDetailColumn(g, dt, mouseX, mouseY, openEase);

        // 6) 底部返回锚点与平滑进度条
        renderFooter(g, dt, mouseX, mouseY, openEase);

        // 7) 搜索框文本
        if (!this.shortcuts.isOpen()) {
            this.search.render(g, mouseX, mouseY, partialTick);
        }

        // 8) 浮层严格最后绘制，且抬高 Z=400 彻底避免 ModernUI SDF 文字深度穿透
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 400f);
        this.search.renderSuggestions(g, mouseX, mouseY);
        g.flush();
        this.shortcuts.render(g, mouseX, mouseY, ruleLabel());
        g.flush();
        g.pose().popPose();

        RenderSystem.enableDepthTest();
    }

    private void renderTopBar(GuiGraphics g, int mouseX, int mouseY, float alpha) {
        // 左栏上方：主标题
        Component titleText = Component.translatable("gui.lensouls.photos.title");
        SurveyUiKit.drawScaledStringAlpha(g, this.font, titleText, archX, headerY + 5, 1.15f,
                SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));

        // 中栏上方：统一平面矩形搜索框
        boolean focused = this.search != null && this.search.isFocused();
        g.fill(searchX, searchY, searchX + searchW, searchY + searchH, SurveyUiKit.withAlpha(SurveyUiKit.MATTE, alpha));
        g.renderOutline(searchX, searchY, searchW, searchH,
                SurveyUiKit.withAlpha(focused ? SurveyUiKit.COBALT : SurveyUiKit.HAIRLINE, alpha));
        SurveyUiKit.drawSearchIcon(g, searchX + 7, searchY + (searchH - 1) / 2,
                SurveyUiKit.withAlpha(focused ? SurveyUiKit.COBALT : SurveyUiKit.MUTED, alpha));

        // 含未解锁 / 仅收藏（动画复选框）
        Component lockedLabel = Component.translatable(page == 0
                ? "gui.lensouls.photos.filter.locked_short"
                : "gui.lensouls.photos.filter.locked_set_short");
        SurveyUiKit.drawCheckboxAnimated(g, this.font, chkLockedX, headerY, headerH, lockedLabel,
                chkLockedAnim, chkLockedHover, alpha);

        Component favLabel = Component.translatable("gui.lensouls.photos.filter.favorites_short");
        SurveyUiKit.drawCheckboxAnimated(g, this.font, chkFavX, headerY, headerH, favLabel,
                chkFavAnim, chkFavHover, alpha);

        // 一体分段控件 [ 阶段：S2 │ 当前 S2 ]
        int by = headerY + 1;
        int bh = 18;
        int segRight = locateStageX + locateStageW;
        boolean filtered = stageFilter >= 0;
        int current = menu.unlockedStage();
        int targetVal = current >= 4 ? 4 : current;
        boolean alreadyAtCurrent = stageFilter == targetVal;

        g.fill(stageBtnX, by, segRight, by + bh, SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha));
        float stageBgAmt = Math.max(stageHover * 0.85f, Math.min(1f, stagePress.value() * 1.15f));
        if (stageBgAmt > 0.02f) {
            g.fill(stageBtnX, by, locateStageX, by + bh,
                    SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha * stageBgAmt));
        }
        float locBgAmt = Math.max(locateHover * 0.85f, Math.min(1f, locatePress.value() * 1.15f));
        if (locBgAmt > 0.02f) {
            g.fill(locateStageX, by, segRight, by + bh,
                    SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha * locBgAmt));
        }
        SurveyUiKit.vLine(g, locateStageX, by + 4, by + bh - 4, SurveyUiKit.withAlpha(0xFFC3CFE0, alpha));

        int stageTextCol = filtered ? SurveyUiKit.INK : SurveyUiKit.MUTED;
        long now = Util.getMillis();
        float animT = stageAnimMs == 0L ? 1f : SurveyUiKit.clamp01((now - stageAnimMs) / 210f);
        float ease = SurveyUiKit.easeOutQuart(animT);
        Component curTxt = Component.translatable("gui.lensouls.photos.stage.cycle", stageLabel(stageFilter));
        int baseTextY = by + (bh - 8) / 2;
        if (animT < 1f && prevStageFilter != stageFilter) {
            Component oldTxt = Component.translatable("gui.lensouls.photos.stage.cycle", stageLabel(prevStageFilter));
            float slideDist = 11.0f;
            float oldOff = -ease * slideDist * stageDir;
            float newOff = (1f - ease) * slideDist * stageDir;
            SurveyUiKit.enableScissor(g, stageBtnX + 1, by + 1, locateStageX - 1, by + bh - 1);
            SurveyUiKit.withTranslate(g, 0f, oldOff, () ->
                    SurveyUiKit.drawTextAlpha(g, this.font, oldTxt,
                            stageBtnX + (stageBtnW - this.font.width(oldTxt)) / 2, baseTextY,
                            SurveyUiKit.withAlpha(stageTextCol, alpha * (1f - ease))));
            SurveyUiKit.withTranslate(g, 0f, newOff, () ->
                    SurveyUiKit.drawTextAlpha(g, this.font, curTxt,
                            stageBtnX + (stageBtnW - this.font.width(curTxt)) / 2, baseTextY,
                            SurveyUiKit.withAlpha(stageTextCol, alpha * ease)));
            g.disableScissor();
        } else {
            SurveyUiKit.drawTextAlpha(g, this.font, curTxt,
                    stageBtnX + (stageBtnW - this.font.width(curTxt)) / 2,
                    baseTextY, SurveyUiKit.withAlpha(stageTextCol, alpha));
        }

        Component locateLabel = Component.translatable("gui.lensouls.photos.stage.locate_short", current);
        int locTextCol = alreadyAtCurrent ? SurveyUiKit.SOFT
                : SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.COBALT, locateHover);
        SurveyUiKit.drawTextAlpha(g, this.font, locateLabel,
                locateStageX + (locateStageW - this.font.width(locateLabel)) / 2,
                baseTextY, SurveyUiKit.withAlpha(locTextCol, alpha));

        // 右栏上方：快捷按钮（平滑三角 + 按压微缩）+ 关闭
        boolean quickOpen = this.shortcuts.isOpen();
        int quickBg = quickOpen
                ? SurveyUiKit.INK
                : SurveyUiKit.lerpColor(SurveyUiKit.RECESS, SurveyUiKit.HAIRLINE, quickHover);
        int quickFg = quickOpen ? SurveyUiKit.WHITE : SurveyUiKit.INK;
        float qScale = 1f - 0.03f * quickPress.value();
        SurveyUiKit.withScaleAround(g, quickX + quickW * 0.5f, quickY + quickH * 0.5f, qScale, () -> {
            g.fill(quickX, quickY, quickX + quickW, quickY + quickH, SurveyUiKit.withAlpha(quickBg, alpha));
            Component quickText = Component.translatable("gui.lensouls.photos.shortcut.short");
            int qtW = this.font.width(quickText);
            int groupW = qtW + 4 + 5;
            int qtX = quickX + (quickW - groupW) / 2;
            SurveyUiKit.drawTextAlpha(g, this.font, quickText, qtX, quickY + (quickH - 8) / 2,
                    SurveyUiKit.withAlpha(quickFg, alpha));
            float caretShift = this.shortcuts.openAnim() * 1.2f;
            SurveyUiKit.withTranslate(g, 0f, caretShift, () ->
                    SurveyUiKit.drawDownCaret(g, qtX + qtW + 6, quickY + quickH / 2,
                            SurveyUiKit.withAlpha(quickFg, alpha)));
        });

        float cScale = 1f - 0.06f * closePress.value();
        SurveyUiKit.withScaleAround(g, closeX + closeSize * 0.5f, closeY + closeSize * 0.5f, cScale, () -> {
            if (closeHover > 0.02f) {
                g.fill(closeX, closeY, closeX + closeSize, closeY + closeSize,
                        SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * closeHover));
            }
            SurveyUiKit.drawCloseX(g, closeX + closeSize / 2, closeY + closeSize / 2,
                    SurveyUiKit.withAlpha(SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.CRIMSON, closeHover), alpha));
        });
    }

    private void renderArchetypeRail(GuiGraphics g, float dt, int mouseX, int mouseY, float alpha) {
        // 顶部共享滑块 [生物 | 套装] 分段切换
        int trackRight = tabSetX + tabSetW;
        g.fill(tabPhotoX, tabY, trackRight, tabY + tabH, SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha));
        boolean hoverPhoto = SurveyUiKit.isOver(mouseX, mouseY, tabPhotoX, tabY, tabPhotoW, tabH);
        boolean hoverSet = SurveyUiKit.isOver(mouseX, mouseY, tabSetX, tabY, tabSetW, tabH);
        if (hoverPhoto && page != 0) {
            g.fill(tabPhotoX, tabY, tabPhotoX + tabPhotoW, tabY + tabH, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha * 0.65f));
        }
        if (hoverSet && page != 1) {
            g.fill(tabSetX, tabY, trackRight, tabY + tabH, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha * 0.65f));
        }

        float slideT = Math.max(0f, Math.min(1f, pageTabSpring.value()));
        float pillX = tabPhotoX + slideT * tabPhotoW;
        int pillW = Math.round(tabPhotoW + (tabSetW - tabPhotoW) * slideT);
        int pillBaseX = (int) Math.floor(pillX);
        float pillFrac = pillX - pillBaseX;
        SurveyUiKit.withTranslate(g, pillFrac, 0f, () ->
                g.fill(pillBaseX, tabY, pillBaseX + pillW, tabY + tabH, SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha)));

        Component photoTab = Component.translatable("gui.lensouls.photos.tab.short.photo");
        Component setTab = Component.translatable("gui.lensouls.photos.tab.short.set");
        int photoCol = SurveyUiKit.lerpColor(SurveyUiKit.WHITE, hoverPhoto ? SurveyUiKit.INK : SurveyUiKit.MUTED, slideT);
        int setCol = SurveyUiKit.lerpColor(hoverSet ? SurveyUiKit.INK : SurveyUiKit.MUTED, SurveyUiKit.WHITE, slideT);
        SurveyUiKit.drawTextAlpha(g, this.font, photoTab, tabPhotoX + (tabPhotoW - this.font.width(photoTab)) / 2,
                tabY + (tabH - 8) / 2, SurveyUiKit.withAlpha(photoCol, alpha));
        SurveyUiKit.drawTextAlpha(g, this.font, setTab, tabSetX + (tabSetW - this.font.width(setTab)) / 2,
                tabY + (tabH - 8) / 2, SurveyUiKit.withAlpha(setCol, alpha));

        Archetype[] all = Archetype.values();
        int hovArchIdx = -1;
        if (!mouseOverPopup(mouseX, mouseY)) {
            for (int i = 0; i < all.length; i++) {
                int ry = archStartY + i * archRowH;
                if (SurveyUiKit.isOver(mouseX, mouseY, archX, ry, archW, archRowH)) {
                    hovArchIdx = i;
                    break;
                }
            }
        }
        if (hovArchIdx != lastArchHoverIdx) {
            if (hovArchIdx >= 0) SurveyUiSounds.playHover(-0.04f + hovArchIdx * 0.012f);
            lastArchHoverIdx = hovArchIdx;
        }
        if (hovArchIdx >= 0) {
            float targetY = archStartY + hovArchIdx * archRowH + 1;
            if (!archHoverInit || archHoverAlpha < 0.05f) {
                archHoverY.snap(targetY);
                archHoverInit = true;
            } else {
                archHoverY.setTarget(targetY);
            }
        }
        archHoverY.step(dt);
        archHoverAlpha = SurveyUiKit.approach(archHoverAlpha, hovArchIdx >= 0 ? 1f : 0f, 18f, dt);

        // 连续竖直追踪的 RECESS 悬停底块
        if (archHoverAlpha > 0.01f) {
            float hy = archHoverY.displayValue();
            int baseY = (int) Math.floor(hy);
            float frac = hy - baseY;
            SurveyUiKit.withTranslate(g, 0f, frac, () ->
                    g.fill(archX, baseY, archX + archW, baseY + archRowH - 2,
                            SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * archHoverAlpha)));
        }

        for (int i = 0; i < all.length; i++) {
            Archetype a = all[i];
            int ry = archStartY + i * archRowH;
            boolean active = (a == Archetype.ALL) ? selectedArchetypes.isEmpty() : selectedArchetypes.contains(a);
            float sw = SurveyUiKit.approach(archSweep[i], active ? 1f : 0f, active ? 18f : 14f, dt);
            archSweep[i] = sw;
            if (sw > 0.01f) {
                int swW = Math.round(archW * sw);
                if (swW > 0) {
                    g.fill(archX, ry + 1, archX + swW, ry + archRowH - 1,
                            SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));
                }
            }
            String num = String.format("%02d", i);
            int numCol = SurveyUiKit.lerpColor(SurveyUiKit.SOFT, 0xFFCDE0FF, sw);
            int lblCol = SurveyUiKit.lerpColor(SurveyUiKit.INK, SurveyUiKit.WHITE, sw);
            SurveyUiKit.drawTextAlpha(g, this.font, num, archX + 4, ry + (archRowH - 8) / 2,
                    SurveyUiKit.withAlpha(numCol, alpha));
            String label = SurveyUiKit.ellipsize(this.font, Component.translatable(a.langKey()).getString(), archW - 22);
            SurveyUiKit.drawTextAlpha(g, this.font, label, archX + 20, ry + (archRowH - 8) / 2,
                    SurveyUiKit.withAlpha(lblCol, alpha));
        }
    }

    private void renderCellBackground(GuiGraphics g, GalleryEntry entry, int x, int y, float fyOff,
                                      CellAnim ca, float alpha) {
        int bg = entry.unlocked() ? SurveyUiKit.MATTE : SurveyUiKit.RECESS;
        float scale = 1f - 0.025f * ca.press;
        SurveyUiKit.withTranslate(g, 0f, fyOff, () ->
                SurveyUiKit.withScaleAround(g, x + cellW * 0.5f, y + cellH * 0.5f, scale, () -> {
                    SurveyUiKit.fillChamfer(g, x, y, cellW, cellH, 6, SurveyUiKit.withAlpha(bg, alpha));
                    if (ca.select > 0.02f) {
                        int selCol = SurveyUiKit.lerpColor(SurveyUiKit.HAIRLINE, SurveyUiKit.COBALT, ca.select);
                        SurveyUiKit.outlineChamfer(g, x, y, cellW, cellH, 6,
                                SurveyUiKit.withAlpha(selCol, alpha * Math.min(1f, ca.select * 1.25f)),
                                ca.select > 0.45f ? 2 : 1);
                    } else if (ca.hover > 0.02f) {
                        SurveyUiKit.outlineChamfer(g, x, y, cellW, cellH, 6,
                                SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha * ca.hover), 1);
                    }
                    // 跳转定位脉冲高亮框
                    if (entry.id().equals(jumpPulseId) && jumpPulseAnim > 0.01f) {
                        float pulseA = (float) Math.sin(jumpPulseAnim * Math.PI) * alpha;
                        SurveyUiKit.outlineChamfer(g, x - 1, y - 1, cellW + 2, cellH + 2, 7,
                                SurveyUiKit.withAlpha(SurveyUiKit.COBALT_HOVER, pulseA), 2);
                    }
                }));
    }

    /**
     * 格子内的真实 3D 实体渲染（严格限制在模型裁剪区内，严禁外层 translate）。
     */
    private void renderCellEntity(GuiGraphics g, GalleryEntry entry, int x, int y, float fyOff, CellAnim ca) {
        if (entry.isSet()) return;

        int sx = x + 2;
        int sy = Math.max(gridY, y + 2);
        int ex = x + cellW - 2;
        int ey = Math.min(gridY + gridH, y + cellH - NAME_STRIP_H - 2);
        if (sx >= ex || sy >= ey) return;

        Mob mob = crashedModels.contains(entry.id()) ? null : PhotoGalleryEntityCache.get(entry.id());
        if (mob == null) {
            try {
                ItemStack icon = PhotoBadgeIcon.getEggStack(ResourceLocation.tryParse(entry.id()));
                if (icon != null && !icon.isEmpty()) {
                    g.renderItem(icon, sx + (ex - sx - 16) / 2, sy + (ey - sy - 16) / 2);
                }
            } catch (Throwable ignored) {
            }
            return;
        }

        SurveyUiKit.enableScissor(g, sx, sy, ex, ey);
        var pose = g.pose();
        Matrix4f saved = new Matrix4f(pose.last().pose());
        pose.pushPose();
        try {
            int rawEy = y + cellH - NAME_STRIP_H - 2;
            int rawSy = y + 2;
            float baselineY = rawEy - 1.0F + fyOff;
            float availH = Math.max(8.0F, (rawEy - rawSy) - 4.0F);
            float availW = Math.max(8.0F, (ex - sx) - 6.0F);
            float bbH = Math.max(0.05F, mob.getBbHeight());
            float bbW = Math.max(0.05F, mob.getBbWidth());
            float zoom = 1.0f + 0.07f * Math.max(ca.hover, ca.select * 0.65f);
            float pressShrink = 1.0f - 0.04f * ca.press;
            float size = Math.min(availW / bbW, availH / bbH) * zoom * pressShrink;
            InventoryScreen.renderEntityInInventory(g,
                    sx + (ex - sx) / 2.0F, baselineY, size,
                    new Vector3f(),
                    new Quaternionf().rotationXYZ(0.43633232F, (float) Math.PI + ca.yawOffset, (float) Math.PI),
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

    private void renderCellOverlay(GuiGraphics g, GalleryEntry entry, int x, int y, float fyOff,
                                   CellAnim ca, boolean cardHover, int mouseX, int mouseY, float alpha) {
        float scale = 1f - 0.025f * ca.press;
        SurveyUiKit.withTranslate(g, 0f, fyOff, () ->
                SurveyUiKit.withScaleAround(g, x + cellW * 0.5f, y + cellH * 0.5f, scale, () -> {
                    if (entry.isSet()) {
                        String title = SurveyUiKit.ellipsize(this.font, entry.name().getString(), cellW - 16);
                        SurveyUiKit.drawTextAlpha(g, this.font, title, x + 7, y + Math.round(cellH * 0.30f),
                                SurveyUiKit.withAlpha(entry.unlocked() ? SurveyUiKit.INK : SurveyUiKit.MUTED, alpha));
                        String prog = entry.collected() + " / " + entry.collectedTotal();
                        SurveyUiKit.drawTextAlpha(g, this.font, prog, x + 7, y + Math.round(cellH * 0.56f),
                                SurveyUiKit.withAlpha(entry.complete() ? SurveyUiKit.EMERALD : SurveyUiKit.COBALT, alpha));
                        if (entry.complete()) {
                            SurveyUiKit.drawCheck(g, x + cellW - 10, y + cellH - 10,
                                    SurveyUiKit.withAlpha(SurveyUiKit.EMERALD, alpha));
                        }
                    } else {
                        String name = SurveyUiKit.ellipsize(this.font, entry.name().getString(), cellW - 10);
                        int nx = x + (cellW - this.font.width(name)) / 2;
                        int ny = y + cellH - NAME_STRIP_H + 1;
                        SurveyUiKit.drawTextAlpha(g, this.font, name, nx, ny,
                                SurveyUiKit.withAlpha(entry.unlocked() ? SurveyUiKit.INK : SurveyUiKit.MUTED, alpha));
                    }

                    // 贴角 45° 三角标（平滑颜色过渡 + 切换微弹）
                    int inset = ca.select > 0.45f ? 2 : 0;
                    int tri = Math.round(9f + 2f * ca.favPop);
                    boolean cornerHover = cardHover && isOverStar(mouseX, mouseY, x, y);
                    int baseFavCol;
                    if (cornerHover) {
                        baseFavCol = 0xFFE0BA6E;
                    } else if (ca.hover > 0.2f || ca.select > 0.2f) {
                        baseFavCol = 0xFFC0CEDF;
                    } else {
                        baseFavCol = entry.unlocked() ? 0xFFE3E9F2 : 0xFFD4DDE8;
                    }
                    int favCornerCol = SurveyUiKit.lerpColor(baseFavCol, SurveyUiKit.GOLD, ca.favAnim);
                    SurveyUiKit.fillTopRightTriangle(g, x + cellW - inset, y + inset, tri,
                            SurveyUiKit.withAlpha(favCornerCol, alpha));

                    if (!entry.isSet() && PhotoGalleryClientCache.isNewlyUnlocked(entry.id())) {
                        SurveyUiKit.fillTopLeftTriangle(g, x + inset, y + inset, 9,
                                SurveyUiKit.withAlpha(SurveyUiKit.CRIMSON, alpha));
                    }
                }));
    }

    private void renderDetailColumn(GuiGraphics g, float dt, int mouseX, int mouseY, float screenAlpha) {
        detailMemberHits.clear();
        GalleryEntry entry = findEntryById(selectedId);
        if (entry == null) {
            Component none = Component.translatable("gui.lensouls.photos.detail.none");
            SurveyUiKit.drawTextAlpha(g, this.font, none, detailX, bodyY + 12,
                    SurveyUiKit.withAlpha(SurveyUiKit.MUTED, screenAlpha));
            return;
        }

        if (!entry.id().equals(lastDetailId)) {
            lastDetailId = entry.id();
            detailAnim = 0f;
            memberHoverInit = false;
            lastMemberHoverIdx = -1;
        }
        float dEase = SurveyUiKit.easeOutCubic(detailAnim);
        float alpha = screenAlpha * dEase;
        float slideX = (1f - dEase) * 5f;

        int y = bodyY + 2;
        int playerStage = menu.unlockedStage();
        int maxContentY = actBtnY - 8;

        // 记录本帧成员行命中区（先画文本，悬停高亮条绘制于文字下方）
        int hoveredMemberIdx = -1;
        List<String> memberIds = new ArrayList<>();
        List<Integer> memberYs = new ArrayList<>();

        SurveyUiKit.withTranslate(g, slideX, 0f, () -> {
            int cy = y;
            if (!entry.isSet()) {
                int st = PhotoGalleryCatalog.entityStage(entry.id());
                String stTag = st >= 4 ? "S4-S5" : "S" + st;
                String modName = PhotoGalleryCatalog.sourceModName(entry.id());
                SurveyUiKit.drawTextAlpha(g, this.font, stTag + " · " + SurveyUiKit.ellipsize(this.font, modName, detailW - 36),
                        detailX, cy, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha));
                cy += 12;

                if (!entry.unlocked()) {
                    String lbl = Component.translatable("gui.lensouls.photos.status.locked").getString();
                    g.fill(detailX, cy, detailX + this.font.width(lbl) + 8, cy + 12,
                            SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha));
                    SurveyUiKit.drawTextAlpha(g, this.font, lbl, detailX + 4, cy + 2,
                            SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha));
                    cy += 16;
                } else if (st > playerStage) {
                    String lbl = Component.translatable("gui.lensouls.photos.status.above_stage", st).getString();
                    g.fill(detailX, cy, detailX + this.font.width(lbl) + 8, cy + 12,
                            SurveyUiKit.withAlpha(SurveyUiKit.CRIMSON_SOFT, alpha));
                    SurveyUiKit.drawTextAlpha(g, this.font, lbl, detailX + 4, cy + 2,
                            SurveyUiKit.withAlpha(SurveyUiKit.CRIMSON, alpha));
                    cy += 16;
                }

                String mobName = SurveyUiKit.ellipsize(this.font, entry.name().getString(), Math.round(detailW / 1.2f));
                SurveyUiKit.drawScaledStringAlpha(g, this.font, mobName, detailX, cy, 1.2f,
                        SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
                cy += 16;

                SurveyUiKit.hLine(g, detailX, detailX + detailW, cy, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                cy += 7;

                List<Component> worn = PhotoSpecialEffects.describeWornAttributes(
                        entry.id(), PhotographEffectRegistry.descriptionText(entry.id()));
                int textCol = SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha);
                if (worn.isEmpty()) {
                    String fallback = PhotographEffectRegistry.descriptionText(entry.id());
                    if (fallback != null && !fallback.isEmpty()) {
                        for (FormattedCharSequence line : this.font.split(Component.literal(fallback), detailW)) {
                            if (cy + 10 > maxContentY - 40) break;
                            if (((textCol >>> 24) & 0xFF) >= 8) g.drawString(this.font, line, detailX, cy, textCol, false);
                            cy += 10;
                        }
                    }
                } else {
                    for (Component c : worn) {
                        if (cy + 10 > maxContentY - 46) break;
                        String plain = c.getString().replaceAll("§[0-9a-fk-or]", "");
                        for (FormattedCharSequence line : this.font.split(Component.literal(plain), detailW)) {
                            if (cy + 10 > maxContentY - 46) break;
                            if (((textCol >>> 24) & 0xFF) >= 8) g.drawString(this.font, line, detailX, cy, textCol, false);
                            cy += 10;
                        }
                    }
                }

                List<String> sets = PhotoSetRegistry.getSets(entry.id());
                if (!sets.isEmpty() && cy + 28 < maxContentY) {
                    cy += 6;
                    SurveyUiKit.hLine(g, detailX, detailX + detailW, cy, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                    cy += 7;
                    String setId = sets.get(0);
                    PhotoSetDefs.SetDef def = PhotoSetDefs.get(setId);
                    String setName = def != null ? def.name() : setId;
                    List<String> members = PhotoSetRegistry.getMembers(setId);
                    int have = 0;
                    for (String m : members) {
                        if (PhotoGalleryClientCache.isUnlocked(m)) have++;
                    }
                    String prog = have + " / " + members.size();
                    SurveyUiKit.drawTextAlpha(g, this.font, SurveyUiKit.ellipsize(this.font, setName, detailW - this.font.width(prog) - 6),
                            detailX, cy, SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
                    SurveyUiKit.drawTextAlpha(g, this.font, prog, detailX + detailW - this.font.width(prog), cy,
                            SurveyUiKit.withAlpha(SurveyUiKit.COBALT, alpha));
                    cy += 12;

                    int shown = 0;
                    for (String m : members) {
                        if (shown >= 4 || cy + 10 > maxContentY) break;
                        int rx = detailX - 4;
                        int ry = cy - 1;
                        int rw = detailW + 8;
                        int rh = 10;
                        detailMemberHits.add(new MemberHit(m, rx, ry, rw, rh));
                        memberIds.add(m);
                        memberYs.add(cy);
                        cy += 10;
                        shown++;
                    }
                }
            } else {
                int st = PhotoGalleryCatalog.setStage(entry.id());
                String stTag = st >= 4 ? "S4-S5" : "S" + st;
                SurveyUiKit.drawTextAlpha(g, this.font, stTag + " · " + entry.collected() + " / " + entry.collectedTotal(),
                        detailX, cy, SurveyUiKit.withAlpha(SurveyUiKit.MUTED, alpha));
                cy += 12;
                String setTitle = SurveyUiKit.ellipsize(this.font, entry.name().getString(), Math.round(detailW / 1.15f));
                SurveyUiKit.drawScaledStringAlpha(g, this.font, setTitle, detailX, cy, 1.15f,
                        SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha));
                cy += 15;
                SurveyUiKit.hLine(g, detailX, detailX + detailW, cy, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                cy += 7;

                int textCol = SurveyUiKit.withAlpha(SurveyUiKit.INK, alpha);
                PhotoSetDefs.SetDef def = PhotoSetDefs.get(entry.id());
                if (def != null) {
                    for (PhotoSetDefs.Tier tier : def.tiers()) {
                        for (Component line : PhotoSetRegistry.formatTier(tier)) {
                            if (cy + 10 > maxContentY - 40) break;
                            String plain = line.getString().replaceAll("§[0-9a-fk-or]", "");
                            for (FormattedCharSequence wrapped : this.font.split(Component.literal(plain), detailW)) {
                                if (cy + 10 > maxContentY - 40) break;
                                if (((textCol >>> 24) & 0xFF) >= 8) g.drawString(this.font, wrapped, detailX, cy, textCol, false);
                                cy += 10;
                            }
                        }
                    }
                }
                if (cy + 20 < maxContentY && !"boss_barrage".equals(entry.id())) {
                    cy += 5;
                    SurveyUiKit.hLine(g, detailX, detailX + detailW, cy, SurveyUiKit.withAlpha(SurveyUiKit.HAIRLINE, alpha));
                    cy += 6;
                    int shown = 0;
                    for (String m : PhotoSetRegistry.getMembers(entry.id())) {
                        if (shown >= 5 || cy + 10 > maxContentY) break;
                        int rx = detailX - 4;
                        int ry = cy - 1;
                        int rw = detailW + 8;
                        int rh = 10;
                        detailMemberHits.add(new MemberHit(m, rx, ry, rw, rh));
                        memberIds.add(m);
                        memberYs.add(cy);
                        cy += 10;
                        shown++;
                    }
                }
            }
        });

        // 连续滑移的成员悬停条 + 成员行文字
        if (!memberIds.isEmpty()) {
            for (int i = 0; i < detailMemberHits.size(); i++) {
                MemberHit hit = detailMemberHits.get(i);
                if (!mouseOverPopup(mouseX, mouseY) && SurveyUiKit.isOver(mouseX, mouseY, hit.x(), hit.y(), hit.w(), hit.h())) {
                    hoveredMemberIdx = i;
                    break;
                }
            }
            if (hoveredMemberIdx != lastMemberHoverIdx) {
                if (hoveredMemberIdx >= 0) SurveyUiSounds.playHover(-0.02f + hoveredMemberIdx * 0.02f);
                lastMemberHoverIdx = hoveredMemberIdx;
            }
            if (hoveredMemberIdx >= 0) {
                float targetY = detailMemberHits.get(hoveredMemberIdx).y();
                if (!memberHoverInit || memberHoverAlpha < 0.05f) {
                    memberHoverY.snap(targetY);
                    memberHoverInit = true;
                } else {
                    memberHoverY.setTarget(targetY);
                }
            }
            memberHoverY.step(dt);
            memberHoverAlpha = SurveyUiKit.approach(memberHoverAlpha, hoveredMemberIdx >= 0 ? 1f : 0f, 18f, dt);

            SurveyUiKit.withTranslate(g, slideX, 0f, () -> {
                if (memberHoverAlpha > 0.01f) {
                    float hy = memberHoverY.displayValue();
                    int baseY = (int) Math.floor(hy);
                    float frac = hy - baseY;
                    SurveyUiKit.withTranslate(g, 0f, frac, () ->
                            g.fill(detailX - 4, baseY, detailX + detailW + 4, baseY + 10,
                                    SurveyUiKit.withAlpha(SurveyUiKit.RECESS, alpha * memberHoverAlpha)));
                }
                for (int i = 0; i < memberIds.size(); i++) {
                    String m = memberIds.get(i);
                    int my = memberYs.get(i);
                    boolean ok = PhotoGalleryClientCache.isUnlocked(m);
                    String mName = SurveyUiKit.ellipsize(this.font, PhotoGalleryNameIndex.displayName(m), detailW - (ok ? 4 : 40));
                    SurveyUiKit.drawTextAlpha(g, this.font, mName, detailX, my,
                            SurveyUiKit.withAlpha(ok ? SurveyUiKit.INK : SurveyUiKit.MUTED, alpha));
                    if (!ok) {
                        String miss = Component.translatable("gui.lensouls.photos.detail.missing").getString();
                        SurveyUiKit.drawTextAlpha(g, this.font, miss, detailX + detailW - this.font.width(miss), my,
                                SurveyUiKit.withAlpha(SurveyUiKit.CRIMSON, alpha));
                    }
                }
            });
        } else {
            lastMemberHoverIdx = -1;
            memberHoverAlpha = SurveyUiKit.approach(memberHoverAlpha, 0f, 18f, dt);
        }

        // 底部具体动作按钮（平滑悬停 + 按压回弹）
        boolean canAct = entry.isSet() ? entry.collected() > 0 : entry.unlocked();
        PhotoGalleryData.ClickRule rule = this.menu == null ? PhotoGalleryData.ClickRule.GRANT : this.menu.clickRule();
        Component actLabel = !canAct
                ? Component.translatable("gui.lensouls.photos.status.locked")
                : Component.translatable(rule == PhotoGalleryData.ClickRule.EQUIP
                        ? "gui.lensouls.photos.action.equip"
                        : "gui.lensouls.photos.action.grant");
        int actBg = !canAct ? SurveyUiKit.RECESS
                : SurveyUiKit.lerpColor(SurveyUiKit.COBALT, SurveyUiKit.COBALT_HOVER, actHover);
        float aScale = canAct ? (1f - 0.03f * actPress.value()) : 1f;
        SurveyUiKit.withScaleAround(g, actBtnX + actBtnW * 0.5f, actBtnY + actBtnH * 0.5f, aScale, () -> {
            SurveyUiKit.fillChamfer(g, actBtnX, actBtnY, actBtnW, actBtnH, 6, SurveyUiKit.withAlpha(actBg, screenAlpha));
            SurveyUiKit.drawTextAlpha(g, this.font, actLabel,
                    actBtnX + (actBtnW - this.font.width(actLabel)) / 2,
                    actBtnY + (actBtnH - 8) / 2,
                    SurveyUiKit.withAlpha(canAct ? SurveyUiKit.WHITE : SurveyUiKit.MUTED, screenAlpha));
        });

        Component favLbl = Component.translatable(entry.favorite()
                ? "gui.lensouls.photos.action.unfav"
                : "gui.lensouls.photos.action.fav");
        int favBg = SurveyUiKit.lerpColor(SurveyUiKit.RECESS, SurveyUiKit.HAIRLINE, favHover);
        float fScale = 1f - 0.03f * favPress.value();
        SurveyUiKit.withScaleAround(g, favBtnX + favBtnW * 0.5f, favBtnY + favBtnH * 0.5f, fScale, () -> {
            g.fill(favBtnX, favBtnY, favBtnX + favBtnW, favBtnY + favBtnH, SurveyUiKit.withAlpha(favBg, screenAlpha));
            SurveyUiKit.drawTextAlpha(g, this.font, favLbl,
                    favBtnX + (favBtnW - this.font.width(favLbl)) / 2,
                    favBtnY + (favBtnH - 8) / 2,
                    SurveyUiKit.withAlpha(entry.favorite() ? SurveyUiKit.GOLD : SurveyUiKit.INK, screenAlpha));
        });
    }

    private void renderFooter(GuiGraphics g, float dt, int mouseX, int mouseY, float alpha) {
        SurveyUiKit.drawBackAnchorAnimated(g, this.font, backBtnX, backBtnY, backBtnH,
                Component.translatable("gui.lensouls.ui.back"),
                backHover, backPress.value(), alpha, true);

        int unlocked = PhotoGalleryClientCache.unlockedCount();
        int total = PhotoGalleryCatalog.photoIds().size();
        String countText = total > 0
                ? Component.translatable("gui.lensouls.photos.footer.count", unlocked, total).getString()
                : "";
        int countW = this.font.width(countText);
        int rightEdge = detailX + detailW;
        int barX = gridX;
        int barW = Math.max(40, (rightEdge - countW - 12) - barX);

        boolean hovProg = SurveyUiKit.isOver(mouseX, mouseY, barX, footerY, rightEdge - barX, footerH);
        footerProgHover = SurveyUiKit.approach(footerProgHover, hovProg ? 1f : 0f, 10f, dt);

        int trackCol = SurveyUiKit.lerpColor(0xFFDCE3EE, SurveyUiKit.HAIRLINE, footerProgHover);
        int fillCol = SurveyUiKit.lerpColor(0xFFA9BCD8, SurveyUiKit.COBALT, footerProgHover);
        int textCol = SurveyUiKit.lerpColor(0xFF9AA8BC, SurveyUiKit.MUTED, footerProgHover);

        if (!countText.isEmpty()) {
            SurveyUiKit.drawTextAlpha(g, this.font, countText, rightEdge - countW, footerY + (footerH - 8) / 2,
                    SurveyUiKit.withAlpha(textCol, alpha));
        }
        float targetRatio = total > 0 ? unlocked / (float) total : 0f;
        footerProgRatio = SurveyUiKit.approach(footerProgRatio, targetRatio, 8f, dt);
        SurveyUiKit.drawProgressBar(g, barX, footerY + footerH / 2 - 1, barW, 3, footerProgRatio,
                SurveyUiKit.withAlpha(trackCol, alpha), SurveyUiKit.withAlpha(fillCol, alpha));
    }

    private Component ruleLabel() {
        PhotoGalleryData.ClickRule rule = this.menu == null ? PhotoGalleryData.ClickRule.GRANT : this.menu.clickRule();
        return Component.translatable(rule == PhotoGalleryData.ClickRule.GRANT
                ? "gui.lensouls.photos.rule.grant"
                : "gui.lensouls.photos.rule.equip");
    }

    // ========== 交互 ==========

    @Override
    public boolean mouseClicked(double rawMouseX, double rawMouseY, int button) {
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseX = view.toVirtualX(rawMouseX);
        double mouseY = view.toVirtualY(rawMouseY);
        // 1) 右上关闭 & 左下返回
        if (SurveyUiKit.isOver(mouseX, mouseY, closeX, closeY, closeSize, closeSize)) {
            pressedControl = PRESS_CLOSE;
            closePress.impulse(4.5f);
            this.onClose();
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH)) {
            pressedControl = PRESS_BACK;
            backPress.impulse(4.5f);
            this.onClose();
            return true;
        }

        // 2) 搜索框聚焦时右键清空
        if (button == 1 && this.search.isFocused()) {
            this.search.setValue("");
            SurveyUiSounds.playTap();
            resetScroll();
            repopulate();
            gridRefreshAnim = 0f;
            return true;
        }

        // 3) 快捷功能按钮与浮层（与搜索补全严格互斥，绝不弹窗套弹窗）
        if (SurveyUiKit.isOver(mouseX, mouseY, quickX, quickY, quickW, quickH)) {
            pressedControl = PRESS_QUICK;
            quickPress.impulse(4.2f);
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
            SurveyUiSounds.playTap();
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
            SurveyUiSounds.playToggle(showLocked[page]);
            resetScroll();
            repopulate();
            gridRefreshAnim = 0f;
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, chkFavX, headerY, chkFavW, headerH)) {
            favoritesOnly[page] = !favoritesOnly[page];
            SurveyUiSounds.playToggle(favoritesOnly[page]);
            resetScroll();
            repopulate();
            gridRefreshAnim = 0f;
            return true;
        }

        // 8) 单一阶段循环按钮（左键向前 / 右键向后）& 定位当前阶段
        if (SurveyUiKit.isOver(mouseX, mouseY, stageBtnX, headerY + 1, stageBtnW, 18)) {
            pressedControl = PRESS_STAGE;
            stagePress.impulse(4.0f);
            cycleStageFilter(button == 1 ? -1 : 1);
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, locateStageX, headerY + 1, locateStageW, 18)) {
            pressedControl = PRESS_LOCATE;
            locatePress.impulse(4.0f);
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
                boolean nowOn;
                if (a == Archetype.ALL) {
                    selectedArchetypes.clear();
                    nowOn = true;
                } else if (selectedArchetypes.contains(a)) {
                    selectedArchetypes.remove(a);
                    nowOn = false;
                } else {
                    selectedArchetypes.add(a);
                    nowOn = true;
                }
                SurveyUiSounds.playToggle(nowOn);
                resetScroll();
                repopulate();
                gridRefreshAnim = 0f;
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
                if (canAct) {
                    pressedControl = PRESS_ACT;
                    actPress.impulse(5.0f);
                    triggerEntryAction(sel);
                }
                return true;
            }
            if (SurveyUiKit.isOver(mouseX, mouseY, favBtnX, favBtnY, favBtnW, favBtnH)) {
                pressedControl = PRESS_FAV;
                favPress.impulse(4.5f);
                cellAnim(sel.id()).favPop = 1.0f;
                SurveyUiSounds.playToggle(!sel.favorite());
                PacketDistributor.sendToServer(PhotoGalleryActionPacket.toggleFavorite(sel.favoriteKey()));
                return true;
            }
        }

        // 11) 滚动条拖动/跳转
        if (SurveyUiKit.isOver(mouseX, mouseY, scrollbarX - 5, gridY, 14, gridH) && maxScroll() > 0f) {
            float vpRatio = contentHeight() > 0f ? gridH / contentHeight() : 1f;
            float maxScr = maxScroll();
            SurveyUiKit.ScrollbarMetrics m = SurveyUiKit.scrollbarMetrics(gridY, gridH, visualScroll, maxScr, 0f, vpRatio);
            scrollDragging = true;
            overscroll = 0f;
            if (mouseY >= m.thumbY() && mouseY <= m.thumbY() + m.thumbH()) {
                scrollGrabOffset = mouseY - m.thumbY();
            } else {
                scrollGrabOffset = m.thumbH() * 0.5;
                float ratio = m.travel() > 0f ? (float) ((mouseY - gridY - scrollGrabOffset) / m.travel()) : 0f;
                targetScroll = Math.max(0f, Math.min(maxScr, ratio * maxScr));
                visualScroll = targetScroll;
            }
            return true;
        }

        // 12) 网格卡片：单击选中看详情，双击直接发放/装备，点角标切收藏
        int idx = indexAt(mouseX, mouseY);
        if (idx >= 0) {
            GalleryEntry entry = entries.get(idx);
            if (isOverStar(mouseX, mouseY, cellX(idx), cellY(idx))) {
                cellAnim(entry.id()).favPop = 1.0f;
                SurveyUiSounds.playToggle(!entry.favorite());
                PacketDistributor.sendToServer(PhotoGalleryActionPacket.toggleFavorite(entry.favoriteKey()));
                return true;
            }
            pressedCellId = entry.id();
            selectEntry(entry.id());
            if (!entry.isSet()) {
                PhotoGalleryClientCache.markSeen(entry.id());
            }
            long now = System.currentTimeMillis();
            if (entry.id().equals(lastClickId) && (now - lastClickMs) <= DOUBLE_CLICK_MS) {
                triggerEntryAction(entry);
                lastClickId = null;
            } else {
                SurveyUiSounds.playTap();
                lastClickId = entry.id();
                lastClickMs = now;
            }
            return true;
        }

        return true;
    }

    private void jumpToMob(String entityId) {
        if (entityId == null || entityId.isEmpty()) return;
        SurveyUiSounds.playSwitch();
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
        selectEntry(entityId);
        PhotoGalleryClientCache.markSeen(entityId);
        for (int i = 0; i < entries.size(); i++) {
            if (entityId.equals(entries.get(i).id())) {
                int row = i / cols;
                float top = row * (float) rowPitch;
                float centered = top - (gridH - cellH) * 0.5f;
                targetScroll = Math.max(0f, Math.min(maxScroll(), centered));
                jumpPulseId = entityId;
                jumpPulseAnim = 1.0f;
                break;
            }
        }
    }

    private void triggerEntryAction(GalleryEntry entry) {
        SurveyUiSounds.playConfirm();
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
        } else if (row == PhotoGalleryShortcutPanel.ROW_ORIGIN) {
            this.onClose();
            PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.origin.OriginOpenRequestPacket());
        }
    }

    private void switchPage(int newPage) {
        if (newPage == page) return;
        page = newPage;
        SurveyUiSounds.playSwitch();
        this.search.setValue(searchText[page]);
        updateSearchHint();
        this.search.setSuggestions(List.of());
        selectedId = null;
        lastDetailId = null;
        resetScroll();
        computeLayout();
        syncSearchRect();
        repopulate();
        gridRefreshAnim = 0f;
    }

    @Override
    public boolean mouseDragged(double rawMouseX, double rawMouseY, int button, double dragX, double dragY) {
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseX = view.toVirtualX(rawMouseX);
        double mouseY = view.toVirtualY(rawMouseY);
        if (this.search != null && this.search.mouseDraggedSuggestions(mouseY)) {
            return true;
        }
        if (this.scrollDragging && maxScroll() > 0f) {
            float vpRatio = contentHeight() > 0f ? gridH / contentHeight() : 1f;
            float maxScr = maxScroll();
            SurveyUiKit.ScrollbarMetrics m = SurveyUiKit.scrollbarMetrics(gridY, gridH, visualScroll, maxScr, 0f, vpRatio);
            float ratio = m.travel() > 0f ? (float) ((mouseY - scrollGrabOffset - gridY) / m.travel()) : 0f;
            targetScroll = Math.max(0f, Math.min(maxScr, ratio * maxScr));
            visualScroll = targetScroll;
            overscroll = 0f;
            return true;
        }
        return super.mouseDragged(rawMouseX, rawMouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double rawMouseX, double rawMouseY, int button) {
        if (this.search != null) this.search.mouseReleasedSuggestions();
        this.scrollDragging = false;
        this.pressedControl = PRESS_NONE;
        this.pressedCellId = null;
        return super.mouseReleased(rawMouseX, rawMouseY, button);
    }

    @Override
    public boolean mouseScrolled(double rawMouseX, double rawMouseY, double scrollX, double scrollY) {
        SurveyUiKit.UiViewport view = ensureViewport();
        double mouseX = view.toVirtualX(rawMouseX);
        double mouseY = view.toVirtualY(rawMouseY);
        if (this.search.isFocused() && this.search.mouseScrolledSuggestions(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (SurveyUiKit.isOver(mouseX, mouseY, gridX, gridY, gridW + 14, gridH)) {
            float max = maxScroll();
            float delta = (float) (-scrollY * rowPitch * 0.65f);
            float next = targetScroll + delta;
            if (next < 0f) {
                overscroll = Math.max(-14f, overscroll + next * 0.25f);
                targetScroll = 0f;
            } else if (next > max) {
                overscroll = Math.min(14f, overscroll + (next - max) * 0.25f);
                targetScroll = max;
            } else {
                targetScroll = next;
            }
            return true;
        }
        return super.mouseScrolled(rawMouseX, rawMouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (this.shortcuts.isOpen()) {
                this.shortcuts.close();
                SurveyUiSounds.playClose();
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
        SurveyUiSounds.playClose();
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
