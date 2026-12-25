package com.plumejade.lensouls.ncorp.labyrinth;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.entity.Level2StaffBossEntity;
import com.plumejade.lensouls.entity.ModEntities;
import com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/**
 * 「镜像迷宫」服务端流程管理器。
 * <p>
 * 全程严格运行在服务端线程：
 * <ul>
 *   <li>经验罐头右键触发 {@link #requestEnter(ServerPlayer)}：先发 PreFx（拍摄特效 + 渐强模糊），
 *       24 tick（1.2s）后在模糊高点静默传送入维度；</li>
 *   <li>进入维度后进入 {@code ARRIVE}（高空镜头俯冲 + 类反胃扭曲，3.25s）；</li>
 *   <li>{@code CORRIDOR} 阶段：血腥长廊（z=0..110）与大厅（z=110..174）完全无缝互通，可自由往回走；</li>
 *   <li>右键中央静立 {@link LabyrinthGuideEntity} → {@code TALK} → 确认后 {@code TWITCH}（1.45s 剧烈抽搐）→ {@code FIGHT}；</li>
 *   <li>击杀真身后进入 {@code VICTORY}，北端出口光幕激活，踏入即安全返回原世界坐标。</li>
 * </ul>
 */
public final class LabyrinthServer {
    private LabyrinthServer() {}

    private static final String ACTOR_TAG = "lensouls_labyrinth_actor";
    private static final TicketType<UUID> STAGE_TICKET = TicketType.create("lensouls_labyrinth", UUID::compareTo);
    private static final Map<UUID, Run> RUNS = new HashMap<>();
    private static final Map<UUID, Integer> PENDING_ENTRY_TICKS = new HashMap<>();
    private static final Map<UUID, Integer> PENDING_CONSUME = new HashMap<>(); // 记录待扣罐头数
    private static int serial;

    private static volatile long pausedTotal, pauseStart;
    public static void pause(boolean value) {
        if (value && pauseStart == 0) pauseStart = System.nanoTime();
        if (!value && pauseStart != 0) {
            pausedTotal += System.nanoTime() - pauseStart;
            pauseStart = 0;
        }
    }

    private static long clock(MinecraftServer server) {
        long start = pauseStart;
        return server.isDedicatedServer() ? System.nanoTime() : (start == 0 ? System.nanoTime() : start) - pausedTotal;
    }

    /** 玩家普通右键经验罐头时调用：记录安全返回点、广播 PreFx 并排期 24 tick 后入维。 */
    public static boolean requestEnter(ServerPlayer player) {
        if (in(player.level()) || player.isSpectator()) return false;
        ServerLevel target = player.server.getLevel(KEY);
        if (target == null) {
            LenSouls.LOGGER.warn("Mirror Labyrinth dimension unavailable");
            return false;
        }
        UUID id = player.getUUID();
        if (PENDING_ENTRY_TICKS.containsKey(id)) return false;

        LabyrinthLedger ledger = LabyrinthLedger.get(player);
        CompoundTag row = ledger.recordFor(player);
        row.putString("source", player.level().dimension().location().toString());
        row.putLong("door", safeDoor(player).asLong());
        ledger.setDirty();

        PENDING_ENTRY_TICKS.put(id, 24);
        PENDING_CONSUME.put(id, 1);
        PacketDistributor.sendToPlayer(player, new LabyrinthWire.EntryPreFx());
        return true;
    }

    public static void openDialogue(ServerPlayer player, LabyrinthGuideEntity guide) {
        Run run = RUNS.get(player.getUUID());
        if (run == null || run.guide != guide || run.stage != CORRIDOR) return;
        if (!player.canInteractWithEntity(guide, 1.5D)) return;
        run.change(TALK);
    }

    public static void input(ServerPlayer player, LabyrinthWire.Input msg) {
        Run run = RUNS.get(player.getUUID());
        if (run == null || run.player != player || run.stage != TALK || run.token != msg.serial()) return;
        if (msg.action() == LabyrinthWire.Input.CLOSE) {
            run.change(CORRIDOR);
            return;
        }
        if (msg.action() == LabyrinthWire.Input.CONFIRM) {
            if (run.guide != null && run.guide.isAlive()) {
                run.guide.setTwitching(true);
            }
            run.change(TWITCH);
        }
    }

    public static void defeated(Level2StaffBossEntity boss) {
        if (!in(boss.level())) return;
        for (Run run : RUNS.values()) {
            if (run.boss == boss && run.stage == FIGHT) {
                run.win();
                break;
            }
        }
    }

    public static void registerChild(Level2StaffBossEntity boss, Entity child) {
        if (!in(boss.level())) return;
        for (Run run : RUNS.values()) {
            if (run.boss == boss) {
                child.addTag(ACTOR_TAG);
                run.children.add(child);
                break;
            }
        }
    }

    /** 管理员/测试指令重置当前玩家的镜像迷宫状态并安全返程。 */
    public static void reset(ServerPlayer player) {
        UUID id = player.getUUID();
        PENDING_ENTRY_TICKS.remove(id);
        PENDING_CONSUME.remove(id);
        Run run = RUNS.remove(id);
        if (run != null) {
            run.clean(true);
            if (in(player.level())) {
                run.returnHome();
            }
        }
    }

    private static BlockPos safeDoor(ServerPlayer p) {
        BlockPos door = p.blockPosition();
        for (BlockPos at : BlockPos.spiralAround(door, 6, Direction.EAST, Direction.SOUTH)) {
            for (int dy = 0; dy <= 2; dy++) {
                BlockPos q = at.above(dy);
                if (p.level().getBlockState(q).isAir()
                        && p.level().getBlockState(q.above()).isAir()
                        && p.level().getBlockState(q.below()).blocksMotion()) {
                    return q.immutable();
                }
            }
        }
        return p.serverLevel().getSharedSpawnPos();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        // 1) 推进待入维倒计时
        if (!PENDING_ENTRY_TICKS.isEmpty()) {
            Iterator<Map.Entry<UUID, Integer>> it = PENDING_ENTRY_TICKS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Integer> entry = it.next();
                UUID id = entry.getKey();
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null || !player.isAlive() || in(player.level())) {
                    it.remove();
                    PENDING_CONSUME.remove(id);
                    continue;
                }
                int left = entry.getValue() - 1;
                if (left > 0) {
                    entry.setValue(left);
                    continue;
                }
                it.remove();
                PENDING_CONSUME.remove(id);
                ServerLevel target = server.getLevel(KEY);
                if (target == null) continue;
                Run run = new Run(player, target);
                try {
                    if (run.arrive()) {
                        RUNS.put(id, run);
                        run.sync();
                    } else {
                        run.clean(true);
                        run.returnHome();
                    }
                } catch (RuntimeException ex) {
                    LenSouls.LOGGER.error("Cannot prepare Mirror Labyrinth for {}", id, ex);
                    run.clean(true);
                    run.returnHome();
                }
            }
        }

        // 2) 推进已入维玩家状态
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (!p.isAlive()) {
                removeRun(id);
                continue;
            }
            Run run = RUNS.get(id);
            if (run != null && (run.player != p || !in(p.level()))) {
                removeRun(id);
                run = null;
            }
            if (p.isSpectator()) {
                if (run != null) removeRun(id);
                continue;
            }
            // 若玩家重登后仍身处镜像迷宫，自动重建 Run
            if (run == null && in(p.level())) {
                ServerLevel target = server.getLevel(KEY);
                if (target == null) continue;
                run = new Run(p, target);
                run.stage = CORRIDOR;
                run.reserve(CENTRE_Z);
                run.spawnGuide();
                run.stamp = clock(server);
                RUNS.put(id, run);
                run.sync();
            }
            if (run != null) {
                run.tick();
            }
        }
    }

    private static void removeRun(UUID id) {
        Run run = RUNS.remove(id);
        if (run != null) run.clean(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PENDING_ENTRY_TICKS.remove(p.getUUID());
            PENDING_CONSUME.remove(p.getUUID());
            removeRun(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && KEY.equals(e.getFrom()) && !KEY.equals(e.getTo())) {
            removeRun(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        RUNS.clear();
        PENDING_ENTRY_TICKS.clear();
        PENDING_CONSUME.clear();
    }

    @SubscribeEvent
    public static void onProtect(LivingIncomingDamageEvent e) {
        if (!in(e.getEntity().level()) || e.getEntity().level().isClientSide) return;
        Entity source = e.getSource().getEntity();
        if (e.getEntity() instanceof ServerPlayer p) {
            Run run = RUNS.get(p.getUUID());
            if (run == null) return;
            if (source instanceof ServerPlayer other && other != p) {
                e.setCanceled(true);
                return;
            }
            if (run.stage != FIGHT && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                e.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent e) {
        if (!in(e.getEntity().level()) || e.getEntity().level().isClientSide || e.getNewAboutToBeSetTarget() == null) return;
        for (Run run : RUNS.values()) {
            if (run.boss == e.getEntity() || (e.getEntity() instanceof Level2StaffCloneEntity c && run.boss != null && run.boss.getUUID().equals(c.getOwnerUuid()))) {
                if (e.getNewAboutToBeSetTarget() != run.player) {
                    e.setNewAboutToBeSetTarget(run.player);
                }
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onNoBlockPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getEntity() instanceof net.minecraft.world.entity.player.Player p && in(p.level())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNoBlockBreak(BlockEvent.BreakEvent e) {
        if (in(e.getPlayer().level())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNoAttack(AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Run r = RUNS.get(p.getUUID());
            if (r != null && (r.stage == ARRIVE || r.stage == TALK || r.stage == TWITCH)) e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onNoItemUse(PlayerInteractEvent.RightClickItem e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Run r = RUNS.get(p.getUUID());
            if (r != null && (r.stage == ARRIVE || r.stage == TALK || r.stage == TWITCH)) e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onNoPearl(EntityTeleportEvent.EnderPearl e) {
        if (in(e.getEntity().level())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNoChorus(EntityTeleportEvent.ChorusFruit e) {
        if (in(e.getEntity().level())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStaleActor(EntityJoinLevelEvent e) {
        if (!in(e.getLevel()) || e.getLevel().isClientSide) return;
        if (e.loadedFromDisk() && e.getEntity().getTags().contains(ACTOR_TAG)) {
            e.setCanceled(true);
        }
    }

    private static final class Run {
        final ServerPlayer player;
        final ServerLevel world;
        final LabyrinthLedger ledger;
        final CompoundTag row;
        final int origin;
        int token, stage, age;
        long stamp;
        double seconds;
        ChunkPos ticket;
        LabyrinthGuideEntity guide;
        Level2StaffBossEntity boss;
        final Set<Entity> children = new HashSet<>();

        Run(ServerPlayer player, ServerLevel world) {
            this.player = player;
            this.world = world;
            this.ledger = LabyrinthLedger.get(player);
            this.row = ledger.recordFor(player);
            this.origin = row.getInt("slot") * SPACING;
            this.stage = ARRIVE;
            this.token = ++serial;
        }

        double x() {
            return origin + 0.5D;
        }

        void reserve(double z) {
            ChunkPos next = new ChunkPos(BlockPos.containing(x(), FLOOR, z));
            if (next.equals(ticket)) return;
            releaseTicket();
            ticket = next;
            world.getChunkSource().addRegionTicket(STAGE_TICKET, ticket, 5, player.getUUID());
        }

        void releaseTicket() {
            if (ticket != null) {
                world.getChunkSource().removeRegionTicket(STAGE_TICKET, ticket, 5, player.getUUID());
                ticket = null;
            }
        }

        boolean arrive() {
            world.getChunkAt(BlockPos.containing(x(), FLOOR, SPAWN_Z));
            reserve(SPAWN_Z);
            player.stopRiding();
            player.teleportTo(world, x(), FLOOR, SPAWN_Z, 0.0F, 0.0F);
            if (player.level() != world) return false;
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0.0F;
            spawnGuide();
            stamp = clock(player.server);
            return true;
        }

        void returnHome() {
            if (!row.contains("door")) {
                ServerLevel ov = player.server.overworld();
                BlockPos sp = ov.getSharedSpawnPos();
                player.teleportTo(ov, sp.getX() + 0.5D, sp.getY(), sp.getZ() + 0.5D, player.getYRot(), 0.0F);
                return;
            }
            BlockPos door = BlockPos.of(row.getLong("door"));
            String src = row.getString("source");
            for (ServerLevel lvl : player.server.getAllLevels()) {
                if (lvl.dimension().location().toString().equals(src)) {
                    player.teleportTo(lvl, door.getX() + 0.5D, door.getY(), door.getZ() + 0.5D, player.getYRot(), 0.0F);
                    return;
                }
            }
            ServerLevel ov = player.server.overworld();
            BlockPos sp = ov.getSharedSpawnPos();
            player.teleportTo(ov, sp.getX() + 0.5D, sp.getY(), sp.getZ() + 0.5D, player.getYRot(), 0.0F);
        }

        void change(int next) {
            token = ++serial;
            stage = next;
            age = 0;
            seconds = 0.0D;
            stamp = clock(player.server);
            sync();
        }

        void sync() {
            Entity actor = boss != null ? boss : guide;
            PacketDistributor.sendToPlayer(player,
                    new LabyrinthWire.State(token, stage, origin, actor == null ? -1 : actor.getId(), seconds));
        }

        void spawnGuide() {
            if (guide != null && !guide.isRemoved()) return;
            LabyrinthGuideEntity npc = new LabyrinthGuideEntity(GUIDE.get(), world);
            npc.addTag(ACTOR_TAG);
            npc.moveTo(x(), FLOOR, CENTRE_Z, 180.0F, 0.0F);
            npc.yBodyRot = 180.0F;
            npc.setYHeadRot(180.0F);
            if (world.addFreshEntity(npc)) {
                guide = npc;
            }
        }

        void startBattle() {
            Level2StaffBossEntity b = ModEntities.LEVEL2_STAFF_BOSS.get().create(world);
            if (b == null) {
                change(CORRIDOR);
                return;
            }
            b.addTag(ACTOR_TAG);
            b.moveTo(x(), FLOOR, CENTRE_Z, 180.0F, 0.0F);
            b.yBodyRot = 180.0F;
            b.yBodyRotO = 180.0F;
            b.setYHeadRot(180.0F);
            b.yHeadRotO = 180.0F;
            b.setPersistenceRequired();
            b.setTarget(player);
            if (!world.addFreshEntity(b)) {
                change(CORRIDOR);
                return;
            }
            boss = b;
            if (guide != null) {
                guide.discard();
                guide = null;
            }
            change(FIGHT);
        }

        void win() {
            clean(false);
            change(VICTORY);
        }

        void clean(boolean actors) {
            if (actors) {
                if (guide != null && !guide.isRemoved()) guide.discard();
                if (boss != null && !boss.isRemoved()) boss.discard();
                guide = null;
                boss = null;
            }
            for (Entity child : children) {
                if (!child.isRemoved()) child.discard();
            }
            children.clear();
            if (actors) releaseTicket();
        }

        void tick() {
            long now = clock(player.server);
            seconds += Math.max(0.0D, (now - stamp) * 1e-9D);
            stamp = now;
            age++;
            if (age % 20 == 0) {
                children.removeIf(Entity::isRemoved);
                sync();
            }

            if (stage == ARRIVE) {
                // 入维高空镜头推镜期：锚定起点
                if (player.distanceToSqr(x(), FLOOR, SPAWN_Z) > 0.04D) {
                    player.teleportTo(world, x(), FLOOR, SPAWN_Z, 0.0F, 0.0F);
                }
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance = 0.0F;
                if (seconds >= ARRIVE_SECONDS) {
                    change(CORRIDOR);
                }
            } else if (stage == CORRIDOR) {
                // 血腥长廊与大厅完全无缝互通，玩家可自由来回走动！
                applySeamlessBounds(false);
                if (player.getZ() > 70.0D) {
                    reserve(CENTRE_Z);
                    if (guide == null || guide.isRemoved()) spawnGuide();
                } else {
                    reserve(SPAWN_Z);
                }
                if (guide != null && guide.isAlive() && guide.distanceToSqr(player) < 400.0D) {
                    float aim = (float) Math.toDegrees(Math.atan2(x() - player.getX(), player.getZ() - CENTRE_Z));
                    guide.setYHeadRot(Mth.approachDegrees(guide.getYHeadRot(), aim, 6.0F));
                    guide.setYRot(Mth.approachDegrees(guide.getYRot(), aim, 2.0F));
                    guide.yBodyRot = guide.getYRot();
                }
            } else if (stage == TALK || stage == TWITCH) {
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance = 0.0F;
                if (guide == null || guide.isRemoved()) {
                    spawnGuide();
                    change(CORRIDOR);
                    return;
                }
                if (stage == TWITCH && seconds >= TWITCH_SECONDS) {
                    startBattle();
                }
            } else if (stage == FIGHT) {
                applySeamlessBounds(true);
                if (boss == null || boss.isRemoved()) {
                    // 异常消失则重回大厅待机，防卡死
                    clean(true);
                    reserve(CENTRE_Z);
                    spawnGuide();
                    change(CORRIDOR);
                    return;
                }
                // 防 Boss 被打飞出大厅边界
                double dx = boss.getX() - x();
                double dz = boss.getZ() - CENTRE_Z;
                if (Math.hypot(dx, dz) > HALL_RADIUS - 1.5D || boss.getY() < FLOOR - 1.0D) {
                    boss.teleportTo(x(), FLOOR + 0.1D, CENTRE_Z);
                }
            } else if (stage == VICTORY) {
                applySeamlessBounds(true);
                // 靠近北端出口光幕（z >= EXIT_GATE_Z - 1.6）踏出
                if (Math.abs(player.getX() - x()) <= 2.4D && player.getZ() >= EXIT_GATE_Z - 1.6D) {
                    change(LEAVE);
                }
            } else if (stage == LEAVE) {
                if (seconds >= 0.75D) {
                    clean(true);
                    returnHome();
                }
            }
        }

        /** 无缝走廊 + 大厅软碰撞边界（绝不锁死往回走的路径）。 */
        void applySeamlessBounds(boolean hallOnly) {
            double px = player.getX();
            double pz = player.getZ();
            double py = player.getY();
            double cx = x();

            double targetX = px;
            double targetZ = pz;
            double targetY = Mth.clamp(py, FLOOR, FLOOR + 12.0D);

            if (!hallOnly && pz < HALL_JOIN_Z + 4.0D) {
                // 走廊段
                targetX = Mth.clamp(px, cx - CORRIDOR_HALF_W, cx + CORRIDOR_HALF_W);
                targetZ = Mth.clamp(pz, 1.5D, EXIT_GATE_Z + 0.5D);
            } else {
                // 圆形大厅段（向走廊入口开口，保留无缝往回走的通道）
                double dx = px - cx;
                double dz = pz - CENTRE_Z;
                double dist = Math.hypot(dx, dz);
                boolean inDoorway = !hallOnly && dz < 0.0D && Math.abs(dx) <= CORRIDOR_HALF_W;
                if (!inDoorway && dist > HALL_RADIUS - 1.0D) {
                    double k = (HALL_RADIUS - 1.0D) / dist;
                    targetX = cx + dx * k;
                    targetZ = CENTRE_Z + dz * k;
                }
                if (hallOnly) {
                    targetZ = Math.max(targetZ, HALL_JOIN_Z + 1.5D);
                }
            }

            if (Math.abs(targetX - px) > 0.04D || Math.abs(targetZ - pz) > 0.04D) {
                player.setPos(targetX, targetY, targetZ);
                player.connection.teleport(targetX, targetY, targetZ, player.getYRot(), player.getXRot());
                player.hurtMarked = true;
            } else if (Math.abs(targetY - py) > 0.05D) {
                player.connection.teleport(0, targetY, 0, 0, 0, Set.of(
                        RelativeMovement.X, RelativeMovement.Z, RelativeMovement.Y_ROT, RelativeMovement.X_ROT));
            }
        }
    }
}
