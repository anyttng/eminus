package com.eminus.render.tree.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.eminus.render.far.client.FarRenderer;
import com.eminus.session.client.ClientSession;

import org.jspecify.annotations.Nullable;

public final class TreeReading {
    public static @Nullable CompletableFuture<List<long[]>> start(int blockX, int blockY, int blockZ) {
        FarRenderer renderer = ClientSession.getRenderer();
        return renderer == null ? null : renderer.describe(blockX, blockY, blockZ);
    }

    public static @Nullable CompletableFuture<Map<String, Long>> churn() {
        FarRenderer renderer = ClientSession.getRenderer();
        return renderer == null ? null : renderer.getChurn();
    }

    private TreeReading() {
    }
}
