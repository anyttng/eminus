package com.eminus.compat.sodium;

import com.eminus.client.frame.TerrainFilter;

public final class SodiumTerrainFilter {
    public static TerrainFilter read() {
        return SodiumMixinPlugin.isSodiumPresent() ? SodiumPixelFilter.read() : TerrainFilter.LINEAR;
    }

    private SodiumTerrainFilter() {
    }
}
