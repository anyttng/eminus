package com.eminus.render.tree.view;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.handoff.NearField;

public final class NearFieldCells {
    public static boolean isDrawing(NearField field, CellFrame frame, long key) {
        return field.isDrawing(CellFrame.originXOf(key), frame.originYOf(key), CellFrame.originZOf(key),
                DetailLevel.blocksPerCell(CellKey.level(key)));
    }

    private NearFieldCells() {
    }
}
