package com.plumejade.lensouls.mindworld;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 远程搜索并发协调器与限流调度器（纯 Java 状态机，对齐「一切唯心开服核查」）。
 * <p>
 * 默认休眠状态下不会被游戏循环调用；此处完整实现并发与取消语义，供离线穷举测试与后续专服接入使用：
 * <ul>
 *   <li>每人最多 1 个活动搜索，全服最多 32 个活动请求，按玩家轮转（round-robin）。</li>
 *   <li>物理任务按 {@code (dimension, chunkX, chunkZ)} 合并，并发上限 4，每 tick 最多新派发 1 个。</li>
 *   <li>令牌桶：个人突发 4 / 每分钟 8；全服突发 80 / 每分钟 120；撤销不返还已消耗额度。</li>
 *   <li>三元组 {@code (sessionEpoch, requestId, physicalTaskId)} 识别过期回调，禁止按 UUID/坐标无条件误删新任务。</li>
 * </ul>
 */
public final class RemoteSearchCoordinator {

    public static final int MAX_ACTIVE_REQUESTS = 32;
    public static final int MAX_IN_FLIGHT_PHYSICAL_TASKS = 4;
    public static final int MAX_DISPATCH_PER_TICK = 1;
    public static final int PLAYER_BURST = 4;
    public static final int PLAYER_REFILL_PER_MIN = 8;
    public static final int GLOBAL_BURST = 80;
    public static final int GLOBAL_REFILL_PER_MIN = 120;

    public record PhysicalChunkKey(String dimensionId, int chunkX, int chunkZ) {
    }

    public record SearchToken(long sessionEpoch, long requestId, UUID ownerId, String structureId, PhysicalChunkKey targetChunk) {
    }

    public enum SubmitStatus {
        ACCEPTED,
        REJECTED_PLAYER_BUSY,
        REJECTED_SERVER_FULL,
        REJECTED_PLAYER_QUOTA,
        REJECTED_GLOBAL_QUOTA
    }

    public record SubmitResult(SubmitStatus status, SearchToken token) {
    }

    public record DeliveryDecision(boolean delivered, String reason, SearchToken token) {
    }

    private static final class TokenBucket {
        final double capacity;
        final double refillPerTick;
        double tokens;

        TokenBucket(int burst, int perMinute) {
            this.capacity = burst;
            this.refillPerTick = perMinute / 1200.0; // 20 TPS * 60s
            this.tokens = burst;
        }

        void refillTicks(int ticks) {
            tokens = Math.min(capacity, tokens + refillPerTick * Math.max(0, ticks));
        }

        boolean hasOne() {
            return tokens >= 1.0 - 1e-9;
        }

        void consumeOne() {
            tokens = Math.max(0.0, tokens - 1.0);
        }
    }

    private static final class ActiveRequest {
        final SearchToken token;
        boolean revoked;
        long physicalTaskId = -1;
        boolean dispatched;

        ActiveRequest(SearchToken token) {
            this.token = token;
        }
    }

    private static final class PhysicalTask {
        final long physicalTaskId;
        final PhysicalChunkKey chunkKey;
        final Set<Long> subscriberRequestIds = new LinkedHashSet<>();
        Set<String> frozenEntryGrants = Set.of();
        boolean enteredGeneration;
        boolean completed;

        PhysicalTask(long physicalTaskId, PhysicalChunkKey chunkKey) {
            this.physicalTaskId = physicalTaskId;
            this.chunkKey = chunkKey;
        }
    }

    private long nextSessionEpoch = 1;
    private long nextRequestId = 1;
    private long nextPhysicalTaskId = 1;

    private final Map<UUID, Long> playerRequestId = new HashMap<>();
    private final Map<Long, ActiveRequest> requestsById = new LinkedHashMap<>();
    private final Deque<Long> pendingQueue = new ArrayDeque<>();
    private final Map<PhysicalChunkKey, PhysicalTask> activeTasksByChunk = new HashMap<>();
    private final Map<Long, PhysicalTask> activeTasksById = new HashMap<>();
    private final Map<UUID, TokenBucket> playerBuckets = new HashMap<>();
    private final TokenBucket globalBucket = new TokenBucket(GLOBAL_BURST, GLOBAL_REFILL_PER_MIN);

    public synchronized SubmitResult submit(UUID playerId, String dimensionId, int chunkX, int chunkZ, String structureId) {
        Objects.requireNonNull(playerId, "playerId");
        if (playerRequestId.containsKey(playerId)) {
            return new SubmitResult(SubmitStatus.REJECTED_PLAYER_BUSY, null);
        }
        if (requestsById.size() >= MAX_ACTIVE_REQUESTS) {
            return new SubmitResult(SubmitStatus.REJECTED_SERVER_FULL, null);
        }
        TokenBucket pb = playerBuckets.computeIfAbsent(playerId, k -> new TokenBucket(PLAYER_BURST, PLAYER_REFILL_PER_MIN));
        if (!pb.hasOne()) {
            return new SubmitResult(SubmitStatus.REJECTED_PLAYER_QUOTA, null);
        }
        if (!globalBucket.hasOne()) {
            return new SubmitResult(SubmitStatus.REJECTED_GLOBAL_QUOTA, null);
        }

        // 先登记，实际派发物理任务时扣额度（撤销已发出任务不返还）
        long reqId = nextRequestId++;
        SearchToken token = new SearchToken(nextSessionEpoch, reqId, playerId, structureId, new PhysicalChunkKey(dimensionId, chunkX, chunkZ));
        ActiveRequest req = new ActiveRequest(token);
        requestsById.put(reqId, req);
        playerRequestId.put(playerId, reqId);
        pendingQueue.addLast(reqId);
        return new SubmitResult(SubmitStatus.ACCEPTED, token);
    }

    /**
     * 取消/退出/切模式撤销指定请求（仅按精确三元组识别，绝不影响玩家后来重搜的新请求）。
     */
    public synchronized boolean revoke(SearchToken token) {
        if (token == null || token.sessionEpoch() != nextSessionEpoch) {
            return false;
        }
        ActiveRequest req = requestsById.get(token.requestId());
        if (req == null || req.token.sessionEpoch() != token.sessionEpoch() || !req.token.ownerId().equals(token.ownerId())) {
            return false;
        }
        req.revoked = true;
        requestsById.remove(token.requestId());
        Long bound = playerRequestId.get(token.ownerId());
        if (bound != null && bound == token.requestId()) {
            playerRequestId.remove(token.ownerId());
        }
        pendingQueue.remove(token.requestId());
        if (req.physicalTaskId > 0) {
            PhysicalTask task = activeTasksById.get(req.physicalTaskId);
            if (task != null) {
                task.subscriberRequestIds.remove(token.requestId());
                // 若还没进入生成入口且已无任何订阅者，释放物理任务
                if (!task.enteredGeneration && task.subscriberRequestIds.isEmpty()) {
                    activeTasksByChunk.remove(task.chunkKey);
                    activeTasksById.remove(task.physicalTaskId);
                }
            }
        }
        return true;
    }

    /**
     * 模拟一次旧清理消息到达：严格校验三元组，防止误删同玩家的新请求。
     */
    public synchronized boolean staleCleanup(SearchToken staleToken, long stalePhysicalTaskId) {
        if (staleToken == null || staleToken.sessionEpoch() != nextSessionEpoch) {
            return false;
        }
        ActiveRequest cur = requestsById.get(staleToken.requestId());
        if (cur == null) {
            return false;
        }
        if (cur.physicalTaskId != stalePhysicalTaskId) {
            return false;
        }
        return revoke(staleToken);
    }

    /**
     * 每 tick 调度：补令牌桶 -> 轮转最多派发 1 个物理任务（合并同区块），在途不超过 4。
     */
    public synchronized List<Long> tickDispatch(int elapsedTicks) {
        globalBucket.refillTicks(elapsedTicks);
        for (TokenBucket b : playerBuckets.values()) {
            b.refillTicks(elapsedTicks);
        }
        List<Long> newlyCreatedTasks = new ArrayList<>();
        int dispatchedCount = 0;

        int tries = pendingQueue.size();
        while (tries-- > 0 && !pendingQueue.isEmpty() && dispatchedCount < MAX_DISPATCH_PER_TICK) {
            Long reqId = pendingQueue.pollFirst();
            ActiveRequest req = requestsById.get(reqId);
            if (req == null || req.revoked) {
                continue;
            }
            PhysicalTask existing = activeTasksByChunk.get(req.token.targetChunk());
            if (existing != null && !existing.enteredGeneration) {
                // 同区块合并，扣个人额度，不新增物理任务
                TokenBucket pb = playerBuckets.computeIfAbsent(req.token.ownerId(), k -> new TokenBucket(PLAYER_BURST, PLAYER_REFILL_PER_MIN));
                if (!pb.hasOne()) {
                    pendingQueue.addLast(reqId);
                    continue;
                }
                pb.consumeOne();
                existing.subscriberRequestIds.add(reqId);
                req.physicalTaskId = existing.physicalTaskId;
                req.dispatched = true;
                continue;
            }
            if (activeTasksById.size() >= MAX_IN_FLIGHT_PHYSICAL_TASKS) {
                pendingQueue.addLast(reqId);
                break;
            }
            TokenBucket pb = playerBuckets.computeIfAbsent(req.token.ownerId(), k -> new TokenBucket(PLAYER_BURST, PLAYER_REFILL_PER_MIN));
            if (!pb.hasOne() || !globalBucket.hasOne()) {
                pendingQueue.addLast(reqId);
                continue;
            }
            pb.consumeOne();
            globalBucket.consumeOne();

            long taskId = nextPhysicalTaskId++;
            PhysicalTask task = new PhysicalTask(taskId, req.token.targetChunk());
            task.subscriberRequestIds.add(reqId);
            activeTasksByChunk.put(task.chunkKey, task);
            activeTasksById.put(taskId, task);
            req.physicalTaskId = taskId;
            req.dispatched = true;
            newlyCreatedTasks.add(taskId);
            dispatchedCount++;
        }
        return newlyCreatedTasks;
    }

    /**
     * 生成入口分界：一次性冻结当前仍有效的订阅者所授权的结构集合。
     */
    public synchronized Set<String> enterStructureStarts(PhysicalChunkKey chunkKey) {
        PhysicalTask task = activeTasksByChunk.get(chunkKey);
        if (task == null) {
            return Set.of();
        }
        Set<String> frozen = new LinkedHashSet<>();
        for (Long reqId : task.subscriberRequestIds) {
            ActiveRequest req = requestsById.get(reqId);
            if (req != null && !req.revoked) {
                frozen.add(req.token.structureId());
            }
        }
        task.frozenEntryGrants = Set.copyOf(frozen);
        task.enteredGeneration = true;
        return task.frozenEntryGrants;
    }

    /**
     * 物理任务完成回报：仅向「三元组仍匹配、未撤销、且当前仍具备搜索权限」的订阅者交付。
     */
    public synchronized List<DeliveryDecision> completePhysicalTask(
            PhysicalChunkKey chunkKey,
            Set<String> generatedStructures,
            java.util.function.BiPredicate<UUID, String> livePermissionCheck
    ) {
        PhysicalTask task = activeTasksByChunk.remove(chunkKey);
        if (task == null) {
            return List.of();
        }
        activeTasksById.remove(task.physicalTaskId);
        task.completed = true;
        List<DeliveryDecision> decisions = new ArrayList<>();
        Set<String> actual = generatedStructures == null ? Set.of() : generatedStructures;

        for (Long reqId : List.copyOf(task.subscriberRequestIds)) {
            ActiveRequest req = requestsById.remove(reqId);
            if (req == null || req.revoked || req.token.sessionEpoch() != nextSessionEpoch) {
                continue;
            }
            Long bound = playerRequestId.get(req.token.ownerId());
            if (bound != null && bound == reqId) {
                playerRequestId.remove(req.token.ownerId());
            }
            if (!livePermissionCheck.test(req.token.ownerId(), req.token.structureId())) {
                decisions.add(new DeliveryDecision(false, "permission_revoked_before_delivery", req.token));
                continue;
            }
            if (actual.contains(req.token.structureId())) {
                decisions.add(new DeliveryDecision(true, "hit", req.token));
            } else {
                decisions.add(new DeliveryDecision(false, "not_generated_in_chunk", req.token));
            }
        }
        return decisions;
    }

    public synchronized int activeRequestCount() {
        return requestsById.size();
    }

    public synchronized int inFlightTaskCount() {
        return activeTasksById.size();
    }

    public synchronized long currentSessionEpoch() {
        return nextSessionEpoch;
    }

    /**
     * 关服/维度卸载收尾：推进会话代次并清空全部活动请求、任务与授权。重启后不恢复。
     */
    public synchronized void clearAllOnShutdown() {
        nextSessionEpoch++;
        playerRequestId.clear();
        requestsById.clear();
        pendingQueue.clear();
        activeTasksByChunk.clear();
        activeTasksById.clear();
    }
}
