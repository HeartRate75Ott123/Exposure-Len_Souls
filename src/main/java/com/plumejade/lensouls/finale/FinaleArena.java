package com.plumejade.lensouls.finale;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.IdentityHashMap;
import java.util.Map;

import static com.plumejade.lensouls.finale.FinaleScene.*;

/** Shared preview staging. No campaign progress, actor spawning or loot. */
@EventBusSubscriber(modid = LenSouls.MODID)
public final class FinaleArena extends SavedData {
    private static final String RETURN = "lensouls.finaleReturn";
    private final Map<ServerPlayer,FinaleScene> sent = new IdentityHashMap<>();
    private FinaleScene scene;
    private float floorRadius = -1;
    private float edge;

    private FinaleArena(FinaleScene scene) { this.scene = scene; }

    private static FinaleArena get(ServerLevel world) {
        boolean heart = world.dimension() == HEART;
        return world.getDataStorage().computeIfAbsent(new Factory<>(() -> new FinaleArena(initial(heart)),
                (tag,lookup) -> new FinaleArena(new FinaleScene(heart,tag.getInt("phase"),tag.getInt("previous"),
                        tag.getLong("start"),tag.getBoolean("red"),tag.getFloat("oldTint"),
                        tag.getLong("switched"),tag.getBoolean("model"))),null), "lensouls_finale");
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("phase",scene.phase());
        tag.putInt("previous",scene.previous());
        tag.putLong("start",scene.start());
        tag.putBoolean("red",scene.red());
        tag.putFloat("oldTint",scene.oldTint());
        tag.putLong("switched",scene.switched());
        tag.putBoolean("model",scene.standIn());
        return tag;
    }

    private static void stop(ServerPlayer p) {
        p.setDeltaMovement(0,0,0);
        p.hurtMarked = true;
        p.fallDistance = 0;
    }

    // Pull only endangered players inward before removing any support. Leave the sky open.
    private void update(ServerLevel world) {
        long now = world.getGameTime();
        float t = scene.collapse(now,0);
        float r = scene.radius(t), n = scene.north(t);
        boolean shrinking = scene.collapsing() && t >= .30f && t < .68f;
        sent.keySet().retainAll(world.players());
        for (ServerPlayer p : world.players()) {
            if (sent.get(p) != scene) {
                PacketDistributor.sendToPlayer(p,scene);
                sent.put(p,scene);
            }
            if (p.isSpectator() || !p.isAlive()) continue;
            double x = p.getX(), z = p.getZ(), d = Math.hypot(x,z);
            double limit = shrinking ? 22 : r, cut = shrinking ? -15 : n;
            if (p.getY() < Y-.15 || d > limit || z < cut) {
                double scale = Math.min(1,(limit-.75)/Math.max(.01,d));
                p.teleportTo(x*scale,Math.max(Y,p.getY()),Math.max(cut+.75,z*scale));
                stop(p);
            }
        }
        if (r == floorRadius && n == edge) return;
        // Only the hidden support changes. Never generate a global plane, roof or wall.
        var pos = new BlockPos.MutableBlockPos();
        for (int x=-25; x<25; x++) for (int z=-25; z<25; z++) {
            // Test the nearest point on the block, not its centre. Otherwise parts of the
            // continuous rim have no support under a 0.6-wide player. Movement uses r and n.
            int dx = x < 0 ? x+1 : x, dz = z < 0 ? z+1 : z;
            int d2 = dx*dx+dz*dz;
            boolean solid = z+1 > n && d2 < r*r;
            if (floorRadius > 0 && solid == (z+1 > edge && d2 < floorRadius*floorRadius)) continue;
            var state = world.getBlockState(pos.set(x,Y-1,z));
            if ((solid && state.isAir()) || (!solid && state.is(Blocks.BARRIER))) {
                world.setBlock(pos, (solid ? Blocks.BARRIER : Blocks.AIR).defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        floorRadius = r;
        edge = n;
    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post e) {
        if (e.getLevel() instanceof ServerLevel world && matches(world)) {
            FinaleArena arena = get(world);
            if (!world.players().isEmpty()) arena.update(world);
            else arena.sent.clear();
        }
    }

    @SubscribeEvent public static void place(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof Level world && matches(world)) e.setCanceled(true);
    }

    @SubscribeEvent public static void destroy(BlockEvent.BreakEvent e) {
        if (matches(e.getPlayer().level())) e.setCanceled(true);
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        var root = Commands.literal("lensouls_finale");
        for (String name : new String[]{"heart","terminus","p1","p2","p3","p4","p5",
                "blue","red","collapse","model","reset","return"}) {
            root.then(Commands.literal(name).requires(s -> name.equals("return") || s.hasPermission(2))
                    .executes(ctx -> preview(ctx.getSource().getPlayerOrException(),name)));
        }
        e.getDispatcher().register(root);
    }

    private static int enter(ServerPlayer p, ResourceKey<Level> key) {
        ServerLevel to = p.server.getLevel(key);
        if (to == null) return 0;
        CompoundTag back = new CompoundTag();
        boolean save = !matches(p.level());
        if (save) {
            back.putString("dim",p.level().dimension().location().toString());
            back.putDouble("x",p.getX());
            back.putDouble("y",p.getY());
            back.putDouble("z",p.getZ());
            back.putFloat("yaw",p.getYRot());
            back.putFloat("pitch",p.getXRot());
        }
        FinaleArena arena = get(to);
        arena.update(to);
        p.teleportTo(to,0,Y,key == HEART ? 8 : 11,180, key == HEART ? 0 : -8);
        if (p.level() != to) return 0;
        if (save) p.getPersistentData().put(RETURN,back);
        stop(p);
        arena.sent.remove(p);
        arena.update(to);
        return 1;
    }

    private static int leave(ServerPlayer p) {
        var data = p.getPersistentData();
        var tag = data.getCompound(RETURN);
        var id = ResourceLocation.tryParse(tag.getString("dim"));
        ServerLevel to = id == null ? null : p.server.getLevel(ResourceKey.create(Registries.DIMENSION,id));
        if (to != null && !matches(to)) {
            p.teleportTo(to,tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z"),
                    tag.getFloat("yaw"),tag.getFloat("pitch"));
        } else {
            to = p.server.overworld();
            var spawn = to.getSharedSpawnPos();
            p.teleportTo(to,spawn.getX()+.5,spawn.getY(),spawn.getZ()+.5,0,0);
        }
        if (p.level() != to) return 0;
        data.remove(RETURN);
        stop(p);
        return 1;
    }

    private static int preview(ServerPlayer p, String name) {
        if (name.equals("heart")) return enter(p,HEART);
        if (name.equals("terminus")) return enter(p,TERMINUS);
        ServerLevel world = p.serverLevel();
        if (!matches(world)) {
            p.sendSystemMessage(Component.literal("/lensouls_finale heart | terminus"));
            return 0;
        }
        if (name.equals("return")) return leave(p);
        var arena = get(world);
        FinaleScene s = arena.scene;
        long now = world.getGameTime();
        FinaleScene next = switch (name) {
            case "red","blue" -> s.heart() ? s.color(name.equals("red"),now) : null;
            case "reset" -> initial(s.heart());
            case "model" -> s.toggle();
            case "collapse" -> s.heart() ? null : s.change(3,now,false).change(4,now,true);
            default -> {
                int num = name.charAt(1)-'0';
                // p4 jumps straight to the cliff. Only "collapse" plays the full hand-off.
                yield s.heart() && num > 2 ? null : s.change(num,now,num == s.phase()+1 && num != 4);
            }
        };
        if (next == null) {
            p.sendSystemMessage(Component.literal(s.heart() ? "heart · p1 / p2 / blue / red" : "terminus · p1–p5 / collapse"));
            return 0;
        }
        arena.scene = next;
        arena.setDirty();
        arena.update(world);
        return 1;
    }
}
