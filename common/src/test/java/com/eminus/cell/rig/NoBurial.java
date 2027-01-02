package com.eminus.cell.rig;

import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.BuriedVoxels;

public final class NoBurial {
    private static final int NEVER_WHOLE_OPACITY = 0;

    public static final BuriedVoxels RULE = new BuriedVoxels(level -> state -> NEVER_WHOLE_OPACITY,
            new FakeLayers(state -> false), VoxelEntry.AIR_STATE_ID);

    private NoBurial() {
    }
}
