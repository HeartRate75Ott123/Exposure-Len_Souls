package com.plumejade.lensouls.wenjing.network;

/**
 * 文镜客户端瞬时特效枚举（3A GLSL 多通道绘制 + Photon 2 隔离桥 + 骨骼快照残影）。
 */
public enum WenJingVfxKind {
    /** 捕获 Boss 当前 GeckoLib 骨骼姿态并烘焙为分色阶梯全息残影（entityId 存放在 extraInt，color 存分色或 0 自动阶梯） */
    BONE_AFTERIMAGE,
    /** 高步进瞬步：推进器音爆 + 流光爆发 */
    BLINK_BURST,
    /** 科技手枪枪口星芒焰 + 曳光束 + 淬金抛壳光棱（extraInt = bossEntityId 时自动吸附真实枪口 loc_gun_muzzle） */
    GUN_MUZZLE_TRACER,
    /** 背身处决前猩红危险十字闪光 + 机誓锁定准星 */
    RED_DANGER_FLASH,
    /** 蓄力处决高能电磁弹光束涟漪（extraInt = bossEntityId 时吸附枪口） */
    EXECUTION_BEAM_RIPPLE,
    /** 钩锁在 u=0.45 断开瞬间的电火花爆散 */
    GRAPPLE_SNAP_SPARK,
    /** 折线追踪光矢在折点急停爆出的空心青蓝菱形闪光环 */
    LANCE_REDIRECT_RING,
    /** 轨道炮 / 矩阵斩舰炮高能等离子光柱（pos -> endPos；extraInt=1 为连续横扫斩舰炮） */
    RAILGUN_BEAM,
    /** 符文爆破柱自下而上爆发 */
    RUNE_PILLAR_ERUPT,
    /** 坠星全屏地面冲击波（纯地面判定视觉扩散环） */
    METEOR_SHOCKWAVE,
    /** 全息速构金色 3D 八面体拼装线框 */
    HOLO_WIREFRAME_BUILD,
    /** 供能无人机/六翼击毁爆裂 + 过载电火花 + 坍缩震荡波（extraInt=1 为全屏破防坍缩大波） */
    OVERLOAD_SPARKS,
    /** 幽灵流光狼突进紫色风灵爆发 */
    WOLF_DASH_BURST,
    /** 阶段切换青蓝-明金双重能量环爆发 */
    PHASE_BURST,
    /** 相机震动（scale = 强度, durationTicks = 持续 tick） */
    CAMERA_SHAKE,
    /** 客户端播放自定义音效（extraInt = 音轨序号，scale = pitch，color = 编码 volume*1000 或 0 默认） */
    CLIENT_SOUND,
    /** 光弹/激光命中方块或实体时的星芒爆溅（extraInt=1 为处决破盾大爆裂） */
    BOLT_HIT_SPARK,
    /** 护盾发生器/六翼破盾瞬间的六角蜂巢崩解演出（pos = Boss 坐标，scale = 半径） */
    SHIELD_SHATTER,
    /** 三维 Z 字瞬步起终点的竖直空间折跃裂隙 */
    WARP_RIFT,
    /** 弹幕战惊险擦弹（Graze）电青/淬金火花反馈 */
    GRAZE_SPARK,
    /** 机誓四向收缩几何锁敌准星框（pos = 锁定点，durationTicks = 收缩时长） */
    TACTICAL_LOCK_RETICLE,
    /** 棱镜无人机穿透狙击激光爆发（pos -> endPos） */
    PRISM_SNIPE_BEAM,
    /** 残影延迟补射前 0.25s 激光预瞄丝（pos -> endPos） */
    AFTERIMAGE_AIM_LINE,
    /** 百分比吸血能源虹吸弧线（pos = 受害者 -> endPos = 文镜本体） */
    LIFESTEAL_SIPHON,
    /** 文镜专属季沧癸级高光贴地预警框（extraInt=0 圆形 radius=scale；extraInt=1 长条 length=scale, width=endPos.x, yawDeg=endPos.y） */
    WENJING_TELEGRAPH,
    /** 无人机解除构筑：自上而下逆向全息拆解扫描环 + 收束光环 + 消散光尘（extraInt = droneEntityId 时实时跟随无人机） */
    HOLO_DECONSTRUCT,
    /** 幽灵流光狼紫色风魂召唤爆发（Cylinder 上升紫白灵魂微尘 + 底部风压轻环，extraInt=1 为二阶段强化品紫态） */
    WOLF_SUMMON_SPIRIT;

    public static WenJingVfxKind byId(int ordinal) {
        WenJingVfxKind[] vals = values();
        return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : BLINK_BURST;
    }
}
