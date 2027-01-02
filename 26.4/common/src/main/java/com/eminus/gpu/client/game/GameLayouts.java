package com.eminus.gpu.client.game;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import com.eminus.gpu.Format;
import com.eminus.gpu.client.game.resource.GameTypes;

import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import org.jspecify.annotations.Nullable;

final class GameLayouts {
    private static final String NAME = "eminus";
    private static final int COLOR_COUNT = 1;
    private static final Map<Key, RenderPassLayout> LAYOUTS = new ConcurrentHashMap<>();

    private GameLayouts() {
    }

    private record Key(@Nullable Format color, @Nullable Format depth) {
    }

    static RenderPassLayout of(@Nullable Format color, @Nullable Format depth) {
        if (color == null && depth == null) {
            throw new IllegalArgumentException("A render pass layout needs a color or a depth attachment");
        }
        return LAYOUTS.computeIfAbsent(new Key(color, depth), GameLayouts::create);
    }

    private static RenderPassLayout create(Key key) {
        if (key.color() == null) {
            return RenderPassLayout.simple(NAME, GameTypes.format(Objects.requireNonNull(key.depth())));
        }
        return key.depth() == null
                ? RenderPassLayout.simple(NAME, GameTypes.format(key.color()), COLOR_COUNT)
                : RenderPassLayout.simple(NAME, GameTypes.format(key.color()), COLOR_COUNT,
                        GameTypes.format(key.depth()));
    }
}
