package com.eminus.cell.state;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;

import net.minecraft.world.level.block.Blocks;

public final class BuriedVoxels {
    private static final int FIRST_INNER_VOXEL = 1;
    private static final int LAST_INNER_VOXEL = DetailLevel.VOXELS_PER_SIDE - 2;

    private final LevelOpacity opacity;
    private final StateLayers layers;
    private final int replacementStateId;

    public BuriedVoxels(LevelOpacity opacity, StateLayers layers, int replacementStateId) {
        this.opacity = opacity;
        this.layers = layers;
        this.replacementStateId = replacementStateId;
    }

    public static BuriedVoxels of(StateTable states) {
        return new BuriedVoxels(LevelOpacity.of(states, true), states, states.idOf(Blocks.STONE.defaultBlockState()));
    }

    public StateOpacity getOpacity(int level) {
        return opacity.getOpacity(level);
    }

    public boolean isWhole(long entry, StateOpacity levelOpacity) {
        if (VoxelEntry.isAir(entry) || VoxelEntry.gaps(entry) != VoxelEntry.NO_GAPS) {
            return false;
        }

        int state = VoxelEntry.state(entry);
        return layers.getLayerBlocks(state) == StateLayers.NOT_LAYERED
                && levelOpacity.getOpacity(state) >= StateTable.FULL_OPACITY;
    }

    public long bury(long entry) {
        return VoxelEntry.withState(entry, replacementStateId);
    }

    public boolean isReplacement(long entry) {
        return VoxelEntry.state(entry) == replacementStateId;
    }

    public static boolean isInner(int x, int y, int z) {
        return isInner(x) && isInner(y) && isInner(z);
    }

    private static boolean isInner(int voxel) {
        return voxel >= FIRST_INNER_VOXEL && voxel <= LAST_INNER_VOXEL;
    }
}
