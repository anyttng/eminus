package com.eminus.client.session;

import com.eminus.mixin.BiomeManagerAccessor;

import net.minecraft.client.multiplayer.ClientLevel;

final class GameSeed {
    static long of(ClientLevel level) {
        return ((BiomeManagerAccessor) level.getBiomeManager()).eminus$biomeZoomSeed();
    }

    private GameSeed() {
    }
}
