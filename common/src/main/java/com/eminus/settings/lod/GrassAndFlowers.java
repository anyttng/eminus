package com.eminus.settings.lod;

import java.util.Optional;

public enum GrassAndFlowers {
    FULL("full"),
    SIMPLIFIED("simplified"),
    OFF("off");

    private final String key;

    GrassAndFlowers(String key) {
        this.key = key;
    }

    public String getKey() {
        return key;
    }

    public boolean isDrawn() {
        return this != OFF;
    }

    public boolean isSplittingGroundCover() {
        return this == FULL;
    }

    public static GrassAndFlowers of(boolean isDrawn) {
        return isDrawn ? FULL : OFF;
    }

    public static Optional<GrassAndFlowers> fromKey(String key) {
        for (GrassAndFlowers value : values()) {
            if (value.key.equals(key)) {
                return Optional.of(value);
            }
        }

        return Optional.empty();
    }
}
