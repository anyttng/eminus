package com.eminus.store;

import com.eminus.beam.BeamStore;
import com.eminus.cell.Cell;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.state.Dictionary;

import org.jspecify.annotations.Nullable;

public interface CellStore extends BeamStore, AutoCloseable {
    @Nullable Cell read(long key);

    void write(long key, int occupancy, byte[] record);

    void delete(long key);

    void putDictionaryEntry(String name, int id, String value);

    void readDictionary(String name, Dictionary.Persistence<String> into);

    void putColumn(long chunk, int lowestLevel);

    void readColumns(ColumnCoverage.Loader into);

    void maintain();

    void leaveUnclean();

    @Override
    void close();
}
