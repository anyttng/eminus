package com.eminus.render.tree.request;

import java.util.ArrayList;
import java.util.List;

import com.eminus.mesh.output.CellMesh;

public final class ModelWaits {
    public record Waiting(CellMesh mesh, long request) {
    }

    private final List<Waiting> waiting = new ArrayList<>();
    private int coveredCount = CellMesh.NO_MODELS;

    public boolean isCovered(CellMesh mesh) {
        return mesh.neededModelCount() <= coveredCount;
    }

    public void park(CellMesh mesh, long request) {
        waiting.add(new Waiting(mesh, request));
    }

    public List<Waiting> cover(int count) {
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
