package com.eminus.client.gpu.game;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.eminus.gpu.Format;

import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import org.jspecify.annotations.Nullable;

final class GameLayouts {
    private static final String NAME = "eminus";
    private static final int COLOR_COUNT = 1;
    private static final Map<Key, RenderPassLayout> LAYOUTS = new ConcurrentHashMap<>();

    private GameLayouts() {
    }

    private record Key(Format color, @Nullable Format depth) {
    }

    static RenderPassLayout of(Format color, @Nullable Format depth) {
        return LAYOUTS.computeIfAbsent(new Key(color, depth), GameLayouts::create);
    }

    private static RenderPassLayout create(Key key) {
        return key.depth() == null
                ? RenderPassLayout.simple(NAME, GameTypes.format(key.color()), COLOR_COUNT)
                : RenderPassLayout.simple(NAME, GameTypes.format(key.color()), COLOR_COUNT,
                        GameTypes.format(key.depth()));
    }
}
