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
 * 文镜三阶段智能招式调度引擎（4 招防复读历史队列 + 类别共享冷却 + 三阶段必放开局斩舰炮 + <15% 坠星终结技优先级）。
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
    private int recoveryTicks = 12;

    public WenJingActionManager(WenJingEntity boss) {
        this.boss = boss;
        WenJingActions.registerAll(this);
    }

    public void register(String id, Supplier<WenJingAction> factory) {
        registry.put(id, factory);
        templates.put(id, factory.get());
    }

    public boolean isBusy() {
        return current != null;
    }

    public void forceStartAction(String id, @Nullable LivingEntity target) {
        Supplier<WenJingAction> factory = registry.get(id);
        if (factory == null) return;
        if (current != null) {
            current.stop(boss, true);
        }
        WenJingAction next = factory.get();
        current = next;
        next.start(boss, target);
        if (current != next) return;
        if (!next.getAnimName().isEmpty()) {
            boss.setActiveAction(next.getAnimName());
        }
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
            if (current != action) {
                return;
            }
            if (action.isFinished()) {
                current = null;
                action.stop(boss, false);
                boss.clearActiveAction();
                applyCooldown(action);
                recoveryTicks = boss.getPhase() >= 3 ? 14 : (boss.getPhase() == 2 ? 16 : 20);
            }
            return;
        }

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
        // 玩家贴身（<= 5 格）且【枪斗·钩锁飞跃】冷却就绪 -> 高优先级反制！
        if (dist <= 5.2D && boss.getPhase() < 3 && !cooldowns.containsKey("grapple_vault")) {
            forceStartAction("grapple_vault", target);
            return;
        }

        // 加权随机选招
        List<String> candidates = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        int totalWeight = 0;

        for (Map.Entry<String, WenJingAction> e : templates.entrySet()) {
            String id = e.getKey();
            WenJingAction tpl = e.getValue();
            if (tpl.getCategory() == WenJingAction.Category.TRANSITION) continue;
            if (cooldowns.containsKey(id)) continue;
            if (categoryCooldowns.containsKey(tpl.getCategory())) continue;
            if (id.equals(history.peekFirst())) continue;
            if (!tpl.canUse(boss, target, dist)) continue;

            int w = tpl.dynamicWeight(boss, target, dist);
            if (w <= 0) continue;
            // 历史队列衰减防乒乓复读
            int seen = 0;
            for (String h : history) if (h.equals(id)) seen++;
            if (seen > 0) w = Math.max(1, w / (seen + 2));

            candidates.add(id);
            weights.add(w);
            totalWeight += w;
        }

        if (totalWeight <= 0) {
            // 冷却兜底：释放一次基础点射
            forceStartAction("gun_burst", target);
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

    private void applyCooldown(WenJingAction action) {
        cooldowns.put(action.getId(), action.getCooldownTicks());
        int catCd = switch (action.getCategory()) {
            case BARRAGE -> 65;
            case SUMMON -> 80;
            case ULTIMATE -> 160;
            case BLINK -> 35;
            default -> 16;
        };
        if (action.getCategory() != WenJingAction.Category.TRANSITION) {
            categoryCooldowns.put(action.getCategory(), catCd);
            history.addFirst(action.getId());
            while (history.size() > HISTORY_LIMIT) history.removeLast();
        }
    }
}
