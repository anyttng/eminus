package com.eminus.render.far.client;

import java.util.function.Supplier;

import com.eminus.cell.cache.CellHandle;
import com.eminus.mesh.MeshService;
import com.eminus.render.tree.request.TreeBuilds;

import org.jspecify.annotations.Nullable;

final class FarBuilds implements TreeBuilds {
    private final Supplier<MeshService> meshes;

    FarBuilds(Supplier<MeshService> meshes) {
        this.meshes = meshes;
    }

    @Override
    public void build(long key, @Nullable CellHandle handle, int referenceCount, long request, float priority,
            boolean isFirstMesh, long waitingSinceNanos, boolean isDrawnByGame) {
        meshes.get().request(key, handle, referenceCount, request, priority, isFirstMesh, waitingSinceNanos,
                isDrawnByGame);
    }

    @Override
    public void release(CellHandle handle, int referenceCount) {
        meshes.get().release(handle, referenceCount);
    }

    @Override
    public int getBacklog() {
        return meshes.get().getBacklog();
    }

    @Override
    public void leadBuild(long key, long request) {
        meshes.get().leadBuild(key, request);
    }

    @Override
    public void urgent(boolean isUrgent) {
        meshes.get().urgent(isUrgent);
    }
}
