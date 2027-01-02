package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.mindworld.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Only authorize the single candidate actually being checked. Never force terrain or FULL chunks. */
@EventBusSubscriber(modid="lensouls")
public final class SideLocator {
    private static final Map<UUID,SideLocator> ACTIVE=new LinkedHashMap<>();
    private static final String[] ARROWS={"↑","↗","→","↘","↓","↙","←","↖"};
    private final SideSite site;
    private final Structure structure;
    private final ArrayDeque<ChunkPos> queue=new ArrayDeque<>();
    private ChunkPos pending;
    private CompletableFuture<ChunkResult<ChunkAccess>> future;
    private BlockPos destination;
    private long deadline;
    private static int turn;

    private SideLocator(ServerPlayer p,SideSite site) {
        this.site=site;
        var level=p.serverLevel();
        var registry=level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        structure=registry.get(site.id());
        if (structure==null) return;
        var saved=SideProgress.read(p,site);
        if (saved.contains("start")) {
            queue.add(new ChunkPos(saved.getLong("start")));
            return;
        }
        var state=level.getChunkSource().getGeneratorState();
        ChunkPos center=p.chunkPosition();
        for (var placement:state.getPlacementsForStructure(registry.wrapAsHolder(structure))) {
            if (!(placement instanceof RandomSpreadStructurePlacement grid)) continue;
            List<ChunkPos> candidates=new ArrayList<>();
            for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++) {
                ChunkPos at=grid.getPotentialStructureChunk(level.getSeed(),center.x+x*grid.spacing(),center.z+z*grid.spacing());
                if (level.getWorldBorder().isWithinBounds(at) && (!saved.contains("avoid") || saved.getLong("avoid")!=at.toLong())) candidates.add(at);
            }
            candidates.sort(Comparator.comparingDouble(c->c.getMiddleBlockPosition(0).distSqr(center.getMiddleBlockPosition(0))));
            queue.addAll(candidates);
        }
    }

    static void begin(ServerPlayer p,SideSite site) {
        if (!site.allowed(p)) return;
        if (p.level().dimension()!=Level.OVERWORLD) {
            p.sendSystemMessage(Component.translatable("side.lensouls.overworld"));
            return;
        }
        var old=ACTIVE.get(p.getUUID());
        if (old==null || old.site!=site) {
            ACTIVE.put(p.getUUID(),new SideLocator(p,site));
            refresh(p);
        }
        p.sendSystemMessage(Component.translatable("side.lensouls.search",Component.translatable(site.key())));
    }

    private static void refresh(ServerPlayer p) {
        if (MindWorldFeatureGate.isEnabled()) MindWorldRuntime.publishAllDimensions(p.server);
    }

    public static Map<PermissionSnapshot.ChunkKey,List<PermissionSnapshot.RemoteChunkGrant>> grants(ServerLevel level) {
        if (level.dimension()!=Level.OVERWORLD) return Map.of();
        var result=new HashMap<PermissionSnapshot.ChunkKey,List<PermissionSnapshot.RemoteChunkGrant>>();
        for (var entry:ACTIVE.entrySet()) {
            SideLocator search=entry.getValue();
            ChunkPos pos=search.pending;
            if (pos==null) continue;
            var player=level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player==null || player.level()!=level || !search.site.allowed(player)) continue;
            result.computeIfAbsent(new PermissionSnapshot.ChunkKey(pos.x,pos.z),k->new ArrayList<>())
                .add(new PermissionSnapshot.RemoteChunkGrant(0,search.deadline,pos.toLong(),pos.x,pos.z,
                        entry.getKey(),Set.of(search.site.id().toString())));
        }
        return result;
    }

    static void stop(ServerPlayer p) {
        if (ACTIVE.remove(p.getUUID())!=null) refresh(p);
    }

    @SubscribeEvent public static void clear(ServerStoppedEvent event) { ACTIVE.clear(); }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        var server=event.getServer();
        int tick=server.getTickCount();
        boolean dirty=false;
        int busy=0;
        List<ServerPlayer> ready=new ArrayList<>();
        var it=ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            var entry=it.next();
            var p=server.getPlayerList().getPlayer(entry.getKey());
            SideLocator q=entry.getValue();
            if (p==null || p.level().dimension()!=Level.OVERWORLD || !p.isAlive() || !q.site.allowed(p)
                    || (q.site!=SideSite.TEMPLE && FlowProgress.hasNode(p,q.site.node))) {
                it.remove();
                dirty=true;
                continue;
            }
            if (q.pending!=null) {
                if (!q.future.isDone() && tick<q.deadline) { busy++; continue; }
                if (q.future.isDone() && !q.future.isCompletedExceptionally()) {
                    var chunk=q.future.join().orElse(null);
                    var start=chunk==null ? null : chunk.getStartForStructure(q.structure);
                    if (start!=null && start.isValid() && start.getPieces().getFirst() instanceof SideStructure.Piece piece) {
                        Vec3 point=q.site.world(Vec3.atLowerCornerOf(piece.templatePosition()),piece.getRotation(),
                                new Vec3(q.site.width*.5,q.site.buried+1,0.5));
                        q.destination=BlockPos.containing(point);
                        p.sendSystemMessage(Component.translatable("side.lensouls.found",Component.translatable(q.site.key()),q.destination.toShortString()));
                    }
                }
                q.pending=null;
                q.future=null;
                dirty=true;
            }
            if (q.destination!=null) {
                double dx=q.destination.getX()+.5-p.getX(),dz=q.destination.getZ()+.5-p.getZ();
                int distance=(int)Math.hypot(dx,dz);
                if (distance<9) { it.remove(); continue; }
                if (tick%20==0) {
                    double angle=Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx,dz))-p.getYRot());
                    p.displayClientMessage(Component.translatable("side.lensouls.direction",
                            ARROWS[Math.floorMod((int)Math.round(angle/45),8)],Component.translatable(q.site.key()),distance),true);
                }
            } else if (q.queue.isEmpty()) {
                p.sendSystemMessage(Component.translatable("side.lensouls.not_found"));
                it.remove();
            } else ready.add(p);
        }
        if (busy<2 && !ready.isEmpty() && tick%2==0) {
            ServerPlayer p=ready.get(Math.floorMod(turn++,ready.size()));
            SideLocator q=ACTIVE.get(p.getUUID());
            q.pending=q.queue.removeFirst();
            q.deadline=tick+200;
            refresh(p);
            q.future=p.serverLevel().getChunkSource().getChunkFuture(q.pending.x,q.pending.z,ChunkStatus.STRUCTURE_STARTS,true);
        } else if (dirty && MindWorldFeatureGate.isEnabled()) MindWorldRuntime.publishAllDimensions(server);
    }
}
