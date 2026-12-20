package com.eminus.render.tree;

import com.eminus.render.arena.ArenaDemand;

final class ChildDemand {
    static boolean isWanted(CellBox box, float sizePixels, int subdivisionPixels, double farBlocks, TreeHorizon horizon) {
        return sizePixels > subdivisionPixels * ArenaDemand.PREFETCH_SHARE && box.horizontalDistanceBlocks() <= farBlocks
                && isWithinHorizon(box, horizon);
    }

    static boolean isWithinHorizon(CellBox box, TreeHorizon horizon) {
        return horizon.canRefine(TreeHorizon.key(box.horizontalDistanceBlocks(), box.getLevel()));
    }

    private ChildDemand() {
    }
}
