package com.eminus.render.tree;

import java.util.ArrayList;
import java.util.List;

import com.eminus.mesh.CellMesh;

final class ModelWaits {
    record Waiting(CellMesh mesh, long request) {
    }

    private final List<Waiting> waiting = new ArrayList<>();
    private int coveredCount = CellMesh.NO_MODELS;

    boolean isCovered(CellMesh mesh) {
        return mesh.neededModelCount() <= coveredCount;
    }

    void park(CellMesh mesh, long request) {
        waiting.add(new Waiting(mesh, request));
    }

    List<Waiting> cover(int count) {
        coveredCount = count;
        List<Waiting> released = new ArrayList<>();
        waiting.removeIf(parked -> {
            if (!isCovered(parked.mesh())) {
                return false;
            }

            released.add(parked);
            return true;
        });
        return released;
    }
}
