package com.plumejade.lensouls.negative;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.negative.entity.MisterNegativeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.IdentityHashMap;
import java.util.Map;

import static com.plumejade.lensouls.negative.DarkforceLayout.*;

/** Single shared stage in lensouls:darkforce. No chunk tickets, no boss spawning or move scheduling. */
@EventBusSubscriber(modid = LenSouls.MODID)
public final class DarkforceArena {
    private static final int Y = (int) DarkforceDimension.FLOOR_Y;
    private static final String RETURN = "lensouls.darkforcePreviewReturn";
    private static final AABB RING = new AABB(-RADIUS,Y,-RADIUS,RADIUS+1,Y+HEIGHT,RADIUS+1);
    private static final AABB DOOR = new AABB(-1,Y,GATE,2,Y+4,GATE+1);
    private static final Map<ServerPlayer, DarkforceScene> sent = new IdentityHashMap<>();
    private static final Map<ServerPlayer, Vec3> safe = new IdentityHashMap<>();
    private static boolean ready;
    private static DarkforceScene scene = DarkforceScene.EMPTY;
    private static MisterNegativeEntity actor;

    private DarkforceArena() {}

    private static void initialize(ServerLevel level) {
        if (ready) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        shell((x,h,z) -> {
            pos.set(x,Y+h,z);
            if (level.getBlockState(pos).isAir()) {
                level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
        gate(level, false);
        ready = true;
    }

    private static void gate(ServerLevel level, boolean closed) {
        if (closed) {
            for (ServerPlayer player : level.players()) {
                if (player.getBoundingBox().intersects(DOOR)) {
                    move(player, player.getZ() < GATE + .5 ? 21.5 : 25.5);
                    safe.put(player,player.position());
                }
            }
        }
        for (int x=-1; x<=1; x++) for (int h=0; h<4; h++) {
            BlockPos pos = new BlockPos(x,Y+h,GATE);
            var current = level.getBlockState(pos);
            if (closed ? current.isAir() : current.is(Blocks.BARRIER)) {
                level.setBlock(pos, (closed ? Blocks.BARRIER : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void move(ServerPlayer player, double z) {
        player.teleportTo(.5,Y,z);
        stop(player);
    }

    private static void stop(ServerPlayer player) {
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.fallDistance = 0;
    }

    private static void trackActor(ServerLevel level) {
        if (actor != null && (!actor.isAlive() || actor.level() != level || !RING.intersects(actor.getBoundingBox()))) {
            actor = null;
            if (scene.locked()) gate(level,false);
            scene = DarkforceScene.EMPTY;
        }
        if (actor == null && level.getGameTime() % 5 == 0) {
            var bosses = level.getEntitiesOfClass(MisterNegativeEntity.class, RING, MisterNegativeEntity::isAlive);
            if (!bosses.isEmpty()) actor = bosses.getFirst();
        }
        if (actor == null) return;
        var state = actor.getEncounterState();
        boolean locked = switch (state) {
            case INTRO, FIGHT_P1, PHASE_TRANSITION, FIGHT_P2, FINALE -> true;
            default -> false;
        };
        long start = scene.actor() == actor.getId() ? scene.start() : DarkforceScene.FIRST;
        // Consume the boss clock when available. The current placeholder can also cross half HP in IDLE.
        if (state == MisterNegativeEntity.EncounterState.RETREAT) {
            start = DarkforceScene.FIRST;
        } else if (start == DarkforceScene.FIRST) {
            if (state == MisterNegativeEntity.EncounterState.PHASE_TRANSITION) {
                start = level.getGameTime() - actor.getMoveTick();
            } else if (state == MisterNegativeEntity.EncounterState.FIGHT_P2 ||
                    actor.getPhase() == MisterNegativeEntity.Phase.PHASE_2_DEVELOP) {
                start = DarkforceScene.SECOND;
            } else if (actor.getHealth() <= actor.getMaxHealth() * .5f) {
                start = level.getGameTime();
            }
        }
        if (scene.locked() != locked) gate(level,locked);
        if (scene.start() != start || scene.actor() != actor.getId() || scene.locked() != locked) {
            scene = new DarkforceScene(start,locked,actor.getId());
        }
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !DarkforceDimension.in(level)) return;
        if (level.players().isEmpty()) {
            if (scene.locked()) gate(level,false);
            if (actor != null || scene != DarkforceScene.EMPTY || !sent.isEmpty()) clear();
            return;
        }
        initialize(level);
        trackActor(level);
        sent.keySet().retainAll(level.players());
        safe.keySet().retainAll(level.players());
        for (ServerPlayer player : level.players()) {
            if (sent.get(player) != scene) {
                PacketDistributor.sendToPlayer(player,scene);
                sent.put(player,scene);
            }
            if (player.isSpectator() || !player.isAlive()) {
                safe.remove(player);
                continue;
            }
            int x = player.getBlockX(), z = player.getBlockZ(), h = player.getBlockY()-Y;
            Vec3 last = safe.get(player);
            boolean forbidden = scene.locked() && last != null && RING.contains(last) != arena(x,z);
            if (forbidden || !footprint(x,z) || h < 0 || h >= HEIGHT ||
                    (z == GATE && (scene.locked() || !door(x,h,z)))) {
                if (last != null) {
                    player.teleportTo(last.x,last.y,last.z);
                    stop(player);
                } else move(player,HALL_Z+.5);
            } else if (player.onGround() && h == 0 && !player.getBoundingBox().intersects(DOOR) && z != GATE) {
                safe.put(player,player.position());
            }
        }
    }

    private static void clear() {
        actor = null;
        scene = DarkforceScene.EMPTY;
        sent.clear();
        safe.clear();
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        clear();
        ready = false;
    }

    @SubscribeEvent
    public static void place(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && DarkforceDimension.in(level)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void destroy(BlockEvent.BreakEvent event) {
        if (DarkforceDimension.in(event.getPlayer().level())) event.setCanceled(true);
    }

    private static final String SIDE_RETURN = "lensouls.templeReturn";

    public static void enter(ServerPlayer player,BlockPos door) {
        if (!com.plumejade.lensouls.flow.FlowProgress.hasNode(player,"b.temple")
                || player.level().dimension()!=net.minecraft.world.level.Level.OVERWORLD || player.isSpectator()) return;
        ServerLevel target=player.server.getLevel(DarkforceDimension.KEY);
        if (target==null) return;
        CompoundTag back=new CompoundTag();
        back.putLong("door",door.asLong());
        back.putFloat("yaw",player.getYRot()+180);
        initialize(target);
        player.teleportTo(target,.5,Y,HALL_Z+.5,180,0);
        if (player.level()!=target) return;
        stop(player);
        player.getPersistentData().put(SIDE_RETURN,back);
        com.plumejade.lensouls.flow.FlowProgress.completeNode(player,"b.enter");
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("side.lensouls.return"));
    }

    private static int returnFromHall(ServerPlayer player) {
        if (!DarkforceDimension.in(player.level()) || !player.getPersistentData().contains(SIDE_RETURN)
                || player.getZ()<HALL_Z-HALL_D) return 0;
        CompoundTag back=player.getPersistentData().getCompound(SIDE_RETURN);
        ServerLevel world=player.server.overworld();
        BlockPos door=BlockPos.of(back.getLong("door"));
        BlockPos safePos=null;
        for (BlockPos check:BlockPos.withinManhattan(door,3,2,3)) {
            if (world.getWorldBorder().isWithinBounds(check)
                    && world.getBlockState(check.below()).isFaceSturdy(world,check.below(),net.minecraft.core.Direction.UP)
                    && world.getBlockState(check).isAir() && world.getBlockState(check.above()).isAir()) {
                safePos=check.immutable();
                break;
            }
        }
        if (safePos==null) safePos=world.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                world.getSharedSpawnPos());
        player.teleportTo(world,safePos.getX()+.5,safePos.getY(),safePos.getZ()+.5,back.getFloat("yaw"),0);
        if (player.level()!=world) return 0;
        player.getPersistentData().remove(SIDE_RETURN);
        stop(player);
        return 1;
    }

    @SubscribeEvent
    public static void returnGate(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && DarkforceDimension.in(p.level()) && p.isAlive()
                && p.getZ()>HALL_Z+3 && Math.abs(p.getX()-.5)<2 && p.getPersistentData().contains(SIDE_RETURN)) {
            if (p.isShiftKeyDown()) returnFromHall(p);
            else if (p.tickCount%15==0) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("side.lensouls.return"),true);
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lensouls_flow").then(Commands.literal("return")
                .executes(ctx->returnFromHall(ctx.getSource().getPlayerOrException()))));
        var root = Commands.literal("lensouls_darkforce").requires(s -> s.hasPermission(2));
        for (String action : new String[]{"enter","return","p1","transition","p2"}) {
            root.then(Commands.literal(action).executes(c -> preview(c.getSource().getPlayerOrException(), action)));
        }
        event.getDispatcher().register(root);
    }

    private static int preview(ServerPlayer player, String action) {
        ServerLevel level = player.serverLevel();
        var server = level.getServer();
        var data = player.getPersistentData();
        if (action.equals("enter")) {
            ServerLevel target = server.getLevel(DarkforceDimension.KEY);
            if (target == null || DarkforceDimension.in(level)) return 0;
            CompoundTag origin = new CompoundTag();
            origin.putString("dim",level.dimension().location().toString());
            origin.putDouble("x",player.getX());
            origin.putDouble("y",player.getY());
            origin.putDouble("z",player.getZ());
            origin.putFloat("yaw",player.getYRot());
            origin.putFloat("pitch",player.getXRot());
            data.put(RETURN,origin);
            initialize(target);
            player.teleportTo(target,.5,Y,HALL_Z+.5,180,0);
            stop(player);
            return 1;
        }
        if (!DarkforceDimension.in(level)) return 0;
        if (action.equals("return")) {
            CompoundTag origin = data.getCompound(RETURN);
            var id = ResourceLocation.tryParse(origin.getString("dim"));
            var target = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION,id));
            if (target == null) return 0;
            player.teleportTo(target,origin.getDouble("x"),origin.getDouble("y"),origin.getDouble("z"),
                    origin.getFloat("yaw"),origin.getFloat("pitch"));
            stop(player);
            if (player.level() == target) data.remove(RETURN);
            return 1;
        }
        if (actor != null || !level.getEntitiesOfClass(MisterNegativeEntity.class, RING,
                MisterNegativeEntity::isAlive).isEmpty()) return 0;
        long start = switch (action) {
            case "transition" -> level.getGameTime();
            case "p2" -> DarkforceScene.SECOND;
            default -> DarkforceScene.FIRST;
        };
        scene = new DarkforceScene(start,false,-1);
        return 1;
    }
}
