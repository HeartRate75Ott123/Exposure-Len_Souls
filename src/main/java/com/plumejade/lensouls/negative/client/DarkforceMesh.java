package com.plumejade.lensouls.negative.client;

import java.util.Random;

import static com.plumejade.lensouls.negative.DarkforceLayout.*;

/** Immutable parametric quads. The same emitter drives the game and the offline GPU check.
 * Color bytes = material, object index, face light, variation. UV is either a pivot or local coordinates.
 * Space is relative to the centre of block (0,79,0), at its upper surface.
 */
public final class DarkforceMesh {
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, int material, int id, int light, int seed);
    }

    private static final int SKY = 0, FLOOR = 1, WALL = 2, FRAME = 3, SEAL = 4, PRINT = 5, INK = 6, SHARD = 7;
    private final Sink sink;
    private final Random rng = new Random(0xDA4CF11EL);

    public DarkforceMesh(Sink sink) {
        this.sink = sink;
    }

    public void emit() {
        // Closest opaque surfaces first. Background cube is camera-centred and forced to far depth.
        float extent = RADIUS+.5f, bridge = BRIDGE_W+.5f, hall = HALL_W+.5f;
        float threshold = HALL_Z-HALL_D-.5f;
        floor(-extent, -extent, extent, extent, 0);
        floor(-bridge, extent, bridge, threshold, 1);
        floor(-hall, threshold, hall, HALL_Z+HALL_D+.5f, 2);
        for (int side : new int[]{-1, 1}) {
            box(1.62f * side, 2, extent+.18f, .12f, 2, .18f, FRAME, 0, 0, 0);
        }
        box(0, 4.12f, extent+.18f, 1.74f, .12f, .18f, FRAME, 0, 0, 0);
        plane(0, 2, extent+.01f, SEAL, 0);
        // A broken, asymmetric skyline on every bearing. Keep the sightline behind the boss open.
        wall(0, -38, -19, 17, 19);
        wall(1, 31, -28, 26, 15);
        wall(2, 35, 8, 13, 26);
        wall(3, 6, 50, 26, 15);
        wall(4, -24, 35, 23, 18);
        wall(5, -38, 8, 10, 32);
        wall(6, -12, -61, 33, 24);
        wall(7, 74, -9, 28, 33);
        wall(8, -66, -33, 39, 26);
        wall(9, 9, 78, 34, 24);
        for (int i = 0; i < 24; i++) {
            double a = i * 2.399963;
            float x = (float) Math.sin(a), z = (float) Math.cos(a);
            float r = (26 + rng.nextFloat()*5) / Math.max(Math.abs(x),Math.abs(z));
            // Exclude the bridge, the anteroom and the boss sightline.
            if (Math.abs(x*r) < 11) continue;
            plane(x*r, 2 + rng.nextFloat() * 8, z*r, PRINT, i);
        }
        box(0, 0, 0, 1, 1, 1, SKY, 0, 0, 0);
    }

    private void floor(float x, float z, float endX, float endZ, int id) {
        put(x, 0, z, 0, 0, FLOOR, id, 0, 0);
        put(x, 0, endZ, 0, 1, FLOOR, id, 0, 0);
        put(endX, 0, endZ, 1, 1, FLOOR, id, 0, 0);
        put(endX, 0, z, 1, 0, FLOOR, id, 0, 0);
    }

    private void plane(float x, float y, float z, int kind, int id) {
        for (int i = 0; i < 4; i++) {
            int u = i == 1 || i == 2 ? 1 : 0;
            int v = i >= 2 ? 1 : 0;
            put(x + (kind == PRINT ? 0 : (2 * u - 1) * 1.5f),
                    y + (kind == PRINT ? 0 : (2 * v - 1) * 2), z, u, v, kind, id, 0, 0);
        }
    }

    // Extruded silhouette with real window reveals. Merge horizontal runs, emit only exposed side faces.
    private void wall(int id, float px, float pz, int width, int height) {
        boolean[][] solid = new boolean[height + 2][width + 2];
        for (int x = 1; x <= width; x++) {
            int bottom = (int) (Math.abs(x - width * .64) * .42) + rng.nextInt(3);
            int top = height - Math.max(0, x - width + 5) / 2;
            for (int y = 1; y <= height; y++) {
                boolean hole = id != 2 && id != 5 && (x + id) % 9 < 3 && x > 2 && x < width - 1
                        && y >= height - 7 && y <= height - 4;
                solid[y][x] = y > bottom && y <= top && !hole;
            }
        }
        float d = id == 2 || id == 5 ? 4.0f : 2.1f;
        for (int y = 1; y <= height; y++) {
            float b = y - 1 - height * .5f;
            int start = 0;
            for (int x = 1; x <= width; x++) {
                if (!solid[y][x]) continue;
                float l = x - 1 - width * .5f;
                if (!solid[y][x - 1]) {
                    start = x;
                    face(l,b,-d, l,b+1,d, 0, WALL,id,px,pz,105);
                }
                if (!solid[y][x + 1]) {
                    face(l+1,b,-d, l+1,b+1,d, 0, WALL,id,px,pz,150);
                    float a = start - 1 - width * .5f;
                    face(a,b,d, l+1,b+1,d, 2, WALL,id,px,pz,75);
                    face(a,b,-d, l+1,b+1,-d, 2, WALL,id,px,pz,58);
                }
                if (!solid[y - 1][x]) face(l,b,-d, l+1,b,d, 1, WALL,id,px,pz,25);
                if (!solid[y + 1][x]) face(l,b+1,-d, l+1,b+1,d, 1, WALL,id,px,pz,213);
            }
        }
        if (id >= 6 || id == 3) return;
        for (int i = 0; i < 13; i++) {
            float s = .06f + rng.nextFloat() * .37f;
            box((rng.nextFloat() - .5f) * width, -height * .45f - rng.nextFloat() * 5,
                    2 + rng.nextFloat() * 3, s,s,s, SHARD,id,px,pz);
        }
        // Three parametric streamers share each near wall's rigid transform.
        for (int strand = 0; strand < 3; strand++) {
            for (int j = 0; j < 48; j++) {
                for (int k = 0; k < 4; k++) {
                    float t = (j + (k >= 2 ? 1 : 0)) / 48f;
                    float side = k == 1 || k == 2 ? 1 : -1;
                    put((id % 2 == 0 ? 1 : -1) * width * .38f, t, side,
                            px,pz,INK,id, strand,0);
                }
            }
        }
    }

    private void box(float x, float y, float z, float w, float h, float d,
                     int kind, int id, float u, float v) {
        for (int s : new int[]{-1, 1}) {
            face(x+s*w,y-h,z-d, x+s*w,y+h,z+d, 0,kind,id,u,v,116);
            face(x-w,y+s*h,z-d, x+w,y+s*h,z+d, 1,kind,id,u,v,s > 0 ? 220 : 42);
            face(x-w,y-h,z+s*d, x+w,y+h,z+s*d, 2,kind,id,u,v,80);
        }
    }

    // Double sided. Axis = fixed coordinate, other two are never degenerate.
    private void face(float x, float y, float z, float ex, float ey, float ez,
                      int axis, int kind, int id, float u, float v, int light) {
        int seed = axis;
        put(x,y,z,u,v,kind,id,light,seed);
        put(axis == 0 ? x : ex,axis == 0 ? ey : y,z,u,v,kind,id,light,seed);
        put(ex,ey,ez,u,v,kind,id,light,seed);
        put(x,axis == 0 ? y : ey,ez,u,v,kind,id,light,seed);
    }

    private void put(float x, float y, float z, float u, float v, int kind, int id, int light, int seed) {
        sink.vertex(x,y,z,u,v,kind,id,light,seed);
    }
}
