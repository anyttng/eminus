package com.eminus.session.client;

import com.eminus.mixin.accessor.BiomeManagerAccessor;

import net.minecraft.client.multiplayer.ClientLevel;

final class GameSeed {
    static long of(ClientLevel level) {
        return ((BiomeManagerAccessor) level.getBiomeManager()).eminus$biomeZoomSeed();
    }

    private GameSeed() {
    }
}
