package com.eminus.mesh.output;

import com.eminus.cell.OccupancyMask;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadGroups;

@SuppressWarnings("ArrayRecordComponent")
public record CellMesh(long key, int occupancy, long[] quads, long[] occlusion, int[] groupStart, int[] groupCount,
        int[] groupSolid, long[] colors, boolean hasMissingColumns, long grandchildren, boolean isReadingBelow,
        int neededModelCount) {
    public static final int NO_MODELS = 0;

    public CellMesh(long key, int occupancy, long[] quads, int[] groupStart, int[] groupCount, long[] colors) {
        this(key, occupancy, quads, new long[0], groupStart, groupCount, new int[QuadGroups.COUNT], colors);
    }

    public CellMesh(long key, int occupancy, long[] quads, long[] occlusion, int[] groupStart, int[] groupCount,
            int[] groupSolid, long[] colors) {
        this(key, occupancy, quads, occlusion, groupStart, groupCount, groupSolid, colors, false,
                OccupancyMask.NO_GRANDCHILDREN, false, neededModelCountOf(quads));
    }

    private static int neededModelCountOf(long[] quads) {
        int count = NO_MODELS;
        for (long quad : quads) {
            count = Math.max(count, Quad.modelId(quad) + 1);
        }

        return count;
    }

    public static CellMesh empty(long key) {
        return empty(key, OccupancyMask.EMPTY);
    }

    public static CellMesh empty(long key, int occupancy) {
        return new CellMesh(key, occupancy, new long[0], new int[QuadGroups.COUNT], new int[QuadGroups.COUNT],
                new long[0]);
    }

    public int getQuadCount() {
        return quads.length;
    }

    public MeshSummary summary() {
        return new MeshSummary(key, occupancy, quads.length, groupCount[QuadGroups.TRANSLUCENT], hasMissingColumns,
                grandchildren, isReadingBelow);
    }

    public CellMesh lackingColumns() {
        return new CellMesh(key, occupancy, quads, occlusion, groupStart, groupCount, groupSolid, colors, true,
                grandchildren, isReadingBelow, neededModelCount);
    }

    public CellMesh withGrandchildren(long mask) {
        return new CellMesh(key, occupancy, quads, occlusion, groupStart, groupCount, groupSolid, colors,
                hasMissingColumns, mask, isReadingBelow, neededModelCount);
    }

    public CellMesh readingBelow(boolean isReadingBelow) {
        return new CellMesh(key, occupancy, quads, occlusion, groupStart, groupCount, groupSolid, colors,
                hasMissingColumns, grandchildren, isReadingBelow, neededModelCount);
    }

    public int getSlotCount() {
        return quads.length + occlusion.length + colors.length;
    }

    public boolean isEmpty() {
        return quads.length == 0;
    }

    public int getGroupStart(int group) {
        return groupStart[group];
    }

    public int getGroupCount(int group) {
        return groupCount[group];
    }

    public int getGroupSolid(int group) {
        return groupSolid[group];
    }

    public long getQuad(int index) {
        return quads[index];
    }

    public int getOcclusion(int index) {
        return OcclusionWord.unpack(occlusion, quads.length, index);
    }

    public int getColor(long quad) {
        return MeshBuffer.colorOf(colors[Quad.colorIndex(quad)]);
    }

    public int getPlacement(long quad) {
        return MeshBuffer.placementOf(colors[Quad.colorIndex(quad)]);
    }
}
