package com.eminus.mesh.merge;

import com.eminus.cell.DetailLevel;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.Quad;

public final class GreedyMerger {
    @FunctionalInterface
    public interface Emitter {
        void emit(int u, int v, int widthVoxels, int heightVoxels, long data, int occlusion);

        default boolean canMerge(long data) {
            return true;
        }

        default boolean canStack(long data) {
            return true;
        }
    }

    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int MAX_RUN = Quad.MAX_SIDE_VOXELS;

    private static final int START_SHIFT = 0;
    private static final int WIDTH_SHIFT = 5;
    private static final int ROW_SHIFT = 10;
    private static final int HEIGHT_SHIFT = 15;
    private static final int FIELD_MASK = 0x1F;

    private final int[] rowStart = new int[SIDE_VOXELS];
    private final int[] rowWidth = new int[SIDE_VOXELS];
    private final long[] rowData = new long[SIDE_VOXELS];
    private final int[] rowOcclusion = new int[SIDE_VOXELS];

    private int[] open = new int[SIDE_VOXELS];
    private long[] openData = new long[SIDE_VOXELS];
    private int[] openOcclusion = new int[SIDE_VOXELS];
    private int[] grown = new int[SIDE_VOXELS];
    private long[] grownData = new long[SIDE_VOXELS];
    private int[] grownOcclusion = new int[SIDE_VOXELS];

    private int openCount;
    private int rowCount;

    public void merge(FacePlane plane, Emitter emitter) {
        openCount = 0;

        for (int v = 0; v < SIDE_VOXELS; v++) {
            rowCount = runCount(plane, v, emitter);
            match(v, emitter);
        }

        for (int index = 0; index < openCount; index++) {
            emit(open[index], openData[index], openOcclusion[index], emitter);
        }
    }

    private int runCount(FacePlane plane, int v, Emitter emitter) {
        int present = plane.getRow(v);
        int count = 0;
        int u = 0;

        while (u < SIDE_VOXELS) {
            if ((present & (1 << u)) == 0) {
                u++;
                continue;
            }

            long data = plane.data(u, v);
            int occlusion = plane.occlusion(u, v);
            int widthVoxels = 1;
            boolean canMerge = emitter.canMerge(data);

            while (canMerge && widthVoxels < MAX_RUN && u + widthVoxels < SIDE_VOXELS
                    && (present & (1 << (u + widthVoxels))) != 0
                    && plane.data(u + widthVoxels, v) == data
                    && OcclusionWord.canJoinAlongU(occlusion, plane.occlusion(u + widthVoxels, v))) {
                occlusion = OcclusionWord.joinAlongU(occlusion, plane.occlusion(u + widthVoxels, v));
                widthVoxels++;
            }

            rowStart[count] = u;
            rowWidth[count] = widthVoxels;
            rowData[count] = data;
            rowOcclusion[count] = occlusion;
            count++;
            u += widthVoxels;
        }

        return count;
    }

    private void match(int v, Emitter emitter) {
        int grownCount = 0;
        int index = 0;

        for (int at = 0; at < rowCount; at++) {
            int start = rowStart[at];
            int widthVoxels = rowWidth[at];
            long data = rowData[at];
            int occlusion = rowOcclusion[at];
            boolean isMerged = false;

            while (index < openCount && start(open[index]) <= start) {
                if (start(open[index]) == start && widthVoxels(open[index]) == widthVoxels
                        && openData[index] == data && heightVoxels(open[index]) < MAX_RUN && emitter.canMerge(data)
                        && emitter.canStack(data) && OcclusionWord.canJoinAlongV(openOcclusion[index], occlusion)) {
                    grown[grownCount] = taller(open[index]);
                    grownData[grownCount] = data;
                    grownOcclusion[grownCount] = OcclusionWord.joinAlongV(openOcclusion[index], occlusion);
                    grownCount++;
                    index++;
                    isMerged = true;
                    break;
                }

                emit(open[index], openData[index], openOcclusion[index], emitter);
                index++;
            }

            if (!isMerged) {
                grown[grownCount] = run(start, widthVoxels, v, 1);
                grownData[grownCount] = data;
                grownOcclusion[grownCount] = occlusion;
                grownCount++;
            }
        }

        while (index < openCount) {
            emit(open[index], openData[index], openOcclusion[index], emitter);
            index++;
        }

        swapRows(grownCount);
    }

    private void swapRows(int grownCount) {
        int[] carriedRuns = open;
        long[] carriedData = openData;
        int[] carriedOcclusion = openOcclusion;
        open = grown;
        openData = grownData;
        openOcclusion = grownOcclusion;
        grown = carriedRuns;
        grownData = carriedData;
        grownOcclusion = carriedOcclusion;
        openCount = grownCount;
    }

    private static void emit(int run, long data, int occlusion, Emitter emitter) {
        emitter.emit(start(run), row(run), widthVoxels(run), heightVoxels(run), data, occlusion);
    }

    private static int run(int start, int widthVoxels, int row, int heightVoxels) {
        return start << START_SHIFT | widthVoxels << WIDTH_SHIFT | row << ROW_SHIFT | heightVoxels << HEIGHT_SHIFT;
    }

    private static int taller(int run) {
        return run + (1 << HEIGHT_SHIFT);
    }

    private static int start(int run) {
        return run >>> START_SHIFT & FIELD_MASK;
    }

    private static int widthVoxels(int run) {
        return run >>> WIDTH_SHIFT & FIELD_MASK;
    }

    private static int row(int run) {
        return run >>> ROW_SHIFT & FIELD_MASK;
    }

    private static int heightVoxels(int run) {
        return run >>> HEIGHT_SHIFT & FIELD_MASK;
    }
}
