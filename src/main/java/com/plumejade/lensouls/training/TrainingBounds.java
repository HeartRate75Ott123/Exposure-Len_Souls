package com.plumejade.lensouls.training;

import net.minecraft.world.phys.Vec3;

/**
 * 教学场圆形可行走边界（与 N 公司 LabyrinthBounds 同款本地预测裁剪 + 切向滑动算法）。
 */
public final class TrainingBounds {
    public static final double WALK_RADIUS = 21.4D;
    public static final double CENTER_Z = 0.5D;
    public static final double FLOOR_Y = TrainingDimension.FLOOR_Y;
    public static final double CEILING_Y = TrainingDimension.FLOOR_Y + 14.0D;
    private static final double CONTACT = 1.0E-6D;

    private TrainingBounds() {}

    /** 在原版碰撞之前裁掉越界部分。Y 留给原版处理，避免干扰落地检测。 */
    public static Vec3 clipMove(Vec3 from, Vec3 move, double cx) {
        Vec3 end = from.add(move);
        Vec3 target = limit(end, cx);
        if (end.x == target.x && end.z == target.z) return move;
        return new Vec3(target.x - from.x, move.y, target.z - from.z);
    }

    public static Vec3 limit(Vec3 pos, double cx) {
        double dx = pos.x - cx;
        double dz = pos.z - CENTER_Z;
        double x = pos.x;
        double z = pos.z;
        double r2 = dx * dx + dz * dz;
        if (r2 > WALK_RADIUS * WALK_RADIUS) {
            double r = Math.sqrt(r2);
            double s = WALK_RADIUS / r;
            x = cx + dx * s;
            z = CENTER_Z + dz * s;
        }
        double y = Math.clamp(pos.y, FLOOR_Y, CEILING_Y);
        if (x == pos.x && y == pos.y && z == pos.z) return pos;
        return new Vec3(x, y, z);
    }

    /** 在接触点沿外法线投影，只移除向外的径向速度分量，保留切向顺滑沿边滑动。 */
    public static Vec3 slide(Vec3 at, Vec3 velocity, double cx) {
        double dx = at.x - cx;
        double dz = at.z - CENTER_Z;
        double r2 = dx * dx + dz * dz;
        double vx = velocity.x;
        double vz = velocity.z;
        if (r2 >= (WALK_RADIUS - CONTACT) * (WALK_RADIUS - CONTACT) && r2 > 1.0E-12D) {
            double outward = (dx * vx + dz * vz) / r2;
            if (outward > 0.0D) {
                vx -= dx * outward;
                vz -= dz * outward;
            }
        }
        double vy = velocity.y;
        if (at.y >= CEILING_Y - CONTACT && vy > 0.0D) vy = 0.0D;
        if (vx == velocity.x && vy == velocity.y && vz == velocity.z) return velocity;
        return new Vec3(vx, vy, vz);
    }
}
