package com.eminus.ingest.pyramid;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.StateLayers;
import com.eminus.cell.state.StateOpacity;

public final class PyramidDownsampler {
    private static final int NONE_FOUND = -1;
    private static final int CLEAR = 0;
    private static final int BLOCK_SUM_SHIFT = 16;
    private static final int COUNT_SHIFT = 32;
    private static final long SUM_MASK = 0xFFFFL;
    private static final long NO_COVER = VoxelEntry.AIR;

    public static void build(SectionPyramid pyramid, StateOpacity opacity, StateLayers layers) {
        for (int level = DetailLevel.MIN + 1; level <= DetailLevel.MAX; level++) {
            reduce(pyramid.getLevel(level - 1), pyramid.getLevel(level), SectionPyramid.sideOf(level),
                    DetailLevel.blocksPerVoxel(level - 1), opacity, layers);
        }
    }

    private static void reduce(long[] source, long[] target, int targetSideVoxels, int sourceBlocks,
            StateOpacity opacity, StateLayers layers) {
        int sourceSideVoxels = targetSideVoxels * 2;

        for (int y = 0; y < targetSideVoxels; y++) {
            for (int z = 0; z < targetSideVoxels; z++) {
                for (int x = 0; x < targetSideVoxels; x++) {
                    long entry = combine(source, sourceSideVoxels, sourceBlocks, x * 2, y * 2, z * 2, opacity);
                    target[SectionPyramid.indexAt(targetSideVoxels, x, y, z)] = VoxelEntry.isAir(entry) ? entry
                            : layered(entry, source, sourceSideVoxels, sourceBlocks, x * 2, y * 2, z * 2, opacity,
                                    layers);
                }
            }
        }
    }

    private static long layered(long entry, long[] source, int sideVoxels, int sourceBlocks, int originX, int originY,
            int originZ, StateOpacity opacity, StateLayers layers) {
        int block = layers.getLayerBlock(VoxelEntry.state(entry));
        if (layers.hasFluid(block)) {
            return entry;
        }

        int fluid = NONE_FOUND;
        int fluidTop = 0;
        int fluidBottom = 2 * sourceBlocks;
        int solidBottom = 2 * sourceBlocks;

        for (int dy = 1; dy >= 0; dy--) {
            for (int dz = 1; dz >= 0; dz--) {
                for (int dx = 1; dx >= 0; dx--) {
                    long child = source[SectionPyramid.indexAt(sideVoxels, originX + dx, originY + dy, originZ + dz)];
                    if (VoxelEntry.isAir(child)) {
                        continue;
                    }

                    int state = VoxelEntry.state(child);
                    int from = spanStart(child, dy, sourceBlocks);
                    int to = spanEnd(child, dy, sourceBlocks);
                    int heightBlocks = layers.getLayerBlocks(state);
                    boolean isLayer = heightBlocks != StateLayers.NOT_LAYERED;
                    int fluidTo = isLayer ? to - heightBlocks : layers.hasFluid(state) ? to : from;
                    if (fluidTo > from) {
                        fluidBottom = Math.min(fluidBottom, from);
                        if (fluidTo > fluidTop) {
                            fluidTop = fluidTo;
                            fluid = layers.getLayerFluid(state);
                        }
                    }

                    if (fluidTo < to && (isLayer || opacity.getOpacity(state) > CLEAR
                            || opacity.isCoveringGround(child, sourceBlocks))) {
                        solidBottom = Math.min(solidBottom, fluidTo);
                    }
                }
            }
        }

        int top = 2 * sourceBlocks - VoxelEntry.highGapBlocks(entry);
        if (fluid == NONE_FOUND || fluidBottom >= solidBottom || top <= solidBottom) {
            return entry;
        }

        return VoxelEntry.withState(entry, layers.layered(block, fluid, top - solidBottom));
    }

    private static long combine(long[] source, int sideVoxels, int sourceBlocks, int originX, int originY, int originZ,
            StateOpacity opacity) {
        long top = source[SectionPyramid.indexAt(sideVoxels, originX + 1, originY + 1, originZ + 1)];
        long best = top;
        int bestOpacity = NONE_FOUND;
        int bestLowest = 0;
        int bestHighest = 0;
        int lowest = 2 * sourceBlocks;
        int highest = 0;
        int denseLowest = 2 * sourceBlocks;
        int denseHighest = 0;
        boolean isCoverSeen = false;
        long airLight = 0L;
        long clearLight = 0L;
        long gappedDenseLight = 0L;
        long gappedClearLight = 0L;

        for (int dy = 1; dy >= 0; dy--) {
            for (int dz = 1; dz >= 0; dz--) {
                for (int dx = 1; dx >= 0; dx--) {
                    long entry = source[SectionPyramid.indexAt(sideVoxels, originX + dx, originY + dy, originZ + dz)];
                    if (VoxelEntry.isAir(entry)) {
                        airLight += lightOf(entry);
                        continue;
                    }

                    int state = VoxelEntry.state(entry);
                    int value = opacity.getOpacity(state);
                    int from = spanStart(entry, dy, sourceBlocks);
                    int to = spanEnd(entry, dy, sourceBlocks);
                    boolean isGapped = VoxelEntry.gaps(entry) != VoxelEntry.NO_GAPS;
                    boolean isCover = value == CLEAR && opacity.isCover(state);
                    lowest = Math.min(lowest, from);
                    highest = Math.max(highest, to);
                    if (value > CLEAR || (isCover && opacity.isCoveringGround(entry, sourceBlocks))) {
                        denseLowest = Math.min(denseLowest, from);
                        denseHighest = Math.max(denseHighest, isCover ? to - 1 : to);
                        gappedDenseLight += isGapped ? lightOf(entry) : 0L;
                    } else {
                        clearLight += lightOf(entry);
                        gappedClearLight += isGapped ? lightOf(entry) : 0L;
                    }

                    isCoverSeen |= isCover;
                    if (value > bestOpacity) {
                        bestOpacity = value;
                        best = entry;
                        bestLowest = from;
                        bestHighest = to;
                    }
                }
            }
        }

        if (isCoverSeen && denseHighest > 0) {
            long coverEntry = coverOn(source, sideVoxels, sourceBlocks, originX, originY, originZ, denseHighest,
                    opacity);
            if (coverEntry != NO_COVER) {
                return gapped(coverEntry, denseLowest, 2 * sourceBlocks - denseHighest - 1,
                        airLight + clearLight + gappedDenseLight);
            }
        }

        if (bestOpacity > CLEAR) {
            return gapped(best, denseLowest, 2 * sourceBlocks - denseHighest,
                    airLight + clearLight + gappedDenseLight);
        }

        if (bestOpacity == CLEAR && opacity.isCover(VoxelEntry.state(best))) {
            return gapped(best, bestLowest, 2 * sourceBlocks - bestHighest, airLight + gappedClearLight);
        }

        if (bestOpacity == CLEAR) {
            return gapped(best, lowest, 2 * sourceBlocks - highest, airLight + gappedClearLight);
        }

        return VoxelEntry.pack(VoxelEntry.AIR_STATE_ID, VoxelEntry.biome(top), averageLight(airLight));
    }

    private static long coverOn(long[] source, int sideVoxels, int sourceBlocks, int originX, int originY, int originZ,
            int groundTop, StateOpacity opacity) {
        for (int dy = 1; dy >= 0; dy--) {
            for (int dz = 1; dz >= 0; dz--) {
                for (int dx = 1; dx >= 0; dx--) {
                    long entry = source[SectionPyramid.indexAt(sideVoxels, originX + dx, originY + dy, originZ + dz)];
                    if (spanEnd(entry, dy, sourceBlocks) - 1 == groundTop && opacity.isCover(VoxelEntry.state(entry))) {
                        return entry;
                    }
                }
            }
        }

        return NO_COVER;
    }

    private static int spanStart(long entry, int dy, int sourceBlocks) {
        return dy * sourceBlocks + VoxelEntry.lowGapBlocks(entry);
    }

    private static int spanEnd(long entry, int dy, int sourceBlocks) {
        return (dy + 1) * sourceBlocks - VoxelEntry.highGapBlocks(entry);
    }

    private static long gapped(long winner, int lowGapBlocks, int highGapBlocks, long emptyLight) {
        long entry = VoxelEntry.withGaps(winner, lowGapBlocks, highGapBlocks);
        if (VoxelEntry.gaps(entry) == VoxelEntry.NO_GAPS || lightCount(emptyLight) == 0) {
            return entry;
        }

        return VoxelEntry.withLight(entry, averageLight(emptyLight));
    }

    private static long lightOf(long entry) {
        return VoxelEntry.skyLight(entry)
                | (long) VoxelEntry.blockLight(entry) << BLOCK_SUM_SHIFT
                | 1L << COUNT_SHIFT;
    }

    private static int lightCount(long sums) {
        return (int) (sums >>> COUNT_SHIFT & SUM_MASK);
    }

    private static int averageLight(long sums) {
        int count = lightCount(sums);
        return VoxelEntry.light((int) (sums & SUM_MASK) / count, (int) (sums >>> BLOCK_SUM_SHIFT & SUM_MASK) / count);
    }

    private PyramidDownsampler() {
    }
}
