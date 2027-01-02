package com.eminus.render.tree.request;

import com.eminus.cell.cache.CellHandle;

import org.jspecify.annotations.Nullable;

public interface TreeBuilds {
    // The handle arrives with as many references as the build has to release.
    void build(long key, @Nullable CellHandle handle, int referenceCount, long request, float priority,
            boolean isFirstMesh, long waitingSinceNanos, boolean isDrawnByGame);

    void release(CellHandle handle, int referenceCount);

    int getBacklog();

    void leadBuild(long key, long request);

    void urgent(boolean isUrgent);
}
