package com.plumejade.lensouls.combat.vfx;

import java.util.ArrayList;
import java.util.List;

/**
 * 战技局部空间采样表。仅在渲染线程按固定分段和张角复用，不缓存世界坐标、帧时间或 GPU 资源。
 * 保留各原语原先的 float/double 运算顺序，含 u=1 的接缝点。
 */
public final class CombatMesh {
    public record Point(double x, double y, double z, float u, float v) {}

    private enum Shape { SLASH, VEIL, TUBE, SHIELD, SHELL, SPHERE, DOME }
    private static final List<CombatMesh> CACHE = new ArrayList<>();

    private final Shape shape;
    private final int cols, rows;
    private final float horizontal, vertical;
    private final Point[] points;

    static CombatMesh slash(int segments, float span) {
        return get(Shape.SLASH, segments, 0, span, 0);
    }

    static CombatMesh veil(int segments) {
        return get(Shape.VEIL, segments, 0, 0, 0);
    }

    static CombatMesh tube(int radial, int length) {
        return get(Shape.TUBE, radial, length, 0, 0);
    }

    public static CombatMesh shield(int cols, int rows, float horizontal, float vertical) {
        return get(Shape.SHIELD, cols, rows, horizontal, vertical);
    }

    static CombatMesh shell(int cols, int rows) {
        return get(Shape.SHELL, cols, rows, 0, 0);
    }

    static CombatMesh sphere(int cols, int rows) {
        return get(Shape.SPHERE, cols, rows, 0, 0);
    }

    static CombatMesh dome() {
        return get(Shape.DOME, 20, 6, 0, 0);
    }

    public int size() { return points.length; }
    public Point point(int i) { return points[i]; }

    // 所有参数来自绘制处的常量或近/远两档。查表时不分配键对象。
    private static CombatMesh get(Shape shape, int cols, int rows, float h, float v) {
        for (int i = 0; i < CACHE.size(); i++) {
            CombatMesh mesh = CACHE.get(i);
            if (mesh.shape == shape && mesh.cols == cols && mesh.rows == rows
                    && mesh.horizontal == h && mesh.vertical == v) return mesh;
        }
        CombatMesh mesh = new CombatMesh(shape, cols, rows, h, v);
        CACHE.add(mesh);
        return mesh;
    }

    private CombatMesh(Shape shape, int cols, int rows, float horizontal, float vertical) {
        this.shape = shape;
        this.cols = cols;
        this.rows = rows;
        this.horizontal = horizontal;
        this.vertical = vertical;
        int stride = cols + 1;
        Point[] grid = new Point[stride * (rows + 1)];
        for (int j = 0; j <= rows; j++) {
            for (int i = 0; i <= cols; i++) {
                grid[j * stride + i] = sample(i, j);
            }
        }
        if (rows == 0) {
            points = grid; // 刀弧和气膜按一维曲线采样
            return;
        }
        // 每个格点只存一次，绘制顺序与原 QUADS 一致。
        points = new Point[4 * cols * rows];
        int n = 0;
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                int k = j * stride + i;
                points[n++] = grid[k];
                points[n++] = grid[k + 1];
                points[n++] = grid[k + stride + 1];
                points[n++] = grid[k + stride];
            }
        }
    }

    private Point sample(int i, int j) {
        float u = (float) i / cols;
        float v = rows == 0 ? 0f : (float) j / rows;
        double angle = u * Math.PI * 2.0;
        return switch (shape) {
            case SLASH -> {
                float half = (float) Math.toRadians(horizontal * 0.5f);
                float a = -half + 2.0f * half * u;
                yield new Point(Math.cos(a), Math.sin(a), Math.sin(u * Math.PI), u, v);
            }
            case VEIL -> new Point(Math.cos(angle), Math.sin(angle), 0, u, v);
            case TUBE -> {
                double a = angle + v * 1.15f;
                yield new Point(Math.cos(a), Math.sin(a), 0, u, v);
            }
            case SHIELD -> {
                double halfH = Math.toRadians(horizontal * 0.5);
                double halfV = Math.toRadians(vertical * 0.5);
                double az = -halfH + 2.0 * halfH * u;
                double el = -halfV + 2.0 * halfV * v;
                double cEl = Math.cos(el);
                // 分别沿 right、up、forward 的分量
                yield new Point(cEl * Math.sin(az), Math.sin(el), cEl * Math.cos(az), u, v);
            }
            case SHELL, SPHERE -> {
                boolean shell = shape == Shape.SHELL;
                double a = shell ? (double) i / cols * Math.PI * 2.0 : angle;
                double p = Math.PI * (shell ? 0.08 + 0.84 * v : v);
                double s = Math.sin(p);
                yield new Point(s * Math.cos(a), -Math.cos(p), s * Math.sin(a), shell ? 2f + u : u, v);
            }
            case DOME -> {
                double a = (double) i / cols * Math.PI * 2.0;
                float x = v * (float) Math.cos(a), y = v * (float) Math.sin(a);
                yield new Point(x, y, Math.sqrt(Math.max(0.0, 1.0 - v * v)), x, y);
            }
        };
    }
}
