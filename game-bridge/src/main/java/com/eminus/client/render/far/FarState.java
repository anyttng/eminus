package com.eminus.client.render.far;

import com.eminus.client.render.arena.ArenaState;
import com.eminus.render.tree.TreeState;

public record FarState(String dimension, ArenaState arena, TreeState tree, int ingestQueued,
        int pendingBlockChangeCount) {

    public boolean isSettled() {
        return tree.isSettled() && ingestQueued == 0;
    }
}
