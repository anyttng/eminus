package com.eminus.handoff;

public final class NearField {
    public static final NearField NONE = new NearField(0, 0, 0, new long[0], DrawnReach.SearchDistance.NONE);

    private static final int CHUNK_SHIFT = Integer.numberOfTrailingZeros(NearSections.SECTION_BLOCKS);
    private static final int WORD_SHIFT = Integer.numberOfTrailingZeros(Long.SIZE);
    private static final int WORD_MASK = Long.SIZE - 1;

    private final int minChunkX;
    private final int minChunkZ;
    private final int sideChunks;
    private final long[] held;
    private final DrawnReach reach;

    private NearField(int minChunkX, int minChunkZ, int sideChunks, long[] held, DrawnReach reach) {
        this.minChunkX = minChunkX;
        this.minChunkZ = minChunkZ;
        this.sideChunks = sideChunks;
        this.held = held;
        this.reach = reach;
    }

    public static NearField of(int centerChunkX, int centerChunkZ, int radiusChunks, ChunkQuery query,
            DrawnReach reach) {
        int sideChunks = 2 * radiusChunks + 1;
        int minChunkX = centerChunkX - radiusChunks;
        int minChunkZ = centerChunkZ - radiusChunks;
        long[] held = new long[Math.ceilDiv(sideChunks * sideChunks, Long.SIZE)];
        for (int dz = 0; dz < sideChunks; dz++) {
            for (int dx = 0; dx < sideChunks; dx++) {
                if (query.isHeld(minChunkX + dx, minChunkZ + dz)) {
                    int index = dz * sideChunks + dx;
                    held[index >>> WORD_SHIFT] |= 1L << (index & WORD_MASK);
                }
            }
        }

        return new NearField(minChunkX, minChunkZ, sideChunks, held, reach);
    }

    public boolean isDrawing(int minBlockX, int minBlockY, int minBlockZ, int sideBlocks) {
        int fromX = minBlockX >> CHUNK_SHIFT;
        int fromY = minBlockY >> CHUNK_SHIFT;
        int fromZ = minBlockZ >> CHUNK_SHIFT;
        int toX = (minBlockX + sideBlocks - 1) >> CHUNK_SHIFT;
        int toY = (minBlockY + sideBlocks - 1) >> CHUNK_SHIFT;
        int toZ = (minBlockZ + sideBlocks - 1) >> CHUNK_SHIFT;
        return isReaching(fromX, fromY, fromZ, toX, toY, toZ) && isHolding(fromX, fromZ, toX, toZ);
    }

    private boolean isReaching(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        return reach.isCovering(fromX, fromY, fromZ) && reach.isCovering(toX, fromY, fromZ)
                && reach.isCovering(fromX, toY, fromZ) && reach.isCovering(toX, toY, fromZ)
                && reach.isCovering(fromX, fromY, toZ) && reach.isCovering(toX, fromY, toZ)
                && reach.isCovering(fromX, toY, toZ) && reach.isCovering(toX, toY, toZ);
    }

    private boolean isHolding(int fromX, int fromZ, int toX, int toZ) {
        if (fromX < minChunkX || fromZ < minChunkZ || toX >= minChunkX + sideChunks || toZ >= minChunkZ + sideChunks) {
            return false;
        }

        for (int chunkZ = fromZ; chunkZ <= toZ; chunkZ++) {
            for (int chunkX = fromX; chunkX <= toX; chunkX++) {
                int index = (chunkZ - minChunkZ) * sideChunks + chunkX - minChunkX;
                if ((held[index >>> WORD_SHIFT] & 1L << (index & WORD_MASK)) == 0L) {
                    return false;
                }
            }
        }

        return true;
    }

    @FunctionalInterface
    public interface ChunkQuery {
        boolean isHeld(int chunkX, int chunkZ);
    }
}
