package com.plumejade.lensouls.wenjing.combat;

import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 文镜三阶段智能战术调度引擎（连招派生链 + 分级动态后摇 + P3 近身脉冲反制 + 防机械骗招 + 4 招防复读队列）。
 */
public final class WenJingActionManager {

    private static final int HISTORY_LIMIT = 4;

    private final WenJingEntity boss;
    private final Map<String, Supplier<WenJingAction>> registry = new LinkedHashMap<>();
    private final Map<String, WenJingAction> templates = new HashMap<>();
    private final Map<String, Integer> cooldowns = new HashMap<>();
    private final Map<WenJingAction.Category, Integer> categoryCooldowns = new EnumMap<>(WenJingAction.Category.class);
    private final Deque<String> history = new ArrayDeque<>(HISTORY_LIMIT + 1);

    @Nullable
    private WenJingAction current;
    @Nullable
    private String pendingComboFollowUp;
    private int recoveryTicks = 10;
    private long currentActionStartGameTime = -1L;

    public WenJingActionManager(WenJingEntity boss) {
        this.boss = boss;
        WenJingActions.registerAll(this);
    }

    public void register(String id, Supplier<WenJingAction> factory) {
        registry.put(id, factory);
        templates.put(id, factory.get());
    }

    public boolean isBusy() { return current != null; }

    public boolean isRunningAction(String id) { return current != null && id.equals(current.getId()); }

    public void forceStartAction(String id, @Nullable LivingEntity target) {
        Supplier<WenJingAction> factory = registry.get(id);
        if (factory == null) return;
        if (current != null) {
            current.stop(boss, true);
        }
        WenJingAction next = factory.get();
        current = next;
        currentActionStartGameTime = boss.level().getGameTime();
        pendingComboFollowUp = null;
        next.start(boss, target);
        if (current != next) return;
        if (!next.getAnimName().isEmpty()) {
            boss.setActiveAction(next.getAnimName());
        }
        boss.setCastStyle(resolveCastStyle(next.getId()));
    }

    private static int resolveCastStyle(String actionId) {
        return switch (actionId) {
            case "summon_wolves", "phase_2_transition" -> WenJingEntity.CAST_STYLE_WOLF_PURPLE;
            case "p3_wolf_phase_salvo" -> WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
            default -> WenJingEntity.CAST_STYLE_DEFAULT;
        };
    }

    public void interruptCurrent() {
        if (current != null) {
            current.stop(boss, true);
            current = null;
            pendingComboFollowUp = null;
            boss.clearActiveAction();
        }
    }

    public void tick(@Nullable LivingEntity target) {
        cooldowns.entrySet().removeIf(e -> {
            int next = e.getValue() - 1;
            if (next <= 0) return true;
            e.setValue(next);
            return false;
        });
        categoryCooldowns.entrySet().removeIf(e -> {
            int next = e.getValue() - 1;
            if (next <= 0) return true;
            e.setValue(next);
            return false;
        });

        if (current != null) {
            WenJingAction action = current;
            action.tickAction(boss, target);
            if (current != action) return;
            if (action.isFinished()) {
                String finishedId = action.getId();
                WenJingAction.Category finishedCat = action.getCategory();
                long startedAt = currentActionStartGameTime;
                current = null;
                action.stop(boss, false);
                boss.clearActiveAction();
                applyCooldown(action);
                if (boss.getPhase() >= 3 && !"p3_overclock_meteor".equals(finishedId)
                        && (finishedCat == WenJingAction.Category.GUN_MELEE
                                || finishedCat == WenJingAction.Category.TELEGRAPH_AOE
                                || finishedCat == WenJingAction.Category.BARRAGE
                                || finishedCat == WenJingAction.Category.SUMMON)) {
                    boss.onP3OffensiveActionFinished(startedAt);
                }

                // 意图驱动的连招派生（轻中招接战术追击，大幅缩短无聊发呆！）
                pendingComboFollowUp = resolveComboFollowUp(finishedId, target);
                if (pendingComboFollowUp != null) {
                    recoveryTicks = 4; // 0.2s 紧促节奏切换
                } else {
                    recoveryTicks = switch (finishedCat) {
                        case BLINK, GUN_MELEE -> boss.getPhase() >= 3 ? 6 : 8;
                        case CONSTRUCT, SUMMON -> 10;
                        case TELEGRAPH_AOE -> 12;
                        case BARRAGE -> 14;
                        case ULTIMATE -> 18;
                        case TRANSITION -> 0;
                        default -> 8;
                    };
                }
            }
            return;
        }

        if (boss.isTransitioning()) return;
        if (recoveryTicks > 0) {
            recoveryTicks--;
            return;
        }
        if (target == null || !target.isAlive()) return;

        // 三阶段进场必放一次【矩阵斩舰炮】
        if (boss.getPhase() == 3 && !boss.isP3OpenerDone()) {
            boss.markP3OpenerDone();
            forceStartAction("p3_matrix_cannon", target);
            return;
        }

        double dist = boss.distanceTo(target);

        // 全阶段高空反制：目标持续高空作战 >= 20s（400t）时，主动抢占发起【超频瞬步·坠星】捕空砸地！
        if (boss.isAerialSlamForced() && dist <= 68.0D
                && !cooldowns.containsKey("p3_overclock_meteor")
                && !categoryCooldowns.containsKey(WenJingAction.Category.ULTIMATE)) {
            forceStartAction("p3_overclock_meteor", target);
            return;
        }

        // 三阶段终结技【超频瞬步·坠星】三轨高优触发（三阶段全程禁钩锁，优先于连招派生与贴身震退，支持地面砸地与高空捕空双路径）：
        // 1) 血量 < 22% 首次必放保底；
        // 2) 连续挨打 >= 5 次或 3.5s 内累计承伤 >= 10% 最大生命值（80% 即时抢占反打）；
        // 3) 连续 3 招进攻落空或 >= 9s 未命中目标（80% 即时抢占锁头破局）。
        if (boss.getPhase() >= 3 && dist <= 52.0D
                && !cooldowns.containsKey("p3_overclock_meteor")
                && !categoryCooldowns.containsKey(WenJingAction.Category.ULTIMATE)
                && !"p3_overclock_meteor".equals(history.peekFirst())) {
            float hpRatio = boss.getHealth() / Math.max(1.0F, boss.getMaxHealth());
            boolean firstLowHpGuarantee = hpRatio < 0.22F && !boss.isMeteorUnlockedUsed();
            boolean reactiveTrigger = (boss.isP3HeavyPressureTriggered() || boss.isP3WhiffBreakoutTriggered())
                    && boss.getRandom().nextFloat() < 0.80F;
            if (firstLowHpGuarantee || reactiveTrigger) {
                forceStartAction("p3_overclock_meteor", target);
                return;
            }
        }

        // 优先执行挂起的战术连招派生
        if (pendingComboFollowUp != null) {
            String nextId = pendingComboFollowUp;
            pendingComboFollowUp = null;
            WenJingAction tpl = templates.get(nextId);
            if (tpl != null && !cooldowns.containsKey(nextId) && tpl.canUse(boss, target, dist)) {
                forceStartAction(nextId, target);
                return;
            }
        }

        // 三阶段贴身反制（<= 5.5 格且冷却就绪）：能量脉冲震退 + 侧后方三维瞬步，告别 P3 木桩挨打！
        if (boss.getPhase() >= 3 && dist <= 5.5D && !cooldowns.containsKey("p3_repulse_blink")) {
            forceStartAction("p3_repulse_blink", target);
            return;
        }

        // 一/二阶段贴身反制（空战态跳过落地的钩锁飞跃，直接三维瞬步拉开压制；地面态防机械骗招）
        if (dist <= 5.4D && boss.getPhase() < 3) {
            if (boss.isAerialChaseMode()) {
                if (!cooldowns.containsKey("z_step_blink") && !"z_step_blink".equals(history.peekFirst())) {
                    forceStartAction("z_step_blink", target);
                    return;
                }
            } else if (!cooldowns.containsKey("grapple_vault") && !"grapple_vault".equals(history.peekFirst())) {
                if (boss.getTargetCloseTicks() > 12 || boss.getRandom().nextFloat() < 0.65F) {
                    forceStartAction("grapple_vault", target);
                    return;
                } else if (!cooldowns.containsKey("z_step_blink")) {
                    forceStartAction("z_step_blink", target);
                    return;
                }
            }
        }

        // 加权随机选招
        List<String> candidates = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        int totalWeight = 0;
        boolean anyOnCooldown = false;
        String repeatFallback = null;

        for (Map.Entry<String, WenJingAction> e : templates.entrySet()) {
            String id = e.getKey();
            WenJingAction tpl = e.getValue();
            if (tpl.getCategory() == WenJingAction.Category.TRANSITION) continue;
            if (!tpl.canUse(boss, target, dist)) continue;
            if (cooldowns.containsKey(id) || categoryCooldowns.containsKey(tpl.getCategory())) {
                anyOnCooldown = true;
                continue;
            }
            if (id.equals(history.peekFirst())) {
                repeatFallback = id;
                continue;
            }

            int w = tpl.dynamicWeight(boss, target, dist);
            if (w <= 0) continue;
            int seen = 0;
            for (String h : history) if (h.equals(id)) seen++;
            if (seen > 0) w = Math.max(1, w / (seen + 2));

            candidates.add(id);
            weights.add(w);
            totalWeight += w;
        }

        if (totalWeight <= 0) {
            if (repeatFallback != null) {
                // 已转完 CD 仅因防复读被跳过：允许复读一次，避免因长 CD 技能仍在冷却而干等发呆
                forceStartAction(repeatFallback, target);
                return;
            }
            if (anyOnCooldown) {
                // 所有可用技能均在冷却中：进入短暂走位/3D 追击窗口，绝不无视 CD 强射变成无限机枪
                recoveryTicks = 6;
                return;
            }
            // 目标暂时超出所有可用招式射程：交由空闲追击与空域折跃拉近距离
            recoveryTicks = 8;
            return;
        }

        int roll = boss.getRandom().nextInt(totalWeight);
        int acc = 0;
        String chosen = candidates.get(0);
        for (int i = 0; i < candidates.size(); i++) {
            acc += weights.get(i);
            if (roll < acc) {
                chosen = candidates.get(i);
                break;
            }
        }
        forceStartAction(chosen, target);
    }

    /** 意图驱动的连招派生表：让招式之间形成“位移→压制→封走位→处决”的活人博弈感。 */
    @Nullable
    private String resolveComboFollowUp(String finishedId, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive()) return null;
        double dist = boss.distanceTo(target);
        int phase = boss.getPhase();
        float r = boss.getRandom().nextFloat();

        boolean aerial = boss.isAerialChaseMode();

        return switch (finishedId) {
            case "z_step_blink" -> {
                if (phase == 1 && dist <= (aerial ? 34.0D : 22.0D) && r < (aerial ? 0.68F : 0.60F)) yield "gun_burst";
                if (phase >= 2 && dist >= 4.5D && r < (aerial ? 0.68F : 0.55F)) yield "dogleg_lances";
                yield null;
            }
            case "rune_blast_array" -> (!aerial && dist >= 5.0D && r < 0.48F) ? "railgun_grid" : null;
            case "holo_construct" -> (phase < 3 && dist <= (aerial ? 32.0D : 20.0D) && r < 0.50F) ? "gun_burst" : null;
            case "p3_repulse_blink" -> (r < 0.62F) ? "dogleg_lances" : "railgun_grid";
            default -> null;
        };
    }

    private void applyCooldown(WenJingAction action) {
        cooldowns.put(action.getId(), action.getCooldownTicks());
        int catCd = switch (action.getCategory()) {
            case BARRAGE -> 52;
            case SUMMON -> 72;
            case ULTIMATE -> 150;
            case BLINK -> 28;
            default -> 10;
        };
        if (action.getCategory() != WenJingAction.Category.TRANSITION) {
            categoryCooldowns.put(action.getCategory(), catCd);
            history.addFirst(action.getId());
            while (history.size() > HISTORY_LIMIT) history.removeLast();
        }
    }
}
