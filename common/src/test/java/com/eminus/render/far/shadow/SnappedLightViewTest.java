package com.eminus.render.far.shadow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class SnappedLightViewTest {
    private static final float HALF_WIDTH_BLOCKS = 256.0F;
    private static final int RESOLUTION_TEXELS = 2048;
    private static final float TEXEL_BLOCKS = 2.0F * HALF_WIDTH_BLOCKS / RESOLUTION_TEXELS;
    private static final float NEAR_PLANE = -100.05F;
    private static final float FAR_PLANE = 156.0F;
    private static final float INTERVAL_BLOCKS = 2.0F;
    private static final float SKY_ANGLE = 0.17F;
    private static final float SUN_PATH_DEGREES = 25.0F;
    private static final double BEFORE_STEP_X = -1990.02;
    private static final double AFTER_STEP_X = -1989.98;
    private static final double CAMERA_Y = 243.84;
    private static final double CAMERA_Z = 551.07;
    private static final double RECEIVER_X = -2150.0;
    private static final double RECEIVER_Y = 70.0;
    private static final double RECEIVER_Z = 610.0;
    private static final float WHOLE_TEXEL_TOLERANCE = 0.002F;
    private static final float FRACTION_FLOOR = 0.02F;
    private static final float MATRIX_TOLERANCE = 1.0E-6F;

    private final Matrix4f projection = new Matrix4f().setOrthoSymmetric(2.0F * HALF_WIDTH_BLOCKS,
            2.0F * HALF_WIDTH_BLOCKS, NEAR_PLANE, FAR_PLANE, true);

    @Test
    void aStepAcrossTheIntervalMovesTheSnappedViewByWholeTexels() {
        Vector2f texels = texelsBetween(snapped(BEFORE_STEP_X), BEFORE_STEP_X, snapped(AFTER_STEP_X), AFTER_STEP_X);

        assertEquals(0.0F, offWhole(texels.x), WHOLE_TEXEL_TOLERANCE);
        assertEquals(0.0F, offWhole(texels.y), WHOLE_TEXEL_TOLERANCE);
    }

    @Test
    void thePackViewMovesByAFractionOfATexelAcrossTheSameStep() {
        Vector2f texels = texelsBetween(packView(BEFORE_STEP_X), BEFORE_STEP_X, packView(AFTER_STEP_X), AFTER_STEP_X);

        assertTrue(Math.max(offWhole(texels.x), offWhole(texels.y)) > FRACTION_FLOOR);
    }

    @Test
    void theSnappedViewKeepsThePackRotationAndDepth() {
        Matrix4fc pack = packView(BEFORE_STEP_X);
        Matrix4fc snapped = snapped(BEFORE_STEP_X);

        assertEquals(pack.m00(), snapped.m00(), MATRIX_TOLERANCE);
        assertEquals(pack.m12(), snapped.m12(), MATRIX_TOLERANCE);
        assertEquals(pack.m21(), snapped.m21(), MATRIX_TOLERANCE);
        assertEquals(pack.m32(), snapped.m32(), MATRIX_TOLERANCE);
    }

    @Test
    void theTexelIsTheWidthOverTheResolution() {
        SnappedLightView view = new SnappedLightView();

        assertTrue(view.trySnap(packView(BEFORE_STEP_X), projection, RESOLUTION_TEXELS, BEFORE_STEP_X, CAMERA_Y,
                CAMERA_Z));
        assertEquals(TEXEL_BLOCKS, view.getTexelBlocks(), MATRIX_TOLERANCE);
    }

    @Test
    void aPerspectiveProjectionIsRefused() {
        Matrix4f perspective = new Matrix4f().perspective((float) Math.toRadians(90.0), 1.0F, 0.05F, 256.0F);

        assertFalse(new SnappedLightView().trySnap(packView(BEFORE_STEP_X), perspective, RESOLUTION_TEXELS,
                BEFORE_STEP_X, CAMERA_Y, CAMERA_Z));
    }

    private Matrix4fc snapped(double cameraX) {
        SnappedLightView view = new SnappedLightView();
        assertTrue(view.trySnap(packView(cameraX), projection, RESOLUTION_TEXELS, cameraX, CAMERA_Y, CAMERA_Z));
        return new Matrix4f(view.getView());
    }

    private static Matrix4f packView(double cameraX) {
        return new Matrix4f()
                .rotateX((float) Math.toRadians(90.0))
                .rotateZ((float) Math.toRadians(SKY_ANGLE * -360.0F))
                .rotateX((float) Math.toRadians(SUN_PATH_DEGREES))
                .translate(irisOffset(cameraX), irisOffset(CAMERA_Y), irisOffset(CAMERA_Z));
    }

    private static float irisOffset(double camera) {
        return (float) camera % INTERVAL_BLOCKS - INTERVAL_BLOCKS / 2.0F;
    }

    private static Vector2f texelsBetween(Matrix4fc before, double beforeX, Matrix4fc after, double afterX) {
        Vector3f first = lightPoint(before, beforeX);
        Vector3f second = lightPoint(after, afterX);
        return new Vector2f((second.x - first.x) / TEXEL_BLOCKS, (second.y - first.y) / TEXEL_BLOCKS);
    }

    private static Vector3f lightPoint(Matrix4fc view, double cameraX) {
        return view.transformPosition((float) (RECEIVER_X - cameraX), (float) (RECEIVER_Y - CAMERA_Y),
                (float) (RECEIVER_Z - CAMERA_Z), new Vector3f());
    }

    private static float offWhole(float texels) {
        return Math.abs(texels - Math.round(texels));
    }
}
