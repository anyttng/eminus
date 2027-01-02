package com.eminus.render.far.shadow;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class WideShadowMaps {
    public static final int MAX_COUNT = 4;

    private static final float WIDTH_STEP = 4.0F;
    private static final float MAX_STRETCH = 1.25F;
    private static final int HALVES_PER_WIDTH = 2;
    private static final int FILTER_REACH_TEXELS = 8;
    private static final float DEPTH_MARGIN_BLOCKS = 8192.0F;
    private static final float PLANE_SLACK_BLOCKS = 16.0F;
    private static final float CLIP_FAR = 1.0F;

    private final float[] halfWidthsBlocks;
    private final int sideTexels;
    private final float depthBlocks;

    private WideShadowMaps(float[] halfWidthsBlocks, int sideTexels, float depthBlocks) {
        this.halfWidthsBlocks = halfWidthsBlocks;
        this.sideTexels = sideTexels;
        this.depthBlocks = depthBlocks;
    }

    public static WideShadowMaps of(float firstHalfWidthBlocks, int wideReachBlocks, int resolutionTexels,
            int maxTextureSideTexels) {
        int count = 0;
        float reachBlocks = firstHalfWidthBlocks;
        while (count < MAX_COUNT && reachBlocks * (count == 0 ? 1.0F : MAX_STRETCH) < wideReachBlocks) {
            reachBlocks *= WIDTH_STEP;
            count++;
        }

        double step = reachBlocks < wideReachBlocks
                ? Math.pow((double) wideReachBlocks / firstHalfWidthBlocks, 1.0 / count) : WIDTH_STEP;
        float[] halfWidths = new float[count];
        for (int map = 0; map < count; map++) {
            halfWidths[map] = map == count - 1 ? wideReachBlocks
                    : (float) (firstHalfWidthBlocks * Math.pow(step, map + 1));
        }
        return new WideShadowMaps(halfWidths, Math.min(resolutionTexels, maxTextureSideTexels / Math.max(count, 1)),
                wideReachBlocks + DEPTH_MARGIN_BLOCKS);
    }

    public static boolean isReachingInDepth(Matrix4fc view, Matrix4fc projection, boolean isDepthZeroToOne,
            int wideReachBlocks) {
        float reachBlocks = wideReachBlocks - PLANE_SLACK_BLOCKS;
        float clipNear = isDepthZeroToOne ? 0.0F : -CLIP_FAR;
        float towards = clipDepth(view, projection, reachBlocks);
        float away = clipDepth(view, projection, -reachBlocks);
        return Math.min(towards, away) >= clipNear && Math.max(towards, away) <= CLIP_FAR;
    }

    private static float clipDepth(Matrix4fc view, Matrix4fc projection, float lightBlocks) {
        return projection.m22() * (lightBlocks + view.m32()) + projection.m32();
    }

    public int getCount() {
        return halfWidthsBlocks.length;
    }

    public float getHalfWidthBlocks(int map) {
        return halfWidthsBlocks[map];
    }

    public int getSideTexels() {
        return sideTexels;
    }

    public float getTexelBlocks(int map) {
        return HALVES_PER_WIDTH * halfWidthsBlocks[map] / sideTexels;
    }

    public float getFilterReachBlocks(int map) {
        return FILTER_REACH_TEXELS * getTexelBlocks(map);
    }

    public Matrix4f projection(int map, boolean isDepthZeroToOne, Matrix4f target) {
        float widthBlocks = HALVES_PER_WIDTH * halfWidthsBlocks[map];
        return target.setOrthoSymmetric(widthBlocks, widthBlocks, -depthBlocks, depthBlocks, isDepthZeroToOne);
    }

    public Matrix4f place(int map, Matrix4fc projection, Matrix4f target) {
        float share = 1.0F / getCount();
        return target.translation((HALVES_PER_WIDTH * map + 1) * share - 1.0F, 0.0F, 0.0F).scale(share, 1.0F, 1.0F)
                .mul(projection);
    }
}
