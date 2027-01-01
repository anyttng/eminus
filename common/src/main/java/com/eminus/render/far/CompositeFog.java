package com.eminus.render.far;

import com.eminus.settings.FarDistance;

public record CompositeFog(float gameFogStartBlocks, float gameFogEndBlocks, float reachBlocks, float fogStartBlocks, float fogEndBlocks,
        float fadeStartBlocks, float fadeEndBlocks, boolean shouldSkip) {
    public static final float NONE = Float.MAX_VALUE;
    public static final float FADE_BAND_BLOCKS = FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;
    public static final float ADAPTED_FOG_AT_CAMERA = 0.2F;
    public static final float ADAPT_BAND_BLOCKS = 64.0F;

    public static CompositeFog of(boolean hasFog, boolean hasFade, float environmentalStart, float environmentalEnd,
            float nearBlocks, float reachBlocks, float horizontalReachBlocks, int farCells) {
        float farBlocks = farBlocks(farCells);

        return new CompositeFog(
                hasFog ? environmentalStart : NONE,
                hasFog ? environmentalEnd : NONE,
                hasFog ? reachBlocks : NONE,
                hasFog ? stretchedStart(environmentalStart, environmentalEnd, reachBlocks, farBlocks) : NONE,
                hasFog ? stretchedEnd(environmentalEnd, reachBlocks, farBlocks) : NONE,
                hasFade ? bandStart(horizontalReachBlocks, farBlocks) : NONE,
                hasFade ? farBlocks : NONE,
                isSkipped(environmentalEnd, nearBlocks));
    }

    private static float bandStart(float horizontalReachBlocks, float farBlocks) {
        return Math.min(Math.max(farBlocks - FADE_BAND_BLOCKS, horizontalReachBlocks), farBlocks);
    }

    public static boolean isSkipped(float environmentalEnd, float nearBlocks) {
        return environmentalEnd <= nearBlocks;
    }

    public static float farBlocks(int farCells) {
        return (float) farCells * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;
    }

    public static float adaptWeight(float environmentalEnd, float reachBlocks, int farCells) {
        if (environmentalEnd >= farBlocks(farCells)) {
            return 0.0F;
        }

        return Math.clamp((reachBlocks + ADAPT_BAND_BLOCKS - environmentalEnd) / ADAPT_BAND_BLOCKS, 0.0F, 1.0F);
    }

    public static float adaptedStart(float environmentalStart, float weight, int farCells) {
        return environmentalStart + (fullyAdaptedStart(farCells) - environmentalStart) * weight;
    }

    public static float adaptedStart(float environmentalStart, float gameStart, float weight, int farCells) {
        return environmentalStart <= gameStart ? adaptedStart(environmentalStart, weight, farCells)
                : environmentalStart;
    }

    public static float adaptedEnd(float environmentalEnd, float weight, int farCells) {
        return environmentalEnd + (farBlocks(farCells) - environmentalEnd) * weight;
    }

    private static float fullyAdaptedStart(int farCells) {
        return -farBlocks(farCells) * ADAPTED_FOG_AT_CAMERA / (1.0F - ADAPTED_FOG_AT_CAMERA);
    }

    // Mirrors far_composite.fsh.
    public float valueAt(float distanceBlocks) {
        return distanceBlocks <= reachBlocks
                ? linear(distanceBlocks, gameFogStartBlocks, gameFogEndBlocks)
                : linear(distanceBlocks, fogStartBlocks, fogEndBlocks);
    }

    private static float linear(float distanceBlocks, float start, float end) {
        if (distanceBlocks <= start) {
            return 0.0F;
        }
        if (distanceBlocks >= end) {
            return 1.0F;
        }

        return (distanceBlocks - start) / (end - start);
    }

    // The line through the game's fog value at the reach and full fog at the far render distance.
    private static float stretchedStart(float gameStart, float gameEnd, float reachBlocks, float farBlocks) {
        if (farBlocks <= reachBlocks || gameEnd <= reachBlocks || gameStart >= reachBlocks) {
            return gameStart;
        }

        float atReach = Math.clamp((reachBlocks - gameStart) / (gameEnd - gameStart), 0.0F, 1.0F);
        return reachBlocks - atReach * (farBlocks - reachBlocks) / (1.0F - atReach);
    }

    private static float stretchedEnd(float gameEnd, float reachBlocks, float farBlocks) {
        return farBlocks <= reachBlocks || gameEnd <= reachBlocks ? gameEnd : farBlocks;
    }
}
