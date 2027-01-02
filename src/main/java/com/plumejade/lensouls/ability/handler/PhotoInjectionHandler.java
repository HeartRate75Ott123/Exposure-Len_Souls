package com.plumejade.lensouls.ability.handler;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ability.AbilityType;
import com.plumejade.lensouls.ability.CameraAbilityStore;
import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.BossEntityLoader;
import com.plumejade.lensouls.enchantment.ModEnchantments;
import com.plumejade.lensouls.util.PhotoLog;
import com.plumejade.lensouls.util.PhotoTargets;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.entity.PartEntity;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PhotoInjectionHandler {

    /** 帧标识符 → 拍摄时的能力（独立存储，互不覆盖） */
    private static final Map<String, AbilityType> pendingAbilities = new ConcurrentHashMap<>();
    private static final Map<String, String> stolenEntityCache = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> bossFlagCache = new ConcurrentHashMap<>();
    /**
     * 帧标识符 → 帧内带元素活性实体的**实体 id**（普通拍照也注入照片组件）。
     * <p>
     * <b>只存 id、不存等级</b>：等级的唯一真值是 {@code attacker_element} 数据包，运行时由
     * {@link AttackerElementLoader#getLevels} 按 id 推导（照片饰品那条链路
     * {@code PhotoSetEffects} / {@code PhotoSpecialEffects#getPhotoElementBonus} 就是这么算的）。
     * 早先这里还往照片上写过一份 {@code lensouls:element_levels} 的等级快照，但那个组件
     * <b>全仓库没有任何读点</b>（只有 PhotoInjector 自己 {@code contains()} 当布尔用），
     * 属第二份真值、且会与数据包热重载脱节（等级快照在 {@link net.minecraft.world.item.ItemStack}
     * 上，无法感知 {@code AttackerElementLoader} 重载）——已删除，别再往照片上写等级表。
     */
    private static final Map<String, String> elementEntityCache = new ConcurrentHashMap<>();

    /**
     * 时空回溯快照（拍摄瞬间的维度/坐标/朝向/生命/饥饿）。
     * <p>
     * 必须在这里缓存：出片可能发生在很久之后（拍立得在手上、暗房冲洗），
     * 出片那一刻的位置不是"拍照位置"。与空间扭曲用帧内坐标同源，这里额外需要
     * 生命/饥饿这些帧里没有的玩家状态，所以直接抓一份完整快照。
     */
    private static final Map<String, com.plumejade.lensouls.ability.util.TemporalSnapshot> temporalSnapshotCache =
            new ConcurrentHashMap<>();

    public static Boolean pollBoss(String exposureId) {
        return exposureId != null ? bossFlagCache.remove(exposureId) : null;
    }

    public static String pollElementEntity(String exposureId) {
        return exposureId != null ? elementEntityCache.remove(exposureId) : null;
    }

    public static void cacheStolenEntity(String exposureId, String entityId) {
        if (exposureId != null && !exposureId.isEmpty()) stolenEntityCache.put(exposureId, entityId);
    }

    public static String pollStolenEntity(String exposureId) {
        return exposureId != null ? stolenEntityCache.remove(exposureId) : null;
    }

    /** 按帧标识符取能力并删除 */
    /** 取出拍摄瞬间缓存的时空回溯快照（取走即删）。 */
    public static com.plumejade.lensouls.ability.util.TemporalSnapshot pollTemporalSnapshot(String exposureId) {
        return exposureId != null ? temporalSnapshotCache.remove(exposureId) : null;
    }

    public static AbilityType pollAbility(String exposureId) {
        return exposureId != null ? pendingAbilities.remove(exposureId) : null;
    }

    /**
     * 拍照瞬间的缓存入口。这里每一个 {@code return} 都对应一种「照片最后变成普通照片」的成因，
     * 所以失败原因一律走 {@link PhotoLog}：<b>INFO 可见 + 按原因限流</b>
     * （同一原因 60 秒一条、全场 40 条上限；藏进 debug 等于排障时没人看，无脑 INFO 又会刷屏）。
     * <p>
     * 排障口径：<b>这一端</b>只回答「拍照时缓存成功了没有」——没选中能力 / 手上没相机 / 没摄魂术 /
     * 窃取时帧内没有非玩家实体；若这里都正常而照片仍是普通照片，断点就在打印端
     * （见 {@code PhotoInjector#inject} 的日志）。「按设计如此」的分支（即时生效能力不产照片）
     * 只走 {@link PhotoLog#debug}，不占 INFO 额度。
     */
    @SubscribeEvent
    public static void onFrameAdded(FrameAddedEvent event) {
        try {
            if (!(event.getCameraHolderEntity() instanceof ServerPlayer player)) return;
            // ⑤ 铁序·封镜 的反转条件：在 Y≥200 处拍照（普通照片也算）
            // ⚠ 必须回报在下面「Y≥50 不记录能力」的早退**之前**：条件是 Y≥200，而 Y≥200 必然满足 Y≥50，
            //   放在早退之后就永远走不到（e22 进度恒为 0 ⇒ 永远无法反转）。
            if (!com.plumejade.lensouls.ability.CameraAbilityRules.isLoan(event.getCamera())) {
                com.plumejade.lensouls.handler.curse.TimecoreCurse.onPhotoTaken(player);
            }
            // ⑤ 铁序·封镜（诅咒态）：Y≥50 时**不记录能力** ⇒ 出片是普通照片（只禁能力照片，不禁拍照）
            if (com.plumejade.lensouls.feather.CurseManager.on(player,
                    com.plumejade.lensouls.feather.CurseDefs.TIMECORE, 21)
                    && player.getY() >= 50.0) {
                if (CameraAbilityStore.getSelected(event.getCamera(), player) == AbilityType.RECORD
                        || CameraAbilityStore.getSelected(event.getCamera(), player) == AbilityType.INVESTIGATE) {
                    player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.lensouls.wish1.sealed"));
                }
                return;
            }
            var frame = event.getFrame();
            if (frame == null) {
                PhotoLog.info("cache-frame-null", () -> "未缓存：事件里的 frame 为空");
                return;
            }
            String exposureId = frame.identifier() != null ? frame.identifier().toString() : null;
            if (exposureId == null || exposureId.isEmpty()) {
                PhotoLog.info("cache-no-exposure-id", () -> "未缓存：帧没有 exposureId");
                return;
            }

            // 帧内第一个带元素活性的实体 → 缓存（普通拍照也注入组件）
            boolean recording = CameraAbilityStore.getSelected(event.getCamera(), player) == AbilityType.RECORD;
            if (!recording && !com.plumejade.lensouls.ability.CameraAbilityRules.isLoan(event.getCamera())) {
                cacheFrameElements(player, exposureId, event.getEntitiesInFrame());
            }

            // ① 羽·荒厄遗咒 e2「封器」：无法发动相机能力 = 只禁能力照片，普通拍照不受影响
            if (com.plumejade.lensouls.feather.CurseManager.on(player,
                    com.plumejade.lensouls.feather.CurseDefs.HARDMAN, 1)) {
                PhotoLog.info("cache-hardman", () -> "未缓存：① e2 封器未反转（exposureId=" + exposureId + "）");
                com.plumejade.lensouls.network.HudHintPacket.send(player,
                        net.minecraft.network.chat.Component.translatable("message.lensouls.hardman.inject_fail"));
                return;
            }

            if (recording) {
                com.plumejade.lensouls.flow.RecordCapture.capture(player, event);
                return;
            }
            AbilityType ability = CameraAbilityStore.getSelected(event.getCamera(), player);
            if (ability == AbilityType.INVESTIGATE) {
                com.plumejade.lensouls.flow.InvestigateHandler.handle(player, event);
                return;
            }
            if (ability == AbilityType.RECORD || com.plumejade.lensouls.ability.CameraAbilityRules.isLoan(event.getCamera())) return;
            if (ability == null) {
                PhotoLog.info("cache-no-ability", () -> "未缓存：相机上没有选中的能力（exposureId=" + exposureId
                        + "）——这一帧出片会是普通照片");
                return;
            }
            // 即时生效类能力（时间定格/要害打击/断魂）不注入照片——行为声明见 AbilityBehavior
            // 这条是「按设计如此」，不算故障 ⇒ 只进 debug.log，不占 INFO 额度
            if (!com.plumejade.lensouls.ability.AbilityBehavior.producesAbilityPhoto(ability)) {
                PhotoLog.debug("cache-instant-ability", () -> "未缓存：能力 " + ability.getId()
                        + " 属即时生效、按设计不产能力照片（exposureId=" + exposureId + "）");
                return;
            }

            ItemStack hand = com.plumejade.lensouls.ability.CameraStacks.getWieldedCamera(player);
            if (ModEnchantments.getSoulPhotographyLevel(player.registryAccess(), hand) <= 0) {
                PhotoLog.info("cache-no-enchant", () -> "未缓存：手持相机没有摄魂术（exposureId=" + exposureId
                        + ", ability=" + ability.getId() + ", 拍摄者此刻手上"
                        + (hand.isEmpty() ? "没有" : "有其它") + "相机）——常见于拍完立刻切手/换物品/进传送门");
                return;
            }

            // 按帧 ID 存储能力，后续切换能力不影响已拍帧
            LenSouls.LOGGER.debug("[PhotoInject] onFrameAdded: exposureId={} ability={}", exposureId, ability);
            pendingAbilities.put(exposureId, ability);

            // 时空回溯：快照要记的是"按下快门那一刻"，不是出片那一刻
            if (ability == AbilityType.TEMPORAL_RECALL) {
                temporalSnapshotCache.put(exposureId,
                        com.plumejade.lensouls.ability.util.TemporalSnapshot.capture(player));
            }

            // 见微知著：把画面中的生物自动解锁进图鉴（只读生物，花草等环境豁免；零额外射线）
            if (ability == AbilityType.WILD_GLIMPSE) {
                var guide = com.plumejade.lensouls.integration.FieldGuideBridge.unlockEntities(
                        player, event.getEntitiesInFrame());
                if (guide.entries() > 0) {
                    PhotoLog.info("glimpse-unlocked",
                            () -> "见微知著解锁图鉴 " + guide.entries() + " 条（exposureId=" + exposureId + "）");
                }
                // ⑦ e10 灵通的计数与图鉴解锁**同源、同一次拍摄**：这个条件的语义是
                // 「用见微知著**解锁**了多少**种**生物图鉴」，所以只记这次真正新解锁的实体类型。
                // ⚠ 不要从照片读：照片可能装在别的模组的相册 / 箱子里，甚至在出片后就被卖掉、丢掉，
                //   而「解锁」这件事只在图鉴里发生一次（玩家 2026-11-27 指正）。
                com.plumejade.lensouls.handler.curse.ZeroforgeCurse.recordGlimpsed(player, guide.newTypes());
            }

            // 能力窃取：缓存被窃取实体 + Boss 判定（首领清单）
            if (ability == AbilityType.ABILITY_STEAL) {
                LivingEntity target = PhotoTargets.subject(
                        player, event.getEntitiesInFrame(), PhotoInjectionHandler::resolveToParent);
                if (target != null) {
                    String stolenId = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
                    cacheStolenEntity(exposureId, stolenId);
                    bossFlagCache.put(exposureId, BossEntityLoader.isBoss(target));
                    com.plumejade.lensouls.flow.StealGuideTracker.onAbilitySteal(player, target);
                    com.plumejade.lensouls.flow.PhotoCaptureTrigger.triggerEntity(player, "ability_steal", target);
                } else {
                    PhotoLog.info("cache-steal-no-subject", () -> "能力窃取未缓存主体：帧内没有「非玩家且非友方」实体"
                            + "（exposureId=" + exposureId + "）——驯服宠物算友方、会被跳过（口径见 AllyFilter）；"
                            + "这一帧出片会是普通照片");
                }
            }
        } catch (Exception e) {
            LenSouls.LOGGER.error("[PhotoInject] fail", e);
        }
    }

    /**
     * 缓存帧内第一个带元素活性实体的 <b>id</b>（选取口径见 {@link PhotoTargets#subjectWithElement}）。
     * <p>
     * 只缓存 id —— 等级由 {@link AttackerElementLoader} 在消费端按 id 推导（见 {@link #elementEntityCache}）。
     * 这里的 {@code getLevels(...).isEmpty()} 仍要查一次：它回答的是「这个实体算不算活性实体」，
     * 判据必须与消费端同源，不能换成别的。
     */
    private static void cacheFrameElements(LivingEntity viewer, String exposureId,
                                           List<LivingEntity> frameEntities) {
        LivingEntity e = PhotoTargets.subjectWithElement(viewer, frameEntities);
        if (e == null) return;
        ResourceLocation rl = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (rl == null) return;
        if (AttackerElementLoader.getLevels(rl).isEmpty()) return;
        elementEntityCache.put(exposureId, rl.toString());
    }

    /**
     * 多部件实体（九头蛇头/娜迦尾等）子体追溯到父体，确保能力窃取取到 BOSS 本体（与削韧一致）。
     * <p>
     * 帧内实体按到相机距离排序，子体往往比父体中心离相机更近而排在最前；直接取
     * {@code get(0)} 会取到部件实体 id，导致 {@link PhotographEffectRegistry#hasEffect}
     * 查不到效果、退化为普通照片。
     */
    private static LivingEntity resolveToParent(LivingEntity entity) {
        // 子部件（九头蛇头/娜迦尾等）实现 PartEntity，追溯到父体
        if ((Entity) entity instanceof PartEntity<?> part) {
            Entity parent = part.getParent();
            if (parent instanceof LivingEntity le) return le;
        }
        return entity;
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        pendingAbilities.clear();
        stolenEntityCache.clear();
        bossFlagCache.clear();
        elementEntityCache.clear();
        temporalSnapshotCache.clear();
    }
}
