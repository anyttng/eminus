package com.eminus.store;

import com.eminus.cell.Cell;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.state.Dictionary;

import org.jspecify.annotations.Nullable;

public final class EmptyCellStore implements CellStore {
    public static final EmptyCellStore INSTANCE = new EmptyCellStore();

    private EmptyCellStore() {
    }

    @Override
    public @Nullable Cell read(long key) {
        return null;
    }

    @Override
    public void write(long key, int occupancy, byte[] record) {
    }

    @Override
    public void delete(long key) {
    }

    @Override
    public void putDictionaryEntry(String name, int id, String value) {
    }

    @Override
    public void readDictionary(String name, Dictionary.Persistence<String> into) {
    }

    @Override
    public void putColumn(long chunk, int lowestLevel) {
    }

    @Override
    public void readColumns(ColumnCoverage.Loader into) {
    }

    @Override
    public void putBeam(long pos, byte[] sections) {
    }

    @Override
    public void deleteBeam(long pos) {
    }

    @Override
    public void readBeams(Rows into) {
    }

    @Override
    public void maintain() {
    }

    @Override
    public void leaveUnclean() {
    }

    @Override
    public void close() {
    }
}
