package com.eminus.store;

import com.eminus.cell.Cell;

public final class CellWrites {
    public static void write(CellStore store, Cell cell) {
        store.write(cell.getKey(), cell.getOccupancy(), CellRecord.encode(cell));
    }

    private CellWrites() {
    }
}
