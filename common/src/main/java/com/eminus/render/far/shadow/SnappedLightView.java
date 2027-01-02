package com.eminus.render.far.shadow;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class SnappedLightView {
    private static final float ORTHOGRAPHIC_W = 1.0F;
    private static final float ORTHOGRAPHIC_PERSPECTIVE_TERM = 0.0F;
    private static final float CAMERA_DEPTH = 0.0F;
    private static final double HALF_TEXEL = 0.5;
    private static final int HALVES_PER_WIDTH = 2;

    private final Matrix3f rotation = new Matrix3f();
    private final Matrix4f view = new Matrix4f();
    private float texelBlocks;

    public boolean trySnap(Matrix4fc packView, Matrix4fc packProjection, int resolutionTexels, double cameraX,
            double cameraY, double cameraZ) {
        if (!isOrthographic(packProjection)) {
            return false;
        }

        snap(packView, HALVES_PER_WIDTH / (packProjection.m00() * resolutionTexels), cameraX, cameraY, cameraZ);
        view.m32(packView.m32());
        return true;
    }

    public void snapWide(Matrix4fc packView, float texelBlocks, double cameraX, double cameraY, double cameraZ) {
        snap(packView, texelBlocks, cameraX, cameraY, cameraZ);
        view.m32(CAMERA_DEPTH);
    }

    private void snap(Matrix4fc packView, float texelBlocks, double cameraX, double cameraY, double cameraZ) {
        this.texelBlocks = texelBlocks;
        view.set3x3(packView.get3x3(rotation));
        view.m30(texelFraction(packView.m00() * cameraX + packView.m10() * cameraY + packView.m20() * cameraZ));
        view.m31(texelFraction(packView.m01() * cameraX + packView.m11() * cameraY + packView.m21() * cameraZ));
    }

    public Matrix4fc getView() {
        return view;
    }

    public float getTexelBlocks() {
        return texelBlocks;
    }

    private float texelFraction(double lightBlocks) {
        return (float) (lightBlocks - Math.floor(lightBlocks / texelBlocks + HALF_TEXEL) * texelBlocks);
    }

    private static boolean isOrthographic(Matrix4fc projection) {
        return projection.m23() == ORTHOGRAPHIC_PERSPECTIVE_TERM && projection.m33() == ORTHOGRAPHIC_W;
    }
}
