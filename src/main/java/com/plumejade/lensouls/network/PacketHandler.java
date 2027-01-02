package com.plumejade.lensouls.network;

import com.plumejade.lensouls.ability.network.AbilityOpenGuiPacket;
import com.plumejade.lensouls.ability.network.AbilityOrderSetPacket;
import com.plumejade.lensouls.ability.network.AbilitySelectPacket;
import com.plumejade.lensouls.ability.network.AbilitySyncPacket;
import com.plumejade.lensouls.ability.network.CameraAbilitySyncPacket;
import com.plumejade.lensouls.ability.network.FreezeSyncPacket;
import com.plumejade.lensouls.ability.network.SpatialWarpActivatePacket;
import com.plumejade.lensouls.ability.network.TemporalRecallTriggerPacket;
import com.plumejade.lensouls.boss.FreezeRejectParticlePacket;
import com.plumejade.lensouls.boss.ToughnessFeedbackPacket;
import com.plumejade.lensouls.boss.ToughnessHitSoundPacket;
import com.plumejade.lensouls.boss.ToughnessParticlePacket;
import com.plumejade.lensouls.boss.ToughnessSyncPacket;
import com.plumejade.lensouls.client.phantom.ClientPhantomHandler;
import com.plumejade.lensouls.entity.BossPhantomType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 网络包注册中心。
 * <p>
 * 通过 {@link #register(IEventBus)} 绑定到 Mod 事件总线，
 * 避免使用已弃用的 {@code @EventBusSubscriber(bus = Bus.MOD)}。
 * <p>
 * 所有 payload 通道（含 S2C 的 {@code playToClient}）必须在此双端注册，
 * 否则专用服务器协议中缺失通道，客户端连接时协商失败。
 * S2C 的 handler 仅在客户端被调用，服务端注册只是声明通道。
 */
public class PacketHandler {

    private static final String PROTOCOL_VERSION = "2";

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(PacketHandler::onRegisterPayloadHandlers);
    }

    private static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        com.plumejade.lensouls.finale.FinaleScene.register(registrar);
        // ---- 季沧癸·海洋族冒险家·扭曲（特效 / 地面预警阵 / 投技同步 / 挣扎 QTE）----
        com.plumejade.lensouls.jicanggui.registry.JicangguiPackets.register(registrar);
        // ---- 文镜·机誓·秘法·a面的残响（体素特效 / 骨骼残影 / 客户端音效）----
        com.plumejade.lensouls.wenjing.registry.WenJingPackets.register(registrar);
        // ---- N公司2级员工重制：镜像迷宫协议 + 战斗视听同步包 ----
        com.plumejade.lensouls.ncorp.labyrinth.LabyrinthWire.register(registrar);
        com.plumejade.lensouls.flow.SideWire.register(registrar);
        registrar.playToClient(
                com.plumejade.lensouls.ncorp.network.NCorpVfxPacket.TYPE,
                com.plumejade.lensouls.ncorp.network.NCorpVfxPacket.STREAM_CODEC,
                com.plumejade.lensouls.ncorp.network.NCorpVfxPacket::handle);

        registrar.playToClient(
                com.plumejade.lensouls.ability.network.GravityTetherSyncPacket.TYPE,
                com.plumejade.lensouls.ability.network.GravityTetherSyncPacket.STREAM_CODEC,
                com.plumejade.lensouls.ability.network.GravityTetherSyncPacket::handle);
        registrar.playToServer(
                ConverterTriggerPacket.TYPE,
                ConverterTriggerPacket.STREAM_CODEC,
                ConverterTriggerPacket::handle
        );

        registrar.playToServer(
                PhotoOpenPacket.TYPE,
                PhotoOpenPacket.STREAM_CODEC,
                PhotoOpenPacket::handle
        );

        registrar.playToServer(
                DimensionalGunCyclePacket.TYPE,
                DimensionalGunCyclePacket.STREAM_CODEC,
                DimensionalGunCyclePacket::handle
        );

        registrar.playToServer(
                DimensionalGunTogglePacket.TYPE,
                DimensionalGunTogglePacket.STREAM_CODEC,
                DimensionalGunTogglePacket::handle
        );

        // ---- 饰品栏相机：活跃相机指向饰品槽（凭空开取景框） ----
        registrar.playToClient(
                com.plumejade.lensouls.ability.camera.CameraCurioSyncPacket.TYPE,
                com.plumejade.lensouls.ability.camera.CameraCurioSyncPacket.STREAM_CODEC,
                (packet, ctx) -> ctx.enqueueWork(() -> packet.handle(
                        net.minecraft.network.protocol.PacketFlow.CLIENTBOUND, ctx.player()))
        );

        // ---- 饰品栏相机：取出（Z 键 / 相机轮盘） ----
        registrar.playToServer(
                com.plumejade.lensouls.ability.network.CameraDrawPacket.TYPE,
                com.plumejade.lensouls.ability.network.CameraDrawPacket.STREAM_CODEC,
                com.plumejade.lensouls.ability.network.CameraDrawPacket::handle
        );

        // ---- 虚拟手持（显示态，S2C） ----
        registrar.playToClient(
                com.plumejade.lensouls.ability.network.VirtualHandPacket.TYPE,
                com.plumejade.lensouls.ability.network.VirtualHandPacket.STREAM_CODEC,
                com.plumejade.lensouls.ability.network.VirtualHandPacket::handle
        );

        // ---- 饰品栏相机：按下快门 ----
        registrar.playToServer(
                com.plumejade.lensouls.ability.network.CameraShootPacket.TYPE,
                com.plumejade.lensouls.ability.network.CameraShootPacket.STREAM_CODEC,
                com.plumejade.lensouls.ability.network.CameraShootPacket::handle
        );

        // ---- 照片挥击信号 C2S（空手/空挥触发 Boss 弹幕） ----
        registrar.playToServer(
                PhotoSwingPacket.TYPE,
                PhotoSwingPacket.STREAM_CODEC,
                PhotoSwingPacket::handle
        );

        // ---- 转换器触发模式切换 C2S（模式写在转换器物品组件上，服务端权威写入） ----
        registrar.playToServer(
                ConverterModeSwitchPacket.TYPE,
                ConverterModeSwitchPacket.STREAM_CODEC,
                ConverterModeSwitchPacket::handle
        );

        // ---- 转换器镜魂选择菜单 C2S ----
        registrar.playToServer(
                ConverterMenuRequestPacket.TYPE,
                ConverterMenuRequestPacket.STREAM_CODEC,
                ConverterMenuRequestPacket::handle
        );
        registrar.playToServer(
                ConverterMenuActivatePacket.TYPE,
                ConverterMenuActivatePacket.STREAM_CODEC,
                ConverterMenuActivatePacket::handle
        );

        // ---- 照片弹幕开关：B 键 C2S 切换 / S2C 回发权威值 ----
        registrar.playToServer(
                BarrageTogglePacket.TYPE,
                BarrageTogglePacket.STREAM_CODEC,
                BarrageTogglePacket::handle
        );
        registrar.playToClient(
                BarrageStatePacket.TYPE,
                BarrageStatePacket.STREAM_CODEC,
                BarrageStatePacket::handle
        );

        // ---- 拍摄主体开关（驯服生物是否纳入）：[ 键 C2S 切换 / S2C 回发权威值 ----
        registrar.playToServer(
                TamedPhotoSubjectTogglePacket.TYPE,
                TamedPhotoSubjectTogglePacket.STREAM_CODEC,
                TamedPhotoSubjectTogglePacket::handle
        );
        registrar.playToClient(
                TamedPhotoSubjectStatePacket.TYPE,
                TamedPhotoSubjectStatePacket.STREAM_CODEC,
                TamedPhotoSubjectStatePacket::handle
        );

        // ---- 能力系统 C2S 包 ----
        registrar.playToServer(
                AbilityOpenGuiPacket.TYPE,
                AbilityOpenGuiPacket.STREAM_CODEC,
                AbilityOpenGuiPacket::handle
        );

        registrar.playToServer(
                AbilitySelectPacket.TYPE,
                AbilitySelectPacket.STREAM_CODEC,
                AbilitySelectPacket::handle
        );

        // ---- 能力展示顺序上报（菜单拖拽排序）C2S ----
        registrar.playToServer(
                AbilityOrderSetPacket.TYPE,
                AbilityOrderSetPacket.STREAM_CODEC,
                AbilityOrderSetPacket::handle
        );

        registrar.playToServer(
                SpatialWarpActivatePacket.TYPE,
                SpatialWarpActivatePacket.STREAM_CODEC,
                SpatialWarpActivatePacket::handle
        );

        registrar.playToServer(
                TemporalRecallTriggerPacket.TYPE,
                TemporalRecallTriggerPacket.STREAM_CODEC,
                TemporalRecallTriggerPacket::handle
        );

        // ---- S2C 包（双端注册；handler 惰性加载，仅客户端执行）----

        // 虚影降临 S2C
        registrar.playToClient(
                PhantomStartPacket.TYPE,
                PhantomStartPacket.STREAM_CODEC,
                (packet, context) -> context.enqueueWork(() -> {
                    BossPhantomType[] values = BossPhantomType.values();
                    if (packet.getBossTypeOrdinal() < 0 || packet.getBossTypeOrdinal() >= values.length) return;
                    BossPhantomType type = values[packet.getBossTypeOrdinal()];
                    ClientPhantomHandler.getInstance().startPhantom(
                            packet.getPlayerId(), type, packet.getLifetimeTicks(),
                            packet.getPhantomX(), packet.getPhantomY(), packet.getPhantomZ(),
                            packet.getPhantomYaw());
                    ClientPhantomHandler.addPhantomEntity(packet.getPhantomEntityId());
                })
        );

        // 虚影技能 S2C
        registrar.playToClient(
                PhantomSkillPacket.TYPE,
                PhantomSkillPacket.STREAM_CODEC,
                (packet, context) -> context.enqueueWork(() -> {
                    BossPhantomType[] values = BossPhantomType.values();
                    if (packet.getBossTypeOrdinal() < 0 || packet.getBossTypeOrdinal() >= values.length) return;
                    BossPhantomType type = values[packet.getBossTypeOrdinal()];
                    ClientPhantomHandler.getInstance().playSkill(type);
                })
        );

        // 虚影消失 S2C
        registrar.playToClient(
                PhantomStopPacket.TYPE,
                PhantomStopPacket.STREAM_CODEC,
                (packet, context) -> context.enqueueWork(() -> {
                    ClientPhantomHandler.getInstance().stopPhantom();
                })
        );

        // 虚影阶段切换 S2C
        registrar.playToClient(
                PhantomTickPacket.TYPE,
                PhantomTickPacket.STREAM_CODEC,
                (packet, context) -> context.enqueueWork(() -> {
                    BossPhantomType[] values = BossPhantomType.values();
                    if (packet.getBossTypeOrdinal() < 0 || packet.getBossTypeOrdinal() >= values.length) return;
                    BossPhantomType type = values[packet.getBossTypeOrdinal()];
                    ClientPhantomHandler.getInstance().playPhase(type, packet.getPhase());
                })
        );

        // ---- 能力系统 S2C ----
        registrar.playToClient(
                AbilitySyncPacket.TYPE,
                AbilitySyncPacket.STREAM_CODEC,
                AbilitySyncPacket::handle
        );

        // 手持相机选中能力变更回声（即时更新客户端镜像，避免滚动回拉）
        registrar.playToClient(
                CameraAbilitySyncPacket.TYPE,
                CameraAbilitySyncPacket.STREAM_CODEC,
                CameraAbilitySyncPacket::handle
        );

        // ---- 时空回溯视觉（前摇 / 落点）S2C ----
        registrar.playToClient(
                com.plumejade.lensouls.ability.network.TemporalRecallFxPacket.TYPE,
                com.plumejade.lensouls.ability.network.TemporalRecallFxPacket.STREAM_CODEC,
                com.plumejade.lensouls.ability.network.TemporalRecallFxPacket::handle
        );

        // ---- 夺魂索命视觉（魂飞魄散）S2C ----
        registrar.playToClient(
                com.plumejade.lensouls.ability.network.SoulSeverFxPacket.TYPE,
                com.plumejade.lensouls.ability.network.SoulSeverFxPacket.STREAM_CODEC,
                com.plumejade.lensouls.ability.network.SoulSeverFxPacket::handle
        );

        // ---- N公司2级员工：拍照闪 / 远程轨迹 S2C ----
        registrar.playToClient(
                Level2StaffCameraFxPacket.TYPE,
                Level2StaffCameraFxPacket.STREAM_CODEC,
                Level2StaffCameraFxPacket::handle
        );
        registrar.playToClient(
                Level2StaffSpikeFxPacket.TYPE,
                Level2StaffSpikeFxPacket.STREAM_CODEC,
                Level2StaffSpikeFxPacket::handle
        );

        // ---- 要害打击命中：受击者身上「血线贯穿」S2C ----
        registrar.playToClient(
                VitalStrikeFxPacket.TYPE,
                VitalStrikeFxPacket.STREAM_CODEC,
                VitalStrikeFxPacket::handle
        );
        // ---- 要害打击没削到韧性：miss 粒子 + 原因 S2C ----
        registrar.playToClient(
                VitalStrikeRejectPacket.TYPE,
                VitalStrikeRejectPacket.STREAM_CODEC,
                VitalStrikeRejectPacket::handle
        );

        // ---- 最上层 HUD 提示弹窗 S2C ----
        registrar.playToClient(
                HudHintPacket.TYPE,
                HudHintPacket.STREAM_CODEC,
                HudHintPacket::handle
        );

        // ---- 滤镜施加成功的世界特效（对焦收束，药水玻璃板用）S2C ----
        registrar.playToClient(
                FilterAppliedFxPacket.TYPE,
                FilterAppliedFxPacket.STREAM_CODEC,
                FilterAppliedFxPacket::handle
        );

        // ---- 特殊滤镜施加成功：屏幕中央弹出该滤镜物品图标（图腾式）S2C ----
        registrar.playToClient(
                FilterItemPopupPacket.TYPE,
                FilterItemPopupPacket.STREAM_CODEC,
                FilterItemPopupPacket::handle
        );

        // ---- 冻结状态同步 S2C ----
        registrar.playToClient(
                FreezeSyncPacket.TYPE,
                FreezeSyncPacket.STREAM_CODEC,
                FreezeSyncPacket::handle
        );

        // ---- BOSS 韧性同步 S2C ----
        registrar.playToClient(
                ToughnessSyncPacket.TYPE,
                ToughnessSyncPacket.STREAM_CODEC,
                ToughnessSyncPacket::handle
        );

        // ---- BOSS 韧性削减音效 S2C ----
        registrar.playToClient(
                ToughnessHitSoundPacket.TYPE,
                ToughnessHitSoundPacket.STREAM_CODEC,
                ToughnessHitSoundPacket::handle
        );

        // ---- BOSS 韧性削减粒子 S2C ----
        registrar.playToClient(
                ToughnessParticlePacket.TYPE,
                ToughnessParticlePacket.STREAM_CODEC,
                ToughnessParticlePacket::handle
        );

        // ---- 削韧命中的屏幕反馈（抖动 + 镜面炸碎，只发给出手的玩家）S2C ----
        registrar.playToClient(
                ToughnessFeedbackPacket.TYPE,
                ToughnessFeedbackPacket.STREAM_CODEC,
                ToughnessFeedbackPacket::handle
        );

        // ---- 时间定格拒绝粒子 S2C ----
        registrar.playToClient(
                FreezeRejectParticlePacket.TYPE,
                FreezeRejectParticlePacket.STREAM_CODEC,
                FreezeRejectParticlePacket::handle
        );

        // ---- 元素弱点螺旋粒子 S2C ----
        registrar.playToClient(
                ElementSpiralPacket.TYPE,
                ElementSpiralPacket.STREAM_CODEC,
                ElementSpiralPacket::handle
        );
        registrar.playToClient(
                ElementStatePacket.TYPE, ElementStatePacket.CODEC, ElementStatePacket::handle);
        registrar.playToClient(
                SoulDotVisualPacket.TYPE,
                SoulDotVisualPacket.STREAM_CODEC,
                SoulDotVisualPacket::handle
        );

        // ---- 扭曲值同步 S2C（左侧 bar） ----
        registrar.playToClient(
                TwistSyncPacket.TYPE,
                TwistSyncPacket.STREAM_CODEC,
                TwistSyncPacket::handle
        );

        // ---- 诅咒状态同步 S2C（反转掩码 + 逐条进度，供物品 tooltip） ----
        registrar.playToClient(
                CurseSyncPacket.TYPE,
                CurseSyncPacket.STREAM_CODEC,
                CurseSyncPacket::handle
        );

        // ---- 诅咒列表装入 C2S（§4.1：按诅咒 id 装入；背包没有则发放） ----
        registrar.playToServer(
                CurseInstallPacket.TYPE,
                CurseInstallPacket.STREAM_CODEC,
                CurseInstallPacket::handle
        );

        // ---- 祸之可能性倒计时 S2C（物品栏上方红字） ----
        registrar.playToClient(
                AbyssCountdownPacket.TYPE,
                AbyssCountdownPacket.STREAM_CODEC,
                AbyssCountdownPacket::handle
        );

        // ---- 数据包解析结果拉取 C2S（客户端登录后主动请求，服务端应答全量包）----
        registrar.playToServer(
                DatapackSyncRequestPacket.TYPE,
                DatapackSyncRequestPacket.STREAM_CODEC,
                DatapackSyncRequestPacket::handle
        );

        // ---- 次元强化界面：选物 C2S / 强化 C2S / 材料持有量 S2C ----
        registrar.playToServer(
                ReinforceSelectPacket.TYPE,
                ReinforceSelectPacket.STREAM_CODEC,
                ReinforceSelectPacket::handle
        );
        registrar.playToServer(
                ReinforceApplyPacket.TYPE,
                ReinforceApplyPacket.STREAM_CODEC,
                ReinforceApplyPacket::handle
        );
        // ---- 羽毛装配界面：装入 / 更换 / 卸下 C2S ----
        registrar.playToServer(
                FeatherSlotPacket.TYPE,
                FeatherSlotPacket.STREAM_CODEC,
                FeatherSlotPacket::handle
        );
        // ---- 羽毛装配界面：请求开屏 C2S（l2tabs 分页点击是纯客户端事件）----
        registrar.playToServer(
                FeatherOpenPacket.TYPE,
                FeatherOpenPacket.STREAM_CODEC,
                FeatherOpenPacket::handle
        );
        registrar.playToClient(
                ReinforceCountsPacket.TYPE,
                ReinforceCountsPacket.STREAM_CODEC,
                ReinforceCountsPacket::handle
        );
        // ---- 照片套装面板排版调试开关（S2C，仅调试指令触发） ----
        registrar.playToClient(
                PhotoSetDebugPacket.TYPE,
                PhotoSetDebugPacket.STREAM_CODEC,
                PhotoSetDebugPacket::handle
        );
        // ---- 数据包解析结果统一同步 S2C（弱点/活性/套装，玩家加入 + /reload 时） ----
        registrar.playToClient(
                DatapackSyncPacket.TYPE,
                DatapackSyncPacket.STREAM_CODEC,
                DatapackSyncPacket::handle
        );
        // ---- 自家幻翼的时效 S2C（替代「往原版 Phantom 塞同步数据槽」，见 SwarmPhantomFade） ----
        registrar.playToClient(
                SwarmPhantomPacket.TYPE,
                SwarmPhantomPacket.STREAM_CODEC,
                SwarmPhantomPacket::handle
        );

        // ---- 照片图鉴：全量同步 S2C（登录 / 每次写入 / 开屏拉取，可捎带界面提示） ----
        registrar.playToClient(
                PhotoGallerySyncPacket.TYPE,
                PhotoGallerySyncPacket.STREAM_CODEC,
                PhotoGallerySyncPacket::handle
        );
        // ---- 照片图鉴：界面操作 C2S（拉取同步 / 收藏 / 规则 / 点格子） ----
        registrar.playToServer(
                PhotoGalleryActionPacket.TYPE,
                PhotoGalleryActionPacket.STREAM_CODEC,
                PhotoGalleryActionPacket::handle
        );
        // ---- 特化实体信息 HUD：按需订阅 C2S + 单目标快照同步 S2C ----
        registrar.playToServer(
                TargetHudSubscribePacket.TYPE,
                TargetHudSubscribePacket.STREAM_CODEC,
                TargetHudSubscribePacket::handle
        );
        registrar.playToClient(
                TargetHudSyncPacket.TYPE,
                TargetHudSyncPacket.STREAM_CODEC,
                TargetHudSyncPacket::handle
        );
        // ---- 照片图鉴：快捷功能 C2S（清空装备照片 / 剔除重复） ----
        registrar.playToServer(
                PhotoGalleryShortcutPacket.TYPE,
                PhotoGalleryShortcutPacket.STREAM_CODEC,
                PhotoGalleryShortcutPacket::handle
        );

        // ---- 轻出身同步 S2C / 选择 C2S / 打开界面 S2C ----
        registrar.playToClient(
                com.plumejade.lensouls.combat.origin.OriginSyncPacket.TYPE,
                com.plumejade.lensouls.combat.origin.OriginSyncPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.origin.OriginSyncPacket::handle
        );
        registrar.playToServer(
                com.plumejade.lensouls.combat.origin.OriginSelectPacket.TYPE,
                com.plumejade.lensouls.combat.origin.OriginSelectPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.origin.OriginSelectPacket::handle
        );
        registrar.playToClient(
                com.plumejade.lensouls.combat.origin.OriginOpenScreenPacket.TYPE,
                com.plumejade.lensouls.combat.origin.OriginOpenScreenPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.origin.OriginOpenScreenPacket::handle
        );
        registrar.playToServer(
                com.plumejade.lensouls.combat.origin.OriginOpenRequestPacket.TYPE,
                com.plumejade.lensouls.combat.origin.OriginOpenRequestPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.origin.OriginOpenRequestPacket::handle
        );
        // ---- 浪人剑技 C2S / S2C ----
        registrar.playToServer(
                com.plumejade.lensouls.combat.ronin.RoninActionPacket.TYPE,
                com.plumejade.lensouls.combat.ronin.RoninActionPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.ronin.RoninActionPacket::handle
        );
        registrar.playToClient(
                com.plumejade.lensouls.combat.ronin.RoninStateSyncPacket.TYPE,
                com.plumejade.lensouls.combat.ronin.RoninStateSyncPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.ronin.RoninStateSyncPacket::handle
        );
        registrar.playToClient(
                com.plumejade.lensouls.combat.xuyushi.GuardTimerPacket.TYPE,
                com.plumejade.lensouls.combat.xuyushi.GuardTimerPacket.CODEC,
                com.plumejade.lensouls.combat.xuyushi.GuardTimerPacket::handle
        );
        // ---- 「虚与实」双武器切换 C2S ----
        registrar.playToServer(
                com.plumejade.lensouls.combat.xuyushi.XuYuShiActionPacket.TYPE,
                com.plumejade.lensouls.combat.xuyushi.XuYuShiActionPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.xuyushi.XuYuShiActionPacket::handle
        );
        // ---- 「虚与实 / 浪人剑技」统一 3D 体积特效与定制音效 S2C ----
        registrar.playToClient(
                com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket.TYPE,
                com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket.STREAM_CODEC,
                com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket::handle
        );
        // ---- 季沧癸次元锤「元素融合」 C2S ----
        registrar.playToServer(
                ElementFusionPacket.TYPE,
                ElementFusionPacket.STREAM_CODEC,
                ElementFusionPacket::handle
        );
        // ---- 独立教学维度 C2S / S2C ----
        registrar.playToServer(
                com.plumejade.lensouls.training.TrainingActionPacket.TYPE,
                com.plumejade.lensouls.training.TrainingActionPacket.STREAM_CODEC,
                com.plumejade.lensouls.training.TrainingActionPacket::handle
        );
        registrar.playToClient(
                com.plumejade.lensouls.training.TrainingStatePacket.TYPE,
                com.plumejade.lensouls.training.TrainingStatePacket.STREAM_CODEC,
                com.plumejade.lensouls.training.TrainingStatePacket::handle
        );
        registrar.playToClient(
                com.plumejade.lensouls.negative.DarkforceScene.TYPE,
                com.plumejade.lensouls.negative.DarkforceScene.CODEC,
                com.plumejade.lensouls.negative.DarkforceScene::receive);
        // ---- 底片先生：负能量个人货币同步 S2C ----
        registrar.playToClient(
                com.plumejade.lensouls.negative.economy.NegativeEnergySyncPacket.TYPE,
                com.plumejade.lensouls.negative.economy.NegativeEnergySyncPacket.STREAM_CODEC,
                com.plumejade.lensouls.negative.economy.NegativeEnergySyncPacket::handle
        );
        // ---- 补给测绘（抽卡系统）S2C / C2S ----
        registrar.playToClient(
                com.plumejade.lensouls.gacha.GachaOpenPacket.TYPE,
                com.plumejade.lensouls.gacha.GachaOpenPacket.STREAM_CODEC,
                com.plumejade.lensouls.gacha.GachaOpenPacket::handle
        );
        registrar.playToServer(
                com.plumejade.lensouls.gacha.GachaDrawRequestPacket.TYPE,
                com.plumejade.lensouls.gacha.GachaDrawRequestPacket.STREAM_CODEC,
                com.plumejade.lensouls.gacha.GachaDrawRequestPacket::handle
        );
        registrar.playToClient(
                com.plumejade.lensouls.gacha.GachaDrawResultPacket.TYPE,
                com.plumejade.lensouls.gacha.GachaDrawResultPacket.STREAM_CODEC,
                com.plumejade.lensouls.gacha.GachaDrawResultPacket::handle
        );
    }
}
