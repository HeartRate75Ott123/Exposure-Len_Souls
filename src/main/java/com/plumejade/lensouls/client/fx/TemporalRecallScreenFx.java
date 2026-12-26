package com.plumejade.lensouls.client.fx;

/**
 * 时空回溯「真实不规则碎玻璃穿梭」屏幕特效（只作用于触发者本人）。
 * <p>
 * <ul>
 *   <li><b>前摇 CHARGE（0.48s）</b>：大小差异悬殊的不规则玻璃裂纹从画面中心向四周放射蔓延，
 *       每片玻璃产生独立倒角折射、边缘微弱棱镜色散与掠射银白反光；末尾仅极短促曝光切场（告别长白屏）；</li>
 *   <li><b>落点 ARRIVE（1.35s）</b>：正在向外径向爆裂、旋转缩小的玻璃碎片内部仍映着
 *       <b>传送前一刹那的旧世界画面</b>（{@code RecallSampler}），碎片炸开空出的区域背后
 *       100% 清澈露出传送后的正常新世界，边缘残留极短的时间折射余波后平滑归零。</li>
 * </ul>
 */
public final class TemporalRecallScreenFx implements ScreenFxEffect {

    private static final float CHARGE_SECONDS = 0.48F;
    private static final float ARRIVE_SECONDS = 1.35F;
    private static final float ORPHAN_SECONDS = 2.00F;

    private static final float MASK_RADIUS_U = 0.62F;
    private static final float MASK_RADIUS_V = 0.74F;
    private static final float MASK_SOFT = 0.16F;
    private static final float MASK_FAR = 1.28F;
    private static final float MASK_NEAR = -0.24F;

    private static TemporalRecallScreenFx current;

    private float t;
    private boolean arriving;
    private float arriveT;

    private TemporalRecallScreenFx() {
    }

    public static void charge() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(com.plumejade.lensouls.sound.ModSounds.TEMPORAL_RECALL.get(), 1.0F, 1.0F);
        }
        current = new TemporalRecallScreenFx();
        ScreenFxManager.push(current);
    }

    public static void arrive() {
        if (current != null && !current.arriving) {
            current.arriving = true;
            current.arriveT = 0.0F;
        } else {
            current = new TemporalRecallScreenFx();
            current.arriving = true;
            ScreenFxManager.push(current);
        }
    }

    public static void reset() {
        current = null;
    }

    @Override
    public boolean update(float dt) {
        if (current != this) return false;
        if (arriving) arriveT += dt;
        else t += dt;
        boolean alive = arriving ? arriveT < ARRIVE_SECONDS : t < ORPHAN_SECONDS;
        if (!alive) current = null;
        return alive;
    }

    @Override
    public void apply(ScreenFxManager.State s) {
        s.recall = this;
        s.captureRecall = !arriving;
        s.flashR = 0.92F;
        s.flashG = 0.97F;
        s.flashB = 1.00F;
        s.warpCenterX = 0.5F;
        s.warpCenterY = 0.5F;
        s.rippleR = 0.58F;
        s.rippleG = 0.90F;
        s.rippleB = 1.00F;

        s.maskRadiusU = MASK_RADIUS_U;
        s.maskRadiusV = MASK_RADIUS_V;
        s.maskSoft = MASK_SOFT;
        s.maskCenterX = 0.5F;
        s.maskCenterY = 0.5F;

        if (!arriving) {
            // ---- CHARGE：不规则多边形玻璃裂纹由内向外蔓延 + 独立倒角折射 + 末尾极短曝光切场 ----
            float k = Math.min(1.0F, t / CHARGE_SECONDS);
            float easeIn = smoothstep(0.0F, 0.14F, t);
            float ease = k * k;
            float tail = t > CHARGE_SECONDS
                    ? Math.max(0.0F, 1.0F - smoothstep(CHARGE_SECONDS, CHARGE_SECONDS + 0.36F, t))
                    : 1.0F;

            // 轻微径向时间牵引，绝不糊屏
            s.warp = 0.24F * ease * easeIn * tail;
            s.shard = 0.96F * easeIn * tail;
            // shardPhase 0..1：驱动裂纹由中心向外迅速蔓开 + 玻璃块轻微错位折射
            s.shardPhase = Math.min(1.0F, 0.14F + 0.86F * (1.0F - (1.0F - k) * (1.0F - k)));
            s.shardRestore = 0.0F;
            s.prism = (0.28F + 0.62F * k) * easeIn * tail;
            s.chroma = 0.18F * ease * easeIn * tail;
            s.streak = 0.0F; // 彻底去掉廉价速度线
            // 仅在传送最后 14% 给一次极短促克制的光学曝光切场（峰值 0.62，彻底告别长时间死白屏）
            s.flash = smoothstep(0.86F, 1.0F, k) * 0.62F * tail;

            // 前摇不做四周硬遮罩，让裂纹从中心自然长满画面
            s.mask = 0.0F;
            s.maskAlpha = 1.0F;
            return;
        }

        // ---- ARRIVE：玻璃碎片映着旧世界径向炸开、背后清晰露出新世界 + 极短边缘时间折射余波 ----
        float u = Math.min(1.0F, arriveT / ARRIVE_SECONDS);

        // 1) 极短切场曝光在 0.10s 内迅速揭开（0.62 -> 0）
        s.flash = 0.62F * (1.0F - smoothstep(0.0F, 0.09F, u));

        // 2) 碎片爆裂进度 shardPhase 1.0 -> 2.35：中心碎片先炸飞、外围紧随其后向外飞离缩小
        float burstEase = 1.0F - (float) Math.pow(1.0F - Math.min(1.0F, u * 1.06F), 1.65);
        s.shardPhase = 1.0F + 1.35F * burstEase;
        s.shardRestore = 0.0F;
        // 碎片自身强度持续到后段才收尾，让飞离过程完整可读
        s.shard = 0.98F * (1.0F - smoothstep(0.68F, 1.00F, u));
        s.prism = 0.95F * (1.0F - smoothstep(0.35F, 0.92F, u));

        // 3) 极轻微的时间折射回收（绝不糊住新世界）
        float omega = 4.6F;
        float spring = (1.0F + omega * u) * (float) Math.exp(-omega * u);
        s.warp = 0.20F * spring * (1.0F - smoothstep(0.32F, 0.65F, u));
        s.chroma = 0.14F * spring * (1.0F - smoothstep(0.28F, 0.60F, u));
        s.streak = 0.0F;

        // 4) 边缘极短时间折射余波（清脆一圈掠过外缘即消）
        if (u < 0.44F) {
            float ru = u / 0.44F;
            float rEase = 1.0F - (1.0F - ru) * (1.0F - ru);
            s.rippleRadius = 0.18F + rEase * 0.92F;
            s.rippleStrength = 0.34F * smoothstep(0.0F, 0.10F, ru) * (1.0F - smoothstep(0.25F, 1.0F, ru));
        }

        // 5) 退出蒙版：屏心天然由碎片炸开露出新世界，尾段轻推外缘确保 100% 干净归零
        float exit = smoothstep(0.28F, 0.98F, u);
        s.mask = smoothstep(0.25F, 0.55F, u);
        s.maskEdge = MASK_NEAR + (MASK_FAR - MASK_NEAR) * exit;
        s.maskAlpha = 1.0F;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float v = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
        return v * v * (3.0F - 2.0F * v);
    }
}
