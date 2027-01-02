package com.eminus.cell.state;

import com.eminus.cell.VoxelEntry;

@FunctionalInterface
public interface StateOpacity {
    int getOpacity(int stateId);

    default boolean isCover(int stateId) {
        return false;
    }

    default boolean isCoveringGround(long entry, int voxelBlocks) {
        return voxelBlocks - VoxelEntry.lowGapBlocks(entry) - VoxelEntry.highGapBlocks(entry) > 1
                && isCover(VoxelEntry.state(entry));
    }
}
