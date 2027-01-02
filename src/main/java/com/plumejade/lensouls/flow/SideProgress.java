package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.ability.AbilityManager;
import com.plumejade.lensouls.ability.AbilityType;
import com.plumejade.lensouls.item.ModItems;
import com.plumejade.lensouls.mindworld.MindWorldUnlockService;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid="lensouls")
public final class SideProgress {
    private SideProgress() {}

    static void enable(ServerPlayer player,SideSite site) {
        MindWorldUnlockService.grantByQuest(player,site.node,false);
        AbilityManager.getInstance().setUnlocked(player,AbilityType.INVESTIGATE,true);
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !FlowProgress.supported(p)) return;
        if (!FlowProgress.hasNode(p,"shade.birth")) FlowProgress.completeNode(p,"shade.birth");
        for (SideSite site: SideSite.values()) if (site.allowed(p)) enable(p,site);
    }

    static CompoundTag read(ServerPlayer p,SideSite site) {
        return FlowProgress.read(p).getCompound("sites").getCompound(site.node);
    }

    static void save(ServerPlayer p,SideSite site,CompoundTag row) {
        CompoundTag state=FlowProgress.read(p).copy();
        CompoundTag sites=state.getCompound("sites");
        sites.put(site.node,row);
        state.put("sites",sites);
        FlowProgress.save(p,state);
    }

    static SideSite current(ServerPlayer p,String side) {
        for (SideSite site:SideSite.values())
            if (site.node.startsWith(side+".") && !FlowProgress.hasNode(p,site.node)) return site;
        return null;
    }

    static boolean claim(ServerPlayer p,String side) {
        if (!FlowProgress.supported(p) || !FlowProgress.hasNode(p,"king.wish1")) return false;
        SideSite target=current(p,side);
        if (target==null) {
            if (side.equals("a") && !Labyrinth.in(p.level())) return give(p,ModItems.EXPERIENCE_CAN.get());
            if (side.equals("b") && p.level().dimension()==net.minecraft.world.level.Level.OVERWORLD) {
                SideLocator.begin(p,SideSite.TEMPLE);
                return true;
            }
            p.sendSystemMessage(Component.translatable("side.lensouls.finished"));
            return false;
        }
        if (target.allowed(p)) {
            SideLocator.begin(p,target);
            return true;
        }
        return give(p,target.ticket());
    }

    static void finish(ServerPlayer p,SideSite site) {
        if (!FlowProgress.completeNode(p,site.node)) return;
        SideLocator.stop(p);
        if (site==SideSite.TEMPLE) {
            p.sendSystemMessage(Component.translatable("side.lensouls.gate"));
        } else if (site==SideSite.FIELD) {
            give(p,ModItems.EXPERIENCE_CAN.get());
        } else {
            give(p,SideSite.values()[site.ordinal()+1].ticket());
        }
    }

    private static boolean give(ServerPlayer p,Item item) {
        if (p.getInventory().contains(stackInSlot -> stackInSlot.is(item))) {
            clearPending(p,item);
            p.sendSystemMessage(Component.translatable("side.lensouls.have"));
            return false;
        }
        ItemStack stack=new ItemStack(item);
        if (!p.getInventory().add(stack)) {
            var drop=p.drop(stack,false);
            if (drop!=null) {
                drop.setTarget(p.getUUID());
                drop.setInvulnerable(true);
                drop.setDeltaMovement(0,0,0);
                drop.setPos(p.position());
            }
            CompoundTag state=FlowProgress.read(p).copy();
            state.putBoolean("pending."+item.getDescriptionId(),true);
            FlowProgress.save(p,state);
            p.sendSystemMessage(Component.translatable("side.lensouls.full"));
        } else {
            clearPending(p,item);
            p.sendSystemMessage(Component.translatable("side.lensouls.received",item.getDescription()));
        }
        return true;
    }

    @SubscribeEvent public static void pickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer p) clearPending(p,event.getOriginalStack().getItem());
    }

    static void clearPending(ServerPlayer p,Item item) {
        String key="pending."+item.getDescriptionId();
        if (!FlowProgress.supported(p) || !FlowProgress.read(p).contains(key)) return;
        CompoundTag state=FlowProgress.read(p).copy();
        state.remove(key);
        FlowProgress.save(p,state);
    }
}
