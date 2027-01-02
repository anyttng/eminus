package com.eminus.mesh.voxel;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.model.MeshModels;

public final class FluidCorners {
    public static final int LEVEL = DetailLevel.MIN;
    public static final int FLAT = 0;
    public static final int STEPS = 255;
    public static final int BITS = 8;
    public static final int NORTH_WEST_SHIFT = 0;
    public static final int NORTH_EAST_SHIFT = BITS;
    public static final int SOUTH_WEST_SHIFT = 2 * BITS;
    public static final int SOUTH_EAST_SHIFT = 3 * BITS;

    private static final int MASK = (1 << BITS) - 1;

    private static final double FULL = 1.0;
    private static final double OPEN = 0.0;
    private static final double BLOCKED = -1.0;
    private static final double HEAVY_FROM = 0.8;
    private static final double HEAVY_WEIGHT = 10.0;
    private static final double LIGHT_WEIGHT = 1.0;

    private final CellVoxels voxels;
    private final MeshModels models;

    private int fluid;
    private double weightedSum;
    private double weights;

    public FluidCorners(CellVoxels voxels, MeshModels models) {
        this.voxels = voxels;
        this.models = models;
    }

    public int of(int stateId, int x, int y, int z) {
        fluid = stateId;
        double self = heightVoxels(x, y, z);
        int flat = step(models.getFluidHeightVoxels(stateId));

        int northWest;
        int northEast;
        int southWest;
        int southEast;
        if (self >= FULL) {
            northWest = northEast = southWest = southEast = STEPS;
        } else {
            double north = heightVoxels(x, y, z - 1);
            double south = heightVoxels(x, y, z + 1);
            double west = heightVoxels(x - 1, y, z);
            double east = heightVoxels(x + 1, y, z);
            northWest = step(average(self, north, west, x - 1, y, z - 1));
            northEast = step(average(self, north, east, x + 1, y, z - 1));
            southWest = step(average(self, south, west, x - 1, y, z + 1));
            southEast = step(average(self, south, east, x + 1, y, z + 1));
        }

        if (northWest == flat && northEast == flat && southWest == flat && southEast == flat) {
            return FLAT;
        }

        return northWest << NORTH_WEST_SHIFT | northEast << NORTH_EAST_SHIFT
                | southWest << SOUTH_WEST_SHIFT | southEast << SOUTH_EAST_SHIFT;
    }

    public static int northWest(int corners) {
        return corners >>> NORTH_WEST_SHIFT & MASK;
    }

    public static int northEast(int corners) {
        return corners >>> NORTH_EAST_SHIFT & MASK;
    }

    public static int southWest(int corners) {
        return corners >>> SOUTH_WEST_SHIFT & MASK;
    }

    public static int southEast(int corners) {
        return corners >>> SOUTH_EAST_SHIFT & MASK;
    }

    public static float heightVoxels(int corners, boolean isEast, boolean isSouth) {
        int steps = isSouth
                ? (isEast ? southEast(corners) : southWest(corners))
                : (isEast ? northEast(corners) : northWest(corners));
        return steps / (float) STEPS;
    }

    public static boolean isFull(int corners) {
        return corners != FLAT && northWest(corners) == STEPS && northEast(corners) == STEPS
                && southWest(corners) == STEPS && southEast(corners) == STEPS;
    }

    public static int step(double heightVoxels) {
        return (int) Math.round(heightVoxels * STEPS);
    }

    // Summed in double, so the two voxels sharing a corner reach the same bits although they add in another order.
    private double average(double self, double first, double second, int cornerX, int y, int cornerZ) {
        if (first >= FULL || second >= FULL) {
            return FULL;
        }

        weightedSum = 0.0;
        weights = 0.0;
        if (first > OPEN || second > OPEN) {
            double corner = heightVoxels(cornerX, y, cornerZ);
            if (corner >= FULL) {
                return FULL;
            }

            weigh(corner);
        }

        weigh(self);
        weigh(first);
        weigh(second);
        return weightedSum / weights;
    }

    private void weigh(double heightVoxels) {
        if (heightVoxels >= HEAVY_FROM) {
            weightedSum += heightVoxels * HEAVY_WEIGHT;
            weights += HEAVY_WEIGHT;
        } else if (heightVoxels >= OPEN) {
            weightedSum += heightVoxels;
            weights += LIGHT_WEIGHT;
        }
    }

    private double heightVoxels(int x, int y, int z) {
        long entry = voxels.getEntry(x, y, z);
        if (VoxelEntry.isAir(entry)) {
            return OPEN;
        }

        int stateId = VoxelEntry.state(entry);
        if (models.isSameFluid(fluid, stateId)) {
            long above = voxels.getEntry(x, y + 1, z);
            return !VoxelEntry.isAir(above) && models.isSameFluid(fluid, VoxelEntry.state(above))
                    ? FULL
                    : models.getFluidHeightVoxels(stateId);
        }

        return models.isSolid(stateId) ? BLOCKED : OPEN;
    }
}
