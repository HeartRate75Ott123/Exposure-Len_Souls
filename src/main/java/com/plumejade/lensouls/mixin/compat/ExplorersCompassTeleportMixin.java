package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.mindworld.ExplorersCompassPolicy;
import com.plumejade.lensouls.mindworld.MindWorldAttachments;
import com.plumejade.lensouls.mindworld.MindWorldFeatureGate;
import com.plumejade.lensouls.mindworld.MindWorldManager;
import com.plumejade.lensouls.mindworld.PlayerMindWorldState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;

/**
 * 探险者指南针传送包一切唯心校验（无编译期第三方依赖）。
 */
@Mixin(targets = "com.chaosthedude.explorerscompass.network.TeleportPacket", remap = false)
public abstract class ExplorersCompassTeleportMixin {

    @Unique
    private static volatile Method lensouls$getStructureKey;

    @Inject(method = "lambda$handle$0", at = @At("HEAD"), cancellable = true, require = 0)
    private static void lensouls$guardTeleport(IPayloadContext context, Object packet, CallbackInfo ci) {
        if (!MindWorldFeatureGate.isEnabled()) {
            return;
        }
        Player raw = context.player();
        if (!(raw instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = findHeldCompass(player);
        if (stack.isEmpty()) {
            return;
        }
        ResourceLocation key = readStructureKey(stack.getItem(), stack);
        if (key == null) {
            return;
        }
        String dimId = player.level().dimension().location().toString();
        PlayerMindWorldState.EffectiveView view = MindWorldAttachments.getIfPresentOrEmpty(player)
                .state().effectiveView(player.isCreative());
        if (!ExplorersCompassPolicy.canTeleport(true, player.getUUID(), key.toString(), dimId, dimId,
                MindWorldManager.registry(), view)) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.structure_locked", key.toString()));
            ci.cancel();
        }
    }

    @Unique
    private static ItemStack findHeldCompass(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (isCompass(main.getItem())) return main;
        ItemStack off = player.getOffhandItem();
        if (isCompass(off.getItem())) return off;
        return ItemStack.EMPTY;
    }

    @Unique
    private static boolean isCompass(Item item) {
        return item != null && item.getClass().getName().equals("com.chaosthedude.explorerscompass.items.ExplorersCompassItem");
    }

    @Unique
    private static ResourceLocation readStructureKey(Item item, ItemStack stack) {
        try {
            Method m = lensouls$getStructureKey;
            if (m == null) {
                m = item.getClass().getMethod("getStructureKey", ItemStack.class);
                lensouls$getStructureKey = m;
            }
            Object res = m.invoke(item, stack);
            return res instanceof ResourceLocation rl ? rl : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
