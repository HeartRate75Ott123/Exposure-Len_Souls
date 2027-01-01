package com.plumejade.lensouls.negative;

/** Block coordinates. Z=23 contains the gate, the open throat is 3 wide and 4 high. */
public final class DarkforceLayout {
    public static final int RADIUS = 22, HEIGHT = 20, GATE = RADIUS + 1;
    public static final int HALL_Z = 32, HALL_W = 8, HALL_D = 5, BRIDGE_W = 2;

    private DarkforceLayout() {}

    public static boolean arena(int x, int z) {
        return Math.abs(x) <= RADIUS && Math.abs(z) <= RADIUS;
    }

    public static boolean footprint(int x, int z) {
        return arena(x,z) || (Math.abs(x) <= BRIDGE_W && z >= GATE && z < HALL_Z-HALL_D)
                || (Math.abs(x) <= HALL_W && Math.abs(z-HALL_Z) <= HALL_D);
    }

    public static boolean door(int x, int h, int z) {
        return z == GATE && Math.abs(x) <= 1 && h >= 0 && h < 4;
    }

    public interface Shell {
        void solid(int x, int h, int z);
    }

    /** Only exterior faces, ceiling and fixed gate surround. The dimension already supplies the floor. */
    public static void shell(Shell out) {
        for (int z = -RADIUS-1; z <= HALL_Z+HALL_D+1; ++z) {
            for (int x = -RADIUS-1; x <= RADIUS+1; ++x) {
                if (footprint(x,z)) {
                    out.solid(x, HEIGHT, z);
                    if (z != GATE) continue;
                } else if (!(footprint(x-1,z) || footprint(x+1,z) || footprint(x,z-1) || footprint(x,z+1))) {
                    continue;
                }
                for (int h=0; h<HEIGHT; h++) if (!door(x,h,z)) out.solid(x,h,z);
            }
        }
    }
}
