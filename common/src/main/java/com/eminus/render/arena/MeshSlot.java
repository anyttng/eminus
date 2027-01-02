package com.eminus.render.arena;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.output.QuadPieces;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.QuadGroups;

@SuppressWarnings("ArrayRecordComponent")
public record MeshSlot(long key, int segment, int quadCount, int occlusion, int colorCount, int[] groupStart,
        int[] groupCount, int[] groupSolid, int[] pieceStart, int[] pieceCount, int[] piecesBefore) {
    public static final int MIN_X = 0;
    public static final int MIN_Y = 1;
    public static final int MIN_Z = 2;
    public static final int MAX_X = 3;
    public static final int MAX_Y = 4;
    public static final int MAX_Z = 5;
    public static final int BOUNDS = 6;

    public static MeshSlot of(CellMesh mesh, int segment) {
        int[] before = QuadPieces.before(mesh.quads(), mesh.getQuadCount());
        int[] pieceStart = new int[QuadGroups.COUNT];
        int[] pieceCount = new int[QuadGroups.COUNT];
        for (int group = 0; group < QuadGroups.COUNT; group++) {
            pieceStart[group] = before[mesh.getGroupStart(group)];
            pieceCount[group] = before[mesh.getGroupStart(group) + mesh.getGroupCount(group)] - pieceStart[group];
        }
        return new MeshSlot(mesh.key(), segment, mesh.getQuadCount(), mesh.occlusion().length, mesh.colors().length,
                mesh.groupStart(), mesh.groupCount(), mesh.groupSolid(), pieceStart, pieceCount,
                QuadPieces.entries(before, mesh.getQuadCount()));
    }

    public MeshSlot at(int segment) {
        return new MeshSlot(key, segment, quadCount, occlusion, colorCount, groupStart, groupCount, groupSolid, pieceStart,
                pieceCount, piecesBefore);
    }

    public int getSlotCount() {
        return quadCount + occlusion + colorCount;
    }

    public boolean isOccluded() {
        return occlusion > 0;
    }

    public boolean isInnerOccluded() {
        return occlusion > OcclusionWord.slotCount(quadCount);
    }

    public int getBaseQuad() {
        return segment * ArenaAllocator.QUADS_PER_SEGMENT;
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

    public int getPieceStart(int group) {
        return pieceStart[group];
    }

    public int getPieceCount(int group) {
        return pieceCount[group];
    }

    public int getPiecesBefore(int entry) {
        return entry < piecesBefore.length ? piecesBefore[entry] : 0;
    }

    public void bounds(CellFrame frame, float[] target) {
        int sideBlocks = DetailLevel.blocksPerCell(CellKey.level(key));

        target[MIN_X] = CellFrame.originXOf(key);
        target[MIN_Y] = frame.originYOf(key);
        target[MIN_Z] = CellFrame.originZOf(key);
        target[MAX_X] = target[MIN_X] + sideBlocks;
        target[MAX_Y] = target[MIN_Y] + sideBlocks;
        target[MAX_Z] = target[MIN_Z] + sideBlocks;
    }
}
