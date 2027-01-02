package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.ability.*;
import com.plumejade.lensouls.mindworld.MindWorldUnlockService;
import com.plumejade.lensouls.mindworld.StructureSpotKey;
import com.plumejade.lensouls.negative.DarkforceArena;
import io.github.mortuusars.exposure.neoforge.api.event.FrameAddedEvent;
import io.github.mortuusars.exposure.world.item.camera.CameraItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

@EventBusSubscriber(modid="lensouls")
public final class SiteInvestigation {
    private static final Map<ServerPlayer,Session> LIVE=new WeakHashMap<>();
    private static final class Session {
        int shade;
        long cooldown;
        SideWire.View sent;
        Shot shot;
        String last="";
    }

    private record Shot(long time,Object camera,int shade,SideWire.View view,Vec3 eye,Vec3 look,double cos) {}
    private SiteInvestigation() {}

    private static Session session(ServerPlayer p) { return LIVE.computeIfAbsent(p,k->new Session()); }
    public static boolean shade(Object player) {
        return player instanceof ServerPlayer p && LIVE.containsKey(p) && LIVE.get(p).shade!=0;
    }

    private static SideWire.View nearby(ServerPlayer p) {
        if (p.level().dimension()!=Level.OVERWORLD) return null;
        var level=p.serverLevel();
        var pos=p.chunkPosition();
        double best=24*24;
        SideWire.View result=null;
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            var chunk=level.getChunkSource().getChunkNow(pos.x+dx,pos.z+dz);
            if (chunk==null) continue;
            for (var start:chunk.getAllStarts().values()) {
                if (!(start.getStructure() instanceof SideStructure structure) || !start.isValid()
                        || !(start.getPieces().getFirst() instanceof SideStructure.Piece piece)) continue;
                SideSite site=structure.site;
                if (!site.allowed(p) || (FlowProgress.hasNode(p,site.node) && site!=SideSite.TEMPLE)) continue;
                BlockPos origin=piece.templatePosition();
                double d=p.distanceToSqr(Vec3.atCenterOf(piece.getBoundingBox().getCenter()));
                if (d>=best) continue;
                CompoundTag row=SideProgress.read(p,site);
                boolean same=!row.contains("start") || row.getLong("start")==start.getChunkPos().toLong();
                if (!same && site!=SideSite.TEMPLE) continue;
                if (!same && !FlowProgress.hasNode(p,site.node)) continue;
                best=d;
                result=new SideWire.View(session(p).shade,site.ordinal(),origin,piece.getRotation(),
                        row.getInt("mask"),row.getBoolean("opened"));
            }
        }
        return result;
    }

    private static long start(SideWire.View v) {
        return new ChunkPos(v.origin().offset(v.site().width/2,0,v.site().depth/2)).toLong();
    }

    private static CompoundTag bind(ServerPlayer p,SideWire.View view) {
        CompoundTag row=SideProgress.read(p,view.site()).copy();
        row.putLong("start",start(view));
        row.putString("dimension",p.level().dimension().location().toString());
        row.putString("structure",view.site().id().toString());
        row.putInt("version",1);
        return row;
    }

    public static boolean visible(net.minecraft.world.entity.player.Player p,Vec3 eye,Vec3 at) {
        var hit=p.level().clip(new ClipContext(eye,at,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
        return hit.getType()==HitResult.Type.MISS || hit.getLocation().distanceToSqr(at)<.035;
    }

    public static boolean shutter(ServerPlayer p,ItemStack stack) {
        if (p.level().dimension()!=Level.OVERWORLD || !FlowProgress.supported(p)) return true;
        Session s=session(p);
        s.shot=null;
        if (CameraAbilityStore.getSelected(stack,p)!=AbilityType.INVESTIGATE ||
                !CameraAbilityRules.allows(stack,AbilityType.INVESTIGATE)) {
            if (s.shade!=0 || s.sent!=null && s.sent.site()!=null)
                p.displayClientMessage(Component.translatable("side.lensouls.camera"),true);
            return s.shade==0;
        }
        if (stack.getItem() instanceof CameraItem cam) {
            double angle=Math.min(6,cam.getFov(p.level(),stack)*.5);
            s.shot=new Shot(p.level().getGameTime(),cam.getOrCreateId(stack),s.shade,nearby(p),
                    p.getEyePosition(),p.getLookAngle(),Math.cos(Math.toRadians(angle)));
        }
        return true;
    }

    static boolean capture(ServerPlayer p,FrameAddedEvent event) {
        Session s=session(p);
        Shot shot=s.shot;
        s.shot=null;
        ItemStack stack=event.getCamera();
        String id=event.getFrame().identifier().toString();
        if (id.equals(s.last)) return true;
        if (shot==null || p.level().getGameTime()-shot.time>200 || shot.shade!=s.shade
                || !event.getFrame().photographer().uuid().equals(p.getUUID())
                || !CameraAbilityRules.allows(stack,AbilityType.INVESTIGATE)
                || !(stack.getItem() instanceof CameraItem camera) || !shot.camera.equals(camera.getOrCreateId(stack)))
            return s.shade!=0 || s.sent!=null && s.sent.site()!=null;
        s.last=id;
        if (s.shade==1) {
            s.shade=2;
            if (!FlowProgress.hasNode(p,"shade.mirror")) FlowProgress.completeNode(p,"shade.mirror");
            p.sendSystemMessage(Component.translatable("side.lensouls.mirror"));
            sync(p);
            return true;
        }
        SideWire.View v=shot.view;
        if (v==null) return false;
        SideSite site=v.site();
        if (!site.allowed(p) || FlowProgress.hasNode(p,site.node)) return true;
        int chosen=-1;
        double best=shot.cos;
        String reason="miss";
        for (int i=0;i<3;i++) {
            Vec3 at=v.point(i), delta=at.subtract(shot.eye);
            double dot=shot.look.dot(delta.normalize());
            if (dot<best) continue;
            if (delta.lengthSqr()<.25 || delta.lengthSqr()>100) { reason="distance"; continue; }
            if (!visible(p,shot.eye,at)) { reason="blocked"; continue; }
            if (site.mirror(i)!=(s.shade==2)) { reason=site.mirror(i)?"switch":"exit"; continue; }
            if (site==SideSite.SHOP && i==1 && !v.opened()) { reason="locked"; continue; }
            if (site==SideSite.SHELTER && i==1) {
                Vec3 normal=v.world(new Vec3(6.5,2.72,7.94)).subtract(at);
                if (shot.eye.subtract(at).normalize().dot(normal)<.87) { reason="miss"; continue; }
            }
            if (site==SideSite.TEMPLE && i==2) {
                Vec3 relative=shot.eye.subtract(v.world(new Vec3(7.5,5.5,8.5)));
                Vec3 axis=at.subtract(v.world(new Vec3(7.5,5.56,8.5))).normalize();
                if (Math.abs(relative.dot(axis))>1.7 || Math.abs(relative.cross(axis).y)>1.65) {
                    reason="behind"; continue;
                }
            }
            best=dot;
            chosen=i;
        }
        if (chosen<0 || (v.mask()&(1<<chosen))!=0) {
            p.displayClientMessage(Component.translatable("side.lensouls."+(chosen<0 ? reason : "repeat")),true);
            return true;
        }
        CompoundTag row=bind(p,v);
        int mask=v.mask()|(1<<chosen);
        row.putInt("mask",mask);
        SideProgress.save(p,site,row);
        p.sendSystemMessage(Component.translatable(site.key()+"."+chosen));
        p.displayClientMessage(Component.translatable("side.lensouls.progress",Component.translatable(site.key()),Integer.bitCount(mask)),true);
        if (site==SideSite.SHOP && chosen==0) p.sendSystemMessage(Component.translatable("side.lensouls.switch"));
        sync(p);
        if (mask==7 && (site!=SideSite.SHOP || v.opened() && FlowProgress.hasNode(p,"shade.mirror"))) {
            ChunkPos cp=new ChunkPos(start(v));
            MindWorldUnlockService.markInvestigated(p,new StructureSpotKey(p.level().dimension().location().toString(),cp.x,cp.z,site.id().toString()));
            if (s.shade!=0) s.shade=0;
            SideProgress.finish(p,site);
        }
        return true;
    }

    static void toggle(ServerPlayer p) {
        Session s=session(p);
        long now=p.level().getGameTime();
        if (now<s.cooldown || !p.isAlive() || p.isSpectator() || !FlowProgress.supported(p)) return;
        s.cooldown=now+6;
        if (s.shade==0) {
            if (p.isPassenger() || p.isSleeping() || p.containerMenu!=p.inventoryMenu || p.level().dimension()!=Level.OVERWORLD) return;
            s.shade=1;
        } else {
            p.closeContainer();
            s.shade=0;
        }
        s.shot=null;
        p.sendSystemMessage(Component.translatable(s.shade==0?"side.lensouls.normal":"side.lensouls.shade"));
        sync(p);
    }

    private static void sync(ServerPlayer p) {
        Session s=session(p);
        var view=nearby(p);
        if (view==null) view=new SideWire.View(s.shade,-1,BlockPos.ZERO,Rotation.NONE,0,false);
        if (!view.equals(s.sent)) {
            s.sent=view;
            PacketDistributor.sendToPlayer(p,view);
        }
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.isAlive()) return;
        if (p.level().dimension()!=Level.OVERWORLD || p.isSpectator()) {
            if (LIVE.containsKey(p)) reset(p);
            return;
        }
        if (p.tickCount%10==0 && (shade(p) || FlowProgress.hasNode(p,"a.start") || FlowProgress.hasNode(p,"b.start"))) sync(p);
        var s=LIVE.get(p);
        if (s==null || s.sent==null) return;
        SideWire.View v=s.sent;
        if (s.shade==0 && v.site()==SideSite.SHOP && (v.mask()&1)!=0 && p.tickCount%90==0)
            p.displayClientMessage(Component.translatable("side.lensouls.switch"),true);
        if (s.shade!=0 && p.tickCount%50==0) p.displayClientMessage(Component.translatable(s.shade==1?"side.lensouls.shade":"side.lensouls.mirror"),true);
        if (v.site()==SideSite.TEMPLE && v.mask()==7 && FlowProgress.hasNode(p,"b.temple")
                && p.position().distanceToSqr(v.point(2).subtract(0,1.56,0))<2.56) {
            if (p.isShiftKeyDown() && !p.isPassenger()) {
                s.shade=0;
                DarkforceArena.enter(p,BlockPos.containing(v.world(new Vec3(7.5,4,9.5))));
            } else if (p.tickCount%10==0) p.displayClientMessage(Component.translatable("side.lensouls.gate"),true);
        }
    }

    private static void reset(ServerPlayer p) {
        LIVE.remove(p);
        PacketDistributor.sendToPlayer(p,new SideWire.View(0,-1,BlockPos.ZERO,Rotation.NONE,0,false));
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) reset(p);
    }
    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) { LIVE.remove(p); SideLocator.stop(p); }
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) reset(p);
    }

    @SubscribeEvent public static void attack(AttackEntityEvent e) { if (shade(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void mine(BlockEvent.BreakEvent e) { if (shade(e.getPlayer())) e.setCanceled(true); }
    @SubscribeEvent public static void place(BlockEvent.EntityPlaceEvent e) { if (shade(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void interact(PlayerInteractEvent.EntityInteract e) { if (shade(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void interactAt(PlayerInteractEvent.EntityInteractSpecific e) { if (shade(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void item(PlayerInteractEvent.RightClickItem e) {
        if (shade(e.getEntity()) && !CameraAbilityRules.isFilmCamera(e.getItemStack())) e.setCanceled(true);
    }
    @SubscribeEvent public static void block(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !shade(p)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.PASS);
        SideWire.View v=nearby(p);
        if (!e.getItemStack().isEmpty() || v==null || v.site()!=SideSite.SHOP || v.shade()!=2 || v.opened()) return;
        Vec3 at=v.point(1);
        if (Vec3.atCenterOf(e.getPos()).distanceToSqr(at)>1.8 || p.getEyePosition().distanceToSqr(at)>25
                || !visible(p,p.getEyePosition(),at) || p.getLookAngle().dot(at.subtract(p.getEyePosition()).normalize())<.94) return;
        // The teaching box contains a fixed lid insert. It has no transferable inventory.
        var contents=new net.minecraft.world.SimpleContainer(9);
        ItemStack film=new ItemStack(net.minecraft.world.item.Items.BLACK_STAINED_GLASS_PANE);
        film.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.translatable("side.lensouls.lid"));
        contents.setItem(4,film);
        var menu=new SimpleMenuProvider((id,inv,user)->new ChestMenu(MenuType.GENERIC_9x1,id,inv,contents,1) {
            @Override public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player,int slot) { return ItemStack.EMPTY; }
            @Override public void clicked(int slot,int button,net.minecraft.world.inventory.ClickType type,net.minecraft.world.entity.player.Player player) {}
        },Component.translatable("side.lensouls.lid"));
        if (p.openMenu(menu).isEmpty()) return;
        CompoundTag row=bind(p,v);
        row.putBoolean("opened",true);
        SideProgress.save(p,v.site(),row);
        e.setCancellationResult(InteractionResult.SUCCESS);
        sync(p);
    }
}
