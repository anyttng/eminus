package com.eminus.cell.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.rig.FakeLayers;

import org.junit.jupiter.api.Test;

class BuriedVoxelsTest {
    private static final int STONE = 1;
    private static final int ORE = 2;
    private static final int GLASS = 3;
    private static final int DAMPENING = 4;
    private static final int LEAVES = 5;
    private static final int FULL = 15;
    private static final int PARTIAL = 14;
    private static final int CLEAR = 0;
    private static final int BIOME = 9;
    private static final int SKY = 11;
    private static final int BLOCK = 3;
    private static final int LOW_GAP_BLOCKS = 1;
    private static final int LAYER_HEIGHT_BLOCKS = 2;
    private static final int LAST_VOXEL = DetailLevel.VOXELS_PER_SIDE - 1;

    private static final StateOpacity OPACITIES = state -> switch (state) {
        case STONE, ORE -> FULL;
        case DAMPENING -> PARTIAL;
        case LEAVES -> FULL;
        default -> CLEAR;
    };
    private static final StateOpacity SEE_THROUGH = state -> state == LEAVES ? CLEAR : OPACITIES.getOpacity(state);

    private final FakeLayers layers = new FakeLayers(state -> false);
    private final BuriedVoxels rule = new BuriedVoxels(
            level -> level == DetailLevel.MIN ? SEE_THROUGH : OPACITIES, layers, STONE);

    @Test
    void aFullyOpaqueVoxelWithNoGapsIsWhole() {
        assertTrue(rule.isWhole(entry(ORE), OPACITIES));
    }

    @Test
    void airAClearAndAPartlyDampeningVoxelAreNotWhole() {
        assertFalse(rule.isWhole(VoxelEntry.AIR, OPACITIES));
        assertFalse(rule.isWhole(entry(GLASS), OPACITIES));
        assertFalse(rule.isWhole(entry(DAMPENING), OPACITIES));
    }

    @Test
    void aVoxelWithGapsIsNotWhole() {
        assertFalse(rule.isWhole(VoxelEntry.withGaps(entry(ORE), LOW_GAP_BLOCKS, 0), OPACITIES));
    }

    @Test
    void aLayeredVoxelIsNotWhole() {
        int layered = layers.layered(ORE, GLASS, LAYER_HEIGHT_BLOCKS);

        assertFalse(rule.isWhole(entry(layered), OPACITIES));
    }

    @Test
    void leavesAreWholeOnlyAboveTheFinestLevel() {
        assertFalse(rule.isWhole(entry(LEAVES), rule.getOpacity(DetailLevel.MIN)));
        assertTrue(rule.isWhole(entry(LEAVES), rule.getOpacity(DetailLevel.MIN + 1)));
    }

    @Test
    void buryingTakesTheReplacementStateAndKeepsBiomeAndLight() {
        long buried = rule.bury(entry(ORE));

        assertEquals(STONE, VoxelEntry.state(buried));
        assertEquals(BIOME, VoxelEntry.biome(buried));
        assertEquals(SKY, VoxelEntry.skyLight(buried));
        assertEquals(BLOCK, VoxelEntry.blockLight(buried));
        assertTrue(rule.isReplacement(buried));
        assertFalse(rule.isReplacement(entry(ORE)));
    }

    @Test
    void onlyVoxelsOffTheCellBorderAreInner() {
        assertTrue(BuriedVoxels.isInner(1, 1, 1));
        assertTrue(BuriedVoxels.isInner(LAST_VOXEL - 1, LAST_VOXEL - 1, LAST_VOXEL - 1));
        assertFalse(BuriedVoxels.isInner(0, 1, 1));
        assertFalse(BuriedVoxels.isInner(1, LAST_VOXEL, 1));
        assertFalse(BuriedVoxels.isInner(1, 1, LAST_VOXEL));
    }

    private static long entry(int state) {
        return VoxelEntry.pack(state, BIOME, VoxelEntry.light(SKY, BLOCK));
    }
}
