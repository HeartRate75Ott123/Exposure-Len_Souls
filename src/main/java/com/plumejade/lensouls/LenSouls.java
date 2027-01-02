package com.plumejade.lensouls;

import com.plumejade.lensouls.ability.AbilityManager;
import com.plumejade.lensouls.ability.gui.AbilityGuiHolder;
import com.plumejade.lensouls.ability.handler.PhotoInjectionHandler;
import com.plumejade.lensouls.ability.handler.SpatialWarpHandler;
import com.plumejade.lensouls.ability.handler.TemporalRecallHandler;
import com.plumejade.lensouls.ability.handler.FreezeCleanupHandler;
import com.plumejade.lensouls.ability.util.TimeFreezeManager;
import com.plumejade.lensouls.config.DataPackLoader;
import com.plumejade.lensouls.component.ModDataComponents;
import com.plumejade.lensouls.damage.ArmorPenHandler;
import com.plumejade.lensouls.damage.DamageHandler;
import com.plumejade.lensouls.damage.PhotoDamageHandler;
import com.plumejade.lensouls.effect.ModEffects;
import com.plumejade.lensouls.enchantment.ModEnchantments;
import com.plumejade.lensouls.entity.BossPhantomManager;
import com.plumejade.lensouls.entity.ModEntities;
import com.plumejade.lensouls.event.EnchantmentRemovalListener;
import com.plumejade.lensouls.event.GunKillHandler;
import com.plumejade.lensouls.event.VillagerTradeHandler;
import com.plumejade.lensouls.gui.ModMenus;
import com.plumejade.lensouls.item.ModCreativeTabs;
import com.plumejade.lensouls.item.ModItems;
import com.plumejade.lensouls.network.PacketHandler;
import com.plumejade.lensouls.timer.TimerService;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(LenSouls.MODID)
public class LenSouls {
    public static final String MODID = "lensouls";
    public static final Logger LOGGER = LogUtils.getLogger();

    public LenSouls(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::commonSetup);

        ModEffects.register(modEventBus);
        com.plumejade.lensouls.attribute.ModAttributes.register(modEventBus);
        ModItems.register(modEventBus);
        ModMenus.register(modEventBus);
        ModEnchantments.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModDataComponents.register(modEventBus);
        com.plumejade.lensouls.flow.PhotoCaptureTrigger.register(modEventBus);
        com.plumejade.lensouls.boss.ModAttachments.register(modEventBus);
        // 羽毛槽（5 槽 + 永久锁定标记，玩家附件，copyOnDeath）
        com.plumejade.lensouls.feather.FeatherAttachments.register(modEventBus);
        // 照片图鉴（解锁表 / 收藏 / 点击规则，玩家附件，copyOnDeath）
        com.plumejade.lensouls.photogallery.PhotoGalleryAttachments.register(modEventBus);
        // 一切唯心玩家附件（默认休眠，关闭时不主动写入存档）
        com.plumejade.lensouls.mindworld.MindWorldAttachments.register(modEventBus);
        // 轻出身与教学维度进度附件
        com.plumejade.lensouls.combat.origin.OriginAttachments.register(modEventBus);
        com.plumejade.lensouls.training.TrainingAttachments.register(modEventBus);
        // 补给测绘（抽卡）保底进度附件
        com.plumejade.lensouls.gacha.GachaPityAttachments.register(modEventBus);
        ModEntities.register(modEventBus);
        // ---- 季沧癸·海洋族冒险家·扭曲：实体、音效与终焉五指悬庭结构 ----
        com.plumejade.lensouls.jicanggui.registry.JicangguiEntities.register(modEventBus);
        com.plumejade.lensouls.jicanggui.registry.JicangguiSounds.register(modEventBus);
        com.plumejade.lensouls.jicanggui.arena.FiveFingerArenaStructures.register(modEventBus);
        // ---- 文镜·机誓·秘法·a面的残响：实体与音效 ----
        com.plumejade.lensouls.wenjing.registry.WenJingEntities.register(modEventBus);
        com.plumejade.lensouls.wenjing.registry.WenJingSounds.register(modEventBus);
        com.plumejade.lensouls.wenjing.mirage.Mirage.register(modEventBus);
        // ---- N公司2级员工：「镜像迷宫」维度与引导体 ----
        com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.register(modEventBus);
        // ---- 底片先生：负能量个人货币与实体骨架（Batch 0）----
        com.plumejade.lensouls.negative.economy.NegativeEnergyAttachments.register(modEventBus);
        com.plumejade.lensouls.negative.registry.NegativeEntities.register(modEventBus);
        com.plumejade.lensouls.recipe.DimensionalGunRecipes.register(modEventBus);
        com.plumejade.lensouls.recipe.CopySoulRecipes.register(modEventBus);
        com.plumejade.lensouls.recipe.PotionGlassPaneRecipes.register(modEventBus);
        com.plumejade.lensouls.recipe.ReinforceRecipes.register(modEventBus);
        com.plumejade.lensouls.particle.ModParticleTypes.register(modEventBus);
        com.plumejade.lensouls.sound.ModSounds.register(modEventBus);
        PacketHandler.register(modEventBus);
        // 其它模组物品的最大堆叠上限 → 64（声明式改默认组件 + mixin 兜可损坏物品，见 handler 注释）
        modEventBus.addListener(com.plumejade.lensouls.handler.ItemStackSizeHandler::onModifyDefaultComponents);

        // 能力选择 GUI（LDLib2 服务端菜单，客户端与服务端共同构建 UI 树）
        AbilityGuiHolder.register();

        modEventBus.addListener(this::registerConditions);

        NeoForge.EVENT_BUS.register(this);
        // 武器跨阶段/跨流派收敛必须先于 DualDefenseHandler（同为 HIGHEST），确保缩放作用于护甲前伤害
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.damage.WeaponBalanceHandler.class);
        // 双抗公式必须先于 DamageHandler 注册（同为 HIGHEST）：先撤销原版护甲，再套用双向双曲双抗
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.damage.DualDefenseHandler.class);
        NeoForge.EVENT_BUS.register(DamageHandler.class);
        NeoForge.EVENT_BUS.register(PhotoDamageHandler.class);
        NeoForge.EVENT_BUS.register(ArmorPenHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.combat.EntityStatScaler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.combat.TierSuppressionHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.combat.origin.OriginAttachments.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.combat.origin.OriginCommands.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.combat.ronin.RoninSwordArtsHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.combat.xuyushi.XuYuShiHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.combat.xuyushi.XuYuShiTooltipHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.training.TrainingManager.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.training.TrainingCommands.class);
        com.plumejade.lensouls.training.TrainingManager.initHooks();
        com.plumejade.lensouls.negative.economy.NegativeEnergyAttachments.registerEvents();
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.boss.MistHealSoftCapHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.barrage.BarrageArchetypeExecutor.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.damage.HitChanceHandler.class);
        NeoForge.EVENT_BUS.register(EnchantmentRemovalListener.class);
        NeoForge.EVENT_BUS.register(VillagerTradeHandler.class);
        NeoForge.EVENT_BUS.register(GunKillHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.GravityTetherManager.class);
        NeoForge.EVENT_BUS.register(BossPhantomManager.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.entity.PhantomDamageHandler.class);
        // 幻灵不破坏方块（EntityMobGriefingEvent / ExplosionEvent.Detonate）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.PhantomGriefHandler.class);

        // ---- 能力系统 ----
        NeoForge.EVENT_BUS.register(AbilityManager.class);
        NeoForge.EVENT_BUS.register(PhotoInjectionHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.flow.KingCommission.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.flow.VillageMapService.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.flow.FlowWorldData.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.flow.FlowCommands.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.flow.MainlineProgressionHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.flow.ProgressionGateHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.mindworld.MindWorldRuntime.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.FilterPhotoHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.damage.FilterDamageHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.FilterTickHandler.class);
        NeoForge.EVENT_BUS.register(SpatialWarpHandler.class);
        NeoForge.EVENT_BUS.register(TemporalRecallHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.fx.FxScheduler.class);
        NeoForge.EVENT_BUS.register(FreezeCleanupHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.ability.command.LensoulsCommand.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.jicanggui.arena.ArenaAnchorTracker.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.jicanggui.arena.ArenaEncounterManager.class);
        com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity.serverInteractHandler =
                com.plumejade.lensouls.jicanggui.arena.ArenaEncounterManager::onDawnCoreInteract;
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.ability.handler.VitalStrikeHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.ability.handler.SoulSeverHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.ability.handler.CameraLoginHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.integration.PhotographEffectRegistry.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.integration.BossPhotoProjHelper.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.integration.PhotoSpecialEffects.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.integration.PhotoSetEffects.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.integration.GytrinketPhotoHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.integration.ReflectiveShieldCompat.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.SuppressHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.IgnisBrandHandler.class);
        // ---- 石之心（单次受伤上限 25% 最大生命，受到伤害 +17%） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.HeartOfStoneHandler.class);
        // ---- 虚影核心 / 虚影残像（死亡掉落托管容器） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.PhantomRemnantHandler.class);

        // Curios 照片饰品槽（运行时检测）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.integration.CuriosIntegration.class);
        com.plumejade.lensouls.integration.CuriosIntegration.registerPhotoCurioPredicate();

        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.ability.handler.TimeFreezeHandler.class);

        // BOSS 韧性系统（注册实例，所有 @SubscribeEvent 用非静态方法）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.boss.ToughnessPhotoHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.boss.BossToughnessManager.getInstance());
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.boss.BossCounterWindowDetector.class);

        // ---- 元素系统 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.AnvilUpgradeHandler.class);

        // ---- 物品获取方式（掉落+配方监听） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.AcquisitionHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.CopySoulDropHandler.class);

        // ---- 羽·元素觉醒者效果 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.FeatherElementRiseHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.FeatherTwitcherHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.FeatherHardmanHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.FeatherAbyssHandler.class);
        // ---- 元素活性唯一结算点：每 tick 对齐「来源 + boost − penalty」 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.ElementActivityTicker.class);
        // ---- 诅咒状态（反转掩码 / 逐条进度）：登录时同步给客户端 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.feather.CurseManager.class);
        // ---- 脱离 Curios：登录时把旧存档戴在饰品栏上的诅咒迁回背包 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.CurseMigrationHandler.class);
        // ---- ⑤ 羽·断时炉心（铁序 · 归一之律 23 条枷锁） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.curse.TimecoreCurse.class);
        // ---- 受伤侧统一易伤乘区：d × (1 + Σ 易伤) × Π 减伤，全诅咒只乘一次 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.curse.CurseTakenDamage.class);
        // ---- 「累计受伤」统一口径：LivingDamageEvent.Post 的真实扣血（打前血量在 Incoming 快照） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.curse.DamageIntake.class);
        // ---- ⑥ 羽·终焉秘仪（秘仪 · 代价之律 7 条） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.curse.FinalriteCurse.class);
        // ---- ⑦ 羽·零号誓炉（机誓 · 失控之律 7 诅咒 + 7 祝福） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.curse.ZeroforgeCurse.class);
        // ---- 元素活性 tooltip（客户端物品 hover 提示） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.ElementActivityTooltipHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.StaffItemTooltipHandler.class);
        // ---- 强化材料 tooltip（数据包驱动，多人同步） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.reinforce.ReinforceTooltipHandler.class);
        // ---- 法师胸针 / 灵魂口哨效果 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.BroochEffectHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.WhistlePhantomHandler.class);
        // ---- 镜魂 DoT 增益（右键激活后攻击附加持续伤害） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.SoulDotHandler.class);
        // ---- 照片弹幕 maxHP% 伤害 10tick 内置间隔 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.PhotoPercentDamageThrottleHandler.class);
        // ---- 照片弹幕自伤/误伤保护（反弹打回玩家自身） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.PhotoProjSafetyHandler.class);
        // ---- 减速铁板（物品栏每块 -10% 移速，每 10tick 扫一次） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.SlowIronPlateHandler.class);
        // ---- 复制之魂封印的全容器扫描（精妙背包内容物 + 超越维度终端） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.CopySoulSealHandler.class);
        // ---- 假死兜底：0 血未死（死亡被取消却没回血 / 直接 setHealth(0)）的当刻止损与周期修复 ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.FalseDeathGuard.class);
        // 坐标 NaN：根因修在源头（暮色幻影骑士 knockback 的 0/0，见 TFKnightKnockbackNaNGuardMixin），
        // 这里不再挂任何每 tick 扫实体的保险。
        // 攻击链路诊断（/lensouls curse debug true）的观测器
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.curse.AttackDiag.class);
        // ---- 弱点透镜照片：双持右键装机 / 耐久 100 / tooltip ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.WeaknessLensHandler.class);
        // ---- 照片图鉴：登录迁移 + 登录同步（解锁记录的写入点见 PhotoInjector 回调） ----
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.photogallery.PhotoGalleryRecorder.class);

        // BOSS 韧性 — 伤害减免 + 自动注册事件处理器
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.boss.ToughnessDamageHandler.class);
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.boss.StunResistanceCleanupHandler.class);
        // 文镜转阶段锁血溢出截断
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.wenjing.entity.WenJingEntity.class);
        // 特化实体信息 HUD：服务端按需目标同步
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.handler.TargetHudServerTracker.class);
        // 汇流来世（Confluence）可选精简兼容层：仅在检测到 confluence 时注册，无编译期依赖
        if (net.neoforged.fml.ModList.get().isLoaded("confluence")) {
            NeoForge.EVENT_BUS.register(com.plumejade.lensouls.compat.confluence.ConfluenceServerCompat.class);
        }
        // 装备套装原生空模块（S1-S3，正式规则为空，零副作用）
        NeoForge.EVENT_BUS.register(com.plumejade.lensouls.equipset.EquipmentSetManager.class);

        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
    }

    private void registerConditions(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.CONDITION_CODECS,
                com.plumejade.lensouls.config.ConfigRecipeCondition.ID,
                () -> com.plumejade.lensouls.config.ConfigRecipeCondition.CODEC);
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
    }

    @SubscribeEvent
    public void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        TimeFreezeManager.getInstance().resetOnServerStopped();
        TimerService.getInstance().clear();
        com.plumejade.lensouls.integration.PhotoSetEffects.clearAll();
        com.plumejade.lensouls.integration.PhotoSpecialEffects.clearAll();
        com.plumejade.lensouls.ability.CameraEquipHandler.clearAll();
        com.plumejade.lensouls.handler.ElementActivityMath.clearAll();
        com.plumejade.lensouls.damage.HitChanceHandler.clearAll();
        com.plumejade.lensouls.handler.FeatherElementRiseHandler.clearAll();
        com.plumejade.lensouls.handler.FalseDeathGuard.clearAll();
        com.plumejade.lensouls.handler.curse.DamageIntake.clearAll();
        com.plumejade.lensouls.handler.curse.FinalriteCurse.clearAll();
        com.plumejade.lensouls.feather.CurseManager.clearAll();
        com.plumejade.lensouls.handler.curse.ZeroforgeCurse.clearAll();
        // ElementActivityAdjustMixin 的节流日志缓存已随 ElementActivityMath.clearAll() 一并清空
        com.plumejade.lensouls.effect.SoulDotEffect.clearAll();
        com.plumejade.lensouls.handler.TargetHudServerTracker.clearAll();
        com.plumejade.lensouls.ncorp.combat.NCorpPinningNailState.clearAll();
        com.plumejade.lensouls.equipset.EquipmentSetManager.clearAll();
        com.plumejade.lensouls.mindworld.MindWorldManager.clearAll();
        com.plumejade.lensouls.handler.CopySoulSealHandler.clearAll();
        com.plumejade.lensouls.reinforce.BeyondDimensionsCompat.clearReentryGuards();
        com.plumejade.lensouls.combat.TierSuppressionHandler.clearAll();
        com.plumejade.lensouls.combat.CounterRiposteTracker.clearAll();
        com.plumejade.lensouls.combat.ProcCoefficientHelper.clearAll();
        com.plumejade.lensouls.combat.ronin.RoninSwordArtsHandler.clearAll();
        com.plumejade.lensouls.combat.xuyushi.XuYuShiHandler.clearAll();
        com.plumejade.lensouls.training.TrainingManager.clearAll();
        com.plumejade.lensouls.boss.MistHealSoftCapHandler.clearAll();
        com.plumejade.lensouls.barrage.BarrageArchetypeExecutor.clearAll();
        com.plumejade.lensouls.gacha.GachaPoolLoader.clearAll();
    }

    /**
     * 注册数据包重载监听器，支持 {@code /reload} 热加载实体弱点配置。
     */
    @SubscribeEvent
    public void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new DataPackLoader());
        event.addListener(new com.plumejade.lensouls.config.ItemElementActivityLoader());
        event.addListener(new com.plumejade.lensouls.config.ArmorElementDefenseLoader());
        event.addListener(new com.plumejade.lensouls.config.DamageTypeElementLoader());
        event.addListener(new com.plumejade.lensouls.config.AttackerElementLoader());
        event.addListener(new com.plumejade.lensouls.config.BossEntityLoader());
        event.addListener(com.plumejade.lensouls.config.CopySoulFilter.instance());
        event.addListener(new com.plumejade.lensouls.config.PhotoSetLoader());
        event.addListener(new com.plumejade.lensouls.config.PhotoSetDefs());
        event.addListener(new com.plumejade.lensouls.config.StaffItemLoader());
        event.addListener(new com.plumejade.lensouls.reinforce.ReinforceDataLoader());
        // 羽毛槽「可放入物品」列表（数据驱动，方便后续追加羽毛）
        event.addListener(new com.plumejade.lensouls.feather.FeatherSlotLoader());
        // 装备套装规则加载器（正式规则目录为空，空表零开销）
        event.addListener(new com.plumejade.lensouls.equipset.EquipmentSetLoader());
        // 一切唯心结构分类加载器（默认关闭，正式规则目录为空）
        event.addListener(new com.plumejade.lensouls.mindworld.MindWorldStructureLoader());
        event.addListener(new com.plumejade.lensouls.combat.CombatFormulasLoader());
        event.addListener(new com.plumejade.lensouls.combat.CombatTierLoader());
        event.addListener(new com.plumejade.lensouls.boss.BossToughnessLoader());
        event.addListener(new com.plumejade.lensouls.config.PhotoDefLoader());
        event.addListener(new com.plumejade.lensouls.gacha.GachaPoolLoader());
    }

    /**
     * 玩家加入 / /reload 时，把服务端解析的数据包结果同步到客户端。
     * <p>
     * 这些 {@code SimpleJsonResourceReloadListener} 只在服务端触发 {@link AddReloadListenerEvent}，
     * 多人客机进程从不执行，需经 S2C 包填充客户端静态缓存，
     * 否则 Jade 面板弱点/活性/韧性与照片套装 Shift tooltip 在客机为空。
     * <p>
     * 该事件在登录时序下存在局域网投递不可靠的情况，因此另加
     * {@link #onPlayerLoggedIn}（登录显式推送）与客户端 C2S 拉取（{@code DatapackSyncRequestPacket}）双保险。
     */
    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        com.plumejade.lensouls.network.DatapackSyncPacket packet =
                com.plumejade.lensouls.network.DatapackSyncPacket.build();
        event.getRelevantPlayers().forEach(player ->
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, packet));
    }

    /**
     * 玩家登录完成（play 阶段）显式推送全量数据包结果，规避 OnDatapackSyncEvent 登录时序不可靠。
     */
    @SubscribeEvent
    public void onPlayerLoggedIn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
                    player, com.plumejade.lensouls.network.DatapackSyncPacket.build());
        }
    }

    /**
     * 服务端每 tick 驱动计时器过期清理和虚影幻灵序列。
     */
    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        TimerService.getInstance().tick();
        BossPhantomManager.getInstance().tick();
        TimeFreezeManager.getInstance().tick();
        com.plumejade.lensouls.boss.BossToughnessManager.getInstance().tick();
    }
}

