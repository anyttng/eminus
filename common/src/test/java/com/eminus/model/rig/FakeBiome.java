package com.eminus.model.rig;

import com.eminus.model.port.TintBiome;

public record FakeBiome(int index, boolean isPositional) implements TintBiome {
    private static final String PREFIX = "test:biome_";

    public FakeBiome(int index) {
        this(index, false);
    }

    public static String name(int index) {
        return PREFIX + index;
    }

    @Override
    public String name() {
        return name(index);
    }
}
