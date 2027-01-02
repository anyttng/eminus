package com.eminus.settings.lod;

public record LodQuality(int storedLevel, LeafMode leaves, GrassAndFlowers grassAndFlowers, boolean hasFullTextures,
        CornerOcclusion cornerOcclusion, boolean hasFullShapes) {
    public static final int MIN_STORED_LEVEL = 0;
    public static final int MAX_STORED_LEVEL = 3;

    private static final int FULL_ATLAS_MIP = 0;
    private static final int ECONOMY_ATLAS_MIP = 1;

    public LodQuality {
        if (storedLevel < MIN_STORED_LEVEL || storedLevel > MAX_STORED_LEVEL) {
            throw new IllegalArgumentException("Stored level " + storedLevel + " is outside "
                    + MIN_STORED_LEVEL + ".." + MAX_STORED_LEVEL);
        }
    }

    public boolean areLeavesSeeThrough() {
        return leaves.isSeeThrough();
    }

    public int atlasFirstMip() {
        return hasFullTextures ? FULL_ATLAS_MIP : ECONOMY_ATLAS_MIP;
    }

    public LodQuality withStoredLevel(int value) {
        return new LodQuality(value, leaves, grassAndFlowers, hasFullTextures, cornerOcclusion, hasFullShapes);
    }

    public LodQuality withLeaves(LeafMode value) {
        return new LodQuality(storedLevel, value, grassAndFlowers, hasFullTextures, cornerOcclusion, hasFullShapes);
    }

    public LodQuality withGrassAndFlowers(GrassAndFlowers value) {
        return new LodQuality(storedLevel, leaves, value, hasFullTextures, cornerOcclusion, hasFullShapes);
    }

    public LodQuality withFullTextures(boolean hasFullTextures) {
        return new LodQuality(storedLevel, leaves, grassAndFlowers, hasFullTextures, cornerOcclusion, hasFullShapes);
    }

    public LodQuality withCornerOcclusion(CornerOcclusion value) {
        return new LodQuality(storedLevel, leaves, grassAndFlowers, hasFullTextures, value, hasFullShapes);
    }

    public LodQuality withFullShapes(boolean hasFullShapes) {
        return new LodQuality(storedLevel, leaves, grassAndFlowers, hasFullTextures, cornerOcclusion, hasFullShapes);
    }

    public static int voxelBlocks(int storedLevel) {
        return 1 << storedLevel;
    }
}
