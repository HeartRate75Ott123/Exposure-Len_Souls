package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.ability.AbilityManager;
import com.plumejade.lensouls.ability.AbilityType;
import com.plumejade.lensouls.ability.CameraAbilityRules;
import com.plumejade.lensouls.ability.CameraAbilityStore;
import com.plumejade.lensouls.ability.CameraStacks;
import com.plumejade.lensouls.ability.network.CameraAbilitySyncPacket;
import com.plumejade.lensouls.combat.origin.OriginAttachments;
import com.plumejade.lensouls.combat.origin.OriginOpenScreenPacket;
import com.plumejade.lensouls.combat.origin.PlayerOrigin;
import com.plumejade.lensouls.enchantment.ModEnchantments;
import com.plumejade.lensouls.item.ModItems;
import io.github.mortuusars.exposure.world.item.PhotographItem;
import io.github.mortuusars.exposure.world.item.StackedPhotographsItem;
import io.github.mortuusars.exposure.world.item.camera.CameraItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.UUID;

/**
 * 矮人老国王线性三单 + 循环委托 + 临时借机 + 支线起始物领取入口。
 */
public final class KingCommission {
    private static final ResourceLocation KING = ResourceLocation.parse("dwarfs_tyranny:dwarf_king");
    private static final List<String> REPEAT_POOL = List.of(
            "minecraft:cow", "minecraft:horse", "minecraft:wolf",
            "minecraft:iron_golem", "minecraft:villager", "minecraft:fox",
            "minecraft:pig", "minecraft:sheep", "minecraft:chicken",
            "minecraft:cat", "minecraft:bee", "minecraft:squid",
            "minecraft:llama", "minecraft:rabbit"
    );

    private KingCommission() {}

    static void tell(Player player, String key) {
        player.sendSystemMessage(Component.translatable("message.lensouls.wish1." + key));
    }

    private static boolean original(ItemStack camera) {
        return CameraStacks.isCamera(camera) && CameraAbilityRules.isInstantCamera(camera)
                && !CameraAbilityRules.isLoan(camera);
    }

    private static boolean enchanted(Player player, ItemStack camera) {
        return original(camera) && ModEnchantments.getSoulPhotographyLevel(player.registryAccess(), camera) > 0;
    }

    static boolean validLoan(Player player, ItemStack camera) {
        if (!HookPermission.enabled() || !CameraAbilityRules.isLoan(camera)) return false;
        CompoundTag tag = camera.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.hasUUID("owner") || !player.getUUID().equals(tag.getUUID("owner"))) return false;
        if (player.level().isClientSide) return true;
        CompoundTag state = FlowProgress.read(player);
        return FlowProgress.supported(player)
                && tag.hasUUID("loan") && state.hasUUID("loan") && tag.getUUID("loan").equals(state.getUUID("loan"));
    }

    static boolean authorized(Player player, ItemStack camera) {
        return enchanted(player, camera) || validLoan(player, camera);
    }

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        Player actor = event.getEntity();
        var king = event.getTarget();
        if (!HookPermission.enabled() || event.getHand() != InteractionHand.MAIN_HAND || !actor.isShiftKeyDown()
                || !KING.equals(BuiltInRegistries.ENTITY_TYPE.getKey(king.getType()))) return;
        ItemStack hand = actor.getMainHandItem();
        ItemStack off = actor.getOffhandItem();
        boolean returning = hand.isEmpty() && CameraAbilityRules.isLoan(off);
        boolean borrowing = hand.isEmpty() && off.isEmpty();
        if (!returning && !borrowing && !original(hand) && !CameraAbilityRules.isLoan(hand)
                && !(hand.getItem() instanceof PhotographItem)
                && !(hand.getItem() instanceof StackedPhotographsItem)) return;

        if (actor instanceof ServerPlayer player) {
            if (!king.isAlive() || !player.isAlive() || player.isSpectator() || player instanceof FakePlayer
                    || !player.canInteractWithEntity(king, 0.0) || !player.hasLineOfSight(king)) return;
            Double reputation = CommissionBridge.reputation(player);
            if (reputation != null && reputation <= -5) return;
            if (reputation == null || !Double.isFinite(reputation) || !FlowProgress.supported(player)) {
                tell(player, "unavailable");
            } else if (returning) {
                returnLoan(player, off);
            } else if (borrowing) {
                if (FlowProgress.hasNode(player, "king.wish1") && (!FlowProgress.hasNode(player, "a.start") || !FlowProgress.hasNode(player, "b.start"))) {
                    sendSideClaimButtons(player);
                }
                borrow(player);
            } else if (hand.getItem() instanceof StackedPhotographsItem || hand.getCount() != 1) {
                tell(player, "single");
            } else if (hand.getItem() instanceof PhotographItem) {
                int stage = FlowProgress.currentWishStage(player);
                if (FlowProgress.deliver(player, hand, stage)) {
                    collectLoan(player);
                    onWishCompleted(player, stage);
                } else if (!FlowProgress.active(player)) {
                    tell(player, "first");
                } else {
                    sendWrongReason(player, stage);
                }
            } else if (authorized(player, hand)) {
                accept(player, hand);
            } else {
                tell(player, "camera");
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(actor.level().isClientSide));
        event.setCanceled(true);
    }

    private static void onWishCompleted(ServerPlayer player, int stage) {
        if (stage == 1) {
            grantFirstOrderReward(player);
            tell(player, "delivered");
            sendSideClaimButtons(player);
        } else if (stage == 2) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.wish2_delivered")
                    .withStyle(ChatFormatting.GREEN));
        } else if (stage == 3) {
            FlowWorldData.unlockOres(player.serverLevel().getServer());
            grantThirdOrderLensReward(player);
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.wish3_delivered")
                    .withStyle(ChatFormatting.GOLD));
            MainlineProgressionHandler.tryRollupEarly(player);
        } else {
            // Repeatable reward
            ItemStack emeralds = new ItemStack(Items.EMERALD, 4);
            if (!player.getInventory().add(emeralds)) player.drop(emeralds, false);
            Item slide = BuiltInRegistries.ITEM.getOptional(
                    ResourceLocation.parse("exposure_polaroid:instant_black_and_white_slide")).orElse(null);
            if (slide != null && slide != Items.AIR) {
                ItemStack slides = new ItemStack(slide, 6);
                if (!player.getInventory().add(slides)) player.drop(slides, false);
            }
            player.giveExperiencePoints(120);
            int repeatCount = FlowProgress.read(player).getInt("repeat_count");
            if (repeatCount > 0 && repeatCount % 3 == 0) {
                Item ticket = BuiltInRegistries.ITEM.getOptional(
                        ResourceLocation.parse("lensouls:gacha_ticket")).orElse(null);
                if (ticket != null && ticket != Items.AIR) {
                    ItemStack bonus = new ItemStack(ticket, 1);
                    if (!player.getInventory().add(bonus)) player.drop(bonus, false);
                    player.sendSystemMessage(Component.translatable("message.lensouls.flow.repeat_bonus_ticket")
                            .withStyle(ChatFormatting.GOLD));
                }
            }
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.repeat_delivered")
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    /** 老国王第三单完成奖励：摄魂镜头 I + 胶卷（每名玩家只发一次），用于胶卷相机削韧。 */
    private static void grantThirdOrderLensReward(ServerPlayer player) {
        if (!FlowProgress.claimWish3LensReward(player)) return;
        Item lens = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("lensouls:lens_tier_1")).orElse(null);
        if (lens != null && lens != Items.AIR) {
            ItemStack stack = new ItemStack(lens, 1);
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
        Item bwFilm = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("exposure:black_and_white_film")).orElse(null);
        if (bwFilm != null && bwFilm != Items.AIR) {
            ItemStack filmStack = new ItemStack(bwFilm, 2);
            if (!player.getInventory().add(filmStack)) player.drop(filmStack, false);
        }
    }

    static Component entityDisplayName(String entityId) {
        ResourceLocation id = ResourceLocation.tryParse(entityId);
        if (id != null) {
            var opt = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            if (opt.isPresent()) return opt.get().getDescription();
        }
        return Component.literal(entityId);
    }

    static void sendWrongReason(ServerPlayer player, int stage) {
        if (stage == 1) {
            tell(player, "wrong");
        } else if (stage == 2) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.wish2_wrong")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (stage == 3) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.wish3_wrong")
                    .withStyle(ChatFormatting.YELLOW));
        } else {
            String target = FlowProgress.read(player).getString("repeat_target");
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.repeat_wrong", entityDisplayName(target))
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    /** 老国王第一单完成奖励：发放「虚与实」，独立标记保证只发一次。 */
    private static void grantFirstOrderReward(ServerPlayer player) {
        if (!FlowProgress.claimXuYuShiReward(player)) return;
        ItemStack stack = new ItemStack(ModItems.XU_YU_SHI.get());
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static void sendSideClaimButtons(ServerPlayer player) {
        var msg = Component.translatable("message.lensouls.flow.side_offer").copy().withStyle(ChatFormatting.GOLD);
        if (!FlowProgress.hasNode(player, "a.start")) {
            msg.append(" ").append(Component.translatable("message.lensouls.flow.btn_side_a")
                    .withStyle(Style.EMPTY.withColor(ChatFormatting.AQUA).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/lensouls_flow claim_side a"))));
        }
        if (!FlowProgress.hasNode(player, "b.start")) {
            msg.append(" ").append(Component.translatable("message.lensouls.flow.btn_side_b")
                    .withStyle(Style.EMPTY.withColor(ChatFormatting.LIGHT_PURPLE).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/lensouls_flow claim_side b"))));
        }
        player.sendSystemMessage(msg);
    }

    private static void accept(ServerPlayer player, ItemStack camera) {
        CompoundTag state = FlowProgress.read(player).copy();
        if (state.getCompound("tickets").size() >= FlowProgress.MAX_TICKETS) {
            if (!player.getOffhandItem().is(Items.PAPER)) {
                tell(player, "full");
                return;
            }
            state.remove("tickets");
            state.remove("round");
            state.remove("round_done");
        }
        int stage = FlowProgress.currentWishStage(player);
        if (!state.hasUUID("round") || state.getBoolean("round_done")) {
            state.putUUID("round", UUID.randomUUID());
            state.putBoolean("round_done", false);
            state.remove("tickets");
        }
        if (stage == 4 && state.getString("repeat_target").isEmpty()) {
            String prev = state.getString("last_repeat_target");
            List<String> pool = REPEAT_POOL.stream().filter(s -> !s.equals(prev)).toList();
            if (pool.isEmpty()) pool = REPEAT_POOL;
            String pick = pool.get(player.getRandom().nextInt(pool.size()));
            state.putString("repeat_target", pick);
        }
        state.putBoolean("camera_seen", true);
        FlowProgress.save(player, state);

        var abilities = AbilityManager.getInstance();
        if (abilities.isUnlocked(player, AbilityType.RECORD)) abilities.syncToClient(player);
        else abilities.setUnlocked(player, AbilityType.RECORD, true);
        select(player, camera);

        if (stage == 1) {
            onFirstAccept(player, OriginAttachments.get(player));
            tell(player, "accepted");
        } else if (stage == 2) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.wish2_accepted")
                    .withStyle(ChatFormatting.AQUA));
        } else if (stage == 3) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.wish3_accepted")
                    .withStyle(ChatFormatting.GOLD));
        } else {
            String target = state.getString("repeat_target");
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.repeat_accepted", entityDisplayName(target))
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    /**
     * 主线批次四衔接入口：首次接单时若玩家仍未选出身，弹出轻量出身选择界面。
     */
    private static void onFirstAccept(ServerPlayer player, PlayerOrigin origin) {
        if (origin == PlayerOrigin.NONE) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new OriginOpenScreenPacket());
        }
    }

    private static void select(ServerPlayer player, ItemStack camera) {
        CameraAbilityStore.setSelected(camera, AbilityType.RECORD, player);
        CameraAbilitySyncPacket.send(player, AbilityType.RECORD.ordinal());
    }

    private static void borrow(ServerPlayer player) {
        CompoundTag state = FlowProgress.read(player).copy();
        if (hasCamera(player, true)) {
            tell(player, "already");
            return;
        }
        if (!state.getBoolean("camera_seen") && !CommissionBridge.personallyClaimedCamera(player)) {
            tell(player, "claim");
            return;
        }
        ItemStack loan = new ItemStack(ModItems.COMMISSION_CAMERA.get());
        if (!(loan.getItem() instanceof CameraItem)) {
            tell(player, "unavailable");
            return;
        }
        UUID id = UUID.randomUUID();
        CompoundTag tag = new CompoundTag();
        tag.putUUID("owner", player.getUUID());
        tag.putUUID("loan", id);
        loan.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        state.putBoolean("camera_seen", true);
        state.putUUID("loan", id);
        FlowProgress.save(player, state);
        player.setItemInHand(InteractionHand.MAIN_HAND, loan);
        if (FlowProgress.active(player)) select(player, loan);
        tell(player, "borrowed");
    }

    private static boolean hasCamera(ServerPlayer player, boolean includeLoan) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (enchanted(player, stack) || (includeLoan && validLoan(player, stack))) return true;
        }
        return false;
    }

    private static boolean owned(Player player, ItemStack stack) {
        if (!CameraAbilityRules.isLoan(stack)) return false;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID("owner") && tag.getUUID("owner").equals(player.getUUID());
    }

    private static void returnLoan(ServerPlayer player, ItemStack loan) {
        if (!owned(player, loan)) {
            tell(player, "invalid_loan");
            return;
        }
        if (validLoan(player, loan)) {
            CompoundTag state = FlowProgress.read(player).copy();
            state.remove("loan");
            FlowProgress.save(player, state);
        }
        recoverSlides(player, loan);
        tell(player, "returned");
    }

    private static void collectLoan(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (owned(player, stack)) recoverSlides(player, stack);
        }
    }

    private static void recoverSlides(ServerPlayer player, ItemStack loan) {
        if (!(loan.getItem() instanceof CameraItem camera)) return;
        ItemStack slides = camera.getFilmAttachment().get(loan).getCopy();
        loan.shrink(1);
        if (!slides.isEmpty()) player.getInventory().placeItemBackInInventory(slides);
        player.getInventory().setChanged();
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer)) return;
        RecordCapture.clear(event.getOriginal());
        FlowProgress.copy(event.getOriginal(), event.getEntity());
    }

    @SubscribeEvent
    public static void travel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) RecordCapture.clear(player);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) FlowProgress.project(player);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) FlowProgress.project(player);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        RecordCapture.expire(player);
        if (player.tickCount % 20 != 0) return;
        if (!HookPermission.enabled() || !FlowProgress.supported(player)) return;
        if (FlowProgress.hasNode(player, "king.wish1") && player.tickCount % 600 == 0) {
            FlowProgress.project(player);
        } else if (!FlowProgress.read(player).getBoolean("camera_seen") && hasCamera(player, false)) {
            CompoundTag state = FlowProgress.read(player).copy();
            state.putBoolean("camera_seen", true);
            FlowProgress.save(player, state);
        }
    }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        RecordCapture.tooltip(event);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) RecordCapture.clear(player);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        RecordCapture.clearAll();
    }
}
