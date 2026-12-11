package com.eminus.client.session;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.BiomeManager;

final class GameSeed {
    private static final long NOT_SENT = 0L;

    static long of(ClientLevel level) {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        ServerLevel saved = server == null ? null : server.getLevel(level.dimension());
        return saved == null ? NOT_SENT : BiomeManager.obfuscateSeed(saved.getSeed());
    }

    private GameSeed() {
    }
}
