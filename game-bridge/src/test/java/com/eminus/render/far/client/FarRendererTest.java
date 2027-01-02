package com.eminus.render.far.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.settings.DetailDistance;
import com.eminus.settings.LodShadows;
import com.eminus.settings.Settings;
import com.eminus.settings.ShaderPackLod;
import com.eminus.settings.lod.CornerOcclusion;
import com.eminus.settings.lod.GrassAndFlowers;
import com.eminus.settings.lod.LeafMode;
import com.eminus.settings.lod.LodChoice;

import org.junit.jupiter.api.Test;

class FarRendererTest {
    private static final Settings BUILT = new Settings(true, LodChoice.ULTRA, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR);
    @Test
    void aFarDistanceChangeResizesAndKeepsTheRenderer() {
        Settings updated = new Settings(true, LodChoice.ULTRA, Settings.DEFAULT_CUSTOM_LOD, 32, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR);

        assertFalse(FarRenderer.shouldRecreate(BUILT, updated));
        assertTrue(FarRenderer.shouldResize(BUILT, updated));
    }

    @Test
    void aDetailDistanceChangeResizesAndKeepsTheRenderer() {
        Settings updated = new Settings(true, LodChoice.ULTRA, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.HIGH, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR);

        assertFalse(FarRenderer.shouldRecreate(BUILT, updated));
        assertTrue(FarRenderer.shouldResize(BUILT, updated));
    }

    @Test
    void aLodQualityChangeResizesNothing() {
        assertFalse(FarRenderer.shouldResize(BUILT, BUILT.withLodChoice(LodChoice.HIGH)));
    }

    @Test
    void aLodQualityChangeRecreatesTheRenderer() {
        assertTrue(FarRenderer.shouldRecreate(BUILT, BUILT.withLodChoice(LodChoice.HIGH)));
    }

    @Test
    void aChangeOfOneLodDetailRecreatesTheRenderer() {
        assertTrue(FarRenderer.shouldRecreate(BUILT, BUILT.withLodChoice(LodChoice.CUSTOM).withCustomLod(BUILT.lodQuality().withGrassAndFlowers(GrassAndFlowers.OFF))));
        assertTrue(FarRenderer.shouldRecreate(BUILT, BUILT.withLodChoice(LodChoice.CUSTOM).withCustomLod(BUILT.lodQuality().withLeaves(LeafMode.OPAQUE))));
        assertTrue(FarRenderer.shouldRecreate(BUILT, BUILT.withLodChoice(LodChoice.CUSTOM).withCustomLod(BUILT.lodQuality().withCornerOcclusion(CornerOcclusion.OFF))));
    }

    @Test
    void aTextureResolutionChangeKeepsTheRenderer() {
        assertFalse(FarRenderer.shouldRecreate(BUILT, BUILT.withLodChoice(LodChoice.CUSTOM).withCustomLod(BUILT.lodQuality().withFullTextures(false))));
    }

    @Test
    void aSwitchBetweenHighAndMediumKeepsTheRenderer() {
        Settings high = BUILT.withLodChoice(LodChoice.HIGH);

        assertFalse(FarRenderer.shouldRecreate(high, high.withLodChoice(LodChoice.MEDIUM)));
        assertFalse(FarRenderer.shouldRecreate(high.withLodChoice(LodChoice.MEDIUM), high));
    }

    @Test
    void aTextureResolutionChangeBesideAnotherDetailRecreatesTheRenderer() {
        assertTrue(FarRenderer.shouldRecreate(BUILT, BUILT.withLodChoice(LodChoice.CUSTOM).withCustomLod(BUILT.lodQuality().withFullTextures(false).withLeaves(LeafMode.OPAQUE))));
    }

    @Test
    void customWithThePresetsOwnValuesKeepsTheRenderer() {
        Settings high = BUILT.withLodChoice(LodChoice.HIGH);
        Settings custom = high.withCustomLod(LodChoice.HIGH.presetQuality().orElseThrow()).withLodChoice(LodChoice.CUSTOM);

        assertFalse(FarRenderer.shouldRecreate(high, custom));
    }

    @Test
    void aCustomSetEditedUnderAPresetKeepsTheRenderer() {
        assertFalse(FarRenderer.shouldRecreate(BUILT, BUILT.withCustomLod(BUILT.customLod().withGrassAndFlowers(GrassAndFlowers.OFF))));
    }

    @Test
    void aFogOrFadeChangeKeepsTheRenderer() {
        assertFalse(FarRenderer.shouldRecreate(BUILT, new Settings(true, LodChoice.ULTRA, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, false, false, ShaderPackLod.DEFAULT, true, LodShadows.NEAR)));
    }

    @Test
    void anIngestionOrWorkerChangeKeepsTheRenderer() {
        assertFalse(FarRenderer.shouldRecreate(BUILT, new Settings(false, LodChoice.ULTRA, Settings.DEFAULT_CUSTOM_LOD, 16, 8, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR)));
    }
}
