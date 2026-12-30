package com.eminus.settings;

import java.util.Optional;

public enum LodShadows {
    NEAR("near"),
    FAR("far");

    private final String key;

    LodShadows(String key) {
        this.key = key;
    }

    public String getKey() {
        return key;
    }

    public static Optional<LodShadows> fromKey(String key) {
        for (LodShadows shadows : values()) {
            if (shadows.key.equals(key)) {
                return Optional.of(shadows);
            }
        }

        return Optional.empty();
    }
}
