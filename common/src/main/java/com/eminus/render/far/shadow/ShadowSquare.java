package com.eminus.render.far.shadow;

import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public record ShadowSquare(Matrix4fc view, Matrix4fc projection, Matrix4fc placedProjection, float sampleReachBlocks,
        @Nullable Inner inner) {
    public static final float SAMPLE_REACH_BLOCKS = 4.0F;

    public record Inner(Matrix4fc view, float halfWidthBlocks) {
    }

    public static ShadowSquare whole(Matrix4fc view, Matrix4fc projection) {
        return new ShadowSquare(view, projection, projection, SAMPLE_REACH_BLOCKS, null);
    }
}
