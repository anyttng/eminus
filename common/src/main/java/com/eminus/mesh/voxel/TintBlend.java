package com.eminus.mesh.voxel;

import java.util.Arrays;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.model.BiomeTints;
import com.eminus.model.port.TintSource;

import net.minecraft.core.BlockPos;

import com.uber.nullaway.annotations.Initializer;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

public final class TintBlend {
    public static final int MAX_RADIUS_VOXELS = 7;
    public static final int NO_COLOR = BiomeTints.NO_COLOR;

    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int MAX_WINDOW_VOXELS = SIDE_VOXELS + 2 * MAX_RADIUS_VOXELS;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int CHANNEL_MASK = 0xFF;

    private static final class RowLayers {
        private final int[][] colors = new int[SIDE_VOXELS][SIDE_VOXELS * SIDE_VOXELS];
        private long built;
    }

    private final Int2ObjectMap<RowLayers> rows = new Int2ObjectOpenHashMap<>();
    private final int[] red = new int[(MAX_WINDOW_VOXELS + 1) * (MAX_WINDOW_VOXELS + 1)];
    private final int[] green = new int[red.length];
    private final int[] blue = new int[red.length];
    private final int[] count = new int[red.length];
    private final BlockPos.MutableBlockPos sampled = new BlockPos.MutableBlockPos();

    private CellVoxels voxels;
    private BiomeTints tints;
    private int level;
    private int originX;
    private int originZ;
    private int radiusVoxels;

    public static int radiusVoxels(int blendRadiusBlocks, int level) {
        return (blendRadiusBlocks + DetailLevel.blocksPerVoxel(level) - 1) >> level;
    }

    @Initializer
    public void begin(CellVoxels voxels, BiomeTints tints, long key, int blendRadiusBlocks) {
        this.voxels = voxels;
        this.tints = tints;
        level = CellKey.level(key);
        originX = CellFrame.originXOf(key);
        originZ = CellFrame.originZOf(key);
        radiusVoxels = radiusVoxels(blendRadiusBlocks, level);

        for (RowLayers layers : rows.values()) {
            layers.built = 0L;
        }
    }

    public int color(int row, int x, int y, int z) {
        int constant = tints.getConstant(row);
        if (constant != NO_COLOR) {
            return constant;
        }

        RowLayers layers = rows.computeIfAbsent(row, key -> new RowLayers());
        long bit = 1L << y;
        if ((layers.built & bit) == 0L) {
            build(row, y, layers.colors[y]);
            layers.built |= bit;
        }

        return layers.colors[y][z * SIDE_VOXELS + x];
    }

    private void build(int row, int y, int[] into) {
        int windowVoxels = SIDE_VOXELS + 2 * radiusVoxels;
        int stride = windowVoxels + 1;
        clearBorders(stride, windowVoxels);
        sumWindow(row, y, windowVoxels, stride);
        average(stride, into);
    }

    private void sumWindow(int row, int y, int windowVoxels, int stride) {
        int lastBiome = VoxelEntry.UNKNOWN_BIOME;
        int lastColor = NO_COLOR;
        boolean isLastPositional = false;

        for (int wz = 0; wz < windowVoxels; wz++) {
            int rowRed = 0;
            int rowGreen = 0;
            int rowBlue = 0;
            int rowCount = 0;

            for (int wx = 0; wx < windowVoxels; wx++) {
                int x = wx - radiusVoxels;
                int z = wz - radiusVoxels;
                int biome = voxels.getBiome(x, y, z);
                int color = NO_COLOR;

                if (biome != VoxelEntry.UNKNOWN_BIOME && biome != lastBiome) {
                    lastBiome = biome;
                    isLastPositional = tints.isPositional(biome);
                    lastColor = isLastPositional ? NO_COLOR : sample(row, biome, x, z);
                }

                if (biome != VoxelEntry.UNKNOWN_BIOME) {
                    color = isLastPositional ? sample(row, biome, x, z) : lastColor;
                }

                if (color != NO_COLOR) {
                    rowRed += (color >> RED_SHIFT) & CHANNEL_MASK;
                    rowGreen += (color >> GREEN_SHIFT) & CHANNEL_MASK;
                    rowBlue += color & CHANNEL_MASK;
                    rowCount++;
                }

                int at = (wz + 1) * stride + wx + 1;
                red[at] = red[at - stride] + rowRed;
                green[at] = green[at - stride] + rowGreen;
                blue[at] = blue[at - stride] + rowBlue;
                count[at] = count[at - stride] + rowCount;
            }
        }
    }

    private void average(int stride, int[] into) {
        int spanVoxels = 2 * radiusVoxels + 1;
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = 0; x < SIDE_VOXELS; x++) {
                int sampleCount = sum(count, stride, x, z, spanVoxels);
                into[z * SIDE_VOXELS + x] = sampleCount == 0
                        ? NO_COLOR
                        : (sum(red, stride, x, z, spanVoxels) / sampleCount) << RED_SHIFT
                                | (sum(green, stride, x, z, spanVoxels) / sampleCount) << GREEN_SHIFT
                                | sum(blue, stride, x, z, spanVoxels) / sampleCount;
            }
        }
    }

    private void clearBorders(int stride, int windowVoxels) {
        for (int[] table : new int[][] {red, green, blue, count}) {
            Arrays.fill(table, 0, stride, 0);
            for (int wz = 1; wz <= windowVoxels; wz++) {
                table[wz * stride] = 0;
            }
        }
    }

    private int sample(int row, int biome, int x, int z) {
        sampled.set(originX + (x << level), TintSource.SAMPLE_Y, originZ + (z << level));
        return tints.color(row, biome, sampled);
    }

    private static int sum(int[] table, int stride, int x, int z, int spanVoxels) {
        int x1 = x + spanVoxels;
        int z1 = z + spanVoxels;
        return table[z1 * stride + x1] - table[z * stride + x1] - table[z1 * stride + x] + table[z * stride + x];
    }
}
