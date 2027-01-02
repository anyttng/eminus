package com.eminus.render.far.client.pass;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class FarProjection {
    public static final float FAR_BLOCKS = 48_000.0F;

    private static final double HALF = 0.5;
    private static final double WIDEST_HALF_ANGLE = Math.toRadians(85.0);
    private static final double UNIT_DEPTH = 1.0;
    private static final double MAX_SINE = 1.0;

    public Matrix4f viewProjection(float nearBlocks, float fovDegrees, Matrix4fc fold, Matrix4fc rotation, float widthPixels,
            float heightPixels, Matrix4f target) {
        return projection(nearBlocks, fovDegrees, fold, widthPixels, heightPixels, target).mul(rotation);
    }

    public Matrix4f projection(float nearBlocks, float fovDegrees, Matrix4fc fold, float widthPixels, float heightPixels, Matrix4f target) {
        return target.setPerspective((float) Math.toRadians(fovDegrees), widthPixels / heightPixels, nearBlocks, FAR_BLOCKS).mul(fold);
    }

    public Matrix4f walkViewProjection(float nearBlocks, float fovDegrees, float turnMarginRadians, Matrix4fc fold, Matrix4fc rotation,
            float widthPixels, float heightPixels, Matrix4f target) {
        float aspect = widthPixels / heightPixels;
        return target.setPerspective((float) Math.toRadians(widenedFov(fovDegrees, aspect, turnMarginRadians)),
                widenedAspect(fovDegrees, aspect, turnMarginRadians), nearBlocks, FAR_BLOCKS).mul(fold).mul(rotation);
    }

    static float widenedFov(float fovDegrees, float aspect, float turnMarginRadians) {
        double halfVertical = halfVertical(fovDegrees);
        double corner = cornerLength(halfVertical, aspect);
        return (float) Math.toDegrees(widened(halfVertical, corner, turnMarginRadians) / HALF);
    }

    static float widenedAspect(float fovDegrees, float aspect, float turnMarginRadians) {
        double halfVertical = halfVertical(fovDegrees);
        double halfHorizontal = Math.atan(Math.tan(halfVertical) * aspect);
        double corner = cornerLength(halfVertical, aspect);
        return (float) (Math.tan(widened(halfHorizontal, corner, turnMarginRadians))
                / Math.tan(widened(halfVertical, corner, turnMarginRadians)));
    }

    private static double halfVertical(float fovDegrees) {
        return Math.toRadians(fovDegrees) * HALF;
    }

    private static double cornerLength(double halfVertical, float aspect) {
        double tanVertical = Math.tan(halfVertical);
        double tanHorizontal = tanVertical * aspect;
        return Math.sqrt(UNIT_DEPTH + tanVertical * tanVertical + tanHorizontal * tanHorizontal);
    }

    private static double widened(double halfAngle, double cornerLength, float turnMarginRadians) {
        double outward = Math.asin(Math.min(MAX_SINE, cornerLength * Math.sin(turnMarginRadians) * Math.cos(halfAngle)));
        return Math.min(halfAngle + outward, Math.max(halfAngle, WIDEST_HALF_ANGLE));
    }

    public static Matrix4f gameViewProjection(Matrix4fc levelProjection, Matrix4fc rotation, Matrix4f target) {
        return target.set(levelProjection).mul(rotation);
    }

    public static Matrix4f reproject(Matrix4fc gameViewProjection, Matrix4fc farViewProjection, Matrix4f farInverse,
            Matrix4f target) {
        farViewProjection.invert(farInverse);
        return gameViewProjection.mul(farInverse, target);
    }

    public static Matrix4f gameToFar(Matrix4fc farViewProjection, Matrix4fc gameViewProjection, Matrix4f gameInverse,
            Matrix4f target) {
        gameViewProjection.invert(gameInverse);
        return farViewProjection.mul(gameInverse, target);
    }

    public static float focalPixels(float fovDegrees, float heightPixels) {
        return (float) (heightPixels * HALF / Math.tan(Math.toRadians(fovDegrees) * HALF));
    }
}
