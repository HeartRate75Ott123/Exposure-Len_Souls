package com.plumejade.lensouls.client.photogallery;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 网格用的**生物模型实例缓存**（主线程分批预算创建，优先构建当前可见与预取格子）。
 * <p>
 * 改自原后台 {@code CompletableFuture.runAsync} 创建方式：在客户端工作线程调用
 * {@code EntityType.create(ClientLevel)} 会跨线程读写 {@code ClientLevel}（随机源、注册表、
 * 第三方模组构造器）。现在改为客户端主线程双级优先队列：
 * <ul>
 *   <li><b>判定性失败</b>（类型不存在 / 不是 Mob / 构造抛异常）→ 记进 {@code failed}，不再重试；</li>
 *   <li><b>可重试失败</b>（level 为空 / create 返回 null）→ 不记，保留在队列外等下轮重试；</li>
 *   <li><b>世界与资源版本隔离</b>：卸载世界或资源重载（F3+T）立即弃用旧表。</li>
 * </ul>
 */
public final class PhotoGalleryEntityCache {

    private static final class WorldModels {
        final Level level;
        final int epoch;
        final Map<String, Mob> cache = new HashMap<>();
        final Set<String> failed = new HashSet<>();
        final Set<String> renderFailed = new HashSet<>();
        final Deque<String> priorityQueue = new ArrayDeque<>();
        final Set<String> prioritySet = new HashSet<>();
        final Deque<String> backgroundQueue = new ArrayDeque<>();
        final Set<String> backgroundSet = new HashSet<>();
        int enqueuedVersion = -1;
        int totalEnqueued = 0;
        int retryableCount = 0;
        boolean loggedDone = false;

        WorldModels(Level level, int epoch) {
            this.level = level;
            this.epoch = epoch;
        }
    }

    private static int resourceEpoch = 0;
    private static WorldModels current = new WorldModels(null, 0);

    private PhotoGalleryEntityCache() {
    }

    public static boolean isLoading() {
        return !current.priorityQueue.isEmpty() || !current.backgroundQueue.isEmpty();
    }

    public static int readyCount() {
        return current.cache.size();
    }

    /** 将候选实体入队到主线程后台队列（幂等；同一世界与资源版本只入队一次）。 */
    public static void enqueueAll(Collection<String> ids, int version) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc == null ? null : mc.level;
        if (level == null) return;
        if (current.level != level || current.epoch != resourceEpoch) {
            current = new WorldModels(level, resourceEpoch);
        }
        WorldModels state = current;
        if (state.enqueuedVersion == version && state.retryableCount == 0) return;

        int added = 0;
        for (String id : ids) {
            if (state.cache.containsKey(id) || state.failed.contains(id)
                    || state.prioritySet.contains(id) || state.backgroundSet.contains(id)) {
                continue;
            }
            state.backgroundQueue.addLast(id);
            state.backgroundSet.add(id);
            added++;
        }
        state.retryableCount = 0;
        state.totalEnqueued += added;
        state.enqueuedVersion = version;
        if (added > 0) {
            state.loggedDone = false;
        }
    }

    /** 将当前可见与预取格子提权到高优队列最前（主线程调用）。 */
    public static void prioritize(List<String> ids) {
        if (ids == null || ids.isEmpty() || current.level == null) return;
        WorldModels state = current;
        for (int i = ids.size() - 1; i >= 0; i--) {
            String id = ids.get(i);
            if (id == null || state.cache.containsKey(id) || state.failed.contains(id)
                    || state.prioritySet.contains(id)) {
                continue;
            }
            state.priorityQueue.addFirst(id);
            state.prioritySet.add(id);
        }
    }

    /** 在客户端主线程按时间/数量预算推进模型构建（至少处理 1 个，避免单个慢构造器饿死队列）。 */
    public static void step(long budgetNanos, int maxCount) {
        step(budgetNanos, maxCount, false);
    }

    public static void stepPriority(long budgetNanos, int maxCount) {
        if (!current.priorityQueue.isEmpty()) step(budgetNanos, maxCount, true);
    }

    private static void step(long budgetNanos, int maxCount, boolean priorityOnly) {
        WorldModels state = current;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level != state.level || state.level == null) return;
        if (state.priorityQueue.isEmpty() && state.backgroundQueue.isEmpty()) return;

        long start = System.nanoTime();
        int processed = 0;
        while (processed < maxCount) {
            if (processed > 0 && System.nanoTime() - start >= budgetNanos) break;
            String id;
            if (!state.priorityQueue.isEmpty()) {
                id = state.priorityQueue.pollFirst();
                state.prioritySet.remove(id);
            } else if (!priorityOnly && !state.backgroundQueue.isEmpty()) {
                id = state.backgroundQueue.pollFirst();
                state.backgroundSet.remove(id);
            } else {
                break;
            }
            if (id == null || state.cache.containsKey(id) || state.failed.contains(id)) {
                continue;
            }
            createOne(state, id);
            processed++;
        }

        if (!state.loggedDone && state.priorityQueue.isEmpty() && state.backgroundQueue.isEmpty()) {
            state.loggedDone = true;
            com.plumejade.lensouls.LenSouls.LOGGER.info(
                    "[PhotoGallery] 生物模型缓存（主线程分批）：成功 {} · 入队 {} · 判定失败 {} · 待重试 {}",
                    state.cache.size(), state.totalEnqueued, state.failed.size(), state.retryableCount);
        }
    }

    private static void createOne(WorldModels state, String id) {
        try {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null) {
                state.failed.add(id);
                return;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
            if (type == null || type == EntityType.PLAYER) {
                state.failed.add(id);
                return;
            }
            var entity = type.create(state.level);
            if (entity instanceof Mob mob) {
                state.cache.put(id, mob);
            } else if (entity != null) {
                entity.discard();
                state.failed.add(id);
            } else {
                state.retryableCount++;
            }
        } catch (Throwable t) {
            state.failed.add(id);
        }
    }

    public static Mob get(String entityId) {
        return current.renderFailed.contains(entityId) ? null : current.cache.get(entityId);
    }

    public static void markRenderFailed(String entityId) {
        current.renderFailed.add(entityId);
    }

    public static boolean isReady(String entityId) {
        return current.cache.containsKey(entityId);
    }

    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() == current.level) clear();
    }

    public static void onResourceReload() {
        resourceEpoch++;
        clear();
    }

    public static void clear() {
        current = new WorldModels(null, resourceEpoch);
    }
}
