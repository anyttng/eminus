package com.eminus.compat.iris;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class IrisFarState {
    static final int NO_TEXTURE = 0;

    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f PROJECTION_INVERSE = new Matrix4f();
    private static final Matrix4f PREVIOUS_PROJECTION = new Matrix4f();
    private static final Matrix4f MERGED_PROJECTION = new Matrix4f();
    private static final Matrix4f MERGED_PROJECTION_INVERSE = new Matrix4f();
    private static final Matrix4f MERGED_PREVIOUS_PROJECTION = new Matrix4f();
    private static final Matrix4f LOD_SHADOW_MODEL_VIEW = new Matrix4f();
    private static final Matrix4f LOD_SHADOW_PROJECTION = new Matrix4f();
    private static final int NO_LOD_SHADOW = 0;

    private static int depthTextureId = NO_TEXTURE;
    private static int opaqueDepthTextureId = NO_TEXTURE;
    private static int mergedDepthTextureId = NO_TEXTURE;
    private static int mergedOpaqueDepthTextureId = NO_TEXTURE;
    private static int lodShadowTextureId = NO_TEXTURE;
    private static int lodShadowDistanceBlocks = NO_LOD_SHADOW;
    private static int renderDistanceBlocks;
    private static float nearPlaneBlocks;
    private static float farPlaneBlocks;
    private static boolean isDistantHorizons;

    private IrisFarState() {
    }

    static void write(int depthTexture, int opaqueDepthTexture, Matrix4fc projection, Matrix4fc previousProjection,
            int renderDistanceBlocks, boolean isDistantHorizonsPath) {
        depthTextureId = depthTexture;
        opaqueDepthTextureId = opaqueDepthTexture;
        PROJECTION.set(projection);
        projection.invert(PROJECTION_INVERSE);
        PREVIOUS_PROJECTION.set(previousProjection);
        IrisFarState.renderDistanceBlocks = renderDistanceBlocks;
        nearPlaneBlocks = projection.perspectiveNear();
        farPlaneBlocks = projection.perspectiveFar();
        isDistantHorizons = isDistantHorizonsPath;
    }

    static void writeMerged(int mergedDepthTexture, int mergedOpaqueDepthTexture, Matrix4fc mergedProjection) {
        mergedDepthTextureId = mergedDepthTexture;
        mergedOpaqueDepthTextureId = mergedOpaqueDepthTexture;
        MERGED_PREVIOUS_PROJECTION.set(MERGED_PROJECTION);
        MERGED_PROJECTION.set(mergedProjection);
        mergedProjection.invert(MERGED_PROJECTION_INVERSE);
    }

    static void writeLodShadow(int textureId, Matrix4fc modelView, Matrix4fc packProjection, int distanceBlocks) {
        lodShadowTextureId = textureId;
        LOD_SHADOW_MODEL_VIEW.set(modelView);
        LOD_SHADOW_PROJECTION.set(packProjection);
        lodShadowDistanceBlocks = distanceBlocks;
    }

    public static void forgetLodShadow() {
        lodShadowTextureId = NO_TEXTURE;
        lodShadowDistanceBlocks = NO_LOD_SHADOW;
    }

    static void clear() {
        depthTextureId = NO_TEXTURE;
        opaqueDepthTextureId = NO_TEXTURE;
        mergedDepthTextureId = NO_TEXTURE;
        mergedOpaqueDepthTextureId = NO_TEXTURE;
        renderDistanceBlocks = 0;
        isDistantHorizons = false;
        forgetLodShadow();
    }

    public static int getDepthTextureId() {
        return depthTextureId;
    }

    public static int getOpaqueDepthTextureId() {
        return opaqueDepthTextureId;
    }

    public static int getMergedDepthTextureId() {
        return mergedDepthTextureId;
    }

    public static int getMergedOpaqueDepthTextureId() {
        return mergedOpaqueDepthTextureId;
    }

    public static Matrix4fc getMergedProjection() {
        return MERGED_PROJECTION;
    }

    public static Matrix4fc getMergedProjectionInverse() {
        return MERGED_PROJECTION_INVERSE;
    }

    public static Matrix4fc getMergedPreviousProjection() {
        return MERGED_PREVIOUS_PROJECTION;
    }

    public static int getLodShadowTextureId() {
        return lodShadowTextureId;
    }

    public static Matrix4fc getLodShadowModelView() {
        return LOD_SHADOW_MODEL_VIEW;
    }

    public static Matrix4fc getLodShadowProjection() {
        return LOD_SHADOW_PROJECTION;
    }

    public static int getLodShadowDistanceBlocks() {
        return lodShadowDistanceBlocks;
    }

    public static int getRenderDistanceBlocks() {
        return renderDistanceBlocks;
    }

    public static Matrix4fc getProjection() {
        return PROJECTION;
    }

    public static Matrix4fc getProjectionInverse() {
        return PROJECTION_INVERSE;
    }

    public static Matrix4fc getPreviousProjection() {
        return PREVIOUS_PROJECTION;
    }

    public static float getNearPlaneBlocks() {
        return nearPlaneBlocks;
    }

    public static float getFarPlaneBlocks() {
        return farPlaneBlocks;
    }

    public static boolean isDistantHorizons() {
        return isDistantHorizons;
    }
}
