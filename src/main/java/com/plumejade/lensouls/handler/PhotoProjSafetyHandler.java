package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.util.AllyFilter;
import com.plumejade.lensouls.util.PhotoProjMarker;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 照片弹幕自伤 / 误伤保护。
 * <p>
 * 弹幕以玩家为 owner/caster，被 BOSS 的反弹、护盾弹回、高延迟下的乱弹之后可能打回玩家自己
 * （实测：骷髅照片的三连箭在网络延迟高时被反弹，命中玩家自身造成伤害）。原版「自己的箭打自己」
 * 是合法行为（盾反），但照片弹幕是拍照附带的派生攻击，回打自己只会变成纯粹的挫败感。
 * <p>
 * 判定严格收窄到「本模组标记过的照片弹幕（{@code lensouls:photo_proj}）」：
 * <ul>
 *   <li>命中发射者本人 → 免伤（本次修复的问题）；</li>
 *   <li>命中<b>任意玩家</b> → 免伤（全局口径，与组队无关）；</li>
 *   <li>命中任意<b>友方单位</b> → 免伤。口径 = 统一大过滤 {@link AllyFilter#isFriendly}
 *       （类别：玩家 + 任意驯服宠物（狼/猫/鹦鹉/马…）+ 自家召唤物（幻灵/幻翼）+ 任意第三方辅助作战单位，
 *       <b>不区分归属</b>；外加同乘），视角 = 弹幕发射者——
 *       队友的宠物、队友（甚至路人）的无人机挡在弹道上，都算误伤而非设计意图。</li>
 * </ul>
 * 普通弓箭、别的玩家射来的箭、BOSS 自己的弹幕一律不受影响；玩家用剑/弓打自己的狗也照旧掉血。
 * <p>
 * 用 {@link LivingIncomingDamageEvent}（无敌帧与护甲结算之前、可取消）而不是
 * {@code LivingDamageEvent.Pre}——后者只能把伤害值置 0，击退与受击动画仍会触发。
 */
public class PhotoProjSafetyHandler {

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.isCanceled()) return;
        Entity victim = event.getEntity();
        var source = event.getSource();
        // 非照片伤害不再额外查询归属、宠物与友军。自身保护仍只认直接来源。
        Entity direct = source.getDirectEntity();
        boolean marked = PhotoProjMarker.isBarrage(direct);
        if (!marked) {
            Entity causer = source.getEntity();
            if (causer == direct || causer instanceof net.minecraft.world.entity.player.Player
                    || !PhotoProjMarker.isBarrage(causer)) return;
        }
        Entity owner = PhotoProjMarker.ownerOf(source);
        if ((marked && owner == victim) || AllyFilter.isFriendly(owner, victim)) {
            event.setCanceled(true);
        }
    }

    private PhotoProjSafetyHandler() {
    }
}
