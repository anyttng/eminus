package com.eminus.render.tree;

import com.eminus.cell.DetailLevel;

final class ProjectedSize {
    static final float UNKNOWN = 0.0F;
    static final float CONTAINS_CAMERA = Float.MAX_VALUE;

    private static final double INSIDE_DISTANCE_BLOCKS = 1.0;
    private static final double OFF_AXIS_FLOOR_RADIANS = 1.0e-4;

    static float of(CellBox box, float pixelsPerBlock) {
        return over(box, box.distanceBlocks(), pixelsPerBlock);
    }

    static float ofColumn(CellBox box, float pixelsPerBlock) {
        return over(box, box.horizontalDistanceBlocks(), pixelsPerBlock);
    }

    private static float over(CellBox box, double distanceBlocks, float pixelsPerBlock) {
        if (distanceBlocks < INSIDE_DISTANCE_BLOCKS) {
            return CONTAINS_CAMERA;
        }

        return (float) (DetailLevel.blocksPerCell(box.getLevel()) * pixelsPerBlock / distanceBlocks);
    }

    static float outOfView(float sizePixels) {
        return -1.0F / sizePixels;
    }

    static float offAxis(float sizePixels, float radians) {
        return sizePixels == CONTAINS_CAMERA ? CONTAINS_CAMERA : (float) (1.0 / (radians + OFF_AXIS_FLOOR_RADIANS));
    }

    private ProjectedSize() {
    }
}
