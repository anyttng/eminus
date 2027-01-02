package com.eminus.render.far.shadow;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.eminus.settings.DetailDistance;
import com.eminus.settings.LodShadows;
import com.eminus.settings.Settings;

import org.junit.jupiter.api.Test;

class WideShadowReachTest {
    private static final float FOCAL_PIXELS = 1000.0F;
    private static final Settings FAR = Settings.defaults().withLodShadows(LodShadows.FAR);

    @Test
    void theReachIsWhereLevelZeroEnds() {
        assertEquals(1000, WideShadowReach.blocks(FAR, FOCAL_PIXELS));
        assertEquals(2000, WideShadowReach.blocks(FAR.withDetailDistance(DetailDistance.HIGH), FOCAL_PIXELS));
    }

    @Test
    void lodWithNoLevelZeroLeavesNoReach() {
        Settings coarser = FAR.withEditedLod(quality -> quality.withStoredLevel(1));

        assertEquals(WideShadowReach.NONE, WideShadowReach.blocks(coarser, FOCAL_PIXELS));
    }

    @Test
    void theReachNeverPassesTheLodDistance() {
        assertEquals(512, WideShadowReach.blocks(FAR.withFarRenderCells(1), FOCAL_PIXELS));
    }

    @Test
    void theSettingIsNearByDefaultAndLeavesNoReach() {
        assertEquals(WideShadowReach.NONE, WideShadowReach.blocks(Settings.defaults(), FOCAL_PIXELS));
    }
}
