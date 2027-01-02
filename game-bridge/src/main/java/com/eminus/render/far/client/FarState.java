package com.eminus.render.far.client;

import com.eminus.render.arena.client.ArenaState;
import com.eminus.render.tree.output.TreeState;

public record FarState(String dimension, ArenaState arena, TreeState tree, int ingestQueued,
        int pendingBlockChangeCount) {

    public boolean isSettled() {
        return tree.isSettled() && ingestQueued == 0;
    }
}
