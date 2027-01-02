package com.eminus.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.settings.lod.CornerOcclusion;
import com.eminus.settings.lod.GrassAndFlowers;
import com.eminus.settings.lod.LeafMode;
import com.eminus.settings.lod.LodChoice;
import com.eminus.settings.lod.LodQuality;

import org.junit.jupiter.api.Test;

class SettingsTest {
    private static final LodQuality CUSTOM_EDIT = new LodQuality(3, LeafMode.OPAQUE, GrassAndFlowers.FULL, true, CornerOcclusion.EVERY_LEVEL,
            true);

    @Test
    void defaultsCarryEverySettingOfTheFirstVersion() {
        Settings defaults = Settings.defaults();

        assertTrue(defaults.isIngestionOn());
        assertEquals(LodChoice.ULTRA, defaults.lodChoice());
        assertEquals(16, defaults.farRenderCells());
        assertEquals(DetailDistance.MEDIUM, defaults.detailDistance());
        assertTrue(defaults.hasFog());
        assertTrue(defaults.hasFade());
        assertEquals(Settings.defaultWorkerThreadCount(Runtime.getRuntime().availableProcessors()),
                defaults.workerThreadCount());
    }

    @Test
    void workerThreadsAreTheCoreCountDividedByOneAndAHalf() {
        assertEquals(2, Settings.defaultWorkerThreadCount(3));
        assertEquals(5, Settings.defaultWorkerThreadCount(8));
        assertEquals(8, Settings.defaultWorkerThreadCount(12));
    }

    @Test
    void workerThreadsNeverDropBelowOne() {
        assertEquals(1, Settings.defaultWorkerThreadCount(1));
        assertEquals(1, Settings.defaultWorkerThreadCount(2));
    }

    @Test
    void workerThreadsNeverRiseAboveEight() {
        assertEquals(8, Settings.defaultWorkerThreadCount(16));
        assertEquals(8, Settings.defaultWorkerThreadCount(1024));
    }

    @Test
    void thePresetsAreReadUnderAPresetAndTheCustomSetUnderCustom() {
        LodQuality custom = new LodQuality(1, LeafMode.SEE_THROUGH, GrassAndFlowers.FULL, false,
                CornerOcclusion.EVERY_LEVEL, false);
        Settings settings = Settings.defaults().withCustomLod(custom);

        assertEquals(LodChoice.ULTRA.presetQuality().orElseThrow(), settings.lodQuality());
        assertEquals(custom, settings.withLodChoice(LodChoice.CUSTOM).lodQuality());
    }

    @Test
    void theCustomSetSurvivesATripThroughAPreset() {
        LodQuality custom = new LodQuality(1, LeafMode.SEE_THROUGH, GrassAndFlowers.FULL, false,
                CornerOcclusion.EVERY_LEVEL, false);
        Settings settings = Settings.defaults().withLodChoice(LodChoice.CUSTOM).withCustomLod(custom);

        assertEquals(custom, settings.withLodChoice(LodChoice.LOW).withLodChoice(LodChoice.CUSTOM).lodQuality());
    }

    @Test
    void eachWitherChangesItsOwnFieldAlone() {
        Settings base = new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR);

        assertEquals(new Settings(false, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR), base.withIngestion(false));
        assertEquals(new Settings(true, LodChoice.LOW, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR), base.withLodChoice(LodChoice.LOW));
        assertEquals(new Settings(true, LodChoice.MEDIUM, CUSTOM_EDIT, 16, 4, DetailDistance.MEDIUM, true, true,
                ShaderPackLod.DEFAULT, true, LodShadows.NEAR), base.withCustomLod(CUSTOM_EDIT));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 40, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR), base.withFarRenderCells(40));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 9, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR), base.withWorkerThreadCount(9));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.LOW, true, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR),
                base.withDetailDistance(DetailDistance.LOW));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, false, true, ShaderPackLod.DEFAULT, true, LodShadows.NEAR), base.withFog(false));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, false, ShaderPackLod.DEFAULT, true, LodShadows.NEAR), base.withFade(false));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DISTANT_HORIZONS,
                        true, LodShadows.NEAR),
                base.withShaderPackLod(ShaderPackLod.DISTANT_HORIZONS));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, false, LodShadows.NEAR),
                base.withLodAnimations(false));
        assertEquals(new Settings(true, LodChoice.MEDIUM, Settings.DEFAULT_CUSTOM_LOD, 16, 4, DetailDistance.MEDIUM, true, true, ShaderPackLod.DEFAULT, true, LodShadows.FAR),
                base.withLodShadows(LodShadows.FAR));
    }
}
