package com.eminus.session;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

import com.eminus.Eminus;
import com.eminus.cell.CellFrame;
import com.eminus.ingest.pyramid.SectionPyramid;
import com.eminus.mesh.pass.MeshScratch;
import com.eminus.work.ShutdownMode;
import com.eminus.work.WorkService;
import com.eminus.work.WorkerPool;

public final class EminusInstance {
    public static final String INGEST_SERVICE = "ingest";
    public static final String SAVE_SERVICE = "save";
    public static final String BUILD_SERVICE = "build";
    public static final String IMPORT_SERVICE = "import";

    public static final int INGEST_WEIGHT = 60;
    public static final int SAVE_WEIGHT = 30;
    public static final int BUILD_WEIGHT = 10;
    public static final int IMPORT_WEIGHT = 10;
    public static final int URGENT_BUILD_WEIGHT = INGEST_WEIGHT;

    private final Path storeBase;
    private final int lowestStoredLevel;
    private final LongSupplier clock;
    private final WorkerPool pool;
    private final WorkService<SectionPyramid> ingest;
    private final WorkService<Void> save;
    private final WorkService<MeshScratch> build;
    private final WorkService<SectionPyramid> imports;
    private final Map<WorldIdentity, DimensionRuntime> runtimes = new HashMap<>();
    private final Set<WorldIdentity> closing = new HashSet<>();
    private final WorldCleaner cleaner = new WorldCleaner(this);

    private boolean isRunning = true;

    private EminusInstance(Path storeBase, int lowestStoredLevel, LongSupplier clock, WorkerPool pool) {
        this.storeBase = storeBase;
        this.lowestStoredLevel = lowestStoredLevel;
        this.clock = clock;
        this.pool = pool;
        ingest = pool.register(INGEST_SERVICE, INGEST_WEIGHT, WorkService.UNLIMITED, SectionPyramid::new);
        save = pool.register(SAVE_SERVICE, SAVE_WEIGHT, WorkService.UNLIMITED, () -> null);
        build = pool.register(BUILD_SERVICE, BUILD_WEIGHT, WorkService.UNLIMITED, MeshScratch::new);
        imports = pool.register(IMPORT_SERVICE, IMPORT_WEIGHT, WorkService.UNLIMITED, SectionPyramid::new);
    }

    public static EminusInstance start(Path storeBase, int threadCount, int lowestStoredLevel, LongSupplier clock) {
        EminusInstance instance =
                new EminusInstance(storeBase, lowestStoredLevel, clock, WorkerPool.start(threadCount));
        instance.cleaner.start();
        Eminus.LOGGER.info("Session started on {} worker threads, store under {}", threadCount, storeBase);
        return instance;
    }

    public Path getStoreBase() {
        return storeBase;
    }

    public WorkService<MeshScratch> build() {
        return build;
    }

    public WorkService<SectionPyramid> getImports() {
        return imports;
    }

    public int getLowestStoredLevel() {
        return lowestStoredLevel;
    }

    public int getWorkerThreadCount() {
        return pool.getSize();
    }

    public synchronized void resizeWorkers(int threadCount) {
        if (!isRunning) {
            throw new IllegalStateException("The session is already stopped.");
        }

        pool.resize(threadCount);
        Eminus.LOGGER.info("Worker pool resized to {} threads", threadCount);
    }

    public synchronized DimensionRuntime acquire(WorldIdentity identity, int minBlockY) {
        while (isRunning && closing.contains(identity)) {
            try {
                wait();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(
                        "Interrupted while waiting for " + identity.dimension() + " to close.");
            }
        }

        if (!isRunning) {
            throw new IllegalStateException("The session is already stopped.");
        }

        DimensionRuntime runtime = runtimes.computeIfAbsent(identity, key -> open(key, minBlockY));
        runtime.acquire();
        return runtime;
    }

    public synchronized void release(DimensionRuntime runtime) {
        runtime.release(clock.getAsLong());
    }

    public void shutdown() {
        synchronized (this) {
            if (!isRunning) {
                return;
            }

            isRunning = false;
        }

        cleaner.stop();
        build.stop(ShutdownMode.DRAIN);
        imports.stop(ShutdownMode.DISCARD);
        ingest.stop(ShutdownMode.DISCARD);
        save.stop(ShutdownMode.INLINE);
        closeRuntimes();
        pool.shutdown();
        Eminus.LOGGER.info("Session stopped");
    }

    void sweepRuntimes() {
        List<DimensionRuntime> open;
        synchronized (this) {
            open = new ArrayList<>(runtimes.values());
        }

        for (DimensionRuntime runtime : open) {
            if (!runtime.isClosed()) {
                runtime.getCells().sweep();
            }
        }
    }

    void closeIdleRuntimes() {
        List<DimensionRuntime> idle = takeIdleRuntimes();

        try {
            for (DimensionRuntime runtime : idle) {
                runtime.close();
                Eminus.LOGGER.info("Dimension runtime closed after idle: {}", runtime.getIdentity().dimension());
                finishClosing(List.of(runtime));
            }
        } finally {
            finishClosing(idle);
        }
    }

    private synchronized List<DimensionRuntime> takeIdleRuntimes() {
        long now = clock.getAsLong();
        List<DimensionRuntime> idle = new ArrayList<>();
        runtimes.values().removeIf(runtime -> {
            if (runtime.getReferenceCount() > 0 || now - runtime.getIdleSinceMillis() < WorldCleaner.IDLE_CLOSE_MILLIS) {
                return false;
            }

            idle.add(runtime);
            closing.add(runtime.getIdentity());
            return true;
        });
        return idle;
    }

    private synchronized void finishClosing(List<DimensionRuntime> closed) {
        closed.forEach(runtime -> closing.remove(runtime.getIdentity()));
        notifyAll();
    }

    synchronized int getRuntimeCount() {
        return runtimes.size();
    }

    private synchronized void closeRuntimes() {
        runtimes.values().forEach(DimensionRuntime::close);
        runtimes.clear();
    }

    private DimensionRuntime open(WorldIdentity identity, int minBlockY) {
        DimensionRuntime runtime = new DimensionRuntime(identity,
                StoreFolders.dimensionFolder(storeBase, identity), new CellFrame(minBlockY), lowestStoredLevel);
        runtime.createFolder();
        runtime.openStore(clock);
        runtime.openCells(save, ingest, clock);
        Eminus.LOGGER.info("Dimension runtime opened for {} at {}", identity.dimension(), runtime.getFolder());
        return runtime;
    }
}
