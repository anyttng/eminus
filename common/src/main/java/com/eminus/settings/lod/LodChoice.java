package com.eminus.settings.lod;

import java.util.Optional;

public enum LodChoice {
    ULTRA("ultra", true, LeafMode.SEE_THROUGH, GrassAndFlowers.FULL, true, CornerOcclusion.FINEST_LEVEL, true),
    HIGH("high", true, LeafMode.OPAQUE, GrassAndFlowers.SIMPLIFIED, true, CornerOcclusion.FINEST_LEVEL, true),
    MEDIUM("medium", true, LeafMode.OPAQUE, GrassAndFlowers.SIMPLIFIED, false, CornerOcclusion.FINEST_LEVEL, true),
    LOW("low", true, LeafMode.OPAQUE, GrassAndFlowers.OFF, false, CornerOcclusion.OFF, false),
    CUSTOM("custom", false, LeafMode.OPAQUE, GrassAndFlowers.OFF, false, CornerOcclusion.OFF, false);

    private static final int PRESET_STORED_LEVEL = LodQuality.MIN_STORED_LEVEL;
    private static final int FORMER_ULTRA_LEVEL = 0;
    private static final int FORMER_MEDIUM_LEVEL = 1;

    private final String key;
    private final boolean isPreset;
    private final LeafMode leaves;
    private final GrassAndFlowers grassAndFlowers;
    private final boolean hasFullTextures;
    private final CornerOcclusion cornerOcclusion;
    private final boolean hasFullShapes;

    LodChoice(String key, boolean isPreset, LeafMode leaves, GrassAndFlowers grassAndFlowers, boolean hasFullTextures,
            CornerOcclusion cornerOcclusion, boolean hasFullShapes) {
        this.key = key;
        this.isPreset = isPreset;
        this.leaves = leaves;
        this.grassAndFlowers = grassAndFlowers;
        this.hasFullTextures = hasFullTextures;
        this.cornerOcclusion = cornerOcclusion;
        this.hasFullShapes = hasFullShapes;
    }

    public String getKey() {
        return key;
    }

    public Optional<LodQuality> presetQuality() {
        return isPreset
                ? Optional.of(new LodQuality(PRESET_STORED_LEVEL, leaves, grassAndFlowers, hasFullTextures,
                        cornerOcclusion, hasFullShapes))
                : Optional.empty();
    }

    public LodQuality quality(LodQuality custom) {
        return presetQuality().orElse(custom);
    }

    public static Optional<LodChoice> fromKey(String key) {
        for (LodChoice choice : values()) {
            if (choice.key.equals(key)) {
                return Optional.of(choice);
            }
        }

        return Optional.empty();
    }

    public static LodChoice fromLowestStoredLevel(int level) {
        return switch (level) {
            case FORMER_ULTRA_LEVEL -> ULTRA;
            case FORMER_MEDIUM_LEVEL -> MEDIUM;
            default -> LOW;
        };
    }
}
