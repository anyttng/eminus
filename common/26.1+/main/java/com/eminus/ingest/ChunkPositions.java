package com.eminus.ingest;

import net.minecraft.world.level.ChunkPos;

public final class ChunkPositions {
    public static int chunkX(ChunkPos pos) {
        return pos.x();
    }

    public static int chunkZ(ChunkPos pos) {
        return pos.z();
    }

    public static long pack(int chunkX, int chunkZ) {
        return ChunkPos.pack(chunkX, chunkZ);
    }

    private ChunkPositions() {
    }
}
