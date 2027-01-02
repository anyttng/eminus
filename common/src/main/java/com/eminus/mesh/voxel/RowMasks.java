package com.eminus.mesh.voxel;

import java.util.Arrays;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.StateLayers;
import com.eminus.cell.state.StateOpacity;
import com.eminus.cell.state.StateTable;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.quad.PlaneAxes;

import net.minecraft.core.Direction;

import it.unimi.dsi.fastutil.ints.IntSet;

public final class RowMasks {
    public static final int ROW_COUNT = DetailLevel.VOXELS_PER_SIDE * DetailLevel.VOXELS_PER_SIDE;

    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int FIRST_VOXEL_BIT = 1;
    private static final long EDGE_BITS = 1L << FIRST_VOXEL_BIT | 1L << (SIDE_VOXELS - 1 + FIRST_VOXEL_BIT);
    private static final long INSIDE_BITS = ((1L << SIDE_VOXELS) - 1L) << FIRST_VOXEL_BIT;

    private final long[] opaque = new long[ROW_COUNT];
    private final long[] nonAir = new long[ROW_COUNT];
    private final long[] positive = new long[ROW_COUNT];
    private final long[] negative = new long[ROW_COUNT];
    private final int[] placing = new int[ROW_COUNT];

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

    public void findPlacing(CellVoxels voxels, IntSet opaqueFluidStates, Direction.Axis axis) {
        Arrays.fill(placing, 0);
        for (int row = 0; row < ROW_COUNT; row++) {
            int v = row / SIDE_VOXELS;
            int u = row % SIDE_VOXELS;
            long buried = nonAir[row] & INSIDE_BITS & opaque[row] & ~positive[row] & ~negative[row] & ~EDGE_BITS;
            long found = nonAir[row] & INSIDE_BITS & ~buried;
            if (!opaqueFluidStates.isEmpty()) {
                found |= withFluid(voxels, opaqueFluidStates, axis, u, v, buried);
            }

            for (long left = found; left != 0L; left &= left - 1L) {
                int plane = Long.numberOfTrailingZeros(left) - FIRST_VOXEL_BIT;
                placing[plane * SIDE_VOXELS + v] |= 1 << u;
            }
        }
    }

    public int getPlacing(int plane, int v) {
        return placing[plane * SIDE_VOXELS + v];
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

    private static long withFluid(CellVoxels voxels, IntSet opaqueFluidStates, Direction.Axis axis, int u, int v,
            long buried) {
        long found = 0L;
        for (long left = buried; left != 0L; left &= left - 1L) {
            int at = Long.numberOfTrailingZeros(left) - FIRST_VOXEL_BIT;
            if (opaqueFluidStates.contains(VoxelEntry.state(entryAt(voxels, axis, u, v, at)))) {
                found |= Long.lowestOneBit(left);
            }
        }

        return found;
    }

    private static long entryAt(CellVoxels voxels, Direction.Axis axis, int u, int v, int at) {
        return voxels.getEntry(PlaneAxes.x(axis, u, v, at), PlaneAxes.y(axis, u, v, at), PlaneAxes.z(axis, u, v, at));
    }

    private static boolean isSet(long mask, int voxel) {
        return (mask & (1L << (voxel + FIRST_VOXEL_BIT))) != 0L;
    }
}
