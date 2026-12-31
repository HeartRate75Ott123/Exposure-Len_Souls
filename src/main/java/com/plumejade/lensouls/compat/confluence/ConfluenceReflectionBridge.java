package com.plumejade.lensouls.compat.confluence;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 汇流来世（Confluence 1.2.15）运行时反射桥接。
 * <p>
 * 全程零 {@code org.confluence.*} 编译期引用，所有反射句柄按需缓存并具备安全降级；
 * 专用服务端与客户端均安全可加载。
 */
public final class ConfluenceReflectionBridge {

    private static final AtomicBoolean HARDMODE_BLOCK_LOGGED = new AtomicBoolean(false);
    private static final AtomicBoolean HARDMODE_REFILL_LOGGED = new AtomicBoolean(false);
    private static final AtomicBoolean AUDIT_LOGGED = new AtomicBoolean(false);

    private static final Map<Class<?>, Field> FORCE_START_FIELDS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Method> CAN_START_METHODS = new ConcurrentHashMap<>();
    private static final Field MISSING_FIELD;

    private static volatile boolean initialized;
    private static Method extraInvOf;
    private static Method extraInvSync;
    private static Object killBoardInstance;
    private static Method killBoardIsFleshDefeated;
    private static Method killBoardIsDefeated;
    private static Method killBoardIsAllMechDefeated;
    private static Method killBoardGetGamePhase;
    private static Object hardmodeConvertorInstance;
    private static Method hardmodeIsStarted;
    private static Method hardmodeIsCompleted;
    private static Field hardmodeSanctification;
    private static Method modUtilsGetBossSpawnPos;
    private static Method bossSummonsSummon;

    static {
        Field sentinel = null;
        try {
            sentinel = ConfluenceReflectionBridge.class.getDeclaredField("AUDIT_LOGGED");
        } catch (NoSuchFieldException ignored) {
        }
        MISSING_FIELD = sentinel;
    }

    private ConfluenceReflectionBridge() {
    }

    public static void ensureInit() {
        if (initialized) {
            return;
        }
        synchronized (ConfluenceReflectionBridge.class) {
            if (initialized) {
                return;
            }
            initQuietly();
            initialized = true;
        }
    }

    private static void initQuietly() {
        try {
            Class<?> extraCls = Class.forName("org.confluence.mod.common.attachment.ExtraInventory");
            extraInvOf = extraCls.getMethod("of", LivingEntity.class);
            extraInvSync = extraCls.getMethod("sync", ServerPlayer.class);
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 无法绑定 ExtraInventory 反射句柄: {}", t.toString());
        }

        try {
            Class<?> kbCls = Class.forName("org.confluence.mod.common.data.saved.KillBoard");
            Field instField = kbCls.getField("INSTANCE");
            killBoardInstance = instField.get(null);
            killBoardIsFleshDefeated = findNoArgMethod(kbCls, "isFleshDefeated");
            killBoardIsDefeated = kbCls.getMethod("isDefeated", EntityType.class);
            killBoardIsAllMechDefeated = findNoArgMethod(kbCls, "isAllMechBossDefeated");
            killBoardGetGamePhase = findNoArgMethod(kbCls, "getGamePhase");
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 无法绑定 KillBoard 反射句柄: {}", t.toString());
        }

        try {
            Class<?> hcCls = Class.forName("org.confluence.mod.common.data.saved.HardmodeConvertor");
            Field instField = hcCls.getField("INSTANCE");
            hardmodeConvertorInstance = instField.get(null);
            hardmodeIsStarted = hcCls.getMethod("isStarted");
            hardmodeIsCompleted = hcCls.getMethod("isCompleted");
            Field sanct = hcCls.getDeclaredField("sanctification");
            sanct.setAccessible(true);
            hardmodeSanctification = sanct;
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 无法绑定 HardmodeConvertor 反射句柄: {}", t.toString());
        }

        try {
            Class<?> modUtilsCls = Class.forName("org.confluence.mod.util.ModUtils");
            modUtilsGetBossSpawnPos = modUtilsCls.getMethod(
                    "getBossSpawnPosition", ServerLevel.class, BlockPos.class, boolean.class);
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 无法绑定 ModUtils.getBossSpawnPosition: {}", t.toString());
        }

        try {
            Class<?> bossSummonsCls = Class.forName("org.confluence.mod.common.entity.boss.BossSummons");
            bossSummonsSummon = bossSummonsCls.getMethod(
                    "summon", ServerLevel.class, Mob.class, MobSpawnType.class, Player.class);
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 无法绑定 BossSummons.summon: {}", t.toString());
        }
    }

    private static Method findNoArgMethod(Class<?> cls, String name) {
        try {
            return cls.getMethod(name);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    public static void logStartupAudit() {
        if (!AUDIT_LOGGED.compareAndSet(false, true)) {
            return;
        }
        ensureInit();
        String version = ModList.get().getModContainerById("confluence")
                .map(c -> c.getModInfo().getVersion().toString())
                .orElse("unknown");
        LenSouls.LOGGER.info(
                "[ConfluenceSlim] 已启用汇流精简兼容层 (confluence={}) | "
                        + "Bridge[extraInv={}, killBoard={}, hardmode={}, bossSummon={}] | "
                        + "已隔离: 肉后转化/方块蔓延/自然世界事件/软核改规则/复活延时/词缀/ExtraInventory自动吸取/成长消耗品 | "
                        + "已保留: Boss战斗完整性/TerraCurio饰品/旧存档安全",
                version,
                extraInvOf != null,
                killBoardInstance != null,
                hardmodeConvertorInstance != null,
                bossSummonsSummon != null);
    }

    /**
     * 由 {@code ConfluenceMixinPlugin.patchGameEventSystem} 替换 {@code GameEventSystem.tick()} 中
     * 的 {@code GameEvent.canStart()} 调用。仅放行 {@code forceStart == true} 的显式强制事件。
     */
    public static boolean allowGameEventStart(Object gameEvent) {
        if (gameEvent == null) {
            return false;
        }
        Class<?> cls = gameEvent.getClass();
        Field f = FORCE_START_FIELDS.computeIfAbsent(cls, c -> {
            Class<?> cur = c;
            while (cur != null && cur != Object.class) {
                try {
                    Field declared = cur.getDeclaredField("forceStart");
                    declared.setAccessible(true);
                    return declared;
                } catch (NoSuchFieldException ignored) {
                    cur = cur.getSuperclass();
                }
            }
            return MISSING_FIELD;
        });
        if (f == MISSING_FIELD) {
            return false;
        }
        try {
            if (!f.getBoolean(gameEvent)) {
                return false;
            }
            Method canStart = CAN_START_METHODS.computeIfAbsent(cls, c -> {
                try {
                    Method m = c.getMethod("canStart");
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException e) {
                    return null;
                }
            });
            return canStart != null && Boolean.TRUE.equals(canStart.invoke(gameEvent));
        } catch (Throwable t) {
            return false;
        }
    }

    public static void logHardmodeBlockedOnce() {
        if (HARDMODE_BLOCK_LOGGED.compareAndSet(false, true)) {
            LenSouls.LOGGER.info("[ConfluenceSlim] 已拦截 ModUtils.prepareHardmode()：肉后全局世界转化保持禁用（Boss 击杀记录保留）。");
        }
    }

    public static void logHardmodeRefillPausedOnce(Object convertor) {
        if (!HARDMODE_REFILL_LOGGED.compareAndSet(false, true)) {
            return;
        }
        int pending = getPendingSanctificationCount(convertor);
        if (pending > 0) {
            LenSouls.LOGGER.warn(
                    "[ConfluenceSlim] 检测到旧存档仍有 {} 条待处理的肉后转化任务，已只读暂停 scheduleRefill（未删除存档数据）。",
                    pending);
        } else {
            LenSouls.LOGGER.info("[ConfluenceSlim] 已暂停 HardmodeConvertor.scheduleRefill()。");
        }
    }

    private static int getPendingSanctificationCount(Object convertor) {
        if (convertor == null || hardmodeSanctification == null) {
            return 0;
        }
        try {
            Object list = hardmodeSanctification.get(convertor);
            if (list instanceof Collection<?> col) {
                return col.size();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static Container getExtraInventory(LivingEntity entity) {
        ensureInit();
        if (extraInvOf == null) {
            return null;
        }
        try {
            Object obj = extraInvOf.invoke(null, entity);
            return obj instanceof Container c ? c : null;
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 读取 ExtraInventory 失败: {}", t.toString());
            return null;
        }
    }

    public static void syncExtraInventory(Object extraInv, ServerPlayer player) {
        ensureInit();
        if (extraInv == null || extraInvSync == null) {
            return;
        }
        try {
            extraInvSync.invoke(extraInv, player);
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[ConfluenceSlim] 同步 ExtraInventory 失败: {}", t.toString());
        }
    }

    public static boolean isFleshDefeated() {
        ensureInit();
        if (killBoardInstance != null && killBoardIsFleshDefeated != null) {
            try {
                return Boolean.TRUE.equals(killBoardIsFleshDefeated.invoke(killBoardInstance));
            } catch (Throwable ignored) {
            }
        }
        return isEntityDefeated("confluence:wall_of_flesh") || isEntityDefeated("confluence:hill_of_flesh");
    }

    public static boolean isEntityDefeated(String entityId) {
        ensureInit();
        if (killBoardInstance == null || killBoardIsDefeated == null) {
            return false;
        }
        ResourceLocation id = ResourceLocation.tryParse(entityId);
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            return false;
        }
        try {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
            return Boolean.TRUE.equals(killBoardIsDefeated.invoke(killBoardInstance, type));
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isAllMechBossDefeated() {
        ensureInit();
        if (killBoardInstance != null && killBoardIsAllMechDefeated != null) {
            try {
                return Boolean.TRUE.equals(killBoardIsAllMechDefeated.invoke(killBoardInstance));
            } catch (Throwable ignored) {
            }
        }
        return isEntityDefeated("confluence:the_destroyer")
                && isEntityDefeated("confluence:skeletron_prime")
                && (isEntityDefeated("confluence:retinazer") || isEntityDefeated("confluence:spazmatism"));
    }

    public static String getGamePhaseName() {
        ensureInit();
        if (killBoardInstance == null || killBoardGetGamePhase == null) {
            return "unknown";
        }
        try {
            Object phase = killBoardGetGamePhase.invoke(killBoardInstance);
            return phase == null ? "null" : phase.toString();
        } catch (Throwable ignored) {
            return "error";
        }
    }

    public static String getHardmodeStatusSummary() {
        ensureInit();
        if (hardmodeConvertorInstance == null) {
            return "unavailable";
        }
        try {
            boolean started = hardmodeIsStarted != null && Boolean.TRUE.equals(hardmodeIsStarted.invoke(hardmodeConvertorInstance));
            boolean completed = hardmodeIsCompleted != null && Boolean.TRUE.equals(hardmodeIsCompleted.invoke(hardmodeConvertorInstance));
            int pending = getPendingSanctificationCount(hardmodeConvertorInstance);
            return "started=" + started + ", completed=" + completed + ", pendingTasks=" + pending;
        } catch (Throwable t) {
            return "error:" + t.getClass().getSimpleName();
        }
    }

    public static Vec3 getBossSpawnPosition(ServerLevel level, BlockPos pos, boolean checkSky) {
        ensureInit();
        if (modUtilsGetBossSpawnPos != null) {
            try {
                Object result = modUtilsGetBossSpawnPos.invoke(null, level, pos, checkSky);
                if (result instanceof Vec3 vec) {
                    return vec;
                }
            } catch (Throwable ignored) {
            }
        }
        return new Vec3(pos.getX() + 0.5, pos.getY() + 12.0, pos.getZ() + 0.5);
    }

    public static boolean summonBoss(ServerLevel level, Mob boss, MobSpawnType spawnType, Player summoner) {
        ensureInit();
        if (bossSummonsSummon != null) {
            try {
                Object res = bossSummonsSummon.invoke(null, level, boss, spawnType, summoner);
                return Boolean.TRUE.equals(res);
            } catch (Throwable t) {
                LenSouls.LOGGER.warn("[ConfluenceSlim] 调用 BossSummons.summon 失败: {}", t.toString());
            }
        }
        boolean added = level.addFreshEntity(boss);
        if (!added) {
            boss.discard();
        }
        return added;
    }
}
