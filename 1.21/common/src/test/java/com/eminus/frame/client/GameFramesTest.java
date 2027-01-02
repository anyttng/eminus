package com.eminus.frame.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.junit.jupiter.api.Test;

class GameFramesTest {
    private static final boolean SHOULD_CLEAR_ATMOSPHERIC_FOG = true;
    private static final boolean IS_RENDER_DISTANCE_FOG = true;
    private static final boolean IS_GAME_BRANCH_ATMOSPHERIC = true;
    private static final boolean IS_IN_OPEN_AIR = true;
    private static final float FOG_START = 128.0F;
    private static final float FOG_END = 192.0F;
    private static final float MOD_FOG_START = 15.0F;
    private static final float MOD_FOG_END = 350.0F;
    private static final Vector4fc COLOR = new Vector4f(0.5F, 0.6F, 0.7F, 1.0F);

    @Test
    void theRenderDistanceBranchFillsTheRenderDistancePairAlone() {
        GameFog fog = GameFrames.fog(FOG_START, FOG_END, IS_RENDER_DISTANCE_FOG, COLOR);

        assertEquals(new GameFog(GameFrames.NO_FOG, GameFrames.NO_FOG, FOG_START, FOG_END, COLOR), fog);
    }

    @Test
    void everyOtherBranchFillsTheEnvironmentalPairAlone() {
        GameFog fog = GameFrames.fog(FOG_START, FOG_END, !IS_RENDER_DISTANCE_FOG, COLOR);

        assertEquals(new GameFog(FOG_START, FOG_END, GameFrames.NO_FOG, GameFrames.NO_FOG, COLOR), fog);
    }

    @Test
    void aPairSetAfterTheGameIsNotTheGamePair() {
        assertTrue(GameFrames.isGamePair(FOG_START, FOG_END, FOG_START, FOG_END));
        assertFalse(GameFrames.isGamePair(MOD_FOG_START, FOG_END, FOG_START, FOG_END));
        assertFalse(GameFrames.isGamePair(FOG_START, MOD_FOG_END, FOG_START, FOG_END));
    }

    @Test
    void aSetupAModReplacedIsAtmosphericInOpenAirAlone() {
        assertTrue(GameFrames.isAtmosphericFog(Float.NaN, !IS_GAME_BRANCH_ATMOSPHERIC, IS_IN_OPEN_AIR));
        assertFalse(GameFrames.isAtmosphericFog(Float.NaN, IS_GAME_BRANCH_ATMOSPHERIC, !IS_IN_OPEN_AIR));
    }

    @Test
    void aSetupTheGameRanIsJudgedByItsOwnBranch() {
        assertTrue(GameFrames.isAtmosphericFog(FOG_END, IS_GAME_BRANCH_ATMOSPHERIC, !IS_IN_OPEN_AIR));
        assertFalse(GameFrames.isAtmosphericFog(FOG_END, !IS_GAME_BRANCH_ATMOSPHERIC, IS_IN_OPEN_AIR));
    }

    @Test
    void theRenderDistanceFogIsClearedWhateverTheAtmosphericSetting() {
        assertTrue(GameFrames.shouldClear(IS_RENDER_DISTANCE_FOG, !SHOULD_CLEAR_ATMOSPHERIC_FOG));
        assertTrue(GameFrames.shouldClear(IS_RENDER_DISTANCE_FOG, SHOULD_CLEAR_ATMOSPHERIC_FOG));
    }

    @Test
    void environmentalFogIsClearedOnlyWhenAtmosphericFogIsCleared() {
        assertFalse(GameFrames.shouldClear(!IS_RENDER_DISTANCE_FOG, !SHOULD_CLEAR_ATMOSPHERIC_FOG));
        assertTrue(GameFrames.shouldClear(!IS_RENDER_DISTANCE_FOG, SHOULD_CLEAR_ATMOSPHERIC_FOG));
    }
}
