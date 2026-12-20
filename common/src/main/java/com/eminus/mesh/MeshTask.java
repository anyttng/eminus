package com.eminus.mesh;

import com.eminus.cell.CellKey;
import com.eminus.cell.cache.CellHandle;

import org.jspecify.annotations.Nullable;

public record MeshTask(long key, boolean isRetried, @Nullable CellHandle held, int referenceCount, long request,
        float priority, boolean isFirstMesh, long waitingSinceNanos, boolean isDrawnByGame) {
    public static final long NO_REQUEST = 0L;
    public static final float LOWEST_PRIORITY = 0.0F;

    private static final int NO_REFERENCES = 0;

    public static MeshTask fresh(long key) {
        return new MeshTask(key, false, null, NO_REFERENCES, NO_REQUEST, LOWEST_PRIORITY, true, System.nanoTime(),
                false);
    }

    public static MeshTask carrying(long key, @Nullable CellHandle held, int referenceCount, long request,
            float priority, boolean isFirstMesh, long waitingSinceNanos, boolean isDrawnByGame) {
        return new MeshTask(key, false, held, referenceCount, request, priority, isFirstMesh, waitingSinceNanos,
                isDrawnByGame);
    }

    public int level() {
        return CellKey.level(key);
    }

    public MeshTask retry() {
        return new MeshTask(key, true, null, NO_REFERENCES, request, priority, isFirstMesh, waitingSinceNanos,
                isDrawnByGame);
    }
}
