package com.eminus.mesh.placement;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.mesh.voxel.FluidCorners;

public final class QuadPlacement {
    public static final int NONE = 0;

    public static boolean isGapped(int level) {
        return level != DetailLevel.MIN;
    }

    public static int ofBlock(int level, long entry, int offset) {
        return isGapped(level) ? VoxelEntry.gaps(entry) : offset;
    }

    public static int ofFluid(int level, long entry, int corners) {
        return isGapped(level) ? VoxelEntry.gaps(entry) : corners;
    }

    public static int gaps(int level, int placement) {
        return isGapped(level) ? placement : VoxelEntry.NO_GAPS;
    }

    public static int lowGapBlocks(int level, int placement) {
        return VoxelEntry.lowGapOf(gaps(level, placement));
    }

    public static int highGapBlocks(int level, int placement) {
        return VoxelEntry.highGapOf(gaps(level, placement));
    }

    public static int offset(int level, boolean isFluid, int placement) {
        return isGapped(level) || isFluid ? QuadOffset.NONE : placement;
    }

    public static int corners(int level, boolean isFluid, int placement) {
        return isGapped(level) || !isFluid ? FluidCorners.FLAT : placement;
    }

    private QuadPlacement() {
    }
}
