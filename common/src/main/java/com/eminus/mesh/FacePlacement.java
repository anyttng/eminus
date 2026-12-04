package com.eminus.mesh;

import net.minecraft.core.Direction;

public final class FacePlacement {
    public static final float FLOOR = 0.0F;
    public static final float CEILING = 1.0F;

    public static float low(float model, int lowGapBlocks, int blocks) {
        return (lowGapBlocks + model) / blocks;
    }

    public static float high(float model, int highGapBlocks, int blocks) {
        return (blocks - 1 - highGapBlocks + model) / blocks;
    }

    public static float depthVoxels(Direction face, float insetVoxels, int lowGapBlocks, int highGapBlocks, int blocks, boolean isInward) {
        if (face == Direction.DOWN) {
            return low(insetVoxels, lowGapBlocks, blocks);
        }

        if (face == Direction.UP) {
            return high(CEILING - insetVoxels, highGapBlocks, blocks);
        }

        float sideDepthVoxels = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? CEILING - insetVoxels : insetVoxels;
        return isInward ? CEILING - sideDepthVoxels : sideDepthVoxels;
    }

    private FacePlacement() {
    }
}
