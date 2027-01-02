package com.eminus.render.tree.output;

import java.util.ArrayList;
import java.util.List;

import com.eminus.mesh.output.CellMesh;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;

import org.jspecify.annotations.Nullable;

// The render list travels with the meshes it draws, so the render thread never lists a mesh it has not uploaded.
public final class TreeBatch {
    private final Long2ObjectLinkedOpenHashMap<CellMesh> meshes = new Long2ObjectLinkedOpenHashMap<>();
    private final LongLinkedOpenHashSet evicted = new LongLinkedOpenHashSet();
    private final Long2LongOpenHashMap requests = new Long2LongOpenHashMap();

    private @Nullable RenderList renderList;
    private @Nullable List<CellMesh> uploadOrder;
    private boolean isRevisionOnly = true;

    // Read once the batch is published, when the tree no longer adds to it.
    public List<CellMesh> meshes() {
        if (uploadOrder == null) {
            uploadOrder = new ArrayList<>(meshes.values());
        }

        return uploadOrder;
    }

    public LongCollection getEvicted() {
        return evicted;
    }

    public @Nullable RenderList getRenderList() {
        return renderList;
    }

    public long getRequest(long key) {
        return requests.get(key);
    }

    public void renderList(RenderList walked, boolean isRevisionWalk) {
        renderList = walked;
        isRevisionOnly &= isRevisionWalk;
    }

    public void add(CellMesh mesh, long request, boolean isRevision) {
        evicted.remove(mesh.key());
        meshes.put(mesh.key(), mesh);
        requests.put(mesh.key(), request);
        isRevisionOnly &= isRevision;
    }

    public void evict(long key) {
        meshes.remove(key);
        requests.remove(key);
        evicted.add(key);
        isRevisionOnly = false;
    }

    public boolean isEmpty() {
        return meshes.isEmpty() && evicted.isEmpty() && renderList == null;
    }

    public boolean isRevisionOnly() {
        return isRevisionOnly;
    }
}
