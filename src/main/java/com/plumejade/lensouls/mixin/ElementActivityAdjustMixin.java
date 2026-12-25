package com.plumejade.lensouls.mixin;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.handler.ElementActivityMath;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 元素活性等级的**施加前调整钩子**（两条落桌入口 + 一条强制禁用）。
 *
 * <pre>
 *   LivingEntity.addEffect(inst, entity)      ← 照片 / 药水 / 命令 / 大多数模组
 *   LivingEntity.forceAddEffect(inst, entity) ← 绕过免疫与 addEffect 的"强制施加"（药水发放器一类）
 * </pre>
 *
 * 两条都在**落桌之前**判定是否需要拒绝（只记账、不改写原实例）：
 * <ul>
 *   <li>「算出来 ≤ 0」时直接 cancel，避免先落桌一帧再被摘掉；</li>
 *   <li>等值修整统一交给 {@link ElementActivityMath#push}（同 tick Post 阶段）。</li>
 * </ul>
 * 自己写的（{@link ElementActivityMath#PUSHING}）一律放行。
 */
@Mixin(LivingEntity.class)
public abstract class ElementActivityAdjustMixin {

    @Inject(
            method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void lensouls$rejectAdd(MobEffectInstance inst, Entity applier,
                                    org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (lensouls$mustReject(inst)) cir.setReturnValue(false);
    }

    @Inject(
            method = "forceAddEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void lensouls$rejectForced(MobEffectInstance inst, Entity applier, CallbackInfo ci) {
        if (lensouls$mustReject(inst)) ci.cancel();
    }

    /** 当前可见等级（0 = 身上没有） */
    private static int visibleLevel(ServerPlayer sp, int idx) {
        MobEffectInstance cur = sp.getEffect(ElementActivityMath.INFUSIONS[idx]);
        return cur == null ? 0 : cur.getAmplifier() + 1;
    }

    /** 该不该拒绝落地（只对四种活性生效；顺便把来源记账，解禁后能按它恢复） */
    private boolean lensouls$mustReject(MobEffectInstance inst) {
        try {
            if (inst == null) return false;
            if (ElementActivityMath.PUSHING.get()) return false;
            if (!((Object) this instanceof ServerPlayer sp)) return false;
            int idx = ElementActivityMath.indexOf(inst.getEffect());
            if (idx < 0) return false;
            int sourceLevel = inst.getAmplifier() + 1;
            // 等级高者胜：已有更高等级的活跃源 ⇒ 这一份不落地、也不记账（否则会挤掉高等级那份）
            // 例外：等级等于当前可见等级的**回声**（别的处理器拿我们修整后的实例再施加）必须放行。
            int active = ElementActivityMath.activeSourceLevel(sp, idx);
            if (active > sourceLevel) {
                if (sourceLevel == visibleLevel(sp, idx)) {
                    logAdjust(sp, idx, sourceLevel, sourceLevel, inst.getDuration(), 200L, "回声放行");
                    return false;
                }
                logAdjust(sp, idx, sourceLevel, active, inst.getDuration(), 100L, "忽略(更低等级)");
                return true;
            }
            int target = ElementActivityMath.resolve(sp, idx, sourceLevel);
            ElementActivityMath.recordSource(sp, idx, sourceLevel, inst.getDuration());
            if (target <= 0) {
                logAdjust(sp, idx, sourceLevel, target, inst.getDuration(), 100L, "拒绝落地");
                return true;
            }
            logAdjust(sp, idx, sourceLevel, target, inst.getDuration(), 400L,
                    target == sourceLevel ? "无需修整" : "放行·待push修整");
            return false;
        } catch (Throwable t) {
            return false;                                           // 绝不让异常打断别人的药水逻辑
        }
    }

    /** 同一玩家/元素/取值 在节流窗口内不重复（诊断开关打开时不节流） */
    private static final java.util.Map<String, Long> LAST_LOG = new java.util.HashMap<>();

    public static void clearLogCache() {
        LAST_LOG.clear();
    }

    private static void logAdjust(ServerPlayer sp, int idx, int sourceLevel, int target, int duration,
                                  long throttle, String outcome) {
        try {
            long now = sp.level().getGameTime();
            String key = sp.getUUID() + "/" + idx + "/" + sourceLevel + ">" + target + outcome;
            Long prev = LAST_LOG.get(key);
            if (!ElementActivityMath.VERBOSE && prev != null && now - prev < throttle) return;
            if (LAST_LOG.size() > 512) LAST_LOG.clear();
            LAST_LOG.put(key, now);
            LenSouls.LOGGER.info("[ActAdjust] {} {} 来源={} (时长={}) → {}={} (boost={} pen={} 禁={})",
                    sp.getName().getString(), ElementActivityMath.INFUSIONS[idx].value().getDescriptionId(),
                    sourceLevel, duration, outcome, target,
                    ElementActivityMath.boost(sp), ElementActivityMath.penalty(sp),
                    ElementActivityMath.blocked(sp));
        } catch (Throwable ignored) {
        }
    }
}
