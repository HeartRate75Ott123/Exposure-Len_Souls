package com.plumejade.lensouls.key;

import com.mojang.blaze3d.platform.InputConstants;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ability.client.ClientAbilityCache;
import com.plumejade.lensouls.ability.gui.AbilityRadialScreen;
import com.plumejade.lensouls.ability.handler.CameraInputHandler;
import com.plumejade.lensouls.client.ClientBarrageState;
import com.plumejade.lensouls.client.ClientTamedPhotoSubject;
import com.plumejade.lensouls.client.photogallery.PhotoGalleryScreen;
import com.plumejade.lensouls.combat.origin.client.OriginSelectScreen;
import com.plumejade.lensouls.component.ModDataComponents;
import com.plumejade.lensouls.gui.ModMenus;
import com.plumejade.lensouls.gui.SoulSelectOverlay;
import com.plumejade.lensouls.item.ConverterItem;
import com.plumejade.lensouls.training.client.TrainingCatalogScreen;
import com.plumejade.lensouls.network.BarrageTogglePacket;
import com.plumejade.lensouls.network.ConverterMenuActivatePacket;
import com.plumejade.lensouls.network.ConverterMenuRequestPacket;
import com.plumejade.lensouls.network.ConverterModeSwitchPacket;
import com.plumejade.lensouls.network.ConverterTriggerPacket;
import com.plumejade.lensouls.network.PhotoOpenPacket;
import com.plumejade.lensouls.network.TamedPhotoSubjectTogglePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.util.Lazy;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 激活键（G）触发逻辑（参考 Sus-InstantSwap 状态机）：
 * <ul>
 *   <li>快速触发：按 G 直接按顺序尝试触发（ConverterTriggerPacket）</li>
 *   <li>精准触发：长按 G 呼出镜魂选择菜单，松开选择</li>
 * </ul>
 * 手持转换器左键空气切换触发模式；模式文字显示在物品栏上方。
 * 模式存于<b>转换器物品组件</b>（逐物品独立、随物品存档与同步），状态行也从组件读取。
 * <p>界面开着时（聊天框/搜索框/告示牌等）按 G 不触发：它与原版其它按键同一口径，
 * 只有精准触发自己的选择菜单例外（长按 G 时它就在屏幕上，抬起要收尾）。
 */
@EventBusSubscriber(modid = LenSouls.MODID, value = Dist.CLIENT)
public class KeyBindings {

    public static final String KEY_CATEGORY = "key.category.lensouls";
    public static final String KEY_CONVERTER = "key.lensouls.converter";
    public static final String KEY_PHOTO_GUI = "key.lensouls.photo_gui";
    public static final String KEY_BARRAGE = "key.lensouls.barrage";
    /** 拍摄主体开关：驯服过的生物是否纳入相机拍摄主体选取 */
    public static final String KEY_TAMED_SUBJECT = "key.lensouls.tamed_subject";
    /** 能力轮盘：长按呼出、松手确认（把指向的能力写进手持相机） */
    public static final String KEY_ABILITY_WHEEL = "key.lensouls.ability_wheel";
    /** 取出饰品栏里的相机（默认 Z）：身上只有一台直接开取景框，多台呼出相机轮盘 */
    public static final String KEY_CAMERA_DRAW = "key.lensouls.camera_draw";

    /** 滚轮切换能力时要按住的键（可改键；默认左 Shift，与原「潜行 + 滚轮」一致） */
    public static final String KEY_ABILITY_SCROLL_MOD = "key.lensouls.ability_scroll_mod";

    /** 诅咒页面：直接打开羽毛装配界面（默认句号键） */
    public static final String KEY_CURSE_PAGE = "key.lensouls.curse_page";

    /** 浪人剑技架势键（默认 R：按住蓄力、松手或左键释放） */
    public static final String KEY_RONIN_STANCE = "key.lensouls.ronin_stance";
    /** 虚与实红蓝槽位切换键（默认 Q；仅虚与实切出武器/已装刀本体占用 Q） */
    public static final String KEY_XUYUSHI_SWITCH = "key.lensouls.xuyushi_switch";
    /** 切换职业键（默认 U） */
    public static final String KEY_ORIGIN_SELECT = "key.lensouls.origin_select";
    /** 打开战斗教学目录键（默认 K） */
    public static final String KEY_TRAINING_CATALOG = "key.lensouls.training_catalog";
    /** 重开当前教学关要点卡键（默认 H，仅在教学维度内生效） */
    public static final String KEY_TRAINING_GUIDE = "key.lensouls.training_guide";
    /** 打开照片图鉴键（默认 O，避开原版 P 社交界面） */
    public static final String KEY_PHOTO_GALLERY = "key.lensouls.photo_gallery";

    /** 触发模式常量落在公共类上（物品组件与 tooltip 共用），此处仅作别名 */
    public static final int MODE_FAST = ModDataComponents.CONVERTER_MODE_FAST;
    public static final int MODE_PRECISE = ModDataComponents.CONVERTER_MODE_PRECISE;

    /** 长按阈值（纳秒，300ms） */
    private static final long HOLD_THRESHOLD_NS = 300_000_000L;

    private static final Lazy<net.minecraft.client.KeyMapping> CONVERTER_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_CONVERTER, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> CURSE_PAGE_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_CURSE_PAGE, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> PHOTO_GUI_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_PHOTO_GUI, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, KEY_CATEGORY));

    /** 弹幕开关（默认 B）：切换是否触发照片弹幕，状态显示在物品栏上方 */
    private static final Lazy<net.minecraft.client.KeyMapping> BARRAGE_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_BARRAGE, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, KEY_CATEGORY));

    /**
     * 拍摄主体开关（默认 {@code [}）：切换「驯服过的生物是否纳入相机拍摄主体选取」，
     * 状态显示在物品栏上方（与弹幕开关同一套提示做法）。
     */
    private static final Lazy<net.minecraft.client.KeyMapping> TAMED_SUBJECT_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_TAMED_SUBJECT, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, KEY_CATEGORY));

    /**
     * 能力轮盘键（默认 Tab）。长按呼出、松手确认。
     * <p>
     * 物理键状态用 {@code InputConstants.isKeyDown} 读，而不是 {@code consumeClick()}：
     * 轮盘本身是个 Screen，屏幕打开后原版 KeyMapping 的按下/抬起计数不再更新，
     * 只靠 KeyMapping 会拿不到「松手」这一刻（这是长按型界面的通用坑）。
     */
    /** 相机取出键（默认 Z） */
    private static final Lazy<net.minecraft.client.KeyMapping> CAMERA_DRAW_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_CAMERA_DRAW, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, KEY_CATEGORY));

    /**
     * 滚轮修饰键。默认左 Shift：改动前「潜行 + 滚轮」的手感原样保留，
     * 想换键的玩家在操作设置里改这一条即可（HUD 提示会跟着变）。
     */
    private static final Lazy<net.minecraft.client.KeyMapping> ABILITY_SCROLL_MOD_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_ABILITY_SCROLL_MOD, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_SHIFT, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> ABILITY_WHEEL_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_ABILITY_WHEEL, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_TAB, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> RONIN_STANCE_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_RONIN_STANCE, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> XUYUSHI_SWITCH_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_XUYUSHI_SWITCH, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> ORIGIN_SELECT_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_ORIGIN_SELECT, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> TRAINING_CATALOG_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_TRAINING_CATALOG, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> TRAINING_GUIDE_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_TRAINING_GUIDE, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, KEY_CATEGORY));

    private static final Lazy<net.minecraft.client.KeyMapping> PHOTO_GALLERY_KEY =
            Lazy.of(() -> new net.minecraft.client.KeyMapping(
                    KEY_PHOTO_GALLERY, KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, KEY_CATEGORY));

    private static boolean converterKeyHeld = false;
    private static long pressStartNanos = 0;
    /** 轮盘键上一 tick 是否按着（边沿检测用） */
    private static boolean wheelKeyHeld = false;

    // ========== 触发模式 ==========

    /** 找玩家身上的转换器（主手 → 副手 → 背包 → 饰品栏），与 G 键触发时服务端的查找口径一致 */
    public static ItemStack findConverter(Minecraft mc) {
        if (mc.player == null) return ItemStack.EMPTY;
        return ModMenus.findConverter(mc.player);
    }

    /**
     * 读取触发模式：以<b>转换器物品组件</b>为准（逐物品独立、随物品存档与同步）。
     * <p>
     * 物品上还没有组件时（旧存档首次使用）回退读取旧版玩家 persistentData 值，
     * 一旦切换过就会写入组件，此后一律以组件为准。
     */
    public static int getMode(Minecraft mc) {
        ItemStack converter = findConverter(mc);
        if (!converter.isEmpty() && ModDataComponents.hasConverterMode(converter)) {
            return ModDataComponents.getConverterMode(converter);
        }
        if (mc.player == null) return MODE_FAST;
        return mc.player.getPersistentData().getInt(ModDataComponents.LEGACY_MODE_TAG) == MODE_PRECISE
                ? MODE_PRECISE : MODE_FAST;
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(CONVERTER_KEY.get());
        event.register(PHOTO_GUI_KEY.get());
        event.register(BARRAGE_KEY.get());
        event.register(TAMED_SUBJECT_KEY.get());
        event.register(ABILITY_WHEEL_KEY.get());
        event.register(ABILITY_SCROLL_MOD_KEY.get());
        event.register(CAMERA_DRAW_KEY.get());
        event.register(CURSE_PAGE_KEY.get());
        event.register(RONIN_STANCE_KEY.get());
        event.register(XUYUSHI_SWITCH_KEY.get());
        event.register(ORIGIN_SELECT_KEY.get());
        event.register(TRAINING_CATALOG_KEY.get());
        event.register(TRAINING_GUIDE_KEY.get());
        event.register(PHOTO_GALLERY_KEY.get());
    }

    // ========== 饰品栏相机（点按 Z 取出） ==========

    @SubscribeEvent
    public static void onCameraDrawTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        if (!CAMERA_DRAW_KEY.get().consumeClick()) return;
        // 手里已经有相机：手持优先，交给原版右键开关取景框
        if (!com.plumejade.lensouls.ability.CameraStacks.getWieldedCamera(mc.player).isEmpty()) return;

        // 已经在用饰品栏相机：再按一次 = 关掉取景框
        if (((io.github.mortuusars.exposure.world.entity.CameraOperator) mc.player)
                .getActiveExposureCamera() instanceof com.plumejade.lensouls.ability.camera.CameraInCurio active) {
            PacketDistributor.sendToServer(new com.plumejade.lensouls.ability.network.CameraDrawPacket(
                    active.slotId(), active.index()));
            return;
        }

        var cameras = com.plumejade.lensouls.ability.CameraEquipHandler.collect(mc.player);
        if (cameras.isEmpty()) {
            mc.player.displayClientMessage(com.plumejade.lensouls.ability.CameraEquipHandler.noneMessage(), true);
            return;
        }
        if (cameras.size() == 1) {
            PacketDistributor.sendToServer(new com.plumejade.lensouls.ability.network.CameraDrawPacket(
                    cameras.get(0).slotId(), cameras.get(0).index()));
        } else {
            mc.setScreen(new com.plumejade.lensouls.ability.gui.CameraRadialScreen(cameras));
        }
    }

    // ========== 能力轮盘（长按呼出 / 松手确认） ==========

    @SubscribeEvent
    public static void onAbilityWheelTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            wheelKeyHeld = false;
            return;
        }
        boolean down = isKeyHeld(mc, ABILITY_WHEEL_KEY.get());

        // 取景器没了 / 中途开了别的界面 ⇒ 覆盖层轮盘跟着收，避免"看不见的轮盘还在吃鼠标"
        if (com.plumejade.lensouls.ability.gui.AbilityWheelOverlay.isOpen()
                && (!viewfinderActive() || mc.screen != null)) {
            com.plumejade.lensouls.ability.gui.AbilityWheelOverlay.close();
        }

        if (down && !wheelKeyHeld) {
            wheelKeyHeld = true;
            if (canOpenWheel(mc)) {
                if (viewfinderActive()) {
                    // 取景器里 Gui.render 被 cancel，屏幕类画不出来 ⇒ 走覆盖层形态
                    com.plumejade.lensouls.ability.gui.AbilityWheelOverlay.open();
                } else {
                    mc.setScreen(new AbilityRadialScreen());
                    // Tab 同时是原版「玩家列表」键：屏幕一开 KeyMapping 就不再更新，
                    // 这里主动复位，免得玩家列表一直挂着压在轮盘底下
                    mc.options.keyPlayerList.setDown(false);
                }
            } else if (mc.screen == null && com.plumejade.lensouls.combat.xuyushi.XuYuShiData.hasBundle(mc.player.getMainHandItem())) {
                mc.setScreen(new com.plumejade.lensouls.combat.xuyushi.XuYuShiRadialScreen());
                mc.options.keyPlayerList.setDown(false);
            } else if (mc.screen == null && com.plumejade.lensouls.combat.ronin.RoninSwordArtsHandler.isEligibleMelee(mc.player, mc.player.getMainHandItem())) {
                PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.ronin.RoninActionPacket(
                        com.plumejade.lensouls.combat.ronin.RoninActionPacket.ACTION_TOGGLE_MODE, 0));
                mc.options.keyPlayerList.setDown(false);
            }
        } else if (!down && wheelKeyHeld) {
            wheelKeyHeld = false;
            if (com.plumejade.lensouls.ability.gui.AbilityWheelOverlay.isOpen()) {
                com.plumejade.lensouls.ability.gui.AbilityWheelOverlay.release();
            } else if (mc.screen instanceof AbilityRadialScreen screen) {
                screen.onWheelKeyReleased();
            } else if (mc.screen instanceof com.plumejade.lensouls.combat.xuyushi.XuYuShiRadialScreen screen) {
                screen.onWheelKeyReleased();
            }
        }
    }

    /** 是否正开着 Exposure 取景器（覆盖层形态的轮盘只在此时启用） */
    private static boolean viewfinderActive() {
        var viewfinder = io.github.mortuusars.exposure.client.camera.CameraClient.viewfinder();
        return viewfinder != null && viewfinder.isLookingThrough();
    }

    /** 覆盖层轮盘开着时把鼠标点击吃掉，免得松手那一下顺手打出攻击/放方块。 */
    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (com.plumejade.lensouls.ability.gui.AbilityWheelOverlay.isOpen()) {
            event.setCanceled(true);
            return;
        }
        // 浪人剑技架势中攻击键按下 → 提前释放力击 / 迅击突进斩
        if (event.getAction() == GLFW.GLFW_PRESS) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.screen == null
                    && com.plumejade.lensouls.combat.ronin.client.RoninClientHud.isInStance()
                    && mc.options.keyAttack.matchesMouse(event.getButton())) {
                event.setCanceled(true);
                PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.ronin.RoninActionPacket(
                        com.plumejade.lensouls.combat.ronin.RoninActionPacket.ACTION_RELEASE_ATTACK, 0));
            }
        }
    }

    /** 只有「手持相机 + 至少解锁一个能力 + 当前没有别的界面」才接管这次按键 */
    private static boolean canOpenWheel(Minecraft mc) {
        if (mc.screen != null) return false;
        if (mc.player == null) return false;
        if (com.plumejade.lensouls.ability.CameraStacks.getWieldedCamera(mc.player).isEmpty()) return false;
        return !ClientAbilityCache.getUnlockedInDisplayOrder().isEmpty();
    }

    /** 轮盘键的当前键名（HUD 提示用；玩家在操作设置里改键后提示会跟着变） */
    public static Component abilityWheelKeyName() {
        return ABILITY_WHEEL_KEY.get().getTranslatedKeyMessage();
    }

    /** 教学目录键的当前键名（HUD 提示用） */
    public static Component trainingCatalogKeyName() {
        return TRAINING_CATALOG_KEY.get().getTranslatedKeyMessage();
    }

    /** 教学要点卡键的当前键名（HUD 提示用） */
    public static Component trainingGuideKeyName() {
        return TRAINING_GUIDE_KEY.get().getTranslatedKeyMessage();
    }

    /** 照片图鉴键的当前键名 */
    public static Component photoGalleryKeyName() {
        return PHOTO_GALLERY_KEY.get().getTranslatedKeyMessage();
    }

    /** 滚轮修饰键的当前键名（HUD 提示用；改键后提示跟着变） */
    public static Component abilityScrollModKeyName() {
        return ABILITY_SCROLL_MOD_KEY.get().getTranslatedKeyMessage();
    }

    /** 滚轮修饰键是否按着（屏幕外读物理键，与轮盘键同一口径） */
    public static boolean isAbilityScrollModDown() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        return isKeyHeld(mc, ABILITY_SCROLL_MOD_KEY.get());
    }

    /** 物理键是否按着（屏幕打开时 KeyMapping 状态不更新，必须直接问窗口） */
    private static boolean isKeyHeld(Minecraft mc, net.minecraft.client.KeyMapping mapping) {
        var key = mapping.getKey();
        if (key.getType() != InputConstants.Type.KEYSYM) return mapping.isDown();
        return InputConstants.isKeyDown(mc.getWindow().getWindow(), key.getValue());
    }

    /** 饰品栏相机取景时，右键 = 按快门（原版只处理手持相机与相机架）。 */
    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        if (!event.isUseItem()) return;
        if (!(((io.github.mortuusars.exposure.world.entity.CameraOperator) mc.player)
                .getActiveExposureCamera() instanceof com.plumejade.lensouls.ability.camera.CameraInCurio)) return;
        event.setCanceled(true);
        PacketDistributor.sendToServer(com.plumejade.lensouls.ability.network.CameraShootPacket.INSTANCE);
    }

    /**
     * 这个按键事件是否被界面「吃掉」：任何界面（聊天框、搜索框、告示牌、背包……）都算。
     * <p>
     * 原版 KeyMapping 本来就是这个口径（开着界面时按键不进游戏），只有激活键走的是裸
     * {@code InputEvent.Key}，所以以前在聊天框里打一个 g 就会把转换器触发出去。
     * <p>
     * 唯一的例外是精准触发自己的选择菜单：长按 G 时它就开着，抬起那一下要在这里收尾。
     */
    private static boolean converterKeyTakenByScreen(Minecraft mc) {
        return mc.screen != null && !(mc.screen instanceof SoulSelectOverlay);
    }

    private static boolean isTextInputFocused(Screen screen) {
        return screen != null
                && screen.getFocused() instanceof EditBox editBox
                && editBox.canConsumeInput();
    }

    /**
     * 蓝雾测绘的三个入口（O 图鉴 / U 职业 / K 教学）：再次按当前键关闭，按另一个键直接跳转。
     * 搜索框聚焦时不抢键，避免输入 O/U/K 被当成界面快捷键。
     */
    private static boolean handleSurveyScreenHotkey(Minecraft mc, InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS) return false;
        Screen current = mc.screen;
        if (!(current instanceof PhotoGalleryScreen)
                && !(current instanceof OriginSelectScreen)
                && !(current instanceof TrainingCatalogScreen)) {
            return false;
        }
        if (isTextInputFocused(current)) return false;

        boolean photo = isKeyMatch(PHOTO_GALLERY_KEY.get(), event);
        boolean origin = isKeyMatch(ORIGIN_SELECT_KEY.get(), event);
        boolean training = isKeyMatch(TRAINING_CATALOG_KEY.get(), event);
        if (!photo && !origin && !training) return false;

        // 这三个键的 KeyMapping click 不能留到界面关闭后再触发，否则会二次开屏。
        while (PHOTO_GALLERY_KEY.get().consumeClick()) {}
        while (ORIGIN_SELECT_KEY.get().consumeClick()) {}
        while (TRAINING_CATALOG_KEY.get().consumeClick()) {}

        if (current instanceof PhotoGalleryScreen gallery) {
            if (photo) {
                gallery.onClose();
            } else if (origin) {
                gallery.closeForSwitch(com.plumejade.lensouls.client.ui.SurveyScreenTransition.PAGE_ORIGIN,
                        () -> PacketDistributor.sendToServer(
                                new com.plumejade.lensouls.combat.origin.OriginOpenRequestPacket()));
            } else {
                gallery.closeForSwitch(com.plumejade.lensouls.client.ui.SurveyScreenTransition.PAGE_TRAINING,
                        () -> PacketDistributor.sendToServer(
                                new com.plumejade.lensouls.training.TrainingActionPacket(
                                        com.plumejade.lensouls.training.TrainingActionPacket.ACTION_OPEN_CATALOG, 0)));
            }
            return true;
        }

        if (current instanceof TrainingCatalogScreen trainingScreen) {
            if (training) {
                trainingScreen.onClose();
            } else if (origin) {
                trainingScreen.closeForSwitch(com.plumejade.lensouls.client.ui.SurveyScreenTransition.PAGE_ORIGIN,
                        () -> PacketDistributor.sendToServer(
                                new com.plumejade.lensouls.combat.origin.OriginOpenRequestPacket()));
            } else {
                trainingScreen.closeForSwitch(com.plumejade.lensouls.client.ui.SurveyScreenTransition.PAGE_GALLERY,
                        () -> PacketDistributor.sendToServer(
                                com.plumejade.lensouls.network.PhotoGalleryActionPacket.openGallery()));
            }
            return true;
        }

        OriginSelectScreen originScreen = (OriginSelectScreen) current;
        if (origin) {
            originScreen.onClose();
        } else if (photo) {
            originScreen.closeForSwitch(com.plumejade.lensouls.client.ui.SurveyScreenTransition.PAGE_GALLERY,
                    () -> PacketDistributor.sendToServer(
                            com.plumejade.lensouls.network.PhotoGalleryActionPacket.openGallery()));
        } else {
            originScreen.closeForSwitch(com.plumejade.lensouls.client.ui.SurveyScreenTransition.PAGE_TRAINING,
                    () -> PacketDistributor.sendToServer(
                            new com.plumejade.lensouls.training.TrainingActionPacket(
                                    com.plumejade.lensouls.training.TrainingActionPacket.ACTION_OPEN_CATALOG, 0)));
        }
        return true;
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onKeyInput(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (handleSurveyScreenHotkey(mc, event)) return;
        boolean textInputFocused = isTextInputFocused(mc.screen);

        if (!textInputFocused && PHOTO_GUI_KEY.get().consumeClick()) {
            PacketDistributor.sendToServer(new PhotoOpenPacket());
        }

        if (mc.screen == null && TRAINING_CATALOG_KEY.get().consumeClick()) {
            PacketDistributor.sendToServer(new com.plumejade.lensouls.training.TrainingActionPacket(
                    com.plumejade.lensouls.training.TrainingActionPacket.ACTION_OPEN_CATALOG, 0));
        }

        if (mc.screen == null && mc.level != null
                && com.plumejade.lensouls.training.TrainingDimension.in(mc.level)
                && TRAINING_GUIDE_KEY.get().consumeClick()) {
            com.plumejade.lensouls.training.client.TrainingHudOverlay.openBriefingPopup();
        }

        if (mc.screen == null && PHOTO_GALLERY_KEY.get().consumeClick()) {
            PacketDistributor.sendToServer(com.plumejade.lensouls.network.PhotoGalleryActionPacket.openGallery());
        }

        // 诅咒页面（默认句号键）：与点「羽毛装配」分页同一套——服务端开屏，客户端复原光标
        if (!textInputFocused && CURSE_PAGE_KEY.get().consumeClick()) {
            com.plumejade.lensouls.client.feather.CursorKeeper.remember();
            PacketDistributor.sendToServer(new com.plumejade.lensouls.network.FeatherOpenPacket());
        }

        // 弹幕开关（B 键）：本地乐观翻转保证提示即时，再上报服务端翻转权威状态
        if (!textInputFocused && BARRAGE_KEY.get().consumeClick()) {
            boolean nowOn = ClientBarrageState.toggle();
            PacketDistributor.sendToServer(new BarrageTogglePacket());
            mc.player.displayClientMessage(barrageStatusMessage(nowOn), true);
        }

        // 拍摄主体开关（[ 键）：同上一套做法——本地乐观翻转，服务端权威裁决
        if (!textInputFocused && TAMED_SUBJECT_KEY.get().consumeClick()) {
            boolean nowIncluded = ClientTamedPhotoSubject.toggle();
            PacketDistributor.sendToServer(new TamedPhotoSubjectTogglePacket());
            mc.player.displayClientMessage(tamedSubjectStatusMessage(nowIncluded), true);
        }

        // 切换职业快捷键（默认 U）
        if (mc.screen == null && event.getAction() == GLFW.GLFW_PRESS && isKeyMatch(ORIGIN_SELECT_KEY.get(), event)) {
            while (ORIGIN_SELECT_KEY.get().consumeClick()) {}
            PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.origin.OriginOpenRequestPacket());
            return;
        }

        // 浪人剑技（默认 R）：显式边沿检测，彻底屏蔽 GLFW_REPEAT 连发抽搐；
        // 按住 R 稳定蓄力/疾驰，松开 R 自动释放（蓄力中点左键也可提前释放）
        if (isKeyMatch(RONIN_STANCE_KEY.get(), event)) {
            while (RONIN_STANCE_KEY.get().consumeClick()) {}
            if (event.getAction() == GLFW.GLFW_REPEAT) {
                return;
            }
            if (event.getAction() == GLFW.GLFW_PRESS) {
                if (mc.screen == null && !roninKeyHeld
                        && (com.plumejade.lensouls.combat.ronin.client.RoninClientHud.isInStance()
                        || com.plumejade.lensouls.combat.ronin.RoninSwordArtsHandler.isEligibleMelee(mc.player, mc.player.getMainHandItem()))) {
                    roninKeyHeld = true;
                    PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.ronin.RoninActionPacket(
                            com.plumejade.lensouls.combat.ronin.RoninActionPacket.ACTION_ENTER_STANCE, 0));
                }
            } else if (event.getAction() == GLFW.GLFW_RELEASE && roninKeyHeld) {
                roninKeyHeld = false;
                if (com.plumejade.lensouls.combat.ronin.client.RoninClientHud.isInStance()) {
                    PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.ronin.RoninActionPacket(
                            com.plumejade.lensouls.combat.ronin.RoninActionPacket.ACTION_RELEASE_ATTACK, 0));
                }
            }
        }

        // 虚与实红蓝槽位切换（默认 Q）：仅对切出武器 / 已装刀本体抢占 Q 键并防丢，其余所有手持物 100% 放行原版 Q 丢弃
        if (mc.screen == null && event.getAction() == GLFW.GLFW_PRESS
                && mc.level != null
                && com.plumejade.lensouls.combat.xuyushi.XuYuShiData.isQProtected(mc.player.getMainHandItem(), mc.level.registryAccess())
                && isKeyMatch(XUYUSHI_SWITCH_KEY.get(), event)) {
            while (mc.options.keyDrop.consumeClick()) {}
            mc.options.keyDrop.setDown(false);
            suppressDropUntilNanos = System.nanoTime() + 120_000_000L;
            com.plumejade.lensouls.combat.vfx.CombatHandAnimator.prepareSwitch();
            PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.xuyushi.XuYuShiActionPacket(
                    com.plumejade.lensouls.combat.xuyushi.XuYuShiActionPacket.ACTION_TOGGLE_SWITCH, ""));
        }

        // 激活键物理状态（Sus 式状态机）
        if (isConverterKeyEvent(event)) {
            // 界面开着时不接管：文本框里的 g 就是普通字符，不是激活键
            if (converterKeyTakenByScreen(mc)) {
                if (event.getAction() == GLFW.GLFW_RELEASE) converterKeyHeld = false;
                return;
            }
            if (event.getAction() == GLFW.GLFW_PRESS) {
                // 兼容 Gunsmith Lib：手持可切换弹种/部件的武器时，优先交给它触发
                if (com.plumejade.lensouls.client.compat.GunsmithLibCompat.tryIntercept(CONVERTER_KEY.get(), true)) {
                    return;
                }
                converterKeyHeld = true;
                pressStartNanos = System.nanoTime();
                if (getMode(mc) == MODE_FAST) {
                    // 快速触发：按下即按顺序尝试
                    PacketDistributor.sendToServer(new ConverterTriggerPacket());
                } else {
                    // 精准触发：请求服务端打开选择容器
                    PacketDistributor.sendToServer(new ConverterMenuRequestPacket());
                }
            } else if (event.getAction() == GLFW.GLFW_RELEASE) {
                converterKeyHeld = false;
                if (getMode(mc) == MODE_PRECISE && mc.screen instanceof SoulSelectOverlay overlay) {
                    int slot = overlay.getHoveredSlot();
                    if (slot >= 0 && overlay.isSlotReady(slot)) {
                        PacketDistributor.sendToServer(new ConverterMenuActivatePacket(slot));
                    }
                    mc.player.closeContainer();
                }
            }
        }
    }

    /** 精准模式：长按超阈值时确保容器菜单已打开；同时用真实纳秒窗防止虚与实 Q 切刀穿透成原版丢弃。 */
    private static long suppressDropUntilNanos = 0L;
    private static boolean roninKeyHeld = false;

    public static void resetTransientInputs() {
        suppressDropUntilNanos = 0L;
        roninKeyHeld = false;
    }

    @SubscribeEvent
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            resetTransientInputs();
            return;
        }
        if (mc.screen != null) {
            if (roninKeyHeld) {
                roninKeyHeld = false;
                if (com.plumejade.lensouls.combat.ronin.client.RoninClientHud.isInStance()) {
                    PacketDistributor.sendToServer(new com.plumejade.lensouls.combat.ronin.RoninActionPacket(
                            com.plumejade.lensouls.combat.ronin.RoninActionPacket.ACTION_EXIT_STANCE, 0));
                }
            }
            return;
        }
        // 严格限定主手为虚与实保护物品时才抑制 keyDrop，切到任何普通物品立刻恢复正常 Q 丢弃
        boolean qProtected = com.plumejade.lensouls.combat.xuyushi.XuYuShiData.isQProtected(
                mc.player.getMainHandItem(), mc.level.registryAccess());
        boolean suppress = qProtected && (System.nanoTime() <= suppressDropUntilNanos
                || isKeyHeld(mc, XUYUSHI_SWITCH_KEY.get()));
        if (suppress) {
            while (mc.options.keyDrop.consumeClick()) {}
            mc.options.keyDrop.setDown(false);
        } else if (!qProtected) {
            suppressDropUntilNanos = 0L;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (converterKeyTakenByScreen(mc)) {
            converterKeyHeld = false;
            return;
        }
        if (getMode(mc) != MODE_PRECISE) return;
        if (converterKeyHeld && !(mc.screen instanceof SoulSelectOverlay)
                && System.nanoTime() - pressStartNanos >= HOLD_THRESHOLD_NS) {
            // 按下时已发 RequestPacket，若尚未显示则重发（极端丢包/延迟场景）
            PacketDistributor.sendToServer(new ConverterMenuRequestPacket());
        }
    }

    /** 手持转换器左键空气 → 切换触发模式（消息发送到物品栏上方） */
    @SubscribeEvent
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        if (!event.getEntity().level().isClientSide) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStack held = mc.player.getMainHandItem();
        if (!(held.getItem() instanceof ConverterItem)) return;

        int mode = getMode(mc) == MODE_FAST ? MODE_PRECISE : MODE_FAST;
        // 模式写在物品组件上：本地乐观写入（保证紧接着的 G 键立刻用新模式），
        // 同时上报服务端权威写入并同步回来
        ModDataComponents.setConverterMode(held, mode);
        PacketDistributor.sendToServer(new ConverterModeSwitchPacket(mode));
        Component keyName = CONVERTER_KEY.get().getTranslatedKeyMessage();
        mc.player.displayClientMessage(
                Component.literal(mode == MODE_FAST
                        ? "§a触发模式：快速（按 "
                        : "§a触发模式：精准（长按 ")
                        .append(keyName)
                        // 键名之后补颜色码：§ 不跨 Component 继承，不补就成了白字（同弹幕/拍摄主体提示）
                        .append(mode == MODE_FAST ? "§a 直接触发）" : "§a 呼出菜单）"),
                true);
    }

    /**
     * 弹幕开关状态提示（显示在物品栏上方的动作栏）。
     * <p>
     * 措辞里嵌 {@code getTranslatedKeyMessage()}，所以玩家在「操作设置」里改了键之后，
     * 提示会跟着显示新键名，而不是永远写死一个「B」——与转换器模式的提示同一套做法。
     * <p>
     * <b>颜色码要补在键名之后</b>：{@code getTranslatedKeyMessage()} 返回的是<b>另一个</b>
     * {@code Component}，{@code §} 只作用在自己那一段文本里（那不是 style，不会向下继承），
     * 所以键名之后的「 切换）」必须自己再带一次颜色码，否则永远是白字——
     * 键名本身保持白色是刻意要的效果。
     */
    private static Component barrageStatusMessage(boolean enabled) {
        return Component.literal(enabled ? "§a弹幕：开启（按 " : "§c弹幕：关闭（按 ")
                .append(BARRAGE_KEY.get().getTranslatedKeyMessage())
                .append(enabled ? "§a 切换）" : "§c 切换）");
    }

    /**
     * 拍摄主体开关状态提示（物品栏上方的动作栏）。
     * <p>
     * 措辞同样嵌 {@code getTranslatedKeyMessage()}：玩家在「操作设置」里改键后提示会跟着变。
     * <p>
     * <b>颜色码要补在键名之后</b>：键名是<b>另一个</b> {@code Component}，{@code §} 只作用在自己那一段
     * 文本里（它不是 style、不向下继承），不补就成了白字「 切换）」——键名本身保持白色是刻意要的效果。
     */
    private static Component tamedSubjectStatusMessage(boolean included) {
        return Component.literal(included
                        ? "§a拍摄主体：含驯服生物（按 "
                        : "§c拍摄主体：不含驯服生物（按 ")
                .append(TAMED_SUBJECT_KEY.get().getTranslatedKeyMessage())
                .append(included ? "§a 切换）" : "§c 切换）");
    }

    private static boolean isConverterKeyEvent(InputEvent.Key event) {
        return isKeyMatch(CONVERTER_KEY.get(), event);
    }

    private static boolean isKeyMatch(net.minecraft.client.KeyMapping mapping, InputEvent.Key event) {
        var key = mapping.getKey();
        return key.getType() == InputConstants.Type.KEYSYM && event.getKey() == key.getValue();
    }
}
