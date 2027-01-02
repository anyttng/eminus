package com.eminus.render.far.shadow;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ShadowCasterVolumeTest {
    private static final float RIGHT_ANGLE = (float) Math.toRadians(90.0);
    private static final float NEAR = 0.05F;
    private static final float FAR = 48_000.0F;
    private static final float HALF = 0.5F;
    private static final Vector3f DOWN = new Vector3f(0.0F, -1.0F, 0.0F);
    private static final Vector3f TOWARDS_THE_CAMERA = new Vector3f(0.0F, 0.0F, 1.0F);

    private final Matrix4f camera = new Matrix4f().perspective(RIGHT_ANGLE, 1.0F, NEAR, FAR);

    @Test
    void aBoxAboveThePointsInViewCastsDownIntoView() {
        assertTrue(canCast(DOWN, 0.0F, 100.0F, -50.0F));
    }

    @Test
    void aBoxInsideTheViewCasts() {
        assertTrue(canCast(DOWN, 0.0F, 0.0F, -50.0F));
    }

    @Test
    void aBoxBehindTheCameraCastsNothingIntoViewUnderALightFromAbove() {
        assertFalse(canCast(DOWN, 0.0F, 100.0F, 50.0F));
    }

    @Test
    void aBoxBesideTheViewCastsNothingIntoViewUnderALightFromAbove() {
        assertFalse(canCast(DOWN, 200.0F, 100.0F, -50.0F));
    }

    @Test
    void aBoxTwoBlocksBesideTheViewStillCastsForALookupThatReachesPastItsReceiver() {
        assertTrue(canCast(DOWN, 52.0F, 100.0F, -50.0F));
    }

    @Test
    void aBoxBelowTheViewCastsOnlyFurtherDown() {
        assertFalse(canCast(DOWN, 0.0F, -200.0F, -50.0F));
    }

    @Test
    void aBoxBehindTheCameraCastsNothingWhenTheLightTravelsTowardsTheCamera() {
        assertFalse(canCast(TOWARDS_THE_CAMERA, 0.0F, 0.0F, 50.0F));
    }

    @Test
    void aBoxAheadOfTheCameraCastsWhenTheLightTravelsTowardsTheCamera() {
        assertTrue(canCast(TOWARDS_THE_CAMERA, 0.0F, 0.0F, -100.0F));
    }

    @Test
    void aBoxWhollyInsideTheInnerSquareIsLeftOut() {
        assertFalse(canCastPast(20.0F, 19.0F));
    }

    @Test
    void aBoxAcrossTheEdgeOfTheInnerSquareCasts() {
        assertTrue(canCastPast(20.0F, 20.0F));
    }

    private boolean canCastPast(float innerHalfWidthBlocks, float x) {
        Matrix4f fromAbove = new Matrix4f().rotateX(RIGHT_ANGLE);
        ShadowSquare square = new ShadowSquare(fromAbove, fromAbove, fromAbove, ShadowSquare.SAMPLE_REACH_BLOCKS,
                new ShadowSquare.Inner(fromAbove, innerHalfWidthBlocks));
        return new ShadowCasterVolume().set(new Matrix4f().perspective(RIGHT_ANGLE, 1.0F, NEAR, FAR)
                        .rotateX(RIGHT_ANGLE), DOWN, square)
                .canCast(x - HALF, -100.0F - HALF, -HALF, x + HALF, -100.0F + HALF, HALF);
    }

    private boolean canCast(Vector3f lightTravel, float x, float y, float z) {
        return new ShadowCasterVolume().set(camera, lightTravel)
                .canCast(x - HALF, y - HALF, z - HALF, x + HALF, y + HALF, z + HALF);
    }
}
