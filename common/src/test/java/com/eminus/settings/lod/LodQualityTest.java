package com.eminus.settings.lod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import com.eminus.settings.Settings;

import org.junit.jupiter.api.Test;

class LodQualityTest {
    private static final LodQuality CUSTOM = new LodQuality(2, LeafMode.SEE_THROUGH, GrassAndFlowers.FULL, false, CornerOcclusion.EVERY_LEVEL,
            false);

    @Test
    void ultraDrawsSeeThroughLeaves() {
        assertTrue(preset(LodChoice.ULTRA).areLeavesSeeThrough());
    }

    @Test
    void everyOtherPresetDrawsLeavesOpaque() {
        for (LodChoice choice : presets()) {
            if (choice != LodChoice.ULTRA) {
                assertFalse(preset(choice).areLeavesSeeThrough(), choice.getKey());
            }
        }
    }

    @Test
    void eachLeafModeCutsOutOrNot() {
        assertTrue(LeafMode.SEE_THROUGH.isSeeThrough());
        assertFalse(LeafMode.OPAQUE.isSeeThrough());
        assertEquals(LeafMode.SEE_THROUGH, LeafMode.of(true));
        assertEquals(LeafMode.OPAQUE, LeafMode.of(false));
    }

    @Test
    void anOldStoredLevelMapsToItsPreset() {
        assertEquals(LodChoice.ULTRA, LodChoice.fromLowestStoredLevel(0));
        assertEquals(LodChoice.MEDIUM, LodChoice.fromLowestStoredLevel(1));
        assertEquals(LodChoice.LOW, LodChoice.fromLowestStoredLevel(2));
        assertEquals(LodChoice.LOW, LodChoice.fromLowestStoredLevel(3));
        assertEquals(LodChoice.LOW, LodChoice.fromLowestStoredLevel(4));
    }

    @Test
    void everyPresetStoresTheFinestLevel() {
        for (LodChoice choice : presets()) {
            assertEquals(LodQuality.MIN_STORED_LEVEL, preset(choice).storedLevel(), choice.getKey());
        }
    }

    @Test
    void ultraDrawsFullGrassAndFlowersHighAndMediumSimplifiedAndLowNone() {
        for (LodChoice choice : presets()) {
            GrassAndFlowers expected = switch (choice) {
                case ULTRA -> GrassAndFlowers.FULL;
                case LOW -> GrassAndFlowers.OFF;
                default -> GrassAndFlowers.SIMPLIFIED;
            };
            assertEquals(expected, preset(choice).grassAndFlowers(), choice.getKey());
        }
    }

    @Test
    void lowAloneFlattensBlockShapes() {
        for (LodChoice choice : presets()) {
            boolean expected = choice != LodChoice.LOW;
            assertEquals(expected, preset(choice).hasFullShapes(), choice.getKey());
        }
    }

    @Test
    void mediumAndLowAloneUploadTheAtlasFromTheFirstMip() {
        assertEquals(0, preset(LodChoice.ULTRA).atlasFirstMip());
        assertEquals(0, preset(LodChoice.HIGH).atlasFirstMip());
        assertEquals(1, preset(LodChoice.MEDIUM).atlasFirstMip());
        assertEquals(1, preset(LodChoice.LOW).atlasFirstMip());
    }

    @Test
    void aPresetIgnoresTheCustomSetAndCustomTakesIt() {
        assertEquals(preset(LodChoice.MEDIUM), LodChoice.MEDIUM.quality(CUSTOM));
        assertEquals(CUSTOM, LodChoice.CUSTOM.quality(CUSTOM));
        assertEquals(Optional.empty(), LodChoice.CUSTOM.presetQuality());
    }

    @Test
    void customStaysCustomWhenItsValuesEqualAPreset() {
        assertEquals(preset(LodChoice.HIGH), LodChoice.CUSTOM.quality(preset(LodChoice.HIGH)));
        assertEquals(LodChoice.CUSTOM, Settings.defaults().withLodChoice(LodChoice.CUSTOM)
                .withCustomLod(preset(LodChoice.HIGH)).lodChoice());
    }

    @Test
    void anEditUnderAPresetTakesCustomWithThePresetsValuesAndTheEdit() {
        Settings edited = Settings.defaults().withLodChoice(LodChoice.HIGH).withCustomLod(CUSTOM)
                .withEditedLod(lod -> lod.withFullTextures(false));

        assertEquals(LodChoice.CUSTOM, edited.lodChoice());
        assertEquals(preset(LodChoice.HIGH).withFullTextures(false), edited.customLod());
    }

    @Test
    void anEditUnderCustomKeepsCustomEvenWhenItMatchesAPreset() {
        Settings edited = Settings.defaults().withLodChoice(LodChoice.CUSTOM)
                .withCustomLod(preset(LodChoice.HIGH).withLeaves(LeafMode.SEE_THROUGH))
                .withEditedLod(lod -> lod.withLeaves(LeafMode.OPAQUE));

        assertEquals(LodChoice.CUSTOM, edited.lodChoice());
        assertEquals(preset(LodChoice.HIGH), edited.customLod());
    }

    @Test
    void aVoxelSizeEditUnderAnyPresetTakesCustom() {
        for (LodChoice choice : presets()) {
            Settings edited = Settings.defaults().withLodChoice(choice)
                    .withEditedLod(lod -> lod.withStoredLevel(LodQuality.MAX_STORED_LEVEL));

            assertEquals(LodChoice.CUSTOM, edited.lodChoice(), choice.getKey());
            assertEquals(preset(choice).withStoredLevel(LodQuality.MAX_STORED_LEVEL), edited.customLod(), choice.getKey());
        }
    }

    @Test
    void everyChoiceReadsBackFromItsKey() {
        for (LodChoice choice : LodChoice.values()) {
            assertEquals(Optional.of(choice), LodChoice.fromKey(choice.getKey()));
        }
    }

    @Test
    void lowAloneDarkensNoCorners() {
        for (LodChoice choice : presets()) {
            CornerOcclusion expected = choice == LodChoice.LOW ? CornerOcclusion.OFF : CornerOcclusion.FINEST_LEVEL;
            assertEquals(expected, preset(choice).cornerOcclusion(), choice.getKey());
        }
    }

    @Test
    void everyCornerOcclusionReadsBackFromItsKey() {
        for (CornerOcclusion occlusion : CornerOcclusion.values()) {
            assertEquals(Optional.of(occlusion), CornerOcclusion.fromKey(occlusion.getKey()));
        }
    }

    @Test
    void eachDetailActsOnItsOwn() {
        LodQuality seeThroughAlone = preset(LodChoice.HIGH).withLeaves(LeafMode.SEE_THROUGH);

        assertTrue(seeThroughAlone.areLeavesSeeThrough());
        assertEquals(GrassAndFlowers.SIMPLIFIED, seeThroughAlone.grassAndFlowers());
        assertEquals(0, seeThroughAlone.atlasFirstMip());
        assertEquals(1, preset(LodChoice.HIGH).withFullTextures(false).atlasFirstMip());
    }

    @Test
    void aStoredLevelOutsideTheSliderIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new LodQuality(LodQuality.MAX_STORED_LEVEL + 1, LeafMode.OPAQUE, GrassAndFlowers.OFF, true,
                        CornerOcclusion.EVERY_LEVEL, true));
        assertThrows(IllegalArgumentException.class,
                () -> new LodQuality(LodQuality.MIN_STORED_LEVEL - 1, LeafMode.OPAQUE, GrassAndFlowers.OFF, true,
                        CornerOcclusion.EVERY_LEVEL, true));
    }

    private static LodQuality preset(LodChoice choice) {
        return choice.presetQuality().orElseThrow();
    }

    private static LodChoice[] presets() {
        return new LodChoice[] {LodChoice.ULTRA, LodChoice.HIGH, LodChoice.MEDIUM, LodChoice.LOW};
    }
}
