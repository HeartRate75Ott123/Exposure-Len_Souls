package com.plumejade.lensouls.jicanggui.combat;

import com.plumejade.lensouls.jicanggui.action.Phase1Actions;
import com.plumejade.lensouls.jicanggui.action.Phase2Actions;
import com.plumejade.lensouls.jicanggui.action.PhaseTransitionAction;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 高侵略性招式调度引擎：
 * <ul>
 *   <li>极短发呆间隔（P1 仅 4~8 tick，P2 仅 2~5 tick），保持高攻欲与压迫节奏；</li>
 *   <li>支持无缝派生连招（{@link BossAction#tryBranchNextAction}）；</li>
 *   <li>防连放同一招的权重衰减，保证剑术/弹幕/红区/投技/冰刺轮番压制。</li>
 * </ul>
 */
public final class BossActionManager {

    private final JicangguiEntity boss;
    private final Map<String, Supplier<BossAction>> registry = new LinkedHashMap<>();
    private final Map<String, Integer> cooldowns = new HashMap<>();

    @Nullable
    private BossAction current;
    @Nullable
    private String lastActionId;
    private int recoveryTicks;

    public BossActionManager(JicangguiEntity boss) {
        this.boss = boss;
        Phase1Actions.registerAll(this);
        Phase2Actions.registerAll(this);
        register("phase_trans_1_to_2", PhaseTransitionAction::new);
    }

    public void register(String id, Supplier<BossAction> factory) {
        registry.put(id, factory);
    }

    @Nullable
    public BossAction getCurrent() {
        return current;
    }

    public boolean isBusy() {
        return current != null;
    }

    public void resetCooldowns() {
        cooldowns.clear();
        recoveryTicks = 0;
    }

    public void forceStartAction(String id, @Nullable LivingEntity target) {
        Supplier<BossAction> factory = registry.get(id);
        if (factory == null) return;
        if (current != null) {
            current.stop(boss, true);
        }
        current = factory.get();
        lastActionId = id;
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
        // 衰减冷却
        if (!cooldowns.isEmpty()) {
            cooldowns.entrySet().removeIf(e -> {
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

            // 检查派生连招分支
            String branch = current.tryBranchNextAction(boss, target, t);
            if (branch != null && registry.containsKey(branch) && !boss.isTransitioning()) {
                cooldowns.put(current.getId(), current.getCooldownTicks());
                current.stop(boss, false);
                current = registry.get(branch).get();
                lastActionId = branch;
                boss.setActiveAction(current.getAnimName(), 0);
                current.start(boss, target);
                return;
            }

            if (current.isFinished()) {
                cooldowns.put(current.getId(), current.getCooldownTicks());
                current.stop(boss, false);
                current = null;
                boss.clearActiveAction();
                // 极短喘息间隔，凸显高攻欲（P1 4~8t，P2 2~5t）
                recoveryTicks = boss.getPhase() == 2
                        ? 2 + boss.getRandom().nextInt(4)
                        : 4 + boss.getRandom().nextInt(5);
            }
            return;
        }

        if (boss.isTransitioning() || target == null || !target.isAlive()) return;
        if (recoveryTicks > 0) {
            recoveryTicks--;
            return;
        }

        // 按阶段、距离、冷却筛选候选招式并加权抽取
        double dist = boss.distanceTo(target);
        List<BossAction> candidates = new ArrayList<>();
        int totalWeight = 0;

        for (Map.Entry<String, Supplier<BossAction>> entry : registry.entrySet()) {
            String id = entry.getKey();
            if ("phase_trans_1_to_2".equals(id)) continue;
            if (cooldowns.containsKey(id)) continue;
            BossAction probe = entry.getValue().get();
            if (probe.getWeight() <= 0) continue;
            if (!probe.canUse(boss, target, dist)) continue;

            int w = probe.getWeight();
            if (id.equals(lastActionId)) {
                w = Math.max(1, w / 4); // 强烈抑制连续重复同招
            }
            candidates.add(probe);
            totalWeight += w;
        }

        if (candidates.isEmpty() || totalWeight <= 0) return;

        int roll = boss.getRandom().nextInt(totalWeight);
        int acc = 0;
        for (BossAction action : candidates) {
            int w = action.getId().equals(lastActionId) ? Math.max(1, action.getWeight() / 4) : action.getWeight();
            acc += w;
            if (roll < acc) {
                current = action;
                lastActionId = action.getId();
                boss.setActiveAction(current.getAnimName(), 0);
                current.start(boss, target);
                return;
            }
        }
    }
}
