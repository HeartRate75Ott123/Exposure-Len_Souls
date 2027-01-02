package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.item.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.lang.reflect.Field;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 阶段一至末地主线骨架进度监听（第 4–7 批合并接线）。
 * <p>
 * 只在 {@link HookPermission#enabled()} 为 true 时生效；
 * 多人按「击杀者 ∪ 64 格内满足前置的存活非旁观玩家」个人分别结算，绝不按队伍空投权限。
 */
public final class MainlineProgressionHandler {
    private static final ResourceLocation THE_SIFT = ResourceLocation.parse("the_sift:the_sift");
    private static final ResourceLocation ADV_BFB_DRAGON = ResourceLocation.parse("block_factorys_bosses:kill_dragon");
    private static final ResourceLocation ADV_BFB_SANDWORM = ResourceLocation.parse("block_factorys_bosses:kill_sandworm");
    private static final ResourceLocation ADV_BFB_KRAKEN = ResourceLocation.parse("block_factorys_bosses:kill_kraken");
    private static final ResourceLocation RAD_PORTAL_BLOCK = ResourceLocation.parse("radiation_zone_reborn:radiation_zone_portal_block");
    private static final ResourceLocation RAD_CRYSTAL_BLOCK = ResourceLocation.parse("radiation_zone_reborn:radiance_crystal");
    private static final ResourceLocation RAD_FLAME_ITEM = ResourceLocation.parse("radiation_zone_reborn:radioactive_flame");

    private MainlineProgressionHandler() {
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!HookPermission.enabled()) return;
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (entityId == null) return;
        String id = entityId.toString();

        // 排除文镜幻境、教学复制体、幻灵、克隆体、未真死多段体
        if ("lensouls:wen_jing".equals(id)) return;
        if (com.plumejade.lensouls.training.TrainingDimension.in(entity.level())) return;
        if (com.plumejade.lensouls.entity.PhantomDamageHandler.isPhantomEntity(entity)) return;
        if ("lensouls:twilight_twisted_jicanggui".equals(id) && !isJicangguiFinalDefeat(entity)) {
            return;
        }
        if ("legendary_monsters:the_obliterator".equals(id)
                && entity.getClass().getSimpleName().toLowerCase().contains("clone")) {
            return;
        }
        if ("confluence:eater_of_worlds".equals(id) && !isFinalEaterSegment(entity)) {
            return;
        }
        if ("thedecay:black".equals(id) && !isBlackFinalDefeat(entity)) {
            return;
        }

        Set<ServerPlayer> candidates = gatherEligiblePlayers(event, entity);
        if (candidates.isEmpty()) return;

        for (ServerPlayer player : candidates) {
            handleKill(player, entity, id);
        }
    }

    private static void handleKill(ServerPlayer p, LivingEntity entity, String id) {
        switch (id) {
            // 前期三战
            case "block_factorys_bosses:infernal_dragon" -> completeAndRollupEarly(p, "early.drake");
            case "block_factorys_bosses:sandworm" -> completeAndRollupEarly(p, "early.worm");
            case "block_factorys_bosses:kraken" -> completeAndRollupEarly(p, "early.kraken");

            // 黄粱一梦：击败季沧癸 -> 永久解锁个人元素融合 + 记录暮色终局击杀
            case "lensouls:twilight_twisted_jicanggui" -> {
                if (FlowProgress.completeNode(p, "tw.jicanggui")) {
                    notify(p, "message.lensouls.flow.jicanggui_done", ChatFormatting.GOLD);
                }
                tryRollupTwilight(p);
            }

            // 永恒星光双战
            case "eternal_starlight:lunar_monstrosity" -> completeAndRollupStar(p, "star.lunar");
            case "eternal_starlight:starlight_golem" -> completeAndRollupStar(p, "star.golem");

            // 阶段一：Sift 内史莱姆王 -> 发放次元锤 + stage.one
            case "confluence:king_slime" -> {
                if (THE_SIFT.equals(entity.level().dimension().location())) {
                    if (FlowProgress.completeNode(p, "sift.king_slime")) {
                        if (FlowProgress.completeNode(p, "sift.hammer")) {
                            giveOnce(p, new ItemStack(ModItems.DIMENSIONAL_HAMMER.get()));
                        }
                        if (FlowProgress.completeNode(p, "stage.one")) {
                            notify(p, "message.lensouls.flow.stage1_done", ChatFormatting.GOLD);
                        }
                    }
                }
            }

            // 阶段二：辐射荒原三战
            case "radiation_zone_reborn:decayed_totem" -> completeAndRollupWaste(p, "waste.totem");
            case "radiation_zone_reborn:sandstone_wither" -> completeAndRollupWaste(p, "waste.wither");
            case "radiation_zone_reborn:wastelands_tyrant" -> completeAndRollupWaste(p, "waste.dragon");

            // 阿撒泻勒 & 派蒙
            case "netherman:azazel" -> {
                if (FlowProgress.hasNode(p, "waste.done") && FlowProgress.completeNode(p, "azazel.won")) {
                    notify(p, "message.lensouls.flow.azazel_done", ChatFormatting.GOLD);
                }
            }
            case "wrathofpaimon:paimon" -> {
                if (FlowProgress.hasNode(p, "azazel.won") && FlowProgress.completeNode(p, "paimon.won")) {
                    notify(p, "message.lensouls.flow.paimon_done", ChatFormatting.GOLD);
                }
            }

            // 汇流肉前
            case "confluence:eye_of_cthulhu" -> {
                if (FlowProgress.hasNode(p, "paimon.won") && FlowProgress.completeNode(p, "terra.eye")) {
                    notify(p, "message.lensouls.flow.terra_eye_done", ChatFormatting.AQUA);
                }
            }
            case "confluence:eater_of_worlds", "confluence:brain_of_cthulhu" -> {
                if (FlowProgress.hasNode(p, "terra.eye")) {
                    String node = id.endsWith("eater_of_worlds") ? "terra.worm" : "terra.brain";
                    FlowProgress.completeNode(p, node);
                    if (FlowProgress.completeNode(p, "terra.evil")) {
                        notify(p, "message.lensouls.flow.terra_evil_done", ChatFormatting.AQUA);
                    }
                }
            }
            case "confluence:wall_of_flesh", "confluence:hill_of_flesh" -> {
                if (FlowProgress.hasNode(p, "terra.evil")) {
                    String node = id.endsWith("wall_of_flesh") ? "terra.wall" : "terra.mountain";
                    FlowProgress.completeNode(p, node);
                    if (FlowProgress.completeNode(p, "stage.two")) {
                        notify(p, "message.lensouls.flow.stage2_done", ChatFormatting.GOLD);
                    }
                }
            }

            // 阶段三：监守者、雷霆之塔、Blackey
            case "minecraft:warden" -> {
                if (FlowProgress.hasNode(p, "stage.two") && FlowProgress.completeNode(p, "dark.warden")) {
                    notify(p, "message.lensouls.flow.warden_done", ChatFormatting.AQUA);
                }
            }
            case "harsh_encounters:voltaic_storm_elemental" -> completeAndRollupTower(p, "dark.storm");
            case "harsh_encounters:deviser" -> completeAndRollupTower(p, "dark.deviser");
            case "thedecay:the_decay" -> {
                if (FlowProgress.hasNode(p, "dark.tower_done") && FlowProgress.completeNode(p, "decay.first")) {
                    notify(p, "message.lensouls.flow.decay_first_done", ChatFormatting.AQUA);
                }
            }
            case "thedecay:sylvaneth", "thedecay:mirror_of_rancor" -> {
                if (FlowProgress.hasNode(p, "decay.first")) {
                    FlowProgress.completeNode(p, id.endsWith("sylvaneth") ? "decay.sylvaneth" : "decay.mirror");
                    FlowProgress.completeNode(p, "decay.mid");
                }
            }
            case "thedecay:luna" -> {
                if (FlowProgress.hasNode(p, "decay.mid") && FlowProgress.completeNode(p, "decay.luna")) {
                    notify(p, "message.lensouls.flow.luna_done", ChatFormatting.GOLD);
                }
            }
            case "thedecay:black" -> {
                if (FlowProgress.hasNode(p, "decay.luna")) {
                    FlowProgress.completeNode(p, "decay.black");
                    FlowProgress.completeNode(p, "end.enter");
                    if (FlowProgress.completeNode(p, "stage.three")) {
                        notify(p, "message.lensouls.flow.stage3_done", ChatFormatting.LIGHT_PURPLE);
                    }
                }
            }

            // 末地主线
            case "minecraft:ender_dragon" -> {
                if (FlowProgress.hasNode(p, "stage.three") && FlowProgress.completeNode(p, "end.dragon")) {
                    notify(p, "message.lensouls.flow.dragon_done", ChatFormatting.LIGHT_PURPLE);
                }
            }
            case "dog:devourer_head" -> {
                if (FlowProgress.hasNode(p, "end.dragon") && FlowProgress.completeNode(p, "end.devourer")) {
                    notify(p, "message.lensouls.flow.devourer_done", ChatFormatting.AQUA);
                }
            }
            case "legendary_monsters:annihilation_pursuer" -> {
                if (FlowProgress.hasNode(p, "end.dragon") && FlowProgress.completeNode(p, "end.hunter")) {
                    notify(p, "message.lensouls.flow.hunter_done", ChatFormatting.AQUA);
                }
            }
            case "legendary_monsters:the_obliterator" -> {
                if (FlowProgress.hasNode(p, "end.devourer") && FlowProgress.hasNode(p, "end.hunter")
                        && FlowProgress.completeNode(p, "end.construct")) {
                    notify(p, "message.lensouls.flow.construct_placeholder", ChatFormatting.LIGHT_PURPLE);
                }
            }
            default -> {
            }
        }
    }

    /** 铁序封锁前哨占位触发：stage.one 后右键辐射传送门框或水晶即可放行荒原并发放 1 个放射焰。 */
    @SubscribeEvent
    public static void onOutpostInteract(PlayerInteractEvent.RightClickBlock event) {
        if (!HookPermission.enabled() || event.getLevel().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (FlowProgress.hasNode(player, "outpost.won") || !FlowProgress.hasNode(player, "stage.one")) return;
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(
                event.getLevel().getBlockState(event.getPos()).getBlock());
        if (RAD_PORTAL_BLOCK.equals(blockId) || RAD_CRYSTAL_BLOCK.equals(blockId)) {
            grantOutpostPlaceholder(player);
        }
    }

    public static void grantOutpostPlaceholder(ServerPlayer player) {
        if (FlowProgress.completeNode(player, "outpost.won")) {
            Item flame = BuiltInRegistries.ITEM.getOptional(RAD_FLAME_ITEM).orElse(null);
            if (flame != null && flame != Items.AIR) {
                giveOnce(player, new ItemStack(flame, 1));
            }
            notify(player, "message.lensouls.flow.outpost_placeholder", ChatFormatting.GOLD);
        }
    }

    /** 登录补投影，并仅从玩家本人第三方击杀进度回填前期三战（绝不从观察格/城堡进度反授季沧癸）。 */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!HookPermission.enabled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (!FlowProgress.supported(player)) return;
        backfillIfAdvDone(player, ADV_BFB_DRAGON, "early.drake");
        backfillIfAdvDone(player, ADV_BFB_SANDWORM, "early.worm");
        backfillIfAdvDone(player, ADV_BFB_KRAKEN, "early.kraken");
        tryRollupEarly(player);
        tryRollupTwilight(player);
        FlowProgress.project(player);
    }

    private static void backfillIfAdvDone(ServerPlayer player, ResourceLocation advId, String nodeId) {
        if (FlowProgress.hasNode(player, nodeId)) return;
        var adv = player.serverLevel().getServer().getAdvancements().get(advId);
        if (adv != null && player.getAdvancements().getOrStartProgress(adv).isDone()) {
            FlowProgress.completeNode(player, nodeId);
        }
    }

    private static void completeAndRollupEarly(ServerPlayer p, String node) {
        // 先记个人战绩（允许三单前提前击杀），满足 king.wish3 + 三战全齐时再解锁 early.meet
        FlowProgress.completeNode(p, node);
        tryRollupEarly(p);
    }

    public static void tryRollupEarly(ServerPlayer p) {
        if (FlowProgress.hasNode(p, "king.wish3")
                && FlowProgress.hasNode(p, "early.drake")
                && FlowProgress.hasNode(p, "early.worm")
                && FlowProgress.hasNode(p, "early.kraken")) {
            if (FlowProgress.completeNode(p, "early.meet")) {
                notify(p, "message.lensouls.flow.early_meet_done", ChatFormatting.GOLD);
            }
            tryRollupTwilight(p);
        }
    }

    public static void tryRollupTwilight(ServerPlayer p) {
        if (FlowProgress.hasNode(p, "early.meet") && FlowProgress.hasNode(p, "tw.jicanggui")) {
            completeAndRollupJoin(p, "tw.castle");
        }
    }

    private static boolean isJicangguiFinalDefeat(LivingEntity entity) {
        return entity instanceof com.plumejade.lensouls.jicanggui.entity.JicangguiEntity jc
                && jc.hasEnteredPhase2();
    }

    private static void completeAndRollupStar(ServerPlayer p, String node) {
        if (!FlowProgress.hasNode(p, "early.meet")) return;
        FlowProgress.completeNode(p, node);
        if (FlowProgress.hasNode(p, "star.lunar") && FlowProgress.hasNode(p, "star.golem")) {
            FlowProgress.completeNode(p, "star.done");
            completeAndRollupJoin(p, "star.done");
        }
    }

    private static void completeAndRollupJoin(ServerPlayer p, String node) {
        FlowProgress.completeNode(p, node);
        if (FlowProgress.hasNode(p, "tw.castle") && FlowProgress.hasNode(p, "star.done")
                && FlowProgress.completeNode(p, "early.join")) {
            notify(p, "message.lensouls.flow.early_join_done", ChatFormatting.GOLD);
        }
    }

    private static void completeAndRollupWaste(ServerPlayer p, String node) {
        if (!FlowProgress.hasNode(p, "outpost.won")) return;
        FlowProgress.completeNode(p, node);
        if (FlowProgress.hasNode(p, "waste.totem")
                && FlowProgress.hasNode(p, "waste.wither")
                && FlowProgress.hasNode(p, "waste.dragon")
                && FlowProgress.completeNode(p, "waste.done")) {
            notify(p, "message.lensouls.flow.waste_done", ChatFormatting.GOLD);
        }
    }

    private static void completeAndRollupTower(ServerPlayer p, String node) {
        if (!FlowProgress.hasNode(p, "dark.warden")) return;
        FlowProgress.completeNode(p, node);
        if (FlowProgress.hasNode(p, "dark.storm") && FlowProgress.hasNode(p, "dark.deviser")
                && FlowProgress.completeNode(p, "dark.tower_done")) {
            notify(p, "message.lensouls.flow.tower_done", ChatFormatting.GOLD);
        }
    }

    private static Set<ServerPlayer> gatherEligiblePlayers(LivingDeathEvent event, LivingEntity entity) {
        Set<ServerPlayer> result = new LinkedHashSet<>();
        if (event.getSource().getEntity() instanceof ServerPlayer killer && isValidParticipant(killer)) {
            result.add(killer);
        }
        if (entity.getKillCredit() instanceof ServerPlayer credited && isValidParticipant(credited)) {
            result.add(credited);
        }
        for (Player p : entity.level().players()) {
            if (p instanceof ServerPlayer sp && isValidParticipant(sp) && sp.distanceToSqr(entity) <= 64.0 * 64.0) {
                result.add(sp);
            }
        }
        return result;
    }

    private static boolean isValidParticipant(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !(p instanceof FakePlayer);
    }

    private static boolean isFinalEaterSegment(LivingEntity entity) {
        try {
            Field f = entity.getClass().getDeclaredField("activeSegmentCount");
            f.setAccessible(true);
            int remaining = f.getInt(entity);
            Field r = entity.getClass().getDeclaredField("restructuring");
            r.setAccessible(true);
            return remaining <= 1 && !r.getBoolean(entity);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean isBlackFinalDefeat(LivingEntity entity) {
        try {
            Field f = entity.getClass().getDeclaredField("phase");
            f.setAccessible(true);
            Object v = f.get(entity);
            if (v instanceof Number n) return n.intValue() >= 4;
            if (v != null) return v.toString().contains("4") || v.toString().contains("DEFEAT");
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static void giveOnce(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static void notify(ServerPlayer player, String key, ChatFormatting color) {
        player.sendSystemMessage(Component.translatable(key).withStyle(color));
    }
}
