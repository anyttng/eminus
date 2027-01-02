package com.eminus.render.tree;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.eminus.cell.cache.CellHandle;
import com.eminus.mesh.output.CellMesh;
import com.eminus.render.tree.output.TreeState;

public sealed interface TreeMessage {
    record CellChanged(CellHandle handle, int faceMask, int edgeMask, int occupancy, long sequence)
            implements TreeMessage {
    }

    record CellMeshed(CellMesh mesh, long request) implements TreeMessage {
    }

    record ModelsCovered(int count) implements TreeMessage {
    }

    record CellFailed(long key, long request) implements TreeMessage {
    }

    record CellRefused(long key, long request, boolean isKept) implements TreeMessage {
    }

    record ColumnCovered(int chunkX, int chunkZ) implements TreeMessage {
    }

    record FrameReady() implements TreeMessage {
    }

    record Resize(int capacity) implements TreeMessage {
    }

    record Describe(List<long[]> rows, CompletableFuture<List<long[]>> answer) implements TreeMessage {
    }

    record Snapshot(CompletableFuture<TreeState> answer) implements TreeMessage {
    }

    record Churn(CompletableFuture<Map<String, Long>> answer) implements TreeMessage {
    }
}
