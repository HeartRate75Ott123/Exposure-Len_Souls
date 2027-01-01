package com.plumejade.lensouls.entity;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonChargePlayerPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 借体 Boss 专项适配钩子（按 DS-5 B/C/D 风险分级集中管理）。
 * <p>
 * 全部第三方反射查找按 {@code Class<?>+成员名} 缓存，缺模组/版本差异时静默降级，绝不崩服。
 */
public final class PhantomCompatHooks {

    private static final Optional<Field> MISSING_FIELD = Optional.empty();
    private static final Optional<Method> MISSING_METHOD = Optional.empty();
    private static final Map<String, Optional<Field>> FIELD_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Method>> METHOD_CACHE = new ConcurrentHashMap<>();

    private PhantomCompatHooks() {}

    // ========== 反射缓存工具 ==========

    @Nullable
    private static Field cachedField(Class<?> clazz, String name) {
        String key = clazz.getName() + "#" + name;
        return FIELD_CACHE.computeIfAbsent(key, k -> {
            for (Class<?> c = clazz; c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return Optional.of(f);
                } catch (NoSuchFieldException ignored) {}
            }
            return MISSING_FIELD;
        }).orElse(null);
    }

    @Nullable
    private static Method cachedMethod(Class<?> clazz, String name, Class<?>... params) {
        StringBuilder sb = new StringBuilder(clazz.getName()).append('#').append(name).append('(');
        for (Class<?> p : params) sb.append(p.getName()).append(',');
        sb.append(')');
        return METHOD_CACHE.computeIfAbsent(sb.toString(), k -> {
            for (Class<?> c = clazz; c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    Method m = c.getDeclaredMethod(name, params);
                    m.setAccessible(true);
                    return Optional.of(m);
                } catch (NoSuchMethodException ignored) {}
            }
            return MISSING_METHOD;
        }).orElse(null);
    }

    private static void setIntSafe(Object target, String fieldName, int value) {
        Field f = cachedField(target.getClass(), fieldName);
        if (f == null || f.getType() != int.class) return;
        try { f.setInt(target, value); } catch (Throwable ignored) {}
    }

    private static void clampIntMax(Object target, String fieldName, int maxValue) {
        Field f = cachedField(target.getClass(), fieldName);
        if (f == null || f.getType() != int.class) return;
        try {
            if (f.getInt(target) > maxValue) f.setInt(target, maxValue);
        } catch (Throwable ignored) {}
    }

    private static void setBoolSafe(Object target, String fieldName, boolean value) {
        Field f = cachedField(target.getClass(), fieldName);
        if (f == null || f.getType() != boolean.class) return;
        try { f.setBoolean(target, value); } catch (Throwable ignored) {}
    }

    private static void setObjectSafe(Object target, String fieldName, Object value) {
        Field f = cachedField(target.getClass(), fieldName);
        if (f == null) return;
        try { f.set(target, value); } catch (Throwable ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static <T> void setDataAccessor(Entity entity, String fieldName, T value) {
        Field f = cachedField(entity.getClass(), fieldName);
        if (f == null) return;
        try {
            Object raw = f.get(null);
            if (raw instanceof EntityDataAccessor<?> acc) {
                entity.getEntityData().set((EntityDataAccessor<T>) acc, value);
            }
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static <T> T getDataAccessor(Entity entity, String fieldName, T fallback) {
        Field f = cachedField(entity.getClass(), fieldName);
        if (f == null) return fallback;
        try {
            Object raw = f.get(null);
            if (raw instanceof EntityDataAccessor<?> acc) {
                return (T) entity.getEntityData().get((EntityDataAccessor<T>) acc);
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static void invokeNoArg(Object target, String methodName) {
        Method m = cachedMethod(target.getClass(), methodName);
        if (m == null) return;
        try { m.invoke(target); } catch (Throwable ignored) {}
    }

    private static void invokeOneArg(Object target, String methodName, Class<?> paramType, Object arg) {
        Method m = cachedMethod(target.getClass(), methodName, paramType);
        if (m == null) return;
        try { m.invoke(target, arg); } catch (Throwable ignored) {}
    }

    // ========== 初始化钩子（B/C/D 风险：唤醒 / 锚点 / 休眠解除 / 战斗防逃） ==========

    public static void onInit(BossPhantomType type, Entity entity, ServerLevel level, double ox, double oy, double oz) {
        if (entity == null || level == null) return;
        BlockPos bp = BlockPos.containing(ox, oy, oz);
        Vec3 pos = new Vec3(ox, oy, oz);
        String mod = type.getModId();

        try {
            // ── 原版 ──
            if (entity instanceof EnderDragon dragon) {
                dragon.setDragonFight(null);
                dragon.setFightOrigin(bp);
                dragon.getPhaseManager().setPhase(EnderDragonPhase.STRAFE_PLAYER);
                return;
            }
            if (entity instanceof WitherBoss wither) {
                wither.setInvulnerableTicks(0);
                return;
            }
            if (entity instanceof Warden warden) {
                warden.setPose(Pose.STANDING);
                return;
            }

            // ── 灾变 ──
            if ("cataclysm".equals(mod)) {
                invokeOneArg(entity, "setHomePos", GlobalPos.class, GlobalPos.of(level.dimension(), bp));
                if (type == BossPhantomType.IGNIS) {
                    Field bf = cachedField(entity.getClass(), "blockingProgress");
                    if (bf != null) bf.set(entity, 10.0f);
                    invokeOneArg(entity, "setIsBlocking", boolean.class, true);
                } else if (type == BossPhantomType.THE_HARBINGER) {
                    invokeOneArg(entity, "setIsAct", boolean.class, true);
                    setDataAccessor(entity, "IS_ACT", true);
                } else if (type == BossPhantomType.ANCIENT_REMNANT) {
                    setDataAccessor(entity, "SLEEP", false);
                    invokeOneArg(entity, "setSleep", boolean.class, false);
                }
                return;
            }

            // ── 暮色森林 ──
            if ("twilightforest".equals(mod)) {
                if (type == BossPhantomType.KNIGHT_PHANTOM) {
                    initKnightPhantom(entity);
                } else if (type == BossPhantomType.HYDRA) {
                    setBoolSafe(entity, "renderFakeHeads", true);
                }
                // Naga / Lich / Minoshroom / SnowQueen / UrGhast 均设限制点到召唤位
                invokeOneArg(entity, "setRestrictionPoint", GlobalPos.class, GlobalPos.of(level.dimension(), bp));
                return;
            }

            // ── 永恒星光 ──
            if ("eternal_starlight".equals(mod)) {
                invokeOneArg(entity, "setActivated", boolean.class, true);
                return;
            }

            // ── 传奇怪物 ──
            if ("legendary_monsters".equals(mod)) {
                invokeOneArg(entity, "setSleep", boolean.class, false);
                setIntSafe(entity, "inActiveTicks", 0);
                setIntSafe(entity, "return_to_spawn_ticks", 0);
                return;
            }

            // ── Harsh Encounters ──
            if ("harsh_encounters".equals(mod)) {
                setIntSafe(entity, "inActiveTicks", 0);
                setIntSafe(entity, "returnToSpawnTicks", 0);
                return;
            }

            // ── 辐射荒原 ──
            if ("radiation_zone_reborn".equals(mod)) {
                if (type == BossPhantomType.WASTELANDS_TYRANT) {
                    setDataAccessor(entity, "DATA_sleep", false);
                    setDataAccessor(entity, "DATA_in_sleep_getup", false);
                    setDataAccessor(entity, "DATA_sleep_tick", 0);
                } else if (type == BossPhantomType.SANDSTONE_WITHER) {
                    setDataAccessor(entity, "DATA_spawn_tick", 0);
                }
                return;
            }

            // ── Blackey 主线 ──
            if ("thedecay".equals(mod)) {
                if (type == BossPhantomType.THE_DECAY) {
                    invokeOneArg(entity, "setDormant", boolean.class, false);
                } else if (type == BossPhantomType.BLACK || type == BossPhantomType.LUNA) {
                    invokeOneArg(entity, "setAnchor", BlockPos.class, bp);
                    setObjectSafe(entity, "anchor", bp);
                } else if (type == BossPhantomType.MIRROR_OF_RANCOR) {
                    setObjectSafe(entity, "home", pos);
                }
                return;
            }

            // ── 派蒙之怒 ──
            if ("wrathofpaimon".equals(mod)) {
                setObjectSafe(entity, "home", pos);
                return;
            }

            // ── Archaion ──
            if ("archaion".equals(mod)) {
                Method setSleep = null;
                for (Method m : entity.getClass().getMethods()) {
                    if (m.getName().equals("setSleepingState") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isEnum()) {
                        setSleep = m;
                        break;
                    }
                }
                if (setSleep != null) {
                    Object[] constants = setSleep.getParameterTypes()[0].getEnumConstants();
                    Object chosen = null;
                    for (Object c : constants) {
                        if (c.toString().toUpperCase().contains("AWAKE")) { chosen = c; break; }
                    }
                    if (chosen == null) {
                        for (Object c : constants) {
                            if (!c.toString().toUpperCase().contains("SLEEP")) { chosen = c; break; }
                        }
                    }
                    if (chosen != null) setSleep.invoke(entity, chosen);
                }
                return;
            }

            // ── 幽邃黑暗 ──
            if ("deeperdarker".equals(mod)) {
                setIntSafe(entity, "emergingTime", 0);
                return;
            }

            // ── The Sift ──
            if ("the_sift".equals(mod)) {
                setObjectSafe(entity, "splitOrigin", pos);
                return;
            }

            // ── 逆卡巴拉：觉醒 ──
            if ("fdbosses".equals(mod)) {
                invokeOneArg(entity, "setSpawnPosition", Vec3.class, pos);
                setObjectSafe(entity, "spawnPosition", pos);
                return;
            }

            // ── 首领崛起 ──
            if ("block_factorys_bosses".equals(mod)) {
                setObjectSafe(entity, "homePosition", pos);
                setDataAccessor(entity, "DATA_HOME", bp);
                Method getPhase = cachedMethod(entity.getClass(), "getBossPhase");
                if (getPhase != null && Integer.valueOf(0).equals(getPhase.invoke(entity))) {
                    invokeOneArg(entity, "setBossPhase", int.class, 1);
                }
                return;
            }

            // ── 汇流来世 ──
            if ("confluence".equals(mod)) {
                setBoolSafe(entity, "disengageRetreating", false);
                if (type == BossPhantomType.DEERCLOPS) {
                    setDataAccessor(entity, "DATA_FAR_INVULNERABLE", false);
                }
                return;
            }

            // ── 神明吞噬者 ──
            if ("dog".equals(mod)) {
                setBoolSafe(entity, "departing", false);
                setBoolSafe(entity, "stoleWeather", false);
                setBoolSafe(entity, "restoreWeatherCycle", false);
            }
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[幻灵] {} 专项初始化异常（已跳过）: {}", type.name(), t.getMessage());
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void initKnightPhantom(Entity entity) {
        try {
            if (entity instanceof LivingEntity le) {
                le.setItemSlot(EquipmentSlot.HEAD,
                        new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("twilightforest:phantom_helmet"))));
                le.setItemSlot(EquipmentSlot.CHEST,
                        new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("twilightforest:phantom_chestplate"))));
            }
            Class<?> formationEnum = Class.forName("twilightforest.entity.boss.KnightPhantom$Formation");
            Object attackStart = Enum.valueOf((Class<Enum>) formationEnum, "ATTACK_PLAYER_START");
            Method m = cachedMethod(entity.getClass(), "switchToFormation", formationEnum);
            if (m != null) m.invoke(entity, attackStart);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[幻灵] KnightPhantom init 失败", t);
        }
    }

    // ========== 每 tick 干预钩子（C/D 风险：冷却钳位 / 防撤场 / 多体部件打标） ==========

    public static void onTick(BossPhantomType type, Entity entity, ServerPlayer owner,
                              @Nullable LivingEntity target, int elapsedTicks) {
        if (entity == null || owner == null) return;
        String mod = type.getModId();
        boolean every20 = (elapsedTicks % 20 == 0);

        try {
            // ── 原版 ──
            if (entity instanceof EnderDragon dragon) {
                dragon.setDragonFight(null);
                if (every20 && target != null && target.isAlive()) {
                    dragon.getPhaseManager().setPhase(EnderDragonPhase.CHARGING_PLAYER);
                    if (dragon.getPhaseManager().getCurrentPhase() instanceof DragonChargePlayerPhase charge) {
                        charge.setTarget(target.position());
                    }
                }
                return;
            }
            if (entity instanceof Warden warden) {
                if (elapsedTicks % 10 == 0) {
                    warden.clearAnger(owner);
                    if (target != null && target.isAlive()) {
                        warden.increaseAngerAt(target, 150, false);
                    }
                }
                return;
            }

            // ── 灾变 ──
            if ("cataclysm".equals(mod)) {
                setIntSafe(entity, "homeTicks", 0);
                if (every20) {
                    for (String fn : new String[]{
                            "skill_cooldown", "mode_change_cooldown", "roar_cooldown",
                            "stomp_cooldown", "earthquake_cooldown", "hunting_cooldown",
                            "monoltih_cooldown", "charge_cooldown", "flyattack_cooldown",
                            "grab_cooldown", "masseffect_cooldown", "radagon_cooldown",
                            "spear_swing_cooldown", "spin_cooldown", "uppercut_cooldown"
                    }) {
                        clampIntMax(entity, fn, 20);
                    }
                }
                return;
            }

            // ── 传奇怪物 ──
            if ("legendary_monsters".equals(mod)) {
                setIntSafe(entity, "inActiveTicks", 0);
                setIntSafe(entity, "return_to_spawn_ticks", 0);
                if (every20) {
                    for (String fn : new String[]{
                            "attackCooldown", "smashCooldown", "bigsmashCooldown", "bigsmash2Cooldown",
                            "chargeCooldown", "stunCooldown", "teleportCooldown", "shootCooldown",
                            "doubleSlashCooldown", "bigShootCooldown", "firework_grab_cooldown",
                            "repel_slam_cooldown", "backstep_cooldown", "roarCooldown", "shockCooldown",
                            "tailCooldown", "tailmCooldown", "arm1attackCooldown", "arm2attackCooldown",
                            "runcooldown", "buckshot_cooldown", "shield_stun_cooldown",
                            "stab_finisher_cooldown", "stomp_combo_cooldown", "teleport_slam_cooldown",
                            "ghostComboCooldown", "ghostUppercutCooldown", "grab_and_throw_cooldown",
                            "stab_cooldown", "doubleStabCooldown", "forwardStepCooldown",
                            "shield_combo_cooldown", "synergyCooldown"
                    }) {
                        clampIntMax(entity, fn, 20);
                    }
                }
                return;
            }

            // ── Harsh Encounters ──
            if ("harsh_encounters".equals(mod)) {
                setIntSafe(entity, "inActiveTicks", 0);
                setIntSafe(entity, "returnToSpawnTicks", 0);
                if (every20) {
                    clampIntMax(entity, "seekerSummonCooldown", 20);
                    clampIntMax(entity, "damageCooldown", 10);
                }
                return;
            }

            // ── 汇流来世（防撤场 + 多体部件打标） ──
            if ("confluence".equals(mod)) {
                setBoolSafe(entity, "disengageRetreating", false);
                if (type == BossPhantomType.DEERCLOPS) {
                    setDataAccessor(entity, "DATA_FAR_INVULNERABLE", false);
                }
                if (every20 && entity.level() instanceof ServerLevel sl) {
                    int lvl = entity.getPersistentData().getInt(PhantomDamageHandler.PHANTOM_LEVEL_TAG);
                    if (type == BossPhantomType.EATER_OF_WORLDS) {
                        Method m = cachedMethod(entity.getClass(), "getSegments");
                        if (m != null && m.invoke(entity) instanceof Collection<?> segs) {
                            for (Object o : segs) {
                                if (o instanceof Entity seg) tagPart(seg, owner.getUUID(), type, lvl);
                            }
                        }
                    } else if (type == BossPhantomType.SKELETRON) {
                        Method m = cachedMethod(entity.getClass(), "getHand", int.class);
                        if (m != null) {
                            for (int i = 0; i < 2; i++) {
                                Object h = m.invoke(entity, i);
                                if (h instanceof Entity hand) tagPart(hand, owner.getUUID(), type, lvl);
                            }
                        }
                    } else if (type == BossPhantomType.BRAIN_OF_CTHULHU) {
                        tagUuidCollectionField(sl, entity, "activeNeuronUUIDs", owner.getUUID(), type, lvl);
                    }
                }
                return;
            }

            // ── 神明吞噬者（防撤场 + 体节打标） ──
            if ("dog".equals(mod)) {
                setBoolSafe(entity, "departing", false);
                if (every20 && entity.level() instanceof ServerLevel sl) {
                    int lvl = entity.getPersistentData().getInt(PhantomDamageHandler.PHANTOM_LEVEL_TAG);
                    tagUuidCollectionField(sl, entity, "segmentUUIDs", owner.getUUID(), type, lvl);
                }
                return;
            }

            // ── 逆卡巴拉：觉醒（防回传送点） ──
            if ("fdbosses".equals(mod)) {
                if (every20) {
                    Vec3 anchor = target != null && target.isAlive() ? target.position() : entity.position();
                    invokeOneArg(entity, "setSpawnPosition", Vec3.class, anchor);
                    setObjectSafe(entity, "spawnPosition", anchor);
                }
                return;
            }

            // ── 首领崛起（冷却钳位） ──
            if ("block_factorys_bosses".equals(mod)) {
                if (every20) {
                    Integer cd = getDataAccessor(entity, "DATA_ATTACK_COOLDOWN", 0);
                    if (cd != null && cd > 20) {
                        setDataAccessor(entity, "DATA_ATTACK_COOLDOWN", 20);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void tagPart(Entity part, UUID ownerId, BossPhantomType type, int level) {
        if (part == null || !part.isAlive()) return;
        part.getPersistentData().putBoolean(PhantomDamageHandler.PHANTOM_MINION_TAG, true);
        part.getPersistentData().putUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG, ownerId);
        part.getPersistentData().putInt(PhantomDamageHandler.PHANTOM_LEVEL_TAG, Math.max(1, level));
        part.getPersistentData().putString(PhantomDamageHandler.PHANTOM_TYPE_TAG, type.name());
        if (part instanceof LivingEntity le) {
            le.setInvulnerable(true);
        }
    }

    private static void tagUuidCollectionField(ServerLevel level, Entity ownerEntity, String fieldName,
                                               UUID ownerId, BossPhantomType type, int phantomLevel) {
        Field f = cachedField(ownerEntity.getClass(), fieldName);
        if (f == null) return;
        try {
            Object raw = f.get(ownerEntity);
            if (!(raw instanceof Collection<?> col)) return;
            for (Object o : col) {
                if (o instanceof UUID id) {
                    Entity seg = level.getEntity(id);
                    if (seg != null) tagPart(seg, ownerId, type, phantomLevel);
                }
            }
        } catch (Throwable ignored) {}
    }

    // ========== 退场/死亡清理钩子（多体部件 / 牢笼 / 随从回收） ==========

    public static void onDiscardByEntity(Entity entity) {
        if (entity == null || !(entity.level() instanceof ServerLevel sl)) return;
        String typeName = entity.getPersistentData().getString(PhantomDamageHandler.PHANTOM_TYPE_TAG);
        BossPhantomType type = BossPhantomType.fromNameSafe(typeName);
        if (type == null) {
            type = BossPhantomType.fromEntityId(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        }
        onDiscard(type, entity, sl);
    }

    public static void onDiscard(@Nullable BossPhantomType type, Entity entity, ServerLevel level) {
        if (entity == null || level == null) return;
        try {
            if (type == BossPhantomType.EATER_OF_WORLDS) {
                invokeNoArg(entity, "discardSegments");
            } else if (type == BossPhantomType.SKELETRON) {
                Method m = cachedMethod(entity.getClass(), "getHand", int.class);
                if (m != null) {
                    for (int i = 0; i < 2; i++) {
                        Object h = m.invoke(entity, i);
                        if (h instanceof Entity hand && hand.isAlive()) hand.discard();
                    }
                }
            } else if (type == BossPhantomType.BRAIN_OF_CTHULHU) {
                discardUuidCollectionField(level, entity, "activeNeuronUUIDs");
            } else if (type == BossPhantomType.DEVOURER_HEAD) {
                discardUuidCollectionField(level, entity, "segmentUUIDs");
            } else if (type == BossPhantomType.AZAZEL) {
                invokeOneArg(entity, "clearPrison", ServerLevel.class, level);
            }
        } catch (Throwable ignored) {}

        // 若召唤者已无其他活跃幻灵，回收其 64 格内残留的幻灵随从（触手/小怪/神经细胞等）
        UUID ownerId = entity.getPersistentData().hasUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG)
                ? entity.getPersistentData().getUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG)
                : null;
        if (ownerId != null && BossPhantomManager.getInstance().countActiveForPlayer(ownerId) == 0) {
            AABB box = entity.getBoundingBox().inflate(64.0);
            for (Entity e : level.getEntities(entity, box)) {
                var pd = e.getPersistentData();
                if (!pd.getBoolean(PhantomDamageHandler.PHANTOM_MINION_TAG)) continue;
                if (pd.hasUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG)
                        && ownerId.equals(pd.getUUID(PhantomDamageHandler.PHANTOM_OWNER_TAG))) {
                    if (e instanceof Mob || e instanceof LivingEntity) {
                        e.discard();
                    }
                }
            }
        }
    }

    private static void discardUuidCollectionField(ServerLevel level, Entity ownerEntity, String fieldName) {
        Field f = cachedField(ownerEntity.getClass(), fieldName);
        if (f == null) return;
        try {
            Object raw = f.get(ownerEntity);
            if (!(raw instanceof Collection<?> col)) return;
            for (Object o : col) {
                if (o instanceof UUID id) {
                    Entity seg = level.getEntity(id);
                    if (seg != null && seg.isAlive()) seg.discard();
                }
            }
        } catch (Throwable ignored) {}
    }

    // ========== 同源二阶段觉醒（phantom_phase2_sync） ==========

    /**
     * 若目标 Boss 支持独立二阶段/觉醒形态，切换至二阶段并返回 {@code true}；
     * 否则返回 {@code false}（调用方改发同源共鸣保底：驻场 +20%、入场冲击 +25%）。
     */
    public static boolean tryActivatePhase2(BossPhantomType type, Entity entity, ServerLevel level) {
        if (type == null || entity == null || level == null) return false;
        try {
            return switch (type) {
                case EYE_OF_CTHULHU -> {
                    setDataAccessor(entity, "DATA_COMBAT_STAGE", 1);
                    yield true;
                }
                case BRAIN_OF_CTHULHU -> {
                    setDataAccessor(entity, "DATA_PHASE_TWO", true);
                    setBoolSafe(entity, "phase2", true);
                    invokeNoArg(entity, "enterPhaseTwo");
                    yield true;
                }
                case WALL_OF_FLESH -> {
                    setDataAccessor(entity, "DATA_PHASE_TWO", true);
                    yield true;
                }
                case HILL_OF_FLESH, SKELETRON -> {
                    setBoolSafe(entity, "phase2", true);
                    yield true;
                }
                case SANDSTONE_WITHER -> {
                    setDataAccessor(entity, "DATA_in_phase3", true);
                    yield true;
                }
                case WASTELANDS_TYRANT -> {
                    setDataAccessor(entity, "DATA_phase", 2);
                    yield true;
                }
                case PAIMON -> {
                    invokeOneArg(entity, "setPhased", boolean.class, true);
                    invokeOneArg(entity, "debugPhase", int.class, 2);
                    yield true;
                }
                case DEVOURER_HEAD -> {
                    invokeNoArg(entity, "setPhaseTwo");
                    yield true;
                }
                case DEVISER, VOLTAIC_STORM_ELEMENTAL, LAST_OF_DEEPSLATE,
                     LUNAR_MONSTROSITY, STARLIGHT_GOLEM, THE_GATEKEEPER, SHULKER_MIMIC -> {
                    invokeOneArg(entity, "setPhase", int.class, 2);
                    yield true;
                }
                case BLACK -> {
                    Method m = cachedMethod(entity.getClass(), "devJumpToPhase", ServerLevel.class, int.class);
                    if (m != null) { m.invoke(entity, level, 2); yield true; }
                    yield false;
                }
                case THE_DECAY -> {
                    invokeNoArg(entity, "completePhase2Entry");
                    yield true;
                }
                case AZAZEL_HUMAN -> {
                    setDataAccessor(entity, "IS_PHASE_2", true);
                    setBoolSafe(entity, "phase2Triggered", true);
                    yield true;
                }
                case GEBURAH -> {
                    setDataAccessor(entity, "SECOND_PHASE", true);
                    yield true;
                }
                case INFERNAL_DRAGON, UNDERWORLD_KNIGHT -> {
                    invokeOneArg(entity, "setBossPhase", int.class, 2);
                    yield true;
                }
                case WITHER -> {
                    if (entity instanceof WitherBoss wb) {
                        wb.setHealth(wb.getMaxHealth() * 0.49f);
                        yield true;
                    }
                    yield false;
                }
                default -> false;
            };
        } catch (Throwable t) {
            LenSouls.LOGGER.warn("[幻灵] {} 二阶段觉醒失败: {}", type.name(), t.getMessage());
            return false;
        }
    }
}
