package com.eminus.cell;

public final class OccupancyMask {
    public static final int OCTANT_COUNT = 8;
    public static final int EMPTY = 0;

    private static final int HALF_SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE / 2;

    public static final long NO_GRANDCHILDREN = 0L;

    private static final int GRANDCHILD_BYTE = 0xFF;

    public static int octantOf(int x, int y, int z) {
        return ((y / HALF_SIDE_VOXELS) << 2) | ((z / HALF_SIDE_VOXELS) << 1) | (x / HALF_SIDE_VOXELS);
    }

    public static int grandchildOf(int x, int y, int z) {
        return octantOf(x, y, z) * OCTANT_COUNT
                + octantOf((x % HALF_SIDE_VOXELS) << 1, (y % HALF_SIDE_VOXELS) << 1, (z % HALF_SIDE_VOXELS) << 1);
    }

    public static int grandchildren(long mask, int octant) {
        return (int) (mask >>> (octant * OCTANT_COUNT)) & GRANDCHILD_BYTE;
    }

    public static int set(int mask, int octant) {
        return mask | (1 << octant);
    }

    public static int clear(int mask, int octant) {
        return mask & ~(1 << octant);
    }

    public static boolean isSet(int mask, int octant) {
        return (mask & (1 << octant)) != 0;
    }

    public static int x(int octant) {
        return octant & 1;
    }

    public static int y(int octant) {
        return (octant >> 2) & 1;
    }

    public static int z(int octant) {
        return (octant >> 1) & 1;
    }

    public static boolean isEmpty(int mask) {
        return mask == EMPTY;
    }

    private OccupancyMask() {
    }
}
