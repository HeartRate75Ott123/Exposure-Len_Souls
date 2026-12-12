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
    private int comboDepth;
    private int ticksSinceLastBlink = 100;
    private int ticksSinceLastQuickstep = 100;
    private int consecutiveNavSteps;
    /** 一阶段消后摇全局节流冷却（避免连续每招都取消后摇接小闪/连段导致玩家无反击窗）。 */
    private int p1CancelCooldownTicks;

    public BossActionManager(JicangguiEntity boss) {
        this.boss = boss;
        Phase1Actions.registerAll(this);
        Phase2Actions.registerAll(this);
        register("p1_nav_step", () -> new NavStepAction(false));
        register("p2_nav_step", () -> new NavStepAction(true));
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
        comboDepth = 0;
        ticksSinceLastBlink = 100;
        ticksSinceLastQuickstep = 100;
        consecutiveNavSteps = 0;
        p1CancelCooldownTicks = 0;
    }

    public int getComboDepth() {
        return comboDepth;
    }

    /** 一阶段是否允许触发早取消/消后摇（二阶段不受此节流限制）。 */
    public boolean isP1CancelReady() {
        return boss.getPhase() != 1 || p1CancelCooldownTicks <= 0;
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
        BossAction next = factory.get();
        current = next;
        next.start(boss, target);
        if (current != next) return;
        boss.setActiveAction(next.getActiveAnimName(), 0);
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
        if (p1CancelCooldownTicks > 0) {
            p1CancelCooldownTicks--;
        }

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
            BossAction action = current;
            int t = action.getTick();
            boss.setActionTick(t);
            // 四向寻路小闪期间同步消耗非出招间隔，使小闪落脚瞬间即可无缝衔接下一记进攻招
            if (action.getCategory() == BossAction.ActionCategory.NAV_STEP && recoveryTicks > 0) {
                recoveryTicks--;
            }
            action.step(boss, target);
            // 重入保护：step() 期间可能同步触发玩家死亡撤场（interruptCurrent -> current = null）或 Boss 死亡/转阶段换招
            if (current != action) {
                return;
            }

            // 检查派生连招分支（严格尊重冷却、类别共享冷却与一阶段消后摇节流，杜绝无限取消循环）
            String branch = action.tryBranchNextAction(boss, target, t);
            if (current != action) {
                return;
            }
            if (branch != null && !branch.equals(action.getId()) && isActionReady(branch) && !boss.isTransitioning()) {
                BossAction.ActionCategory fromCat = action.getCategory();
                BossAction nextTpl = templates.get(branch);
                BossAction.ActionCategory toCat = nextTpl != null ? nextTpl.getCategory() : BossAction.ActionCategory.MELEE;
                boolean isP1RecoveryCancel = boss.getPhase() == 1
                        && fromCat != BossAction.ActionCategory.QUICKSTEP
                        && fromCat != BossAction.ActionCategory.NAV_STEP
                        && fromCat != BossAction.ActionCategory.MOBILITY;
                boolean cancelingToQuickstep = toCat == BossAction.ActionCategory.QUICKSTEP;
                // 一阶段仅节流“连续小闪消后摇”，不拦截远距大闪追击，防止玩家拉远时 Boss 原地发呆
                if (isP1RecoveryCancel && cancelingToQuickstep && p1CancelCooldownTicks > 0) {
                    branch = null;
                }
                if (branch != null) {
                    if (isP1RecoveryCancel) {
                        // 触发小闪消后摇：挂 28t（1.4s）防止连环每招秒消；触发攻击派生：挂 16t 防止派生收尾立即接小闪
                        p1CancelCooldownTicks = Math.max(p1CancelCooldownTicks, cancelingToQuickstep ? 28 : 16);
                    }
                    recordFinishedAction(action);
                    action.stop(boss, false);
                    if (current != action) {
                        return;
                    }
                    BossAction next = registry.get(branch).get();
                    current = next;
                    next.start(boss, target);
                    if (current != next) {
                        return;
                    }
                    onActionStarted(next);
                    boss.setActiveAction(next.getActiveAnimName(), 0);
                    return;
                }
            }

            if (action.isFinished()) {
                recordFinishedAction(action);
                action.stop(boss, false);
                if (current != action) {
                    return;
                }
                current = null;
                boss.clearActiveAction();
                if (action.getCategory() != BossAction.ActionCategory.NAV_STEP) {
                    recoveryTicks = action.getRecoveryTicks(boss);
                    if (recoveryTicks >= 3) {
                        comboDepth = 0;
                    }
                }
            }
            return;
        }

        if (boss.isTransitioning() || target == null || !target.isAlive()) return;
        boolean hasLos = boss.getSensing().hasLineOfSight(target);
        double distToTarget = boss.distanceTo(target);

        // 非出招喘息期 / 障碍遮挡寻路期：用四向寻路小闪直接填充，替代原版步行，绝不原地站桩发呆
        if (recoveryTicks > 0) {
            if (recoveryTicks >= 4 || !hasLos || distToTarget > 5.0D) {
                startNavStep(target);
                return;
            }
            recoveryTicks--;
            return;
        }

        // 目标被柱子/墙体遮挡：先用 A* 四向小闪绕障寻路，避免对着墙空挥招式；
        // 若连续 3 步仍无法绕出高墙/掩体，则切大闪瞬移或放行选招防卡死
        if (!hasLos) {
            if ((distToTarget > 12.0D || consecutiveNavSteps >= 3) && ticksSinceLastBlink >= 16) {
                String blinkId = boss.getPhase() == 2 ? "p2_blink_rush" : "p1_blink_step";
                Supplier<BossAction> bf = registry.get(blinkId);
                if (bf != null) {
                    startAction(bf.get(), target);
                    return;
                }
            }
            if (consecutiveNavSteps < 4) {
                startNavStep(target);
                return;
            }
        }

        BossAction.CombatContext ctx = BossAction.CombatContext.capture(boss, target, comboDepth);
        BossAction chosen = pickAction(target, ctx, true);
        if (chosen == null) {
            // 兜底放宽类别冷却与最近 1 招禁令，防止极端情况下发呆卡死
            chosen = pickAction(target, ctx, false);
        }
        if (chosen == null && ctx.dist() > 8.5D && ticksSinceLastBlink >= 12) {
            // 远距兜底：玩家拉远且常规远程全在冷却，直接大闪追进绝不站桩
            String blinkId = boss.getPhase() == 2 ? "p2_blink_rush" : "p1_blink_step";
            Supplier<BossAction> blinkFactory = registry.get(blinkId);
            if (blinkFactory != null) {
                chosen = blinkFactory.get();
            }
        }
        if (chosen == null) {
            // 任意无立即可用进攻招的空窗（含中距死区/全冷却）：统一以四向寻路小闪衔接，零发呆
            startNavStep(target);
            return;
        }

        startAction(chosen, target);
    }

    private void startNavStep(LivingEntity target) {
        String navId = boss.getPhase() == 2 ? "p2_nav_step" : "p1_nav_step";
        Supplier<BossAction> factory = registry.get(navId);
        if (factory == null) return;
        startAction(factory.get(), target);
    }

    private void startAction(BossAction action, @Nullable LivingEntity target) {
        current = action;
        action.start(boss, target);
        if (current != action) return;
        onActionStarted(action);
        boss.setActiveAction(action.getActiveAnimName(), 0);
    }

    private void onActionStarted(BossAction action) {
        BossAction.ActionCategory cat = action.getCategory();
        if (cat == BossAction.ActionCategory.NAV_STEP) {
            consecutiveNavSteps = Math.min(8, consecutiveNavSteps + 1);
            return;
        }
        consecutiveNavSteps = 0;
        if (cat == BossAction.ActionCategory.MOBILITY) {
            ticksSinceLastBlink = 0;
            comboDepth = 0;
        } else if (cat == BossAction.ActionCategory.QUICKSTEP) {
            ticksSinceLastQuickstep = 0;
            // 一阶段小闪不再清零连段深度，避免靠“攻击→小闪→攻击”无限规避节奏减速
            if (boss.getPhase() == 2) {
                comboDepth = 0;
            }
        } else if (cat != BossAction.ActionCategory.TRANSITION
                && cat != BossAction.ActionCategory.NAV_STEP) {
            comboDepth = Math.min(6, comboDepth + 1);
        }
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
                && action.getCategory() != BossAction.ActionCategory.QUICKSTEP
                && action.getCategory() != BossAction.ActionCategory.NAV_STEP) {
            recentHistory.addFirst(action.getId());
            while (recentHistory.size() > HISTORY_LIMIT) {
                recentHistory.removeLast();
            }
        }
    }

    private static int getCategoryCooldown(BossAction.ActionCategory category, int phase) {
        boolean p2 = phase == 2;
        return switch (category) {
            case QUICKSTEP -> p2 ? 6 : 18;
            case NAV_STEP -> 0;
            case GRAB -> p2 ? 95 : 110;
            case MOBILITY -> p2 ? 26 : 32;
            case RANGED_ZONE -> p2 ? 30 : 36;
            case COUNTER -> 65;
            case ULTIMATE -> 200;
            case MELEE, TRANSITION -> 0;
        };
    }
}
