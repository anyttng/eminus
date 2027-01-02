package com.eminus.model.raster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;

import com.eminus.VanillaBootstrap;
import com.eminus.model.port.ModelQuad;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class BoxPiecesTest {
    private static final float HALF = 0.5F;
    private static final int STAIR_TOP_LAYER_QUADS = 9;
    private static final int STAIR_LOWER_LAYER_QUADS = 3;
    private static final int STAIR_PIECES = 2;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @Test
    void aStairSplitsIntoItsOuterFacesAndTheFacesHalfABlockIn() {
        List<List<ModelQuad>> layers = BoxPieces.split(stair());

        assertEquals(2, layers.size());
        assertEquals(STAIR_TOP_LAYER_QUADS, layers.get(0).size());
        assertEquals(STAIR_LOWER_LAYER_QUADS, layers.get(1).size());
    }

    @Test
    void aBoxWithOnePlanePerFaceStaysWhole() {
        List<ModelQuad> slab = ShapeDivergenceTest.box(0, 0, 0, 1, HALF, 1);

        List<List<ModelQuad>> layers = BoxPieces.split(slab);

        assertEquals(1, layers.size());
        assertSame(slab, layers.getFirst());
    }

    @Test
    void aTiltedPlaneTakesAPieceWhereItSharesNoFace() {
        List<ModelQuad> quads = new ArrayList<>(stair());
        ModelQuad ramp = ShapeDivergenceTest.quad(new float[] {0, 1, 0, 0, 0, 1, 1, 0, 1, 1, 1, 0});
        quads.add(ramp);

        List<List<ModelQuad>> layers = BoxPieces.split(quads);

        assertEquals(STAIR_PIECES + 1, layers.size());
        assertEquals(STAIR_TOP_LAYER_QUADS, layers.get(0).size());
        assertEquals(List.of(ramp), layers.get(STAIR_PIECES));
    }

    @Test
    void twoQuadsOfOneTiltedPlaneShareAPiece() {
        List<ModelQuad> quads = new ArrayList<>(stair());
        ModelQuad westHalf = ShapeDivergenceTest.quad(new float[] {0, 1, 0, 0, 0, 1, HALF, 0, 1, HALF, 1, 0});
        ModelQuad eastHalf = ShapeDivergenceTest.quad(new float[] {HALF, 1, 0, HALF, 0, 1, 1, 0, 1, 1, 1, 0});
        quads.add(westHalf);
        quads.add(eastHalf);

        List<List<ModelQuad>> layers = BoxPieces.split(quads);

        assertEquals(List.of(westHalf, eastHalf), layers.get(STAIR_PIECES));
    }

    @Test
    void theTwoSidesOfARaisedRailStayWhole() {
        List<ModelQuad> rail = List.of(
                ShapeDivergenceTest.quad(new float[] {0, 1, 0, 0, 0, 1, 1, 0, 1, 1, 1, 0}),
                ShapeDivergenceTest.quad(new float[] {1, 1, 0, 1, 0, 1, 0, 0, 1, 0, 1, 0}));

        List<List<ModelQuad>> layers = BoxPieces.split(rail);

        assertEquals(1, layers.size());
        assertSame(rail, layers.getFirst());
    }

    public static List<ModelQuad> stair() {
        List<ModelQuad> stair = new ArrayList<>(ShapeDivergenceTest.box(0, 0, 0, 1, HALF, 1));
        stair.addAll(ShapeDivergenceTest.box(0, HALF, HALF, 1, 1, 1));
        return stair;
    }
}
