package com.plumejade.lensouls.jicanggui.network;

/**
 * 季沧癸统一视觉特效类型枚举（服务端发包 → 客户端三层管线分发：GLSL 着色器 + Photon 2 + 骨骼残影/屏幕冲击）。
 */
public enum VfxKind {
    /** P1 翠绿月牙硬边剑气弧 */
    SLASH_ARC_EMERALD,
    /** P2 熔岩炽焰超宽月牙剑气弧 */
    SLASH_ARC_MAGMA,
    /** P2 凌空放大巨刃横扫巨浪 */
    COLOSSAL_SLASH_WAVE,
    /** 物理/火焰扩散气浪冲击波环 */
    SHOCKWAVE_RING,
    /** P2 极寒冰霜扩散环 */
    FROST_RING,
    /** 冲天九头蛇烈焰火柱 */
    FLAME_PILLAR,
    /** 《赤炎焚面》贴脸高压喷火光束 */
    IGNI_FLAME_JET,
    /** 《极冰锁喉·熔刃贯穿》穿背定向炽焰贯刺束 */
    PIERCE_FLAME_SPEAR,
    /** 折线瞬身起终点空间扭曲爆发 */
    DASH_BLINK,
    /** 弹刀招架高饱和十字闪光 */
    PARRY_SPARK,
    /** 投技起手刺眼赤红十字预警 */
    GRAB_WARN_SPARK,
    /** 转阶段擦剑燃火流动焰流 */
    PHASE_TRANS_IGNITE,
    /** 转阶段 50% 冰火双环爆燃 */
    PHASE_TRANS_BURST,
    /** 冰刺破土霜爆与晶屑 */
    ICE_SPIKE_ERUPT,
    /** 火弹落地爆燃 + 焦土火花 */
    FIRE_MORTAR_BURST,
    /** 《断首处决》全屏斩击暗角闪线 */
    BEHEAD_SCREEN_CUT,
    /** 《终极奥义》冰火苍穹陨刃总爆裂 */
    APOCALYPSE_IMPACT,
    /** 无损环形飞溅假方块 */
    DEBRIS_RING,
    /** 无损扇形飞溅假方块 */
    DEBRIS_CONE,
    /** 瞬身真实 GeoModel 骨骼姿态残影 */
    GEO_AFTERIMAGE,
    /** 朝之核魔化终末爆裂（纯恶魔猩红 + 暗金裂星，无冰蓝干扰） */
    DAWN_CORE_CORRUPT_BURST,
    /** 定向屏幕震动（scale = 振幅强度） */
    CAMERA_SHAKE;

    public static VfxKind byOrdinal(int ord) {
        VfxKind[] vals = values();
        return ord >= 0 && ord < vals.length ? vals[ord] : SHOCKWAVE_RING;
    }
}
