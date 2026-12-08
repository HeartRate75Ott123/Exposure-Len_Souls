package com.plumejade.lensouls.wenjing.network;

/**
 * 文镜客户端瞬时特效枚举（高饱和体素绘制 + Photon 2 隔离桥 + 骨骼快照残影）。
 */
public enum WenJingVfxKind {
    /** 捕获 Boss 当前 GeckoLib 骨骼姿态并烘焙为青蓝半透明残影（entityId 存放在 extraInt） */
    BONE_AFTERIMAGE,
    /** 高步进瞬步：推进器方块音爆 + 硬边青蓝立方体爆散 */
    BLINK_BURST,
    /** 科技手枪枪口青蓝十字星焰 + 细长光束拖尾（pos -> targetPos） */
    GUN_MUZZLE_TRACER,
    /** 背身处决前猩红危险十字闪光 + 锁定提示 */
    RED_DANGER_FLASH,
    /** 蓄力处决高能电磁弹光束涟漪 */
    EXECUTION_BEAM_RIPPLE,
    /** 钩锁在 u=0.45 断开瞬间的电火花爆散 */
    GRAPPLE_SNAP_SPARK,
    /** 折线追踪光矢在折点急停爆出的空心青蓝菱形闪光环 */
    LANCE_REDIRECT_RING,
    /** 轨道炮 / 矩阵斩舰炮高能方块截面光柱（pos -> targetPos） */
    RAILGUN_BEAM,
    /** 符文爆破柱自下而上爆发（纯白内芯 + 旋转青蓝方环） */
    RUNE_PILLAR_ERUPT,
    /** 坠星全屏地面冲击波（纯地面判定视觉扩散环） */
    METEOR_SHOCKWAVE,
    /** 全息速构金色几何拼装线框（无人机/护盾发生器生成） */
    HOLO_WIREFRAME_BUILD,
    /** 供能无人机/六翼击毁爆裂 + 过载电火花 */
    OVERLOAD_SPARKS,
    /** 幽灵流光狼突进青蓝流光爆发 */
    WOLF_DASH_BURST,
    /** 阶段切换青蓝-明金双重能量环爆发 */
    PHASE_BURST,
    /** 相机震动（scale = 强度, durationTicks = 持续 tick） */
    CAMERA_SHAKE,
    /** 客户端播放自定义音效（extraInt = WenJingSoundId 序号，确保客户端实机有声） */
    CLIENT_SOUND;

    public static WenJingVfxKind byId(int ordinal) {
        WenJingVfxKind[] vals = values();
        return (ordinal >= 0 && ordinal < vals.length) ? vals[ordinal] : BLINK_BURST;
    }
}
