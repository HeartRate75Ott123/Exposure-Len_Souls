package com.plumejade.lensouls.jicanggui.combat;

import com.plumejade.lensouls.jicanggui.action.Phase1Actions;
import com.plumejade.lensouls.jicanggui.action.Phase2Actions;
import com.plumejade.lensouls.jicanggui.action.PhaseTransitionAction;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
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
 * 智能战术招式调度引擎：
 * <ul>
 *   <li>4 招滑动历史队列衰减（禁连放同招 + 强抑 A-B-A 乒乓复读）；</li>
 *   <li>招式类别共享冷却（杜绝连环投技、无限瞬身或无限远程消耗）；</li>
 *   <li>情境感知动态调权（举盾破防、吃药/拉弓突袭、贴脸贪刀弹反、绕背大横扫）；</li>
 *   <li>派生连招严格校验目标冷却与类别冷却，保证套路丰富且不失控。</li>
 * </ul>
 */
public final class BossActionManager {

    private static final int HISTORY_LIMIT = 4;

    private final JicangguiEntity boss;
    private final Map<String, Supplier<BossAction>> registry = new LinkedHashMap<>();
    private final Map<String, BossAction> templates = new HashMap<>();
    private final Map<String, Integer> cooldowns = new HashMap<>();
    private final Map<BossAction.ActionCategory, Integer> categoryCooldowns = new EnumMap<>(BossAction.ActionCategory.class);
    private final Deque<String> recentHistory = new ArrayDeque<>(HISTORY_LIMIT + 1);

    @Nullable
    private BossAction current;
    private int recoveryTicks;
    private int ticksSinceLastBlink = 100;
    private int ticksSinceLastQuickstep = 100;

    public BossActionManager(JicangguiEntity boss) {
        this.boss = boss;
        Phase1Actions.registerAll(this);
        Phase2Actions.registerAll(this);
        register("phase_trans_1_to_2", PhaseTransitionAction::new);
    }

    public void register(String id, Supplier<BossAction> factory) {
        registry.put(id, factory);
        templates.put(id, factory.get());
    }

    @Nullable
    public BossAction getCurrent() {
        return current;
    }

    public boolean isBusy() {
        return current != null;
    }

    public int getRecoveryTicks() {
        return recoveryTicks;
    }

    public void resetCooldowns() {
        cooldowns.clear();
        categoryCooldowns.clear();
        recentHistory.clear();
        recoveryTicks = 0;
        ticksSinceLastBlink = 100;
        ticksSinceLastQuickstep = 100;
    }

    /** 检查某招式当前是否可由常规选招或派生分支启动（遵守个人 CD、类别共享 CD 与禁立即复读）。 */
    public boolean isActionReady(String id) {
        BossAction tpl = templates.get(id);
        if (tpl == null) return false;
        if (cooldowns.containsKey(id)) return false;
        // 纯派生收尾招（基础权重 0）不受类别冷却与历史队列锁死
        if (tpl.getWeight() <= 0) return true;
        if (categoryCooldowns.containsKey(tpl.getCategory())) return false;
        return !id.equals(recentHistory.peekFirst());
    }

    public void forceStartAction(String id, @Nullable LivingEntity target) {
        Supplier<BossAction> factory = registry.get(id);
        if (factory == null) return;
        if (current != null) {
            current.stop(boss, true);
        }
        current = factory.get();
        boss.setActiveAction(current.getAnimName(), 0);
        current.start(boss, target);
    }

    public void interruptCurrent() {
        if (current != null) {
            current.stop(boss, true);
            current = null;
            boss.clearActiveAction();
        }
    }

    public void tick(@Nullable LivingEntity target) {
        ticksSinceLastBlink = Math.min(1000, ticksSinceLastBlink + 1);
        ticksSinceLastQuickstep = Math.min(1000, ticksSinceLastQuickstep + 1);

        // 衰减个人冷却
        if (!cooldowns.isEmpty()) {
            cooldowns.entrySet().removeIf(e -> {
                int v = e.getValue() - 1;
                if (v <= 0) return true;
                e.setValue(v);
                return false;
            });
        }
        // 衰减类别共享冷却
        if (!categoryCooldowns.isEmpty()) {
            categoryCooldowns.entrySet().removeIf(e -> {
                int v = e.getValue() - 1;
                if (v <= 0) return true;
                e.setValue(v);
                return false;
            });
        }

        if (current != null) {
            int t = current.getTick();
            boss.setActionTick(t);
            current.step(boss, target);

            // 检查派生连招分支（严格尊重冷却与类别共享冷却，杜绝通过瞬身无限刷同一招）
            String branch = current.tryBranchNextAction(boss, target, t);
            if (branch != null && !branch.equals(current.getId()) && isActionReady(branch) && !boss.isTransitioning()) {
                recordFinishedAction(current);
                current.stop(boss, false);
                current = registry.get(branch).get();
                if (current.getCategory() == BossAction.ActionCategory.MOBILITY) {
                    ticksSinceLastBlink = 0;
                } else if (current.getCategory() == BossAction.ActionCategory.QUICKSTEP) {
                    ticksSinceLastQuickstep = 0;
                }
                boss.setActiveAction(current.getAnimName(), 0);
                current.start(boss, target);
                return;
            }

            if (current.isFinished()) {
                BossAction finished = current;
                recordFinishedAction(finished);
                finished.stop(boss, false);
                current = null;
                boss.clearActiveAction();
                recoveryTicks = finished.getRecoveryTicks(boss);
            }
            return;
        }

        if (boss.isTransitioning() || target == null || !target.isAlive()) return;
        if (recoveryTicks > 0) {
            recoveryTicks--;
            return;
        }

        BossAction.CombatContext ctx = BossAction.CombatContext.capture(boss, target);
        BossAction chosen = pickAction(target, ctx, true);
        if (chosen == null) {
            // 兜底放宽类别冷却与最近 1 招禁令，防止极端情况下发呆卡死
            chosen = pickAction(target, ctx, false);
        }
        if (chosen == null && ctx.dist() > 8.5D && ticksSinceLastBlink >= 14) {
            // 远距兜底：若玩家拉远且所有中远程招全在冷却，直接大闪追进不站桩
            String blinkId = boss.getPhase() == 2 ? "p2_blink_rush" : "p1_blink_step";
            Supplier<BossAction> blinkFactory = registry.get(blinkId);
            if (blinkFactory != null) {
                chosen = blinkFactory.get();
            }
        }
        if (chosen == null && ctx.dist() > 3.6D && ticksSinceLastQuickstep >= 10) {
            // 中距兜底：消除 4~8.5 格死区发呆，直接用物理小闪垫步跨入斩击范围
            String qsId = boss.getPhase() == 2 ? "p2_quick_step" : "p1_quick_step";
            Supplier<BossAction> qsFactory = registry.get(qsId);
            if (qsFactory != null) {
                chosen = qsFactory.get();
            }
        }
        if (chosen == null) return;

        current = chosen;
        if (current.getCategory() == BossAction.ActionCategory.MOBILITY) {
            ticksSinceLastBlink = 0;
        } else if (current.getCategory() == BossAction.ActionCategory.QUICKSTEP) {
            ticksSinceLastQuickstep = 0;
        }
        boss.setActiveAction(current.getAnimName(), 0);
        current.start(boss, target);
    }

    @Nullable
    private BossAction pickAction(LivingEntity target, BossAction.CombatContext ctx, boolean strict) {
        List<BossAction> candidates = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        int totalWeight = 0;

        for (Map.Entry<String, Supplier<BossAction>> entry : registry.entrySet()) {
            String id = entry.getKey();
            if ("phase_trans_1_to_2".equals(id)) continue;
            if (cooldowns.containsKey(id)) continue;

            BossAction tpl = templates.get(id);
            if (tpl == null || tpl.getWeight() <= 0) continue;
            if (strict && categoryCooldowns.containsKey(tpl.getCategory())) continue;
            if (!tpl.canUse(boss, target, ctx.dist())) continue;

            int baseW = tpl.computeDynamicWeight(boss, target, ctx);
            if (baseW <= 0) continue;

            double histMult = historyMultiplier(id, strict);
            if (histMult <= 0.0D) continue;

            int finalW = Math.max(1, (int) Math.round(baseW * histMult));
            candidates.add(entry.getValue().get());
            weights.add(finalW);
            totalWeight += finalW;
        }

        if (candidates.isEmpty() || totalWeight <= 0) return null;

        int roll = boss.getRandom().nextInt(totalWeight);
        int acc = 0;
        for (int i = 0; i < candidates.size(); i++) {
            acc += weights.get(i);
            if (roll < acc) {
                return candidates.get(i);
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    /** 4 招滑动历史衰减：禁连放同招，强抑 A-B-A 乒乓，温和压制近期高频招。 */
    private double historyMultiplier(String id, boolean strict) {
        int idx = 0;
        for (String h : recentHistory) {
            if (h.equals(id)) {
                return switch (idx) {
                    case 0 -> strict ? 0.0D : 0.15D;
                    case 1 -> 0.22D;
                    case 2 -> 0.52D;
                    default -> 0.78D;
                };
            }
            idx++;
        }
        return 1.0D;
    }

    private void recordFinishedAction(BossAction action) {
        if (action.getCooldownTicks() > 0) {
            cooldowns.put(action.getId(), action.getCooldownTicks());
        }
        int catCd = getCategoryCooldown(action.getCategory(), boss.getPhase());
        if (catCd > 0) {
            categoryCooldowns.merge(action.getCategory(), catCd, Math::max);
        }
        // 纯派生终结技（weight == 0）与小闪垫步（QUICKSTEP）不冲淡进攻招历史队列，
        // 杜绝“重劈 → 小闪 → 重劈”绕过防复读惩罚
        if (action.getWeight() > 0
                && action.getCategory() != BossAction.ActionCategory.TRANSITION
                && action.getCategory() != BossAction.ActionCategory.QUICKSTEP) {
            recentHistory.addFirst(action.getId());
            while (recentHistory.size() > HISTORY_LIMIT) {
                recentHistory.removeLast();
            }
        }
    }

    private static int getCategoryCooldown(BossAction.ActionCategory category, int phase) {
        boolean p2 = phase == 2;
        return switch (category) {
            case QUICKSTEP -> p2 ? 14 : 18;
            case GRAB -> p2 ? 105 : 120;
            case MOBILITY -> p2 ? 36 : 44;
            case RANGED_ZONE -> p2 ? 40 : 48;
            case COUNTER -> 75;
            case ULTIMATE -> 220;
            case MELEE, TRANSITION -> 0;
        };
    }
}
