package com.eminus.render.tree.node;

import java.util.List;

import com.eminus.cell.CellKey;
import com.eminus.mesh.output.MeshSummary;

public final class NodeRow {
    public static final int LEVEL = 0;
    public static final int CELL_X = 1;
    public static final int CELL_Y = 2;
    public static final int CELL_Z = 3;
    public static final int SLOT_PRESENT = 4;
    public static final int SLOT_QUADS = 5;
    public static final int SLOT_SEGMENT = 6;
    public static final int NODE_PRESENT = 7;
    public static final int MESHED = 8;
    public static final int MESH_QUADS = 9;
    public static final int OCCUPANCY = 10;
    public static final int BUILDING = 11;
    public static final int REQUESTED = 12;
    public static final int CHILDREN_READY = 13;
    public static final int LAST_SEEN = 14;
    public static final int WALKS = 15;
    public static final int MISSING_COLUMNS = 16;
    public static final int STALE = 17;
    public static final int FIELD_COUNT = 18;

    private NodeRow() {
    }

    public static List<long[]> describe(NodeTable nodes, List<long[]> rows, long walkCount) {
        for (long[] row : rows) {
            TreeNode node = nodes.get(CellKey.pack((int) row[LEVEL], (int) row[CELL_X], (int) row[CELL_Y],
                    (int) row[CELL_Z]));
            MeshSummary mesh = node == null ? null : node.getMesh();
            row[NODE_PRESENT] = node == null ? 0 : 1;
            row[MESHED] = mesh == null ? 0 : 1;
            row[MESH_QUADS] = mesh == null ? 0 : mesh.quadCount();
            row[OCCUPANCY] = node == null ? 0 : node.getOccupancy();
            row[BUILDING] = node != null && node.isBuilding() ? 1 : 0;
            row[REQUESTED] = node == null ? 0 : node.getRequestedOctants();
            row[CHILDREN_READY] = node != null && node.areChildrenReady() ? 1 : 0;
            row[LAST_SEEN] = node == null ? 0 : node.getLastSeen();
            row[WALKS] = walkCount;
            row[MISSING_COLUMNS] = mesh != null && mesh.hasMissingColumns() ? 1 : 0;
            row[STALE] = node != null && node.isStale() ? 1 : 0;
        }

        return rows;
    }
}
