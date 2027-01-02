package com.eminus.mesh;

import com.eminus.mesh.output.CellMesh;

@FunctionalInterface
public interface MeshListener {
    void meshed(CellMesh mesh, long request);

    default void failed(long key, long request) {
    }
}
