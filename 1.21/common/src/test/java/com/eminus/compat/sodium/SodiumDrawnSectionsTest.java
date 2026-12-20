package com.eminus.compat.sodium;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SodiumDrawnSectionsTest {
    private static final int CAMERA_Y = 70;
    private static final float HALF = 0.5F;
    private static final float EIGHT_CHUNKS = 128.0F;
    private static final boolean IS_BUILT = true;

    @BeforeEach
    void clear() {
        SodiumDrawnSections.reset();
    }

    @Test
    void visitedSectionStaysDrawnAcrossTraversalsThatSkipIt() {
        SodiumDrawnSections.visited(2, 4, 0, IS_BUILT);
        publish(EIGHT_CHUNKS);
        publish(EIGHT_CHUNKS);

        assertTrue(SodiumDrawnSections.isDrawn(2, 4, 0));
    }

    @Test
    void sectionVisitedBeforeItWasBuiltIsNotDrawn() {
        SodiumDrawnSections.visited(2, 4, 0, !IS_BUILT);
        publish(EIGHT_CHUNKS);

        assertFalse(SodiumDrawnSections.isDrawn(2, 4, 0));
    }

    @Test
    void neverVisitedSectionIsNotDrawn() {
        publish(EIGHT_CHUNKS);

        assertFalse(SodiumDrawnSections.isDrawn(2, 4, 0));
    }

    @Test
    void removedSectionIsNotDrawnUntilVisitedAgain() {
        SodiumDrawnSections.visited(2, 4, 0, IS_BUILT);
        SodiumDrawnSections.removed(2, 4, 0);
        publish(EIGHT_CHUNKS);

        assertFalse(SodiumDrawnSections.isDrawn(2, 4, 0));
    }

    @Test
    void visitedSectionPastThePublishedReachIsNotDrawn() {
        SodiumDrawnSections.visited(9, 4, 0, IS_BUILT);
        publish(EIGHT_CHUNKS);

        assertFalse(SodiumDrawnSections.isDrawn(9, 4, 0));
    }

    @Test
    void reachCountsOnlyOncePublished() {
        SodiumDrawnSections.visited(2, 4, 0, IS_BUILT);
        SodiumDrawnSections.traversal(0, CAMERA_Y, 0, HALF, HALF, HALF, EIGHT_CHUNKS);

        assertFalse(SodiumDrawnSections.isDrawn(2, 4, 0));
    }

    private static void publish(float searchDistanceBlocks) {
        SodiumDrawnSections.traversal(0, CAMERA_Y, 0, HALF, HALF, HALF, searchDistanceBlocks);
        SodiumDrawnSections.publish();
    }
}
