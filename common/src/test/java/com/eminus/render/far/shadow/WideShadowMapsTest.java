package com.eminus.render.far.shadow;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class WideShadowMapsTest {
    private static final float FIRST_BLOCKS = 256.0F;
    private static final int RESOLUTION_TEXELS = 2048;
    private static final int MAX_SIDE_TEXELS = 16384;
    private static final boolean IS_ZERO_TO_ONE = true;
    private static final float TOLERANCE = 1.0E-4F;

    @Test
    void eachMapIsFourTimesWiderAndTheLastEndsAtTheReach() {
        assertHalfWidths(512, 512.0F);
        assertHalfWidths(2048, 1024.0F, 2048.0F);
        assertHalfWidths(8192, 1024.0F, 4096.0F, 8192.0F);
        assertHalfWidths(32768, 1024.0F, 4096.0F, 16384.0F, 32768.0F);
    }

    @Test
    void aMapStretchesOverALittleMoreRatherThanAddAnother() {
        assertHalfWidths(1028, 1028.0F);
        assertHalfWidths(1280, 1280.0F);
        assertHalfWidths(1281, 1024.0F, 1281.0F);
    }

    @Test
    void aFirstMapThatCoversTheReachNeedsNoWideMap() {
        assertEquals(0, maps(FIRST_BLOCKS, 256, MAX_SIDE_TEXELS).getCount());
    }

    @Test
    void fourMapsReachTheEndFromASmallFirstMapInEvenSteps() {
        WideShadowMaps maps = maps(32.0F, 20000, MAX_SIDE_TEXELS);

        assertEquals(WideShadowMaps.MAX_COUNT, maps.getCount());
        assertEquals(5.0F, maps.getHalfWidthBlocks(0) / 32.0F, TOLERANCE);
        assertEquals(20000.0F, maps.getHalfWidthBlocks(3), TOLERANCE);
    }

    @Test
    void theMapsShrinkOnlyWhereTheSharedTextureWouldPassTheDeviceLimit() {
        assertEquals(RESOLUTION_TEXELS, maps(FIRST_BLOCKS, 8192, MAX_SIDE_TEXELS).getSideTexels());
        assertEquals(1365, maps(FIRST_BLOCKS, 8192, 4096).getSideTexels());
    }

    @Test
    void eachMapLandsInItsOwnShareOfTheTexture() {
        WideShadowMaps maps = maps(FIRST_BLOCKS, 8192, MAX_SIDE_TEXELS);
        Matrix4f projection = maps.projection(1, IS_ZERO_TO_ONE, new Matrix4f());
        Matrix4f placed = maps.place(1, projection, new Matrix4f());

        assertEquals(-1.0F / 3.0F, placed.transformPosition(-4096.0F, 0.0F, 0.0F, new Vector3f()).x, TOLERANCE);
        assertEquals(1.0F / 3.0F, placed.transformPosition(4096.0F, 0.0F, 0.0F, new Vector3f()).x, TOLERANCE);
        assertEquals(0.5F, placed.transformPosition(0.0F, 0.0F, 0.0F, new Vector3f()).z, TOLERANCE);
    }

    @Test
    void aFirstMapReachesInDepthOnlyWhenItsPlanesReachTheEnd() {
        Matrix4f view = new Matrix4f().translation(0.0F, 0.0F, 1.0F);

        assertTrue(WideShadowMaps.isReachingInDepth(view, ortho(8192.0F, IS_ZERO_TO_ONE), IS_ZERO_TO_ONE, 8192));
        assertTrue(WideShadowMaps.isReachingInDepth(view, ortho(8192.0F, !IS_ZERO_TO_ONE), !IS_ZERO_TO_ONE, 8192));
        assertFalse(WideShadowMaps.isReachingInDepth(view, ortho(256.0F, IS_ZERO_TO_ONE), IS_ZERO_TO_ONE, 8192));
        assertFalse(WideShadowMaps.isReachingInDepth(view, ortho(256.0F, !IS_ZERO_TO_ONE), !IS_ZERO_TO_ONE, 8192));
    }

    private static Matrix4f ortho(float depthBlocks, boolean isZeroToOne) {
        return new Matrix4f().setOrthoSymmetric(2.0F * FIRST_BLOCKS, 2.0F * FIRST_BLOCKS, -depthBlocks, depthBlocks,
                isZeroToOne);
    }

    private static void assertHalfWidths(int wideReachBlocks, float... expected) {
        WideShadowMaps maps = maps(FIRST_BLOCKS, wideReachBlocks, MAX_SIDE_TEXELS);
        float[] halfWidths = new float[maps.getCount()];
        for (int map = 0; map < halfWidths.length; map++) {
            halfWidths[map] = maps.getHalfWidthBlocks(map);
        }
        assertArrayEquals(expected, halfWidths, TOLERANCE);
    }

    private static WideShadowMaps maps(float firstBlocks, int wideReachBlocks, int maxSideTexels) {
        return WideShadowMaps.of(firstBlocks, wideReachBlocks, RESOLUTION_TEXELS, maxSideTexels);
    }
}
