package com.eminus.handoff;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DrawnReachTest {
    private static final int CAMERA_Y = 70;
    private static final float HALF = 0.5F;
    private static final float EIGHT_CHUNKS = 128.0F;
    private static final float JUST_UNDER_127 = 126.8F;
    private static final boolean IS_SPHERICAL = true;
    private static final DrawnReach EIGHT_CHUNK_CYLINDER =
            new DrawnReach.SearchDistance(0, CAMERA_Y, 0, HALF, HALF, HALF, EIGHT_CHUNKS, !IS_SPHERICAL);
    private static final DrawnReach EIGHT_CHUNK_SPHERE =
            new DrawnReach.SearchDistance(0, CAMERA_Y, 0, HALF, HALF, HALF, EIGHT_CHUNKS, IS_SPHERICAL);
    private static final DrawnReach FOUR_CHUNK_VIEW = new DrawnReach.ViewDistance(0, 4, 0, 4);

    @Test
    void sectionCrossingTheSearchDistanceIsInside() {
        assertTrue(EIGHT_CHUNK_CYLINDER.isCovering(8, 4, 0));
        assertTrue(EIGHT_CHUNK_CYLINDER.isCovering(-9, 4, 0));
    }

    @Test
    void sectionPastTheSearchDistanceIsOutside() {
        assertFalse(EIGHT_CHUNK_CYLINDER.isCovering(9, 4, 0));
        assertFalse(EIGHT_CHUNK_CYLINDER.isCovering(-10, 4, 0));
    }

    @Test
    void horizontalReachIsACircle() {
        assertTrue(EIGHT_CHUNK_CYLINDER.isCovering(5, 4, 5));
        assertFalse(EIGHT_CHUNK_CYLINDER.isCovering(6, 4, 6));
    }

    @Test
    void verticalReachIsTheDistanceEitherWay() {
        assertTrue(EIGHT_CHUNK_CYLINDER.isCovering(0, 12, 0));
        assertFalse(EIGHT_CHUNK_CYLINDER.isCovering(0, 13, 0));
    }

    @Test
    void cameraFractionMovesTheEdge() {
        assertTrue(new DrawnReach.SearchDistance(0, CAMERA_Y, 0, HALF, HALF, HALF, JUST_UNDER_127, !IS_SPHERICAL)
                .isCovering(8, 4, 0));
        assertFalse(new DrawnReach.SearchDistance(0, CAMERA_Y, 0, 0.1F, HALF, HALF, JUST_UNDER_127, !IS_SPHERICAL)
                .isCovering(8, 4, 0));
    }

    @Test
    void sphereCutsTheCornerTheCylinderKeeps() {
        assertTrue(EIGHT_CHUNK_CYLINDER.isCovering(6, 10, 0));
        assertFalse(EIGHT_CHUNK_SPHERE.isCovering(6, 10, 0));
    }

    @Test
    void viewDistanceReachesAsManySectionsUpAndDownAsChunksAcross() {
        assertTrue(FOUR_CHUNK_VIEW.isCovering(0, 0, 0));
        assertFalse(FOUR_CHUNK_VIEW.isCovering(0, -1, 0));
        assertTrue(FOUR_CHUNK_VIEW.isCovering(4, 4, 0));
        assertFalse(FOUR_CHUNK_VIEW.isCovering(6, 4, 0));
    }
}
