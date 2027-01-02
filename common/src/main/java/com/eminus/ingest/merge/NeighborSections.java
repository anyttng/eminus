package com.eminus.ingest.merge;

public final class NeighborSections {
    public static final int NONE = 0;

    private static final int STEPS_PER_AXIS = 3;
    private static final int LOW_STEP = -1;
    private static final int HIGH_STEP = 1;

    @FunctionalInterface
    public interface Visitor {
        void visit(int sectionX, int sectionY, int sectionZ);
    }

    public static int bitOf(int stepX, int stepY, int stepZ) {
        return 1 << (((stepY - LOW_STEP) * STEPS_PER_AXIS + stepZ - LOW_STEP) * STEPS_PER_AXIS + stepX - LOW_STEP);
    }

    public static void forEach(int mask, int sectionX, int sectionY, int sectionZ, Visitor visitor) {
        if (mask == NONE) {
            return;
        }

        for (int stepY = LOW_STEP; stepY <= HIGH_STEP; stepY++) {
            for (int stepZ = LOW_STEP; stepZ <= HIGH_STEP; stepZ++) {
                for (int stepX = LOW_STEP; stepX <= HIGH_STEP; stepX++) {
                    if ((mask & bitOf(stepX, stepY, stepZ)) != 0) {
                        visitor.visit(sectionX + stepX, sectionY + stepY, sectionZ + stepZ);
                    }
                }
            }
        }
    }

    private NeighborSections() {
    }
}
