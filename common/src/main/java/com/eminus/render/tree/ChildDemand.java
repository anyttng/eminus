package com.eminus.render.tree;

final class ChildDemand {
    static final float PREFETCH_SHARE = 0.8F;

    static boolean isWanted(CellBox box, float sizePixels, int subdivisionPixels, double farBlocks, TreeHorizon horizon) {
        return sizePixels > subdivisionPixels * PREFETCH_SHARE && box.horizontalDistanceBlocks() <= farBlocks
                && isWithinHorizon(box, horizon);
    }

    static boolean isWithinHorizon(CellBox box, TreeHorizon horizon) {
        return horizon.canRefine(TreeHorizon.key(box.horizontalDistanceBlocks(), box.getLevel()));
    }

    private ChildDemand() {
    }
}
