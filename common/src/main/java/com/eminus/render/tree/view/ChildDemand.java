package com.eminus.render.tree.view;

import com.eminus.render.arena.ArenaDemand;

public final class ChildDemand {
    public static boolean isWanted(CellBox box, float sizePixels, int subdivisionPixels, double farBlocks, TreeHorizon horizon) {
        return sizePixels > subdivisionPixels * ArenaDemand.PREFETCH_SHARE && box.horizontalDistanceBlocks() <= farBlocks
                && isWithinHorizon(box, horizon);
    }

    public static boolean isWithinHorizon(CellBox box, TreeHorizon horizon) {
        return horizon.canRefine(TreeHorizon.key(box.horizontalDistanceBlocks(), box.getLevel()));
    }

    private ChildDemand() {
    }
}
