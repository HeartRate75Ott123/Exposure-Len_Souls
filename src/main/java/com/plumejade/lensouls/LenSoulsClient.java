package com.plumejade.lensouls;

import com.plumejade.lensouls.ability.client.FrozenOutlineManager;
import com.plumejade.lensouls.ability.client.GravityTetherRenderer;
import com.plumejade.lensouls.ability.client.SpatialWarpOutlineRenderer;

import com.plumejade.lensouls.client.screen.ScreenShakeApplier;
import com.plumejade.lensouls.boss.ToughnessBarRenderer;
import com.plumejade.lensouls.client.render.BossPhantomRenderer;
import com.plumejade.lensouls.client.tabs.PhotoTabRegistry;
import com.plumejade.lensouls.entity.ModEntities;
import com.plumejade.lensouls.effect.ElementInfusionEffect;
import com.plumejade.lensouls.effect.FilterEffect;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.gui.ConverterScreen;
import com.plumejade.lensouls.gui.ModMenus;
import com.plumejade.lensouls.gui.PhotoGuiScreen;
import com.plumejade.lensouls.gui.SoulSelectOverlay;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.GatherEffectScreenTooltipsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import com.plumejade.lensouls.client.itemoutline.ItemOutlineShaders;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import java.util.List;
import java.util.function.Consumer;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = LenSouls.MODID, dist = Dist.CLIENT)
public class LenSoulsClient {

    public LenSoulsClient(IEventBus modEventBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        // 注册到 Mod 事件总线
        modEventBus.addListener(LenSoulsClient::registerScreens);
        modEventBus.addListener(LenSoulsClient::registerClientExtensions);
        modEventBus.addListener(LenSoulsClient::registerEntityRenderers);
        // ---- 季沧癸·海洋族冒险家·扭曲 ----
        com.plumejade.lensouls.jicanggui.client.JicangguiClientEvents.init(modEventBus);
        // ---- 文镜·机誓·秘法·a面的残响 ----
        com.plumejade.lensouls.wenjing.client.WenJingClientEvents.init(modEventBus);
        // ---- N公司2级员工：「镜像迷宫」客户端 + 故障血条着色器 ----
        com.plumejade.lensouls.ncorp.labyrinth.client.LabyrinthClient.init(modEventBus);
        modEventBus.addListener(com.plumejade.lensouls.ncorp.client.hud.Level2StaffBossBarOverlay::registerShader);
        modEventBus.addListener(LenSoulsClient::registerLayerDefinitions);
        modEventBus.addListener(LenSoulsClient::registerLayers);
        modEventBus.addListener(LenSoulsClient::registerShaders);
        // 羽毛界面的圆角（SDF）shader：显式注册并打日志（自动订阅失败是静默的）
        com.plumejade.lensouls.client.feather.FeatherShaders.register(modEventBus);
        modEventBus.addListener(LenSoulsClient::registerParticleProviders);
        modEventBus.addListener(LenSoulsClient::registerItemDecorations);
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm -> {
                    com.plumejade.lensouls.ability.client.CaptureState.clearCaches();
                    com.plumejade.lensouls.ability.client.MaskRenderTypes.clearCache();
                    com.plumejade.lensouls.ability.client.FrozenBlueGlintRenderTypes.clearCache();
                    com.plumejade.lensouls.boss.InvincibleGlintRenderTypes.clearCache();
                    com.plumejade.lensouls.boss.StunGlintRenderTypes.clearCache();
                    com.plumejade.lensouls.jicanggui.client.arena.ArenaActorStencilFade.reset();
                    com.plumejade.lensouls.client.photogallery.PhotoGalleryEntityCache.onResourceReload();
                    com.plumejade.lensouls.client.photogallery.PhotoGalleryCatalog.onResourceReload();
                    com.plumejade.lensouls.client.photogallery.PhotoGalleryNameIndex.invalidate();
                }));

        // 客户端游戏事件（RenderLevelStageEvent）
        NeoForge.EVENT_BUS.register(FrozenOutlineManager.class);
        NeoForge.EVENT_BUS.register(ToughnessBarRenderer.class);
        NeoForge.EVENT_BUS.register(ScreenShakeApplier.class);
        // 时间定格 · 冻结天穹（纯客户端天空替换：AFTER_LEVEL 深度掩码全屏 pass，Iris 兼容）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.ability.client.sky.TimeFreezeSky.class);
        // 屏幕后处理特效（时空回溯 / 夺魂索命）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.client.fx.ScreenFxManager.class);
        // 世界空间特效统一入口（AFTER_LEVEL：Iris 光影下自定义着色器也能正常显示）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.client.fx.WorldFxPass.class);
        // 屏幕抖动（削韧反馈）：抖相机角度，走 ViewportEvent.ComputeCameraAngles
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.fx.CameraShake::onComputeCameraAngles);
        // 断线清理客户端特效缓存
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) -> {
            com.plumejade.lensouls.client.fx.ScreenFxManager.clear();
            com.plumejade.lensouls.client.fx.WorldFxBursts.clear();
            com.plumejade.lensouls.client.fx.Level2StaffFx.clear();
            com.plumejade.lensouls.ncorp.client.NCorpAudioChain.clear();
            com.plumejade.lensouls.ncorp.client.hud.Level2StaffBossBarOverlay.clear();
            com.plumejade.lensouls.client.fx.ToughnessImpactScreenFx.reset();
            com.plumejade.lensouls.client.feather.FeatherToast.clear();
            com.plumejade.lensouls.client.fx.WorldFxPass.reset();
            com.plumejade.lensouls.client.fx.TemporalRecallScreenFx.reset();
            com.plumejade.lensouls.client.fx.AbilityViewfinderFx.reset();
            com.plumejade.lensouls.ability.client.ClientTetherCache.clear();
            com.plumejade.lensouls.jicanggui.client.JicangguiClientEvents.reset();
            com.plumejade.lensouls.wenjing.client.WenJingClientEvents.reset();
            com.plumejade.lensouls.ability.client.ClientFreezeCache.clear();
            com.plumejade.lensouls.client.phantom.SwarmPhantomClient.clear();
            com.plumejade.lensouls.ability.client.FrozenOutlineManager.clear();
            com.plumejade.lensouls.client.itemoutline.ItemOutlinePostProcessor.clear();
            com.plumejade.lensouls.client.feather.GlassRuntime.destroyFramebuffers();
            com.plumejade.lensouls.client.feather.GlassPanel.destroyBuffers();
            com.plumejade.lensouls.boss.ToughnessBarRenderer.clear();
            com.plumejade.lensouls.ability.gui.AbilityGuiHolder.clearSessions();
            com.plumejade.lensouls.ability.client.CaptureState.clearCaches();
            com.plumejade.lensouls.ability.client.MaskRenderTypes.clearCache();
            com.plumejade.lensouls.ability.client.FrozenBlueGlintRenderTypes.clearCache();
            com.plumejade.lensouls.boss.InvincibleGlintRenderTypes.clearCache();
            com.plumejade.lensouls.boss.StunGlintRenderTypes.clearCache();
            com.plumejade.lensouls.client.fx.FrameEntitiesIndex.clear();
            com.plumejade.lensouls.client.VirtualHandCache.clear();
            com.plumejade.lensouls.client.hud.EntityInfoHudOverlay.reset();
        });
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.client.SanBarOverlay.class);
        // 特化版实体信息显示区 HUD（方案 A：折角战术玻璃 + 液态血条 + 4 元素着色器 + 两栏药水滚动）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.client.hud.EntityInfoHudOverlay.class);
        // ⑦ e5「誓约·封库」：检测到精妙背包 / 维度网络界面就自动关闭（ScreenEvent + ClientTick）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.client.curse.LibrarySealScreenHandler.class);
        // 断线清空诅咒镜像（含「是否装着」的 activeMask），避免跨存档 / 跨服务器残留
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.CurseClientCache::onClientLogout);
        // 诅咒的「端无关」查询：让 BreakSpeed 这类**两端都要算**的钩子在客户端也走同一口径
        // （客户端读 CurseSyncPacket 推下来的镜像，服务端读权威附件）
        com.plumejade.lensouls.handler.curse.TimecoreCurse.setClientQuery(
                new com.plumejade.lensouls.feather.CurseSideQuery() {
                    @Override
                    public boolean on(com.plumejade.lensouls.feather.CurseDef def, int entry) {
                        return com.plumejade.lensouls.client.CurseClientCache.on(def, entry);
                    }

                    @Override
                    public boolean rev(com.plumejade.lensouls.feather.CurseDef def, int entry) {
                        return com.plumejade.lensouls.client.CurseClientCache.rev(def, entry);
                    }
                });
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.phantom.ClientPhantomHandler::onPlayerTick);
        // 客户端断线时清理幻灵状态
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.phantom.ClientPhantomHandler::onClientLogout);
        // 客户端断线时清空能力缓存，防止切换存档跨档污染
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.ability.client.ClientAbilityCache::onClientLogout);
        NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) ->
                        com.plumejade.lensouls.boss.BossToughnessClientCache.clear());
        // 照片图鉴的客户端镜像：进/出世界都清空（跨存档污染防护）
        NeoForge.EVENT_BUS.addListener(
                com.plumejade.lensouls.client.photogallery.PhotoGalleryClientCache::onClientLogout);
        NeoForge.EVENT_BUS.addListener(
                com.plumejade.lensouls.client.photogallery.PhotoGalleryEntityCache::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(
                com.plumejade.lensouls.client.photogallery.PhotoGalleryClientCache::onClientLogin);
        // 客户端元素螺旋粒子 Tick 驱动
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.particle.ClientElementSpiralHandler::onClientTick);
        // N公司2级员工 BGM 距离控制（客户端实体表 + 客户端 tick）
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.sound.Level2StaffBossBgmHandler::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.sound.Level2StaffBossBgmHandler::onEntityLeave);
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.sound.Level2StaffBossBgmHandler::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.sound.Level2StaffBossBgmHandler::onClientTick);
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.ncorp.client.NCorpAudioChain::onClientTick);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.ncorp.client.hud.Level2StaffBossBarOverlay.class);
        // 照片图鉴生物模型：主线程空闲分批预热（登录 30 tick 后推进，避免抢占进档首帧）
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null || mc.player == null || mc.screen != null) return;
            if (mc.player.tickCount < 30) return;
            if (com.plumejade.lensouls.client.photogallery.PhotoGalleryEntityCache.readyCount() == 0
                    && !com.plumejade.lensouls.client.photogallery.PhotoGalleryEntityCache.isLoading()) {
                com.plumejade.lensouls.client.photogallery.PhotoGalleryCatalog.warmUp();
            }
            if (com.plumejade.lensouls.client.photogallery.PhotoGalleryEntityCache.isLoading()) {
                com.plumejade.lensouls.client.photogallery.PhotoGalleryEntityCache.step(1_500_000L, 4);
            }
        });
        // 客户端断线停止 BGM（幻灵已在上方注册）
        NeoForge.EVENT_BUS.addListener(com.plumejade.lensouls.client.sound.Level2StaffBossBgmHandler::reset);
        NeoForge.EVENT_BUS.addListener(LenSoulsClient::onGatherEffectTooltips);
        // 登录进世界后主动向服务端拉取数据包解析结果（弱点/活性/套装），
        // 兜底 OnDatapackSyncEvent 在局域网等环境下登录时序不可靠导致的客机缓存为空。
        NeoForge.EVENT_BUS.addListener(LenSoulsClient::onClientLoggingIn);
        // 兼容 Stylish Effects 的 tooltip 事件
        tryRegisterStylishEffectsListener();

        // 注册背包「照片效果」选项卡（L2 Library tabs 框架）
        PhotoTabRegistry.register();
        // 注册背包「羽毛装配」选项卡（同框架，点击后请求服务端开屏）
        com.plumejade.lensouls.client.tabs.FeatherTabRegistry.register();
    }

    /** 注册菜单界面到 RegisterMenuScreensEvent */
    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.CONVERTER.get(), ConverterScreen::new);
        event.register(ModMenus.CONVERTER_SELECT.get(), SoulSelectOverlay::new);
        event.register(ModMenus.PHOTO_GUI.get(), PhotoGuiScreen::new);
        event.register(ModMenus.PHOTO_ALBUM.get(), com.plumejade.lensouls.gui.AlbumScreen::new);
        event.register(ModMenus.REINFORCE.get(), com.plumejade.lensouls.gui.ReinforceScreen::new);
        event.register(ModMenus.FEATHER.get(), com.plumejade.lensouls.client.feather.FeatherScreen::new);
        event.register(ModMenus.PHOTO_GALLERY.get(),
                com.plumejade.lensouls.client.photogallery.PhotoGalleryScreen::new);
    }

    /**
     * 弱点透镜照片的耐久条（NeoForge item decorator）。
     * <p>
     * 刻意**不用**原版耐久组件：那会让照片不可堆叠，而照片堆叠是既有玩法。
     */
    private static void registerItemDecorations(
            net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent event) {
        event.register(io.github.mortuusars.exposure.Exposure.Items.PHOTOGRAPH.get(),
                new com.plumejade.lensouls.client.WeaknessLensDurabilityDecorator());
    }

    /** 注册客户端扩展（显示元素灌注图标，隐藏原版粒子） */
    private static void registerClientExtensions(RegisterClientExtensionsEvent event) {        IClientMobEffectExtensions visible = new IClientMobEffectExtensions() {
            @Override
            public boolean isVisibleInInventory(MobEffectInstance instance) { return true; }
            @Override
            public boolean isVisibleInGui(MobEffectInstance instance) { return true; }
        };
        event.registerMobEffect(visible, ModEffects.FIRE_INFUSION, ModEffects.WATER_INFUSION,
                ModEffects.EARTH_INFUSION, ModEffects.ENDER_INFUSION);
    }

    /** 注册幻灵渲染器（灾变/传奇怪物任一未装时整个幻灵渲染不启用——渲染器构造硬依赖两者模型，幻灵生成已被 isModLoaded 保护） */
    private static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (net.neoforged.fml.ModList.get().isLoaded("cataclysm")
                && net.neoforged.fml.ModList.get().isLoaded("legendary_monsters")) {
            event.registerEntityRenderer(
                    com.plumejade.lensouls.entity.ModEntities.BOSS_PHANTOM.get(),
                    BossPhantomRenderer::new);
        }
        event.registerEntityRenderer(ModEntities.GUN_BULLET.get(),
                ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<com.plumejade.lensouls.entity.GunBulletEntity>(ctx, 0.8f, false));
        event.registerEntityRenderer(ModEntities.GRAVITY_BULLET.get(),
                ctx -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<com.plumejade.lensouls.entity.GravityBulletEntity>(ctx, 1.5f, false));
        event.registerEntityRenderer(ModEntities.TWITCHER.get(),
                com.plumejade.lensouls.client.render.TwitcherRenderer::new);
        // N公司2级员工（GeckoLib，运行时 geckolib 由 mod 提供）
        event.registerEntityRenderer(ModEntities.LEVEL2_STAFF_BOSS.get(),
                com.plumejade.lensouls.client.render.Level2StaffBossRenderer::new);
        event.registerEntityRenderer(ModEntities.LEVEL2_STAFF_CLONE.get(),
                com.plumejade.lensouls.ncorp.client.render.Level2StaffCloneRenderer::new);
        // 虚影残像（悬浮托管容器；自定义渲染器整体放大，便于远处辨识）
        event.registerEntityRenderer(ModEntities.PHANTOM_REMNANT.get(),
                com.plumejade.lensouls.client.render.PhantomRemnantRenderer::new);
    }

    /** 注册幻灵模型层定义 */
    private static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(
                BossPhantomRenderer.PHANTOM_LAYER,
                com.plumejade.lensouls.client.model.BossPhantomModel::createLayer);
    }

    /** 冻结描边不再使用 RenderLayer（改用 EntityRenderDispatcherMixin + FrozenOutlineManager） */
    private static void registerLayers(EntityRenderersEvent.AddLayers event) {
        // 玩家身体金色光效调试层（自包含 RenderType，不依赖 mixin）
        for (var skin : net.minecraft.client.resources.PlayerSkin.Model.values()) {
            var renderer = event.getSkin(skin);
            if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) {
                // 镜魂实体发光层（第三人称，Iris/PA/BC 兼容）
                pr.addLayer(new com.plumejade.lensouls.ability.client.SoulGlowLayer<>(pr));
            }
        }
    }

    /** 注册核心着色器（镜魂描边 + mask） */
    private static void registerShaders(RegisterShadersEvent event) {
        ResourceProvider provider = event.getResourceProvider();

        // 次元强化界面背景改用预渲染贴图（assets/lensouls/textures/gui/reinforce_background.png），不再需要着色器

        // 冻结描边 — 蒙版纯白着色器（NEW_ENTITY）
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "rendertype_mask_entity"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY),
                    instance -> {
                        FrozenOutlineManager.maskShader = instance;
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[Outline] 蒙版着色器加载失败", e);
        }

        // 冻结描边 — 金边复合着色器（POSITION_TEX 全屏 quad）
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "rendertype_gold_outline"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX),
                    instance -> {
                        FrozenOutlineManager.goldOutlineShader = instance;
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[Outline] 金边复合着色器加载失败", e);
        }

        // BOSS 镜魂描边 composite（第一人称手部 mask 描边，distance field 无噪点）——管线已随镜魂 DoT 重构移除

        // 第一人称手持物单色描边 composite（独立 mask 目标，仿 yuyu，仅第一人称手持物）
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "item_outline_composite"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX),
                    instance -> {
                        ItemOutlineShaders.itemCompositeShader = instance;
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[ItemOutline] 第一人称描边 composite 着色器加载失败", e);
        }

        // FBO item mask 着色器 — alpha test + 纯白（手持物品用，避免透明区域方框）
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "rendertype_soul_glow_mask_item"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY),
                    instance -> {
                        com.plumejade.lensouls.ability.client.FrozenOutlineManager.itemMaskShader = instance;
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[SoulGlow] FBO item mask 着色器加载失败", e);
        }

        // 状态光效 glint（物品版）— 采样物品图集做 alpha 测试，剔除透明像素
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "rendertype_status_glint_item"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX),
                    instance -> {
                        com.plumejade.lensouls.ability.client.StatusGlintItemRenderTypes.itemGlintShader = instance;
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[Glint] 物品状态光效着色器加载失败", e);
        }

        // 状态光效 glint（实体版）— Sampler1 采样实体纹理做 alpha 测试，剔除透明面
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "rendertype_status_glint_entity"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX),
                    instance -> {
                        com.plumejade.lensouls.ability.client.CaptureState.glintEntityShader = instance;
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[Glint] 实体状态光效着色器加载失败", e);
        }

        // 时间定格 · 冻结天穹（全屏四边形，POSITION；z=远平面 + LEQUAL 深度掩码只覆盖天空）
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "timefreeze_sky"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION),
                    instance -> {
                        com.plumejade.lensouls.ability.client.sky.TimeFreezeSky.shader = instance;
                        LenSouls.LOGGER.info("[TimeFreezeSky] 冻结天穹着色器已加载");
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[TimeFreezeSky] 冻结天穹着色器加载失败", e);
        }

        // 世界空间发光带（金色电流 / 磁力线 / 魂丝共用一张 fsh，per-draw 设 uniform）
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "fx_ribbon"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR),
                    instance -> {
                        com.plumejade.lensouls.client.fx.WorldFx.shader = instance;
                        LenSouls.LOGGER.info("[WorldFx] fx_ribbon 着色器已加载");
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[WorldFx] fx_ribbon 着色器加载失败", e);
        }

        // 屏幕后处理（时空回溯拉伸 / 夺魂索命绿雾 / 破防白闪共用一张）
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "screen_fx"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION),
                    instance -> {
                        com.plumejade.lensouls.client.fx.ScreenFxManager.shader = instance;
                        LenSouls.LOGGER.info("[ScreenFx] 屏幕特效着色器已加载");
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[ScreenFx] 屏幕特效着色器加载失败", e);
        }

        // 能力取景框色晕（椭圆羽化蒙版；画在 GuiGraphics.flush() 之后 ⇒ 盖在 Exposure 取景框之上）
        com.plumejade.lensouls.client.hud.EntityHudShaders.register(event);
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ability_viewfinder"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION),
                    instance -> {
                        com.plumejade.lensouls.client.fx.AbilityViewfinderFx.shader = instance;
                        LenSouls.LOGGER.info("[AbilityFx] 取景框色晕着色器已加载");
                    }
            );
        } catch (java.io.IOException e) {
            LenSouls.LOGGER.error("[AbilityFx] 取景框色晕着色器加载失败", e);
        }

    }

    /** 注册粒子提供器 */
    private static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.FLYING_SPARK.get(),
                com.plumejade.lensouls.client.particle.FlyingSparkParticle.Provider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.HIT_SPARK.get(),
                com.plumejade.lensouls.client.particle.FlyingSparkParticle.GreenProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.HIT_SPARK_ORANGE.get(),
                com.plumejade.lensouls.client.particle.FlyingSparkParticle.Provider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.HIT_SPARK_PURPLE.get(),
                com.plumejade.lensouls.client.particle.FlyingSparkParticle.PurpleProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.GRASS_BLADE.get(),
                com.plumejade.lensouls.client.particle.GrassBladeParticle.Provider::new);

        // 夺魂索命：绿色魂火（成功）/ 紫色魂火（失败）
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.SOUL_WISP.get(),
                com.plumejade.lensouls.client.particle.SoulWispParticle.Provider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.SOUL_WISP_FAIL.get(),
                com.plumejade.lensouls.client.particle.SoulWispParticle.FailProvider::new);
        // N公司2级员工拍照：银白魂尘
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.SOUL_WISP_WHITE.get(),
                com.plumejade.lensouls.client.particle.SoulWispParticle.WhiteProvider::new);
        // 要害打击：红色魂尘
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.SOUL_WISP_RED.get(),
                com.plumejade.lensouls.client.particle.SoulWispParticle.RedProvider::new);
        // 时间定格拒绝：蓝色魂火（仿夺魂索命失败版）
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.SOUL_WISP_BLUE.get(),
                com.plumejade.lensouls.client.particle.SoulWispParticle.BlueProvider::new);

        // 韧性粒子
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.TOUGHNESS_HIT.get(),
                com.plumejade.lensouls.client.particle.ToughnessHitParticle.Provider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.TOUGHNESS_BREAK.get(),
                com.plumejade.lensouls.client.particle.ToughnessBreakParticle.Provider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.TOUGHNESS_SHOCKWAVE.get(),
                com.plumejade.lensouls.client.particle.ToughnessShockwaveParticle.Provider::new);

        // 时间定格拒绝粒子（天青色）
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.FREEZE_REJECT.get(),
                com.plumejade.lensouls.client.particle.FreezeRejectParticle.Provider::new);

        // 元素灌注环境粒子
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_PARTICLE_FIRE.get(),
                com.plumejade.lensouls.client.particle.ElementParticle.FireProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_PARTICLE_WATER.get(),
                com.plumejade.lensouls.client.particle.ElementParticle.WaterProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_PARTICLE_EARTH.get(),
                com.plumejade.lensouls.client.particle.ElementParticle.EarthProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_PARTICLE_ENDER.get(),
                com.plumejade.lensouls.client.particle.ElementParticle.EnderProvider::new);

        // 元素弱点螺旋粒子
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_SPIRAL_FIRE.get(),
                com.plumejade.lensouls.client.particle.SpiralParticle.FireProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_SPIRAL_WATER.get(),
                com.plumejade.lensouls.client.particle.SpiralParticle.WaterProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_SPIRAL_EARTH.get(),
                com.plumejade.lensouls.client.particle.SpiralParticle.EarthProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_SPIRAL_ENDER.get(),
                com.plumejade.lensouls.client.particle.SpiralParticle.EnderProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_SPIRAL_PROJECTILE.get(),
                com.plumejade.lensouls.client.particle.SpiralParticle.ProjectileProvider::new);
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ELEMENT_SPIRAL_WEAKNESS.get(),
                com.plumejade.lensouls.client.particle.SpiralParticle.WeaknessLensProvider::new);

        // 滤镜效果隐藏粒子：客户端不生成任何粒子（provider 返回 null），既满足「非 null 可被编码」又实现隐藏
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.FILTER_HIDDEN.get(),
                (net.minecraft.client.particle.SpriteSet sprites) ->
                        (type, level, x, y, z, vx, vy, vz) -> null);

        // 折翼沉渊·祸之可能性召唤粒子（精灵）
        event.registerSpriteSet(com.plumejade.lensouls.particle.ModParticleTypes.ABYSS_SUMMON.get(),
                com.plumejade.lensouls.client.particle.SummonSpiritParticle.Provider::new);
    }

    /** 登录进世界后，主动向服务端拉取一次数据包解析结果全量包（弱点/活性/套装兜底同步）。 */
    private static void onClientLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                com.plumejade.lensouls.network.DatapackSyncRequestPacket.instance());
        // 强化界面客户端偏好（收藏/开关/上次搜索）按存档或服务器重新加载
        com.plumejade.lensouls.reinforce.ReinforceClientPrefs.loadForCurrentWorld();
        com.plumejade.lensouls.reinforce.ReinforceClientData.clear();
    }

    private static void onGatherEffectTooltips(GatherEffectScreenTooltipsEvent event) {
        MobEffectInstance inst = event.getEffectInstance();
        MobEffect effect = inst.getEffect().value();
        if (!(effect instanceof ElementInfusionEffect) && !(effect instanceof FilterEffect)) return;
        Component desc = Component.translatable(inst.getDescriptionId() + ".description");
        String raw = desc.getString();
        if (raw.isEmpty() || raw.equals(inst.getDescriptionId() + ".description")) return;
        String[] lines = raw.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            event.getTooltip().add(1 + i, Component.literal(lines[i]));
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void tryRegisterStylishEffectsListener() {
        try {
            Class<?> eventClass = Class.forName(
                    "fuzs.stylisheffects.neoforge.api.v1.client.NeoForgeMobEffectWidgetEvent$EffectTooltip");
            java.lang.reflect.Method addListenerMethod =
                    IEventBus.class.getMethod("addListener", Class.class, Consumer.class);
            java.lang.reflect.Method getContext = eventClass.getMethod("getContext");
            Class<?> contextClass = getContext.getReturnType();
            java.lang.reflect.Method getEffectInstance = contextClass.getMethod("getEffectInstance");
            Class<?> effectInstClass = getEffectInstance.getReturnType();
            java.lang.reflect.Method getEffect = effectInstClass.getMethod("getEffect");
            Class<?> holderClass = getEffect.getReturnType();
            java.lang.reflect.Method holderValue = holderClass.getMethod("value");
            java.lang.reflect.Method getTooltipLines = eventClass.getMethod("getTooltipLines");
            java.lang.reflect.Method getDescriptionId = effectInstClass.getMethod("getDescriptionId");
            Consumer handler = event -> {
                try {
                    Object mobEffectInst = getEffectInstance.invoke(getContext.invoke(event));
                    Object effect = holderValue.invoke(getEffect.invoke(mobEffectInst));
                    if (!(effect instanceof ElementInfusionEffect) && !(effect instanceof FilterEffect)) return;
                    List<Component> tooltip = (List<Component>) getTooltipLines.invoke(event);
                    String descKey = (String) getDescriptionId.invoke(mobEffectInst);
                    Component desc = Component.translatable(descKey + ".description");
                    String raw = desc.getString();
                    if (raw.isEmpty() || raw.equals(descKey + ".description")) return;
                    String[] lines = raw.split("\n", -1);
                    for (int i = 0; i < lines.length; i++) {
                        tooltip.add(1 + i, Component.literal(lines[i]));
                    }
                } catch (Exception ignored) {
                }
            };
            addListenerMethod.invoke(NeoForge.EVENT_BUS, eventClass, handler);
        } catch (Exception ignored) {
        }
    }
}

