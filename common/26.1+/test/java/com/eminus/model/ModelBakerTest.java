package com.eminus.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.eminus.VanillaBootstrap;
import com.eminus.model.port.ModelQuad;
import com.eminus.settings.GrassAndFlowers;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ModelBakerTest {
    private static final float[] NO_UV = new float[ModelQuad.CORNER_COUNT * 2];
    private static final float PIXEL = 1.0F / 16.0F;
    private static final float LITTER_HEIGHT_VOXELS = 0.25F * PIXEL;
    private static final float PETALS_HEIGHT_VOXELS = 2.99F * PIXEL;
    private static final float RAIL_HEIGHT_VOXELS = PIXEL;
    private static final float STEM_SIDE_VOXELS = PIXEL;
    private static final float HALF = 0.5F;
    private static final int FULL_BED = 4;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @Test
    void fallenLeavesAndPetalsAreGroundCovers() {
        assertTrue(isGroundCover(Blocks.LEAF_LITTER, plane(LITTER_HEIGHT_VOXELS, HALF)));
        assertTrue(isGroundCover(Blocks.PINK_PETALS, flowerBed()));
        assertTrue(isGroundCover(Blocks.WILDFLOWERS, flowerBed()));
    }

    @Test
    void aFlatModelOutsideVegetationIsNoGroundCover() {
        assertFalse(isGroundCover(Blocks.RAIL, plane(RAIL_HEIGHT_VOXELS, 1.0F)));
    }

    @Test
    void aFlatVegetationWithCollisionIsNoGroundCover() {
        assertFalse(isGroundCover(Blocks.LILY_PAD, plane(LITTER_HEIGHT_VOXELS, 1.0F)));
    }

    @Test
    void aThinBoxIsNoGroundCover() {
        assertFalse(isGroundCover(Blocks.MOSS_CARPET, box(0.0F, 1.0F, PIXEL)));
        assertFalse(isGroundCover(Blocks.SNOW, box(0.0F, 1.0F, 2.0F * PIXEL)));
        assertFalse(isGroundCover(Blocks.STONE_PRESSURE_PLATE, box(PIXEL, 1.0F - PIXEL, PIXEL)));
        assertFalse(isGroundCover(Blocks.PINK_PETALS, box(0.0F, 1.0F, PIXEL)));
    }

    @Test
    void aCrossIsNoGroundCover() {
        assertFalse(isGroundCover(Blocks.SHORT_GRASS, List.of(stem(0.0F, 0.0F, 1.0F, 1.0F))));
    }

    @Test
    void simplifiedKeepsAFullFlowerBedWhole() {
        List<List<ModelQuad>> pieces = ModelBaker.pieces(fullPinkPetals(), FlowerBedQuads.bed(),
                GrassAndFlowers.SIMPLIFIED);

        assertEquals(1, pieces.size());
        assertEquals(FlowerBedQuads.bed().size(), pieces.getFirst().size());
    }

    @Test
    void fullSplitsAFullFlowerBedAsGroundCoverPiecesDo() {
        List<List<ModelQuad>> pieces = ModelBaker.pieces(fullPinkPetals(), FlowerBedQuads.bed(), GrassAndFlowers.FULL);

        assertEquals(GroundCoverPieces.split(FlowerBedQuads.bed()).size(), pieces.size());
        assertTrue(pieces.size() > 1);
    }

    private static BlockState fullPinkPetals() {
        return Blocks.PINK_PETALS.defaultBlockState().setValue(FlowerBedBlock.AMOUNT, FULL_BED);
    }

    private static boolean isGroundCover(Block block, List<ModelQuad> quads) {
        return ModelBaker.isGroundCover(block.defaultBlockState(), quads);
    }

    private static List<ModelQuad> flowerBed() {
        List<ModelQuad> quads = new ArrayList<>(plane(PETALS_HEIGHT_VOXELS, HALF));
        quads.add(stem(HALF * HALF, HALF * HALF, STEM_SIDE_VOXELS, PETALS_HEIGHT_VOXELS));
        return quads;
    }

    private static List<ModelQuad> plane(float y, float sideVoxels) {
        return List.of(
                quad(Direction.UP, new float[] {0, y, sideVoxels, sideVoxels, y, sideVoxels, sideVoxels, y, 0, 0, y, 0}),
                quad(Direction.DOWN, new float[] {0, y, 0, sideVoxels, y, 0, sideVoxels, y, sideVoxels, 0, y, sideVoxels}));
    }

    private static ModelQuad stem(float x, float z, float sideVoxels, float top) {
        return quad(Direction.NORTH, new float[] {
            x, 0, z, x + sideVoxels, 0, z + sideVoxels, x + sideVoxels, top, z + sideVoxels, x, top, z});
    }

    private static List<ModelQuad> box(float from, float to, float top) {
        return List.of(
                quad(Direction.DOWN, new float[] {from, 0, from, to, 0, from, to, 0, to, from, 0, to}),
                quad(Direction.UP, new float[] {from, top, to, to, top, to, to, top, from, from, top, from}),
                quad(Direction.NORTH, new float[] {from, top, from, to, top, from, to, 0, from, from, 0, from}),
                quad(Direction.SOUTH, new float[] {from, 0, to, to, 0, to, to, top, to, from, top, to}),
                quad(Direction.WEST, new float[] {from, 0, from, from, 0, to, from, top, to, from, top, from}),
                quad(Direction.EAST, new float[] {to, top, from, to, top, to, to, 0, to, to, 0, from}));
    }

    private static ModelQuad quad(Direction direction, float[] positions) {
        return FaceRasterizerTest.quad(direction, direction, positions, NO_UV, ModelQuad.NO_TINT);
    }
}
