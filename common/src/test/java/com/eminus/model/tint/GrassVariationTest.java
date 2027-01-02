package com.eminus.model.tint;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier;

import org.junit.jupiter.api.Test;

class GrassVariationTest {
    @Test
    void onlyTheSwampVariesItsGrassByPosition() {
        assertTrue(GrassVariation.isPositional(GrassColorModifier.SWAMP));
        assertFalse(GrassVariation.isPositional(GrassColorModifier.DARK_FOREST));
        assertFalse(GrassVariation.isPositional(GrassColorModifier.NONE));
    }
}
