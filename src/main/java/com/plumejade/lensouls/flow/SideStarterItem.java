package com.plumejade.lensouls.flow;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

/** A ticket grants access, never the three-shot completion node. */
public class SideStarterItem extends Item {
    private final SideSite site;
    private final String requiredPreNode;

    public SideStarterItem(SideSite site,String requiredPreNode,Properties properties) {
        super(properties);
        this.site=site;
        this.requiredPreNode=requiredPreNode;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        ItemStack stack=player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.consume(stack);
        String failure=null;
        if (!FlowProgress.supported(sp)) failure="side.lensouls.version";
        else if (site.allowed(sp)) failure="side.lensouls.already";
        else if (requiredPreNode!=null && !FlowProgress.hasNode(sp,requiredPreNode))
            failure=site.first() ? "side.lensouls.first" : "side.lensouls.previous";
        if (failure!=null || !FlowProgress.completeNode(sp,site.permission())) {
            sp.sendSystemMessage(Component.translatable(failure==null ? "side.lensouls.version" : failure).withStyle(ChatFormatting.YELLOW));
            return InteractionResultHolder.fail(stack);
        }
        SideProgress.enable(sp,site);
        SideProgress.clearPending(sp,site.ticket());
        if (!sp.isCreative()) stack.shrink(1);
        sp.sendSystemMessage(Component.translatable("side.lensouls.unlocked",Component.translatable(site.key())).withStyle(ChatFormatting.AQUA));
        SideLocator.begin(sp,site);
        return InteractionResultHolder.consume(stack);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> tooltip,TooltipFlag flag) {
        tooltip.add(Component.translatable("side.lensouls.use",Component.translatable(site.key())).withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable(site.key()+".flavor").withStyle(ChatFormatting.GRAY));
    }
}
