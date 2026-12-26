package com.plumejade.lensouls.ncorp.labyrinth;

import net.minecraft.world.phys.Vec3;

import static com.plumejade.lensouls.ncorp.labyrinth.Labyrinth.*;

/** 玩家边界。移动预测和服务端兜底共用同一块可行走区域。 */
public final class LabyrinthBounds {
    private static final double CONTACT = 1.0E-6D;
    private static final double R = WALK_HALL_R;
    private static final double W = WALK_CORRIDOR_HW;

    private LabyrinthBounds() {}

    private static double ceiling(double z) {
        return FLOOR + (z < JOIN_Z ? 5.6D : 11.2D);
    }

    /** 在原版碰撞之前裁掉越界部分。Y 留给原版处理，避免干扰落地检测。 */
    public static Vec3 clipMove(Vec3 from, Vec3 move, double cx, boolean hallOnly) {
        Vec3 end = from.add(move);
        Vec3 target = limit(end, cx, hallOnly);
        if (end.x == target.x && end.z == target.z) return move;
        return new Vec3(target.x - from.x, move.y, target.z - from.z);
    }

    public static Vec3 limit(Vec3 pos, double cx, boolean hallOnly) {
        double dx = pos.x - cx;
        double dz = pos.z - CENTRE_Z;
        double x = pos.x;
        double z = pos.z;
        double r2 = dx * dx + dz * dz;
        boolean inPassage = !hallOnly && Math.abs(dx) <= W
                && z >= WALK_CORRIDOR_MIN_Z && z <= CENTRE_Z;
        if (!inPassage && r2 > R * R) {
            // 战斗时整块圆盘都在封锁门内侧。战前取矩形与圆盘中最近的合法点。
            double r = Math.sqrt(r2);
            x = cx + dx * (R / r);
            z = CENTRE_Z + dz * (R / r);
            if (!hallOnly) {
                double corridorX = Math.clamp(pos.x, cx - W, cx + W);
                double corridorZ = Math.clamp(pos.z, WALK_CORRIDOR_MIN_Z, CENTRE_Z);
                if (Math.hypot(pos.x - corridorX, pos.z - corridorZ) < r - R) {
                    x = corridorX;
                    z = corridorZ;
                }
            }
        }
        double y = Math.clamp(pos.y, FLOOR, ceiling(z));
        if (x == pos.x && y == pos.y && z == pos.z) return pos;
        return new Vec3(x, y, z);
    }

    /** 在接触点沿外法线投影，只移除向外的速度。回身、沿墙和跳跃互不干扰。 */
    public static Vec3 slide(Vec3 at, Vec3 velocity, double cx, boolean hallOnly) {
        double dx = at.x - cx;
        double dz = at.z - CENTRE_Z;
        double r2 = dx * dx + dz * dz;
        double vx = velocity.x;
        double vz = velocity.z;
        boolean passage = !hallOnly && dz < 0 && Math.abs(dx) <= W + CONTACT;
        if (passage && r2 > (R + CONTACT) * (R + CONTACT)) {
            if (Math.abs(dx) >= W - CONTACT && dx * vx > 0) vx = 0;
            if (at.z <= WALK_CORRIDOR_MIN_Z + CONTACT && vz < 0) vz = 0;
        } else if (!passage && r2 >= (R - CONTACT) * (R - CONTACT)) {
            double outward = (dx * vx + dz * vz) / r2;
            if (outward > 0) {
                vx -= dx * outward;
                vz -= dz * outward;
            }
        }
        double vy = velocity.y;
        if (at.y >= ceiling(at.z) - CONTACT && vy > 0) vy = 0;
        if (vx == velocity.x && vy == velocity.y && vz == velocity.z) return velocity;
        return new Vec3(vx, vy, vz);
    }
}
