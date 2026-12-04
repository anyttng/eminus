package com.eminus.render.far;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CompositeFogTest {
    private static final boolean HAS_FOG = true;
    private static final boolean HAS_FADE = true;
    private static final float OVERWORLD_FOG_START = 0.0F;
    private static final float OVERWORLD_FOG_END = 1024.0F;
    private static final float NETHER_FOG_START = 10.0F;
    private static final float NETHER_FOG_END = 96.0F;
    private static final float NEAR_12_CHUNKS = 192.0F;
    private static final float NEAR_2_CHUNKS = 32.0F;
    private static final float NEAR_16_CHUNKS = 256.0F;
    private static final float NEAR_32_CHUNKS = 512.0F;
    private static final float CORNER_12_CHUNKS = 294.0F;
    private static final float REACH_12_CHUNKS = 460.0F;
    private static final float HORIZONTAL_REACH_2_CHUNKS = 96.0F;
    private static final float HORIZONTAL_REACH_12_CHUNKS = 256.0F;
    private static final float HORIZONTAL_REACH_16_CHUNKS = 320.0F;
    private static final float HORIZONTAL_REACH_32_CHUNKS = 576.0F;
    private static final int FAR_CELLS = 16;
    private static final float FAR_BLOCKS = 8192.0F;
    private static final float TOLERANCE = 1.0E-4F;

    @Test
    void fogReachesFullAtTheFarRenderDistanceAndTheGameValueAtTheReach() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END, NEAR_12_CHUNKS,
                REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(FAR_BLOCKS, fog.fogEndBlocks());
        assertEquals(REACH_12_CHUNKS / OVERWORLD_FOG_END, fog.valueAt(REACH_12_CHUNKS), TOLERANCE);
        assertEquals(REACH_12_CHUNKS / OVERWORLD_FOG_END, fog.valueAt(Math.nextUp(REACH_12_CHUNKS)), TOLERANCE);
        assertEquals(1.0F, fog.valueAt(FAR_BLOCKS), TOLERANCE);
    }

    @Test
    void everyDistanceTheNearFieldCanDrawTakesTheGameFog() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END, NEAR_12_CHUNKS,
                REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(NEAR_12_CHUNKS / OVERWORLD_FOG_END, fog.valueAt(NEAR_12_CHUNKS), TOLERANCE);
        assertEquals(CORNER_12_CHUNKS / OVERWORLD_FOG_END, fog.valueAt(CORNER_12_CHUNKS), TOLERANCE);
    }

    @Test
    void pastTheReachTheFogClimbsMoreSlowlyThanTheGames() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END, NEAR_12_CHUNKS,
                REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        float atReach = REACH_12_CHUNKS / OVERWORLD_FOG_END;
        float expected = atReach + (1.0F - atReach) * (OVERWORLD_FOG_END - REACH_12_CHUNKS)
                / (FAR_BLOCKS - REACH_12_CHUNKS);
        assertEquals(expected, fog.valueAt(OVERWORLD_FOG_END), TOLERANCE);
    }

    @Test
    void aGameFogStartAboveZeroKeepsItsValueAtTheNearEdge() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, NETHER_FOG_START, NETHER_FOG_END,
                NEAR_2_CHUNKS, NEAR_2_CHUNKS, HORIZONTAL_REACH_2_CHUNKS, FAR_CELLS);

        float atNear = (NEAR_2_CHUNKS - NETHER_FOG_START) / (NETHER_FOG_END - NETHER_FOG_START);
        assertEquals(atNear, fog.valueAt(NEAR_2_CHUNKS), TOLERANCE);
        assertEquals(FAR_BLOCKS, fog.fogEndBlocks());
        assertFalse(fog.shouldSkip());
    }

    @Test
    void theOuterBandFadesWithTheFogOn() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(FAR_BLOCKS - CompositeFog.FADE_BAND_BLOCKS, fog.fadeStartBlocks());
        assertEquals(FAR_BLOCKS, fog.fadeEndBlocks());
    }

    @Test
    void theFogOffLeavesTheFogOutAndTheOuterBandFading() {
        CompositeFog fog = CompositeFog.of(!HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(CompositeFog.NONE, fog.fogStartBlocks());
        assertEquals(CompositeFog.NONE, fog.fogEndBlocks());
        assertEquals(FAR_BLOCKS - CompositeFog.FADE_BAND_BLOCKS, fog.fadeStartBlocks());
        assertEquals(FAR_BLOCKS, fog.fadeEndBlocks());
    }

    @Test
    void theFadeOffLeavesTheOuterBandOutAndTheFogOn() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, !HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(CompositeFog.NONE, fog.fadeStartBlocks());
        assertEquals(CompositeFog.NONE, fog.fadeEndBlocks());
        assertEquals(FAR_BLOCKS, fog.fogEndBlocks());
    }

    @Test
    void bothOffLeaveEverythingOutAndStillSkipUnderANearFogEnd() {
        CompositeFog open = CompositeFog.of(!HAS_FOG, !HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);
        CompositeFog nether = CompositeFog.of(!HAS_FOG, !HAS_FADE, NETHER_FOG_START, NETHER_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(CompositeFog.NONE, open.fogStartBlocks());
        assertEquals(CompositeFog.NONE, open.fogEndBlocks());
        assertEquals(CompositeFog.NONE, open.fadeStartBlocks());
        assertEquals(CompositeFog.NONE, open.fadeEndBlocks());
        assertFalse(open.shouldSkip());
        assertTrue(nether.shouldSkip());
    }

    @Test
    void aFogEndAtOrNearerThanTheRenderDistanceSkipsWhateverTheFogSetting() {
        assertTrue(CompositeFog.of(HAS_FOG, HAS_FADE, NETHER_FOG_START, NETHER_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS).shouldSkip());
        assertTrue(CompositeFog.of(HAS_FOG, HAS_FADE, NETHER_FOG_START,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS).shouldSkip());
        assertTrue(CompositeFog.of(!HAS_FOG, HAS_FADE, NETHER_FOG_START, NETHER_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS).shouldSkip());
    }

    @Test
    void aFogEndBeyondTheRenderDistanceDoesNotSkip() {
        assertFalse(CompositeFog.of(HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS).shouldSkip());
        assertFalse(CompositeFog.of(!HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_12_CHUNKS, NEAR_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS).shouldSkip());
    }

    @Test
    void aFarDistanceInsideTheNearFieldKeepsTheGameFog() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END, 1024.0F, 1024.0F, 1024.0F,
                1);

        assertEquals(OVERWORLD_FOG_START, fog.fogStartBlocks());
        assertEquals(OVERWORLD_FOG_END, fog.fogEndBlocks());
    }

    @Test
    void oneCellOfFarDistanceFadesFromTheNearReach() {
        CompositeFog fog = CompositeFog.of(!HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_16_CHUNKS, NEAR_16_CHUNKS, HORIZONTAL_REACH_16_CHUNKS, 1);

        assertEquals(HORIZONTAL_REACH_16_CHUNKS, fog.fadeStartBlocks());
        assertEquals(CompositeFog.FADE_BAND_BLOCKS, fog.fadeEndBlocks());
    }

    @Test
    void aNearReachPastTheFarDistanceEndsTheFadeInAHardLine() {
        CompositeFog fog = CompositeFog.of(!HAS_FOG, HAS_FADE, OVERWORLD_FOG_START, OVERWORLD_FOG_END,
                NEAR_32_CHUNKS, NEAR_32_CHUNKS, HORIZONTAL_REACH_32_CHUNKS, 1);

        assertEquals(CompositeFog.FADE_BAND_BLOCKS, fog.fadeStartBlocks());
        assertEquals(CompositeFog.FADE_BAND_BLOCKS, fog.fadeEndBlocks());
    }

    @Test
    void theSkipPredicateAnswersForTheFogEnd() {
        assertTrue(CompositeFog.isSkipped(NETHER_FOG_END, NEAR_12_CHUNKS));
        assertFalse(CompositeFog.isSkipped(OVERWORLD_FOG_END, NEAR_12_CHUNKS));
    }

    @Test
    void aFogEndInsideTheReachIsAdaptedAndOnePastItIsNot() {
        assertTrue(CompositeFog.shouldAdapt(NETHER_FOG_END, REACH_12_CHUNKS, FAR_CELLS));
        assertTrue(CompositeFog.shouldAdapt(REACH_12_CHUNKS, REACH_12_CHUNKS, FAR_CELLS));
        assertFalse(CompositeFog.shouldAdapt(OVERWORLD_FOG_END, REACH_12_CHUNKS, FAR_CELLS));
    }

    @Test
    void aFogEndAtOrPastTheFarRenderDistanceIsNotAdapted() {
        assertFalse(CompositeFog.shouldAdapt(CompositeFog.farBlocks(1), OVERWORLD_FOG_END, 1));
    }

    @Test
    void theAdaptedStartKeepsItsShareOfTheEnd() {
        assertEquals(NETHER_FOG_START * FAR_BLOCKS / NETHER_FOG_END,
                CompositeFog.adaptedStart(NETHER_FOG_START, NETHER_FOG_END, FAR_CELLS), TOLERANCE);
        assertEquals(NETHER_FOG_START * CompositeFog.farBlocks(1) / NETHER_FOG_END,
                CompositeFog.adaptedStart(NETHER_FOG_START, NETHER_FOG_END, 1), TOLERANCE);
    }

    @Test
    void aFogEndOfZeroAdaptsToAStartOfZero() {
        assertEquals(0.0F, CompositeFog.adaptedStart(NETHER_FOG_START, 0.0F, FAR_CELLS));
    }

    @Test
    void anAdaptedPairReachesTheFarLayerUnstretchedWithNoStepAtTheReach() {
        float adaptedStart = CompositeFog.adaptedStart(NETHER_FOG_START, NETHER_FOG_END, FAR_CELLS);
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, adaptedStart, CompositeFog.farBlocks(FAR_CELLS),
                NEAR_12_CHUNKS, REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(adaptedStart, fog.fogStartBlocks(), TOLERANCE);
        assertEquals(FAR_BLOCKS, fog.fogEndBlocks());
        assertFalse(fog.shouldSkip());
        assertEquals(fog.valueAt(REACH_12_CHUNKS), fog.valueAt(Math.nextUp(REACH_12_CHUNKS)), TOLERANCE);
        assertEquals(1.0F, fog.valueAt(FAR_BLOCKS), TOLERANCE);
    }

    @Test
    void anAdaptedPairStartingInsideTheReachReachesTheFarLayerUnstretched() {
        float adaptedStart = CompositeFog.adaptedStart(NETHER_FOG_START, NETHER_FOG_END, 1);
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, adaptedStart, CompositeFog.farBlocks(1),
                NEAR_12_CHUNKS, REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, 1);

        assertEquals(adaptedStart, fog.fogStartBlocks(), TOLERANCE);
        assertEquals(CompositeFog.farBlocks(1), fog.fogEndBlocks());
    }
}
