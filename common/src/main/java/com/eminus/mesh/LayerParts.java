package com.eminus.mesh;

import com.eminus.cell.StateLayers;
import com.eminus.cell.VoxelEntry;

final class LayerParts {
    static long block(long entry, int blocks, int voxelBlocks) {
        if (blocks == StateLayers.NOT_LAYERED) {
            return entry;
        }

        int highGapBlocks = VoxelEntry.highGapBlocks(entry);
        return VoxelEntry.withGaps(entry, voxelBlocks - highGapBlocks - blocks, highGapBlocks);
    }

    static long fluid(long entry, int blocks) {
        return blocks == StateLayers.NOT_LAYERED ? entry
                : VoxelEntry.withGaps(entry, VoxelEntry.lowGapBlocks(entry), VoxelEntry.highGapBlocks(entry) + blocks);
    }

    private LayerParts() {
    }
}
