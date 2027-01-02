package com.eminus.mesh.voxel;

import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.StateLayers;

public final class LayerParts {
    public static long block(long entry, int blocks, int voxelBlocks) {
        if (blocks == StateLayers.NOT_LAYERED) {
            return entry;
        }

        int highGapBlocks = VoxelEntry.highGapBlocks(entry);
        return VoxelEntry.withGaps(entry, voxelBlocks - highGapBlocks - blocks, highGapBlocks);
    }

    public static long fluid(long entry, int blocks) {
        return blocks == StateLayers.NOT_LAYERED ? entry
                : VoxelEntry.withGaps(entry, VoxelEntry.lowGapBlocks(entry), VoxelEntry.highGapBlocks(entry) + blocks);
    }

    private LayerParts() {
    }
}
