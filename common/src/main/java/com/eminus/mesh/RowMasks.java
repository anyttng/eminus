package com.eminus.mesh;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.StateLayers;
import com.eminus.cell.StateOpacity;
import com.eminus.cell.StateTable;
import com.eminus.cell.VoxelEntry;

import net.minecraft.core.Direction;

public final class RowMasks {
    public static final int ROW_COUNT = DetailLevel.VOXELS_PER_SIDE * DetailLevel.VOXELS_PER_SIDE;

    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int FIRST_VOXEL_BIT = 1;

    private final long[] opaque = new long[ROW_COUNT];
    private final long[] nonAir = new long[ROW_COUNT];
    private final long[] positive = new long[ROW_COUNT];
    private final long[] negative = new long[ROW_COUNT];

    public void build(CellVoxels voxels, StateOpacity opacity, MeshModels models, int voxelBlocks,
            Direction.Axis axis) {
        for (int row = 0; row < ROW_COUNT; row++) {
            int v = row / SIDE_VOXELS;
            int u = row % SIDE_VOXELS;
            long occupiedBits = 0L;
            long opaqueBits = 0L;
            long coverBits = 0L;

            for (int at = -1; at <= SIDE_VOXELS; at++) {
                long entry = entryAt(voxels, axis, u, v, at);
                if (VoxelEntry.isAir(entry)) {
                    continue;
                }

                long bit = 1L << (at + FIRST_VOXEL_BIT);
                occupiedBits |= bit;
                int state = VoxelEntry.state(entry);
                if (VoxelEntry.gaps(entry) != VoxelEntry.NO_GAPS
                        || models.getLayerBlocks(state) != StateLayers.NOT_LAYERED) {
                    continue;
                }

                if (opacity.getOpacity(state) >= StateTable.FULL_OPACITY) {
                    opaqueBits |= bit;
                    continue;
                }

                if (!opacity.isCoveringGround(entry, voxelBlocks)) {
                    continue;
                }

                opaqueBits |= bit;
                if (axis != Direction.Axis.Y) {
                    coverBits |= bit;
                }
            }

            long wholeBits = opaqueBits & ~coverBits;
            nonAir[row] = occupiedBits;
            opaque[row] = opaqueBits;
            positive[row] = (wholeBits & ~(wholeBits >>> 1)) | (coverBits & ~(opaqueBits >>> 1));
            negative[row] = (wholeBits & ~(wholeBits << 1)) | (coverBits & ~(opaqueBits << 1));
        }
    }

    public boolean isOccupied(int row, int voxel) {
        return isSet(nonAir[row], voxel);
    }

    public boolean isOpaque(int row, int voxel) {
        return isSet(opaque[row], voxel);
    }

    public boolean isFacingPositive(int row, int voxel) {
        return isSet(positive[row], voxel);
    }

    public boolean isFacingNegative(int row, int voxel) {
        return isSet(negative[row], voxel);
    }

    private static long entryAt(CellVoxels voxels, Direction.Axis axis, int u, int v, int at) {
        return voxels.getEntry(PlaneAxes.x(axis, u, v, at), PlaneAxes.y(axis, u, v, at), PlaneAxes.z(axis, u, v, at));
    }

    private static boolean isSet(long mask, int voxel) {
        return (mask & (1L << (voxel + FIRST_VOXEL_BIT))) != 0L;
    }
}
