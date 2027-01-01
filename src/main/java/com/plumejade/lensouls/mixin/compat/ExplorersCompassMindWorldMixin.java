package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.mindworld.ExplorersCompassPolicy;
import com.plumejade.lensouls.mindworld.MindWorldAttachments;
import com.plumejade.lensouls.mindworld.MindWorldFeatureGate;
import com.plumejade.lensouls.mindworld.MindWorldManager;
import com.plumejade.lensouls.mindworld.PlayerMindWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 探险者指南针（ExplorersCompass 3.4.0）一切唯心兼容 Mixin（无编译期第三方依赖）。
 * <p>
 * 开关关闭时全部直接透传；开启后按持有者个人有效权限过滤列表与拦截搜索。
 */
@Mixin(targets = "com.chaosthedude.explorerscompass.items.ExplorersCompassItem", remap = false)
public abstract class ExplorersCompassMindWorldMixin {

    @Unique
    private static final ThreadLocal<Player> LENSOULS_ACTIVE_COMPASS_USER = new ThreadLocal<>();

    @Unique
    private static volatile Method lensouls$getStructureKeyMethod;

    @Inject(method = "use", at = @At("HEAD"), require = 0)
    private void lensouls$captureUser(
            Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir
    ) {
        LENSOULS_ACTIVE_COMPASS_USER.set(player);
    }

    @Inject(method = "use", at = @At("RETURN"), require = 0)
    private void lensouls$clearUser(
            Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir
    ) {
        LENSOULS_ACTIVE_COMPASS_USER.remove();
    }

    @Redirect(
            method = "use",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/chaosthedude/explorerscompass/util/StructureUtils;getAllowedStructureKeys(Lnet/minecraft/server/level/ServerLevel;)Ljava/util/List;"
            ),
            require = 0
    )
    private List<ResourceLocation> lensouls$filterCompassList(ServerLevel serverLevel) {
        List<ResourceLocation> base = lensouls$invokeGetAllowedStructureKeys(serverLevel);
        if (!MindWorldFeatureGate.isEnabled()) {
            return base;
        }
        Player player = LENSOULS_ACTIVE_COMPASS_USER.get();
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return base;
        }
        PlayerMindWorldState.EffectiveView view = MindWorldAttachments.getIfPresentOrEmpty(serverPlayer)
                .state().effectiveView(serverPlayer.isCreative());
        List<String> allowedIds = ExplorersCompassPolicy.filterListForPlayer(
                true,
                base.stream().map(ResourceLocation::toString).toList(),
                MindWorldManager.registry(),
                view
        );
        return allowedIds.stream().map(ResourceLocation::parse).toList();
    }

    @Inject(method = "searchForStructure", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$guardSearch(
            Level level,
            Player player,
            ResourceLocation key,
            List<ResourceLocation> structureKeys,
            BlockPos pos,
            ItemStack stack,
            boolean isGroup,
            CallbackInfo ci
    ) {
        if (!MindWorldFeatureGate.isEnabled() || level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        PlayerMindWorldState.EffectiveView view = MindWorldAttachments.getIfPresentOrEmpty(serverPlayer)
                .state().effectiveView(serverPlayer.isCreative());
        if (isGroup) {
            if (structureKeys == null || structureKeys.isEmpty()) {
                return;
            }
            for (ResourceLocation k : structureKeys) {
                if (!ExplorersCompassPolicy.canStartSearch(true, serverPlayer.getUUID(), k.toString(),
                        MindWorldManager.registry(), view)) {
                    serverPlayer.sendSystemMessage(Component.translatable("message.lensouls.flow.structure_locked", k.toString()));
                    ci.cancel();
                    return;
                }
            }
            return;
        }
        if (key != null && !ExplorersCompassPolicy.canStartSearch(true, serverPlayer.getUUID(), key.toString(),
                MindWorldManager.registry(), view)) {
            serverPlayer.sendSystemMessage(Component.translatable("message.lensouls.flow.structure_locked", key.toString()));
            ci.cancel();
        }
    }

    @Inject(method = "searchForNextStructure", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$guardSearchNext(
            ServerLevel level,
            Player player,
            BlockPos pos,
            ItemStack stack,
            CallbackInfo ci
    ) {
        if (!MindWorldFeatureGate.isEnabled() || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ResourceLocation key = lensouls$readStructureKey(this, stack);
        if (key == null) {
            return;
        }
        PlayerMindWorldState.EffectiveView view = MindWorldAttachments.getIfPresentOrEmpty(serverPlayer)
                .state().effectiveView(serverPlayer.isCreative());
        if (!ExplorersCompassPolicy.canStartSearch(true, serverPlayer.getUUID(), key.toString(),
                MindWorldManager.registry(), view)) {
            serverPlayer.sendSystemMessage(Component.translatable("message.lensouls.flow.structure_locked", key.toString()));
            ci.cancel();
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private static List<ResourceLocation> lensouls$invokeGetAllowedStructureKeys(ServerLevel level) {
        try {
            Class<?> cls = Class.forName("com.chaosthedude.explorerscompass.util.StructureUtils");
            Method m = cls.getMethod("getAllowedStructureKeys", ServerLevel.class);
            Object res = m.invoke(null, level);
            if (res instanceof List<?> list) {
                return (List<ResourceLocation>) list;
            }
        } catch (Throwable ignored) {
        }
        return List.of();
    }

    @Unique
    private static ResourceLocation lensouls$readStructureKey(Object item, ItemStack stack) {
        try {
            Method m = lensouls$getStructureKeyMethod;
            if (m == null) {
                m = item.getClass().getMethod("getStructureKey", ItemStack.class);
                lensouls$getStructureKeyMethod = m;
            }
            Object res = m.invoke(item, stack);
            return res instanceof ResourceLocation rl ? rl : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
