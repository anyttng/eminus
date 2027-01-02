package com.eminus.session;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import com.eminus.Eminus;
import com.eminus.beam.BeamSet;
import com.eminus.cell.CellFrame;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.cache.CellCache;
import com.eminus.cell.cache.CellHandle;
import com.eminus.cell.state.BuriedVoxels;
import com.eminus.cell.state.Dictionary;
import com.eminus.cell.state.StateTable;
import com.eminus.ingest.IngestService;
import com.eminus.ingest.SectionConverter;
import com.eminus.ingest.merge.CellChangeListener;
import com.eminus.ingest.merge.CellMerger;
import com.eminus.ingest.pyramid.SectionPyramid;
import com.eminus.store.CellStore;
import com.eminus.store.EmptyCellStore;
import com.eminus.store.SaveService;
import com.eminus.store.SqliteCellStore;
import com.eminus.work.WorkService;

import com.uber.nullaway.annotations.Initializer;

public final class DimensionRuntime {
    private static final String DROP_GRACE_PROPERTY = "eminus.store.dropGraceHours";
    private static final int DROP_GRACE_HOURS = 2;

    private final WorldIdentity identity;
    private final Path folder;
    private final CellFrame frame;
    private final int lowestStoredLevel;

    private volatile CellChangeListener changes;
    private CellStore store;
    private int ingestLevel;
    private boolean isStoreUpgraded;
    private SaveService saves;
    private CellCache cells;
    private ColumnCoverage coverage;
    private StateTable states;
    private Dictionary<String> biomes;
    private CellMerger merger;
    private IngestService ingest;
    private BeamSet beams;
    private int referenceCount;
    private long idleSinceMillis;
    private boolean isClosed;

    DimensionRuntime(WorldIdentity identity, Path folder, CellFrame frame, int lowestStoredLevel) {
        this.identity = identity;
        this.folder = folder;
        this.frame = frame;
        this.lowestStoredLevel = lowestStoredLevel;
    }

    public WorldIdentity getIdentity() {
        return identity;
    }

    public Path getFolder() {
        return folder;
    }

    public CellFrame getFrame() {
        return frame;
    }

    public int getLowestStoredLevel() {
        return lowestStoredLevel;
    }

    public boolean isStoreUpgraded() {
        return isStoreUpgraded;
    }

    public CellCache getCells() {
        return cells;
    }

    public ColumnCoverage getCoverage() {
        return coverage;
    }

    public StateTable getStates() {
        return states;
    }

    public Dictionary<String> getBiomes() {
        return biomes;
    }

    public CellMerger getMerger() {
        return merger;
    }

    public IngestService getIngest() {
        return ingest;
    }

    public BeamSet getBeams() {
        return beams;
    }

    public boolean isClosed() {
        return isClosed;
    }

    // A listener that takes the handle replaces the one that releases it, so a cell reaches exactly one owner.
    public void listenTo(CellChangeListener listener) {
        changes = listener;
    }

    public void stopListening() {
        changes = (handle, faceMask, edgeMask, occupancy, sequence) -> cells.release(handle);
    }

    void createFolder() {
        try {
            Files.createDirectories(folder);
        } catch (IOException failure) {
            Eminus.LOGGER.error("Could not create the store folder {}.", folder, failure);
        }
    }

    @Initializer
    void openStore(LongSupplier clock) {
        long dropGraceMillis = TimeUnit.HOURS.toMillis(Integer.getInteger(DROP_GRACE_PROPERTY, DROP_GRACE_HOURS));
        try {
            SqliteCellStore opened = SqliteCellStore.open(folder, lowestStoredLevel, dropGraceMillis, clock);
            store = opened;
            ingestLevel = opened.getHeldLevel();
            isStoreUpgraded = opened.isUpgraded();
        } catch (RuntimeException failure) {
            store = EmptyCellStore.INSTANCE;
            ingestLevel = lowestStoredLevel;
            Eminus.LOGGER.error("Could not open the cell store in {}; {} runs without one.",
                    folder, identity.dimension(), failure);
        }
    }

    @Initializer
    void openCells(WorkService<Void> saveService, WorkService<SectionPyramid> ingestService, LongSupplier clock) {
        Dictionary<String> stateIds = openDictionary(StateTable.DICTIONARY_NAME);
        Dictionary<String> biomeIds = openDictionary(SectionConverter.DICTIONARY_NAME);

        saves = new SaveService(store, saveService);
        cells = new CellCache(store, saves, clock);
        states = new StateTable(stateIds);
        biomes = biomeIds;
        coverage = openCoverage();
        stopListening();
        Changes forwarded = new Changes();
        merger = new CellMerger(cells, frame, ingestLevel, BuriedVoxels.of(states), forwarded);
        ingest = new IngestService(ingestService, states, biomes, merger, coverage, forwarded);
        beams = openBeams(saveService);
        saveService.enqueue(scratch -> store.maintain());
    }

    private BeamSet openBeams(WorkService<Void> saveService) {
        BeamSet opened = new BeamSet(store, write -> saveService.enqueue(scratch -> write.run()));

        try {
            store.readBeams(opened::load);
        } catch (RuntimeException failure) {
            Eminus.LOGGER.error("Could not read the beams in {}; {} starts with none.", folder,
                    identity.dimension(), failure);
        }

        return opened;
    }

    private ColumnCoverage openCoverage() {
        ColumnCoverage opened = new ColumnCoverage(ingestLevel,
                (chunk, lowestLevel) -> store.putColumn(chunk, lowestLevel));

        try {
            store.readColumns(opened::load);
        } catch (RuntimeException failure) {
            Eminus.LOGGER.error("Could not read the covered columns in {}; {} starts with none.", folder,
                    identity.dimension(), failure);
        }

        return opened;
    }

    private Dictionary<String> openDictionary(String name) {
        Dictionary<String> dictionary = new Dictionary<>((id, value) -> store.putDictionaryEntry(name, id, value));

        try {
            store.readDictionary(name, dictionary::load);
        } catch (RuntimeException failure) {
            Eminus.LOGGER.error("Could not read the {} dictionary in {}; {} runs without a store rather than "
                    + "reassigning ids over the cells already there.", name, folder, identity.dimension(), failure);
            closeStore();
            store = EmptyCellStore.INSTANCE;
        }

        return dictionary;
    }

    void acquire() {
        referenceCount++;
    }

    void release(long now) {
        if (referenceCount == 0) {
            throw new IllegalStateException("Dimension runtime " + identity.dimension() + " was released more often than acquired.");
        }

        referenceCount--;
        if (referenceCount == 0) {
            idleSinceMillis = now;
        }
    }

    void close() {
        if (isClosed) {
            return;
        }

        isClosed = true;
        ingest.stop();
        saves.flush();
        if (!cells.tryFlush()) {
            store.leaveUnclean();
        }

        beams.flush();
        closeStore();
    }

    private void closeStore() {
        try {
            store.close();
        } catch (RuntimeException failure) {
            Eminus.LOGGER.error("Could not close the cell store in {}.", folder, failure);
        }
    }

    int getReferenceCount() {
        return referenceCount;
    }

    private final class Changes implements CellChangeListener {
        @Override
        public void changed(CellHandle handle, int faceMask, int edgeMask, int occupancy, long sequence) {
            changes.changed(handle, faceMask, edgeMask, occupancy, sequence);
        }

        @Override
        public void covered(int chunkX, int chunkZ) {
            changes.covered(chunkX, chunkZ);
        }
    }

    long getIdleSinceMillis() {
        return idleSinceMillis;
    }
}
