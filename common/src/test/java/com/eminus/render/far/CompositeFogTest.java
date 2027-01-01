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
    private static final float START_PAST_THE_REACH = 500.0F;
    private static final float START_PAST_THE_GAMES = 48.0F;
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
    void aFogEndAtOrInsideTheReachIsFullyAdapted() {
        assertEquals(1.0F, CompositeFog.adaptWeight(NETHER_FOG_END, REACH_12_CHUNKS, FAR_CELLS));
        assertEquals(1.0F, CompositeFog.adaptWeight(REACH_12_CHUNKS, REACH_12_CHUNKS, FAR_CELLS));
    }

    @Test
    void theWeightFallsLinearlyAcrossTheBandPastTheReach() {
        float quarter = CompositeFog.ADAPT_BAND_BLOCKS / 4.0F;

        assertEquals(0.75F, CompositeFog.adaptWeight(REACH_12_CHUNKS + quarter, REACH_12_CHUNKS, FAR_CELLS),
                TOLERANCE);
        assertEquals(0.5F, CompositeFog.adaptWeight(REACH_12_CHUNKS + 2.0F * quarter, REACH_12_CHUNKS, FAR_CELLS),
                TOLERANCE);
        assertEquals(0.0F, CompositeFog.adaptWeight(REACH_12_CHUNKS + CompositeFog.ADAPT_BAND_BLOCKS,
                REACH_12_CHUNKS, FAR_CELLS));
        assertEquals(0.0F, CompositeFog.adaptWeight(OVERWORLD_FOG_END, REACH_12_CHUNKS, FAR_CELLS));
    }

    @Test
    void aFogEndAtOrPastTheFarRenderDistanceIsNotAdapted() {
        assertEquals(0.0F, CompositeFog.adaptWeight(CompositeFog.farBlocks(1), OVERWORLD_FOG_END, 1));
    }

    @Test
    void theAdaptedPairMovesWithNoStepAsTheFogEndCrossesTheBand() {
        float endStep = (FAR_BLOCKS - REACH_12_CHUNKS) / CompositeFog.ADAPT_BAND_BLOCKS + 1.0F;
        float startStep = (NETHER_FOG_START - fullyAdaptedStart(FAR_CELLS)) / CompositeFog.ADAPT_BAND_BLOCKS
                + TOLERANCE;
        float previousStart = Float.NaN;
        float previousEnd = Float.NaN;
        for (float end = REACH_12_CHUNKS - 8.0F; end <= REACH_12_CHUNKS + CompositeFog.ADAPT_BAND_BLOCKS + 8.0F;
                end += 1.0F) {
            float weight = CompositeFog.adaptWeight(end, REACH_12_CHUNKS, FAR_CELLS);
            float start = CompositeFog.adaptedStart(NETHER_FOG_START, weight, FAR_CELLS);
            float adaptedEnd = CompositeFog.adaptedEnd(end, weight, FAR_CELLS);
            if (!Float.isNaN(previousEnd)) {
                assertTrue(Math.abs(adaptedEnd - previousEnd) <= endStep, "end step at " + end);
                assertTrue(Math.abs(start - previousStart) <= startStep, "start step at " + end);
            }

            previousStart = start;
            previousEnd = adaptedEnd;
        }
    }

    @Test
    void aDenserPairAModWritesAfterTheGameTakesTheSameStartAsTheGamePair() {
        assertEquals(fullyAdaptedStart(FAR_CELLS),
                CompositeFog.adaptedStart(NETHER_FOG_START, NETHER_FOG_START, 1.0F, FAR_CELLS), TOLERANCE);
        assertEquals(fullyAdaptedStart(FAR_CELLS),
                CompositeFog.adaptedStart(NETHER_FOG_START - 1.0F, NETHER_FOG_START, 1.0F, FAR_CELLS), TOLERANCE);
    }

    @Test
    void aStartAModWritesPastTheGamesOrWithNoGamePairIsKept() {
        assertEquals(START_PAST_THE_GAMES,
                CompositeFog.adaptedStart(START_PAST_THE_GAMES, NETHER_FOG_START, 1.0F, FAR_CELLS));
        assertEquals(START_PAST_THE_GAMES,
                CompositeFog.adaptedStart(START_PAST_THE_GAMES, Float.NaN, 1.0F, FAR_CELLS));
    }

    @Test
    void theBandEndsOnTheGamePairAndTheFullyAdaptedPair() {
        float pastBand = REACH_12_CHUNKS + CompositeFog.ADAPT_BAND_BLOCKS;
        float outside = CompositeFog.adaptWeight(pastBand, REACH_12_CHUNKS, FAR_CELLS);
        float inside = CompositeFog.adaptWeight(REACH_12_CHUNKS, REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(NETHER_FOG_START, CompositeFog.adaptedStart(NETHER_FOG_START, outside, FAR_CELLS));
        assertEquals(pastBand, CompositeFog.adaptedEnd(pastBand, outside, FAR_CELLS));
        assertEquals(fullyAdaptedStart(FAR_CELLS), CompositeFog.adaptedStart(NETHER_FOG_START, inside, FAR_CELLS),
                TOLERANCE);
        assertEquals(FAR_BLOCKS, CompositeFog.adaptedEnd(REACH_12_CHUNKS, inside, FAR_CELLS));
    }

    @Test
    void theAdaptedPairCarriesItsShareOfFogAtTheCamera() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, fullyAdaptedStart(FAR_CELLS), FAR_BLOCKS,
                NEAR_12_CHUNKS, REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(CompositeFog.ADAPTED_FOG_AT_CAMERA, fog.valueAt(0.0F), TOLERANCE);
    }

    @Test
    void theAdaptedStartScalesWithTheFarRenderDistance() {
        assertEquals(fullyAdaptedStart(1) * FAR_CELLS, fullyAdaptedStart(FAR_CELLS), TOLERANCE);
    }

    @Test
    void anAdaptedPairReachesTheFarLayerUnstretchedWithNoStepAtTheReach() {
        float adaptedStart = fullyAdaptedStart(FAR_CELLS);
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, adaptedStart, FAR_BLOCKS,
                NEAR_12_CHUNKS, REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(adaptedStart, fog.fogStartBlocks(), TOLERANCE);
        assertEquals(FAR_BLOCKS, fog.fogEndBlocks());
        assertFalse(fog.shouldSkip());
        assertEquals(fog.valueAt(REACH_12_CHUNKS), fog.valueAt(Math.nextUp(REACH_12_CHUNKS)), TOLERANCE);
        assertEquals(1.0F, fog.valueAt(FAR_BLOCKS), TOLERANCE);
    }

    @Test
    void aFogStartPastTheReachIsNotStretched() {
        CompositeFog fog = CompositeFog.of(HAS_FOG, HAS_FADE, START_PAST_THE_REACH, OVERWORLD_FOG_END,
                NEAR_12_CHUNKS, REACH_12_CHUNKS, HORIZONTAL_REACH_12_CHUNKS, FAR_CELLS);

        assertEquals(START_PAST_THE_REACH, fog.fogStartBlocks());
        assertEquals(FAR_BLOCKS, fog.fogEndBlocks());
    }

    private static float fullyAdaptedStart(int farCells) {
        return CompositeFog.adaptedStart(OVERWORLD_FOG_START, 1.0F, farCells);
    }
}
