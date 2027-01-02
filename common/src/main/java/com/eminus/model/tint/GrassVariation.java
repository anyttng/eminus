package com.eminus.model.tint;

import net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier;

public final class GrassVariation {
    private GrassVariation() {
    }

    public static boolean isPositional(GrassColorModifier modifier) {
        return modifier != GrassColorModifier.NONE && modifier != GrassColorModifier.DARK_FOREST;
    }
}
