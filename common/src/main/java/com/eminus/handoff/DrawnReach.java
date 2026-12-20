package com.eminus.handoff;

public sealed interface DrawnReach permits DrawnReach.ViewDistance, DrawnReach.SearchDistance {
    boolean isCovering(int sectionX, int sectionY, int sectionZ);

    record ViewDistance(int cameraSectionX, int cameraSectionY, int cameraSectionZ, int viewDistanceChunks)
            implements DrawnReach {
        @Override
        public boolean isCovering(int sectionX, int sectionY, int sectionZ) {
            return NearSections.isInVanillaViewDistance(cameraSectionX, cameraSectionY, cameraSectionZ,
                    viewDistanceChunks, sectionX, sectionY, sectionZ);
        }
    }

    // Repeats Sodium's OcclusionCuller and TraversableTree distance tests, which Sodium keeps private.
    record SearchDistance(int cameraX, int cameraY, int cameraZ, float fracX, float fracY, float fracZ,
            float distanceBlocks, boolean isSpherical) implements DrawnReach {
        public static final SearchDistance NONE = new SearchDistance(0, 0, 0, 0.0F, 0.0F, 0.0F, 0.0F, false);

        private static final int SECTION_SHIFT = Integer.numberOfTrailingZeros(NearSections.SECTION_BLOCKS);
        private static final int BOX_MARGIN_BLOCKS = 1;

        @Override
        public boolean isCovering(int sectionX, int sectionY, int sectionZ) {
            float dx = nearestToZero((sectionX << SECTION_SHIFT) - cameraX) - fracX;
            float dy = nearestToZero((sectionY << SECTION_SHIFT) - cameraY) - fracY;
            float dz = nearestToZero((sectionZ << SECTION_SHIFT) - cameraZ) - fracZ;
            float limitSquared = distanceBlocks * distanceBlocks;
            return isSpherical ? dx * dx + dy * dy + dz * dz < limitSquared
                    : dx * dx + dz * dz < limitSquared && Math.abs(dy) < distanceBlocks;
        }

        private static int nearestToZero(int offset) {
            int min = offset - BOX_MARGIN_BLOCKS;
            int max = offset + NearSections.SECTION_BLOCKS + BOX_MARGIN_BLOCKS;
            if (min > 0) {
                return min;
            }

            return max < 0 ? max : 0;
        }
    }
}
