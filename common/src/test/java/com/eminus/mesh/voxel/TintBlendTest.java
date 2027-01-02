package com.eminus.mesh.voxel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.eminus.cell.Cell;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.rig.FakeTints;

import org.junit.jupiter.api.Test;

class TintBlendTest {
    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int LAST = SIDE_VOXELS - 1;
    private static final int ROW = 0;
    private static final int CONSTANT_ROW = 1;
    private static final int SPRUCE_GREEN = 0x619961;
    private static final int PLAINS = 1;
    private static final int SWAMP = 2;
    private static final int PLAINS_GREEN = 0x91BD59;
    private static final int SWAMP_GREEN = 0x6A7039;
    private static final int STONE = 1;
    private static final int LAYER = 5;
    private static final int GAME_RADIUS_BLOCKS = 2;
    private static final int NO_RADIUS_BLOCKS = 0;
    private static final int BORDER = 16;
    private static final int MIDDLE = 16;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int BLUE_SHIFT = 0;
    private static final int CHANNEL_MASK = 0xFF;
    private static final long KEY = CellKey.pack(DetailLevel.MIN, 0, 0, 0);

    private final FakeTints tints = new FakeTints();
    private final CellVoxels voxels = new CellVoxels();
    private final TintBlend blend = new TintBlend();

    TintBlendTest() {
        tints.define(ROW, PLAINS, PLAINS_GREEN);
        tints.define(ROW, SWAMP, SWAMP_GREEN);
    }

    @Test
    void theRadiusShrinksWithTheLevelAndStaysAtLeastOneColumn() {
        assertEquals(2, TintBlend.radiusVoxels(GAME_RADIUS_BLOCKS, 0));
        assertEquals(1, TintBlend.radiusVoxels(GAME_RADIUS_BLOCKS, 1));
        assertEquals(1, TintBlend.radiusVoxels(GAME_RADIUS_BLOCKS, DetailLevel.MAX));
        assertEquals(4, TintBlend.radiusVoxels(TintBlend.MAX_RADIUS_VOXELS, 1));
        assertEquals(0, TintBlend.radiusVoxels(NO_RADIUS_BLOCKS, DetailLevel.MAX));
    }

    @Test
    void withoutBlendAVoxelTakesItsOwnBiomesColor() {
        voxels.load(border(BORDER));
        blend.begin(voxels, tints, KEY, NO_RADIUS_BLOCKS);

        assertEquals(PLAINS_GREEN, blend.color(ROW, BORDER - 1, LAYER, MIDDLE));
        assertEquals(SWAMP_GREEN, blend.color(ROW, BORDER, LAYER, MIDDLE));
    }

    @Test
    void acrossABorderTheColorIsTheGamesAverageOverTheSquare() {
        voxels.load(border(BORDER));
        blend.begin(voxels, tints, KEY, GAME_RADIUS_BLOCKS);

        assertEquals(PLAINS_GREEN, blend.color(ROW, BORDER - 3, LAYER, MIDDLE));
        assertEquals(gameAverage(PLAINS_GREEN, 3, SWAMP_GREEN, 2), blend.color(ROW, BORDER - 1, LAYER, MIDDLE));
        assertEquals(gameAverage(PLAINS_GREEN, 2, SWAMP_GREEN, 3), blend.color(ROW, BORDER, LAYER, MIDDLE));
        assertEquals(SWAMP_GREEN, blend.color(ROW, BORDER + 2, LAYER, MIDDLE));
    }

    @Test
    void theFirstColumnIsRightAfterACellOfAnotherLevel() {
        voxels.load(filled(SWAMP, SIDE_VOXELS));
        blend.begin(voxels, tints, KEY, GAME_RADIUS_BLOCKS);
        blend.color(ROW, LAST, LAYER, MIDDLE);

        voxels.load(filled(PLAINS, SIDE_VOXELS));
        blend.begin(voxels, tints, CellKey.pack(DetailLevel.MIN + 1, 0, 0, 0), GAME_RADIUS_BLOCKS);

        assertEquals(PLAINS_GREEN, blend.color(ROW, 0, LAYER, MIDDLE));
    }

    @Test
    void theNeighborCellsColumnsJoinTheSquareAtTheCellEdge() {
        voxels.load(filled(PLAINS, SIDE_VOXELS));
        voxels.loadBiomes(filled(SWAMP, SIDE_VOXELS), 1, 0, GAME_RADIUS_BLOCKS);
        blend.begin(voxels, tints, KEY, GAME_RADIUS_BLOCKS);

        assertEquals(gameAverage(PLAINS_GREEN, 3, SWAMP_GREEN, 2), blend.color(ROW, LAST, LAYER, MIDDLE));
    }

    @Test
    void columnsWithNoIngestedBiomeAreLeftOutOfTheAverage() {
        voxels.load(filled(PLAINS, BORDER));
        blend.begin(voxels, tints, KEY, GAME_RADIUS_BLOCKS);

        assertEquals(PLAINS_GREEN, blend.color(ROW, BORDER - 1, LAYER, MIDDLE));
    }

    @Test
    void aBiomeWhoseColorVariesIsSampledAtEveryColumn() {
        tints.vary(SWAMP);
        voxels.load(filled(SWAMP, SIDE_VOXELS));
        blend.begin(voxels, tints, KEY, NO_RADIUS_BLOCKS);

        assertNotEquals(blend.color(ROW, MIDDLE, LAYER, MIDDLE), blend.color(ROW, MIDDLE + 1, LAYER, MIDDLE));
    }

    @Test
    void aConstantRowAnswersItsColorWhereNoColumnHoldsABiome() {
        tints.fix(CONSTANT_ROW, SPRUCE_GREEN);
        voxels.load(filled(PLAINS, BORDER));
        blend.begin(voxels, tints, KEY, GAME_RADIUS_BLOCKS);

        assertEquals(SPRUCE_GREEN, blend.color(CONSTANT_ROW, LAST, LAYER, MIDDLE));
        assertEquals(SPRUCE_GREEN, blend.color(CONSTANT_ROW, 0, LAYER, MIDDLE));
    }

    private static int gameAverage(int first, int firstColumns, int second, int secondColumns) {
        int count = firstColumns + secondColumns;
        return channel(first, second, RED_SHIFT, firstColumns, secondColumns, count) << RED_SHIFT
                | channel(first, second, GREEN_SHIFT, firstColumns, secondColumns, count) << GREEN_SHIFT
                | channel(first, second, BLUE_SHIFT, firstColumns, secondColumns, count);
    }

    private static int channel(int first, int second, int shift, int firstColumns, int secondColumns, int count) {
        return (((first >> shift) & CHANNEL_MASK) * firstColumns + ((second >> shift) & CHANNEL_MASK) * secondColumns)
                / count;
    }

    private static Cell border(int at) {
        Cell cell = filled(PLAINS, at);
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = at; x < SIDE_VOXELS; x++) {
                cell.trySet(x, LAYER, z, entry(SWAMP));
            }
        }

        return cell;
    }

    private static Cell filled(int biome, int widthVoxels) {
        Cell cell = Cell.blank(KEY);
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = 0; x < widthVoxels; x++) {
                cell.trySet(x, LAYER, z, entry(biome));
            }
        }

        return cell;
    }

    private static long entry(int biome) {
        return VoxelEntry.pack(STONE, biome, VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0));
    }
}
