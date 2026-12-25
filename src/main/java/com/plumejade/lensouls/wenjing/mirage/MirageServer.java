package com.plumejade.lensouls.wenjing.mirage;

import com.plumejade.lensouls.wenjing.entity.*;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.MinecraftServer;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

import static com.plumejade.lensouls.wenjing.mirage.Mirage.*;

/** All mutations run on the server thread. Never change dimensions inside the travel event. */
public final class MirageServer {
    private MirageServer() {}
    private static final Map<UUID,Run> runs=new HashMap<>();
    private static final Set<UUID> pending=new HashSet<>();
    private static final String ACTOR="lensouls_mirage_actor";
    private static int serial;
    private static final TicketType<UUID> STAGE = TicketType.create("lensouls_mirage", UUID::compareTo);
    // An integrated server stops ticking on pause. Only the client marks these intervals.
    private static volatile long paused, pauseStart;
    public static void pause(boolean value) {
        if(value && pauseStart==0) pauseStart=System.nanoTime();
        if(!value && pauseStart!=0) { paused+=System.nanoTime()-pauseStart; pauseStart=0; }
    }
    private static long clock(MinecraftServer server) {
        long start=pauseStart;
        return server.isDedicatedServer()?System.nanoTime():(start==0?System.nanoTime():start)-paused;
    }
    private static BlockPos safeDoor(ServerPlayer p) {
        BlockPos door=p.blockPosition();
        for(BlockPos at:BlockPos.spiralAround(door,6,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)) {
            for(int dy=0;dy<=2;dy++) {
                BlockPos q=at.above(dy);
                if(p.level().getBlockState(q).isAir() && p.level().getBlockState(q.above()).isAir()
                        && p.level().getBlockState(q.below()).blocksMotion()) return q.immutable();
            }
        }
        return p.serverLevel().getSharedSpawnPos();
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void travel(EntityTravelToDimensionEvent e) {
        if(!(e.getEntity() instanceof ServerPlayer p) || !Level.END.equals(e.getDimension())
            || Level.END.equals(p.level().dimension()) || p.isSpectator()) return;
        ServerLevel target=p.server.getLevel(KEY);
        if(target==null) {LenSouls.LOGGER.warn("Awakening mirage unavailable, allowing End travel");return;}
        MirageLedger ledger=MirageLedger.get(p);
        CompoundTag row=ledger.recordFor(p);
        if(row.getBoolean("won") || row.getBoolean("entered")) return;
        if(!row.getBoolean("started")) {
            var old=p.server.getAdvancements().get(ResourceLocation.withDefaultNamespace("end/root"));
            if(old!=null && p.getAdvancements().getOrStartProgress(old).isDone()) {
                row.putBoolean("won",true); ledger.setDirty(); return;
            }
        }
        if(row.getInt("slot")>=29000) return;
        e.setCanceled(true);
        if(!in(p.level()) && pending.add(p.getUUID())) {
            row.putString("source",p.level().dimension().location().toString());
            row.putLong("door",safeDoor(p).asLong());
            ledger.setDirty();
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        for(ServerPlayer p:event.getServer().getPlayerList().getPlayers()) {
            UUID id=p.getUUID();
            if(!p.isAlive()) {pending.remove(id);remove(id);continue;}
            boolean enter=pending.remove(id);
            Run run=runs.get(id);
            if(run!=null && (run.player!=p || !in(p.level()))) { remove(id); run=null; }
            if(p.isSpectator()) { if(run!=null) remove(id); continue; }
            if(run==null && (enter || in(p.level()))) {
                ServerLevel level=p.server.getLevel(KEY);
                if(level==null) continue;
                run=new Run(p,level);
                try {
                    if(!run.arrive()) { run.recover();continue; }
                } catch(RuntimeException ex) {
                    LenSouls.LOGGER.error("Cannot prepare mirage for {}", id, ex);
                    run.clean(true);run.recover();continue;
                }
                runs.put(id,run);
                run.sync();
            }
            if(run!=null) run.tick();
        }
    }

    /** Restart only this player. The normal server tick creates a fresh run if already inside. */
    public static boolean reset(ServerPlayer player) {
        UUID id = player.getUUID();
        pending.remove(id);
        remove(id);
        MirageLedger ledger = MirageLedger.get(player);
        CompoundTag row = ledger.recordFor(player);
        // Keep the assigned lane and safe return point. An explicit replay must override
        // legacy End advancement migration without revoking any vanilla advancement.
        for (String key : List.of("memory", "fold", "hall", "page", "viewed", "won", "entered")) {
            row.remove(key);
        }
        row.putBoolean("started", true);
        boolean inside = in(player.level());
        row.putBoolean("inside", inside && !player.isSpectator());
        ledger.setDirty();
        return inside && player.isAlive() && !player.isSpectator();
    }

    public static void open(ServerPlayer p,MirageGuide guide) {
        Run r=runs.get(p.getUUID());
        if(r==null || r.guide!=guide || r.stage!=HALL || !r.canTalk()) return;
        r.stand=p.position();
        r.page=Mth.clamp(r.row.getInt("page"),0,END_PAGE);
        r.change(TALK);
    }
    public static void input(ServerPlayer p,MirageWire.Input msg) {
        Run r=runs.get(p.getUUID());
        if(r==null || r.player!=p || r.stage!=TALK || r.token!=msg.serial() || !r.canTalk()) return;
        if(msg.action()==CLOSE){r.change(HALL);return;}
        if(msg.page()!=r.page) return;
        if(msg.action()==RETRY && r.row.getBoolean("viewed")) { r.battle();return; }
        if(msg.action()!=NEXT) return;
        if(r.page==REPLY && r.seconds<1.3) {r.sync();return;}
        if (r.page == END_PAGE) {
            r.place(CENTRE - 2.6, -4);
            r.change(INTRO);
        } else {
            r.row.putInt("page",++r.page);
            r.ledger.setDirty();
            r.change(TALK);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if(e.getEntity() instanceof ServerPlayer p){pending.remove(p.getUUID());remove(p.getUUID());}
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if(e.getEntity() instanceof ServerPlayer p && !p.isSpectator() && !p.server.isHardcore()
            && MirageLedger.get(p).recordFor(p).getBoolean("inside")) pending.add(p.getUUID());
    }
    @SubscribeEvent public static void changed(PlayerEvent.PlayerChangedDimensionEvent e) {
        if(e.getEntity() instanceof ServerPlayer p && !KEY.equals(e.getTo()) &&
                (KEY.equals(e.getFrom()) || Level.END.equals(e.getTo()))) {
            pending.remove(p.getUUID());
            remove(p.getUUID());
            MirageLedger d=MirageLedger.get(p); CompoundTag row=d.recordFor(p);
            row.putBoolean("inside",false);
            if(Level.END.equals(e.getTo())) row.putBoolean("entered",true);
            d.setDirty();
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){runs.clear();pending.clear();}
    private static void remove(UUID id) {
        Run r=runs.remove(id);
        if(r!=null) r.clean(true);
    }
    // Called only after LivingEntity.die accepted the death, never for unload or cancelled death events.
    public static void defeated(WenJingEntity boss) {
        if(!in(boss.level())) return;
        for(Run r:runs.values()) if(r.boss==boss && r.stage==FIGHT) {r.win();break;}
    }
    @SubscribeEvent public static void protect(LivingIncomingDamageEvent e) {
        if(!in(e.getEntity().level()) || e.getEntity().level().isClientSide) return;
        Entity source=e.getSource().getEntity();
        if(e.getEntity() instanceof ServerPlayer p) {
            Run r=runs.get(p.getUUID());
            if(r==null) return;
            if(source instanceof ServerPlayer other && other!=p ||
                source instanceof WenJingEntity boss && boss!=r.boss ||
                source!=null && owner(source)!=null && (r.boss==null || !sameBattle(r.boss,source))) {
                e.setCanceled(true);return;
            }
            if(!r.live() && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY))
                e.setCanceled(true);
        } else if(source instanceof ServerPlayer p && (e.getEntity() instanceof WenJingEntity || owner(e.getEntity())!=null)) {
            Run r=runs.get(p.getUUID());
            if(r==null || r.boss==null || (r.boss!=e.getEntity() && !sameBattle(r.boss,e.getEntity()))) e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void target(LivingChangeTargetEvent e) {
        if(!in(e.getEntity().level()) || e.getEntity().level().isClientSide || e.getNewAboutToBeSetTarget()==null) return;
        for(Run r:runs.values()) if(r.boss!=null && (e.getEntity()==r.boss || sameBattle(r.boss,e.getEntity()))) {
            if(e.getNewAboutToBeSetTarget()!=r.player) e.setNewAboutToBeSetTarget(r.player);
            return;
        }
    }
    @SubscribeEvent public static void noBlocks(BlockEvent.EntityPlaceEvent e) {
        if(e.getEntity() instanceof net.minecraft.world.entity.player.Player p && in(p.level())) e.setCanceled(true);
    }
    @SubscribeEvent public static void noBreak(BlockEvent.BreakEvent e) {
        if(in(e.getPlayer().level())) e.setCanceled(true);
    }
    @SubscribeEvent public static void noItems(PlayerInteractEvent.RightClickItem e) {
        if(e.getEntity() instanceof ServerPlayer p && locked(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void noAttack(AttackEntityEvent e) {
        if(e.getEntity() instanceof ServerPlayer p && locked(p)) e.setCanceled(true);
    }
    private static boolean locked(ServerPlayer p) {
        Run r=runs.get(p.getUUID());
        return r!=null && (r.stage==TALK || r.stage==INTRO);
    }
    @SubscribeEvent public static void pearl(EntityTeleportEvent.EnderPearl e) {
        if(in(e.getEntity().level())) e.setCanceled(true);
    }
    @SubscribeEvent public static void fruit(EntityTeleportEvent.ChorusFruit e) {
        if(in(e.getEntity().level())) e.setCanceled(true);
    }
    private static UUID owner(Entity e) {
        return switch(e) {
            case WenJingDroneEntity drone -> drone.mirageOwnerId();
            case PhantomWolfEntity wolf -> wolf.mirageOwnerId();
            case WenJingHazardEntity hazard -> hazard.mirageOwnerId();
            case WenJingBoltEntity bolt -> bolt.mirageOwnerId();
            case WenJingBarrageEntity barrage -> barrage.mirageOwnerId();
            default -> null;
        };
    }
    public static boolean sameBattle(WenJingEntity boss,Entity e) {
        return !in(boss.level()) || boss.getUUID().equals(owner(e));
    }
    @SubscribeEvent public static void stale(EntityJoinLevelEvent e) {
        if(!in(e.getLevel()) || e.getLevel().isClientSide) return;
        Entity entity=e.getEntity();
        if(e.loadedFromDisk() && entity.getTags().contains(ACTOR)) {e.setCanceled(true);return;}
        UUID parent=owner(entity);
        if(parent!=null) for(Run r:runs.values()) if(r.boss!=null && parent.equals(r.boss.getUUID())) {
            if(r.stage!=FIGHT) e.setCanceled(true);
            else {entity.addTag(ACTOR);r.children.add(entity);}
            break;
        }
    }
    /** The cinematic boss has a readable opening before its normal scheduler can start. */
    public static boolean waiting(WenJingEntity entity) {
        if(!in(entity.level()) || !entity.getTags().contains(ACTOR)) return false;
        for(Run r:runs.values()) if(r.boss==entity) return !r.live();
        return false;
    }

    private static final class Run {
        final ServerPlayer player;
        final ServerLevel world;
        final MirageLedger ledger;
        final CompoundTag row;
        final int origin;
        int token,stage,memory,page,phase=1,age,delay;
        long stamp;
        double seconds,warning=-1;
        boolean moved,startedVolley,gateArmed,restoreFlight;
        double lastX,lastZ;
        void releaseFlight(){
            if(restoreFlight && player.getAbilities().mayfly && player.isAlive()) {
                player.getAbilities().flying=true;
                player.onUpdateAbilities();
            }
            restoreFlight=false;
        }
        ChunkPos ticket;
        final Set<Entity> children=new HashSet<>();
        boolean live(){return stage==FIGHT && warning>=0 && seconds>=Math.max(0.35,warning+.20);}
        void reserve(double z) {
            ChunkPos next=new ChunkPos(BlockPos.containing(x(),64,z));
            if(next.equals(ticket)) return;
            release();
            ticket=next;
            world.getChunkSource().addRegionTicket(STAGE,ticket,4,player.getUUID());
        }
        void release(){
            if(ticket!=null) world.getChunkSource().removeRegionTicket(STAGE,ticket,4,player.getUUID());
            ticket=null;
        }
        void recover(){
            if(!row.contains("door")) return;
            BlockPos door=BlockPos.of(row.getLong("door"));
            for(ServerLevel back:player.server.getAllLevels()) if(back.dimension().location().toString().equals(row.getString("source"))) {
                player.teleportTo(back,door.getX()+.5,door.getY(),door.getZ()+.5,player.getYRot(),0);
                if(player.level()==back){row.putBoolean("inside",false);ledger.setDirty();}
                break;
            }
        }

        Vec3 stand;
        MirageGuide guide;
        WenJingEntity boss;

        Run(ServerPlayer p,ServerLevel level) {
            player=p;world=level;ledger=MirageLedger.get(p);row=ledger.recordFor(p);
            origin=row.getInt("slot")*SPACING;
            memory=Mth.clamp(row.getInt("memory"),0,MARKS.length);
            stage=row.getBoolean("won")?EXIT:row.getBoolean("hall")?HALL:row.getBoolean("fold")?FOLD:ROAD;
            token=++serial;
        }
        double x(){return origin+.5;}
        boolean arrive(){
            double z=switch(stage){
                case ROAD -> memory==0?.5:MARKS[memory-1]+2;
                case FOLD -> 182;
                case HALL -> READY;
                default -> CENTRE;
            };
            player.stopRiding();
            world.getChunkAt(BlockPos.containing(x(),FLOOR,z));
            if(!in(player.level())) player.teleportTo(world,x(),FLOOR,z,0,0);
            else place(z,0);
            if(player.level()!=world) return false;
            if(stage==FOLD) {moved=true;seconds=2.5;}
            if(stage>=HALL) reserve(CENTRE);
            lastX=player.getX();lastZ=player.getZ();
            player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;
            row.putBoolean("started",true); row.putBoolean("inside",true);ledger.setDirty();
            if(stage==HALL) spawnGuide();
            stamp=clock(player.server);return true;
        }
        void place(double z,float pitch) {
            player.stopRiding();
            player.teleportTo(world,x(),FLOOR,z,0,pitch);
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance=0;
        }
        void sync(){
            Entity actor=boss!=null?boss:guide;
            PacketDistributor.sendToPlayer(player,new MirageWire.State(token,stage,origin,memory,page,
                actor==null?-1:actor.getId(),phase,row.getBoolean("viewed"),seconds));
        }
        void change(int next) {
            token=++serial;stage=next;age=0;seconds=0;stamp=clock(player.server);sync();
        }
        boolean canTalk(){
            return guide!=null && guide.isAlive() && player.isAlive() && player.level()==world &&
                player.canInteractWithEntity(guide,1.0);
        }
        void spawnGuide() {
            if(guide!=null && !guide.isRemoved()) return;
            var npc=new MirageGuide(GUIDE.get(),world);
            npc.moveTo(x(),FLOOR,CENTRE,180,0);
            npc.yBodyRot=180;npc.setYHeadRot(180);
            if(world.addFreshEntity(npc)) guide=npc;
        }
        void battle(){
            var b=new WenJingEntity(WenJingEntities.WEN_JING.get(),world);
            b.addTag(ACTOR);b.moveTo(x(),FLOOR,CENTRE,180,0);b.yBodyRot=180;b.yBodyRotO=180;b.setYHeadRot(180);b.yHeadRotO=180;
            b.setPersistenceRequired();b.setTarget(player);
            if(!world.addFreshEntity(b)) {spawnGuide();place(READY,-4);change(HALL);return;}
            boss=b;warning=-1;startedVolley=false;
            if(guide!=null) guide.discard();
            guide=null;
            row.putBoolean("viewed",true);row.putInt("page",0);ledger.setDirty();
            if(player.distanceToSqr(x(),FLOOR,READY)>0.04) place(READY,-4);
            phase=1;change(FIGHT);
        }
        void win(){
            row.putBoolean("won",true);ledger.setDirty();
            clean(false);change(POEM);
        }
        void clean(boolean actors){
            if(actors){
                if(guide!=null) guide.discard();
                if(boss!=null && !boss.isRemoved()) boss.discard();
                guide=null;boss=null;
            }
            for(Entity child:children) if(!child.isRemoved()) child.discard();
            children.clear();
            if(actors) {release();releaseFlight();}
        }
        void tick(){
            long now=clock(player.server);
            double delta=(now-stamp)*1e-9;stamp=now;
            seconds+=Math.max(0,delta);
            ++age;
            if(stage<FIGHT){
                if(player.isFallFlying()) player.stopFallFlying();
                if(player.getAbilities().flying){
                    restoreFlight=true;player.getAbilities().flying=false;player.onUpdateAbilities();
                }
            } else releaseFlight();
            if(age%20==0) { children.removeIf(Entity::isRemoved);sync(); }
            if(delay>0) --delay;
            if(stage==ROAD){
                // Smooth uninterrupted forward progression (no invisible forward wall snags!)
                double z=player.getZ();
                while(memory<MARKS.length && Math.max(lastZ,z)>=MARKS[memory]-11) {
                    row.putInt("memory",++memory);ledger.setDirty();sync();
                }
                limit(-7.5,7.5,0,182,90);
                lastZ=player.getZ();
                if(player.getZ()>=180) {
                    if(memory<MARKS.length){memory=MARKS.length;row.putInt("memory",memory);}
                    reserve(CENTRE);
                    row.putBoolean("fold",true);ledger.setDirty();change(FOLD);
                }
            } else if(stage==FOLD){
                // 100% seamless continuous walk from z=180 -> z=235 (ZERO teleport, ZERO freeze!)
                double minBack=Math.max(180.0, Math.min(234.0, lastZ-6.0));
                limit(-6.5,6.5,minBack,237,90);
                lastZ=Math.max(lastZ,player.getZ());
                if(player.getZ()>=202) spawnGuide();
                if(player.getZ()>=235){
                    row.putBoolean("hall",true);ledger.setDirty();
                    spawnGuide();change(HALL);
                }
            } else if(stage==HALL){
                limit(-18,18,234,292,92);
                if(guide==null || guide.isRemoved()) {if(age%20==0){spawnGuide();sync();}}
                else if(guide.distanceToSqr(player)<256) {
                    float aim=(float)Math.toDegrees(Math.atan2(x()-player.getX(),player.getZ()-CENTRE));
                    guide.setYHeadRot(Mth.approachDegrees(guide.getYHeadRot(),aim,7));
                    guide.setYRot(Mth.approachDegrees(guide.getYRot(),aim,2));
                    guide.yBodyRot=guide.getYRot();
                }
            } else if(stage==TALK || stage==INTRO){
                Vec3 pos;
                if (stage == TALK) {
                    pos = stand;
                } else if (seconds < 0.35) {
                    pos = new Vec3(x(), 64, CENTRE - 2.6);
                } else {
                    pos = new Vec3(x(), 64, READY);
                }
                if(player.distanceToSqr(pos)>.01) player.teleportTo(pos.x,pos.y,pos.z);
                player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;
                if(guide==null || guide.isRemoved() || (stage==TALK && (!canTalk() || seconds>300))) {
                    spawnGuide();change(HALL);return;
                }
                if(stage==INTRO){
                    guide.setYRot(180);guide.yBodyRot=180;guide.setYHeadRot(180);
                    if(seconds>=INTRO_SECONDS) battle();
                }
            } else {
                circle();
                if(stage==FIGHT) {
                    if(boss==null || boss.isRemoved()) {clean(true);reserve(CENTRE);place(READY,-4);spawnGuide();change(HALL);return;}
                    if(warning<0 && seconds>=.12) {
                        warning=seconds;
                        boss.faceEntity(player,180);
                        if(!boss.isTransitioning()) boss.setActiveAction("gun_burst");
                        WenJingEntity.broadcastVfx(world,WenJingVfxKind.AFTERIMAGE_AIM_LINE,
                            boss.position().add(0,1.55,0),player.getEyePosition(),.7f,0x00E4FF,15,boss.getId());
                    }
                    if(live() && !startedVolley) {startedVolley=true;boss.mirageOpeningVolley(player);}
                    if(phase!=boss.getPhase()){phase=boss.getPhase();sync();}
                    if(Math.hypot(boss.getX()-x(),boss.getZ()-CENTRE)>50 || boss.getY()<63 || boss.getY()>132)
                        boss.teleportTo(x(),67,CENTRE);
                } else if(stage==POEM && seconds>=OPEN_SECONDS) {
                    lastX=player.getX();lastZ=player.getZ();
                    gateArmed=Math.abs(lastZ-GATE)>.65 || Math.abs(lastX-x())>1.65;
                    change(EXIT);
                } else if(stage==EXIT){
                    double z=player.getZ(),dx=player.getX()-x();
                    if(Math.abs(z-GATE)>.65 || Math.abs(dx)>1.65) gateArmed=true;
                    boolean crosses=(lastZ-GATE)*(z-GATE)<0;
                    double u=crosses?(GATE-lastZ)/(z-lastZ):1;
                    double offset=Mth.lerp(u,lastX,player.getX())-x();
                    lastX=player.getX();lastZ=z;
                    if(gateArmed && delay==0 && Math.abs(offset)<=1.42 &&
                        (crosses || Math.abs(z-GATE)<.4) && player.getY()<69) {
                        change(LEAVE);
                    }
                } else if(stage==LEAVE && seconds>=.95){
                    var jump=((EndPortalBlock)Blocks.END_PORTAL).getPortalDestination(world,player,player.blockPosition());
                    if(jump!=null) player.changeDimension(jump);
                    if(player.level()==world) {gateArmed=false;delay=20;change(EXIT);}
                }
            }
        }
        void circle(){
            double dx=player.getX()-x(),dz=player.getZ()-CENTRE;
            double k=48/Math.max(48,Math.hypot(dx,dz));
            bound(x()+dx*k,CENTRE+dz*k,stage==FIGHT?126:93);
        }
        void limit(double left,double right,double near,double far,double top){
            bound(Mth.clamp(player.getX(),x()+left,x()+right),Mth.clamp(player.getZ(),near,far),top);
        }
        void bound(double x,double z,double top){
            double y=Mth.clamp(player.getY(),64,top);
            double dx=player.getX()-x,dz=player.getZ()-z;
            boolean outH=dx*dx+dz*dz>=0.0025;
            boolean outV=Math.abs(player.getY()-y)>=0.05;
            if(!outH && !outV) return;
            player.stopRiding();
            if(outV && !outH) {
                double py=player.getY();
                if(py>top && py-top<=1.5) {
                    // 轻度触顶：软压垂直速度，不发 teleport 包，避免硬拉回手感
                    Vec3 v=player.getDeltaMovement();
                    player.setDeltaMovement(v.x,Math.min(v.y,-0.08),v.z);
                    player.hurtMarked=true;
                    if(stage!=FIGHT) player.fallDistance=0;
                    return;
                }
                // Clamp ONLY Y without zeroing horizontal flight speed (prevents turtle-slow drag near ceiling!)
                player.connection.teleport(0,y,0,0,0,java.util.Set.of(
                        RelativeMovement.X, RelativeMovement.Z, RelativeMovement.Y_ROT, RelativeMovement.X_ROT));
                if(stage!=FIGHT) player.fallDistance=0;
                return;
            }
            Vec3 v=player.getDeltaMovement();
            // Smoothly slide along the boundary without snagging or killing tangential movement
            double lenSq=Math.max(1e-9,dx*dx+dz*dz);
            double outward=Math.max(0,(v.x*dx+v.z*dz)/lenSq);
            double nx=v.x-dx*outward, nz=v.z-dz*outward;
            if(dx*dx+dz*dz>0.04) {
                player.setPos(x,y,z);
                player.connection.teleport(x,y,z,player.getYRot(),player.getXRot());
            } else {
                nx-=dx*0.35; nz-=dz*0.35;
            }
            player.setDeltaMovement(nx,(y>=top && v.y>0 || y<=64 && v.y<0)?0:v.y,nz);
            player.hurtMarked=true;
            if(stage!=FIGHT)player.fallDistance=0;
        }
    }
}
