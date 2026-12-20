package com.eminus.compat.sodium;

import java.lang.reflect.Field;

import org.jspecify.annotations.Nullable;

import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;

final class SodiumSphericalFog {
    private static final String FIELD_NAME = "useSphericalRenderFog";
    private static final @Nullable Field FIELD = find();

    static boolean isOn() {
        Field field = FIELD;
        if (field == null) {
            return false;
        }

        try {
            return field.getBoolean(SodiumClientMod.options().performance);
        } catch (IllegalAccessException refused) {
            return false;
        }
    }

    private static @Nullable Field find() {
        try {
            return SodiumOptions.PerformanceSettings.class.getField(FIELD_NAME);
        } catch (NoSuchFieldException absent) {
            return null;
        }
    }

    private SodiumSphericalFog() {
    }
}
