package com.eminus.cell;

public final class VoxelEntry {
    public static final int AIR_STATE_ID = 0;
    public static final int UNKNOWN_BIOME = 0xFFFF;
    public static final int KEPT_BIOME = UNKNOWN_BIOME - 1;
    public static final int MAX_BIOME_ID = KEPT_BIOME - 1;
    public static final int MAX_LIGHT = 15;
    public static final int NO_GAPS = 0;
    public static final int NIBBLE_BITS = 4;
    public static final int BLOCK_LIGHT_SHIFT = 0;
    public static final int SKY_LIGHT_SHIFT = NIBBLE_BITS;
    public static final int LOW_GAP_SHIFT = 0;
    public static final int HIGH_GAP_SHIFT = NIBBLE_BITS;

    private static final int BIOME_SHIFT = 32;
    private static final int LIGHT_SHIFT = 48;
    private static final int GAPS_SHIFT = 56;
    private static final long STATE_MASK = 0xFFFF_FFFFL;
    private static final long BIOME_MASK = 0xFFFFL;
    private static final long LIGHT_MASK = 0xFFL;
    private static final long GAPS_MASK = 0xFFL;
    private static final int NIBBLE_MASK = (1 << NIBBLE_BITS) - 1;

    public static final long AIR = pack(AIR_STATE_ID, UNKNOWN_BIOME, light(MAX_LIGHT, 0));

    public static long pack(int stateId, int biomeId, int light) {
        return (stateId & STATE_MASK)
                | ((biomeId & BIOME_MASK) << BIOME_SHIFT)
                | ((light & LIGHT_MASK) << LIGHT_SHIFT);
    }

    public static int light(int skyLight, int blockLight) {
        return ((skyLight & NIBBLE_MASK) << SKY_LIGHT_SHIFT) | ((blockLight & NIBBLE_MASK) << BLOCK_LIGHT_SHIFT);
    }

    public static int state(long entry) {
        return (int) (entry & STATE_MASK);
    }

    public static long withState(long entry, int stateId) {
        return (entry & ~STATE_MASK) | (stateId & STATE_MASK);
    }

    public static int biome(long entry) {
        return (int) ((entry >>> BIOME_SHIFT) & BIOME_MASK);
    }

    public static long withBiome(long entry, int biomeId) {
        return (entry & ~(BIOME_MASK << BIOME_SHIFT)) | ((biomeId & BIOME_MASK) << BIOME_SHIFT);
    }

    public static boolean hasBiome(long entry) {
        return biome(entry) != UNKNOWN_BIOME;
    }

    public static int light(long entry) {
        return (int) ((entry >>> LIGHT_SHIFT) & LIGHT_MASK);
    }

    public static long withLight(long entry, int light) {
        return (entry & ~(LIGHT_MASK << LIGHT_SHIFT)) | ((light & LIGHT_MASK) << LIGHT_SHIFT);
    }

    public static int skyLight(long entry) {
        return skyLightOf(light(entry));
    }

    public static int skyLightOf(int light) {
        return (light >>> SKY_LIGHT_SHIFT) & NIBBLE_MASK;
    }

    public static int blockLight(long entry) {
        return blockLightOf(light(entry));
    }

    public static int blockLightOf(int light) {
        return (light >>> BLOCK_LIGHT_SHIFT) & NIBBLE_MASK;
    }

    public static int gaps(long entry) {
        return (int) ((entry >>> GAPS_SHIFT) & GAPS_MASK);
    }

    public static int lowGapBlocks(long entry) {
        return lowGapOf(gaps(entry));
    }

    public static int highGapBlocks(long entry) {
        return highGapOf(gaps(entry));
    }

    public static int lowGapOf(int gaps) {
        return (gaps >>> LOW_GAP_SHIFT) & NIBBLE_MASK;
    }

    public static int highGapOf(int gaps) {
        return (gaps >>> HIGH_GAP_SHIFT) & NIBBLE_MASK;
    }

    public static long withGaps(long entry, int lowGapBlocks, int highGapBlocks) {
        long gaps = ((long) (highGapBlocks & NIBBLE_MASK) << HIGH_GAP_SHIFT) | ((lowGapBlocks & NIBBLE_MASK) << LOW_GAP_SHIFT);
        return (entry & ~(GAPS_MASK << GAPS_SHIFT)) | (gaps << GAPS_SHIFT);
    }

    public static boolean isAir(long entry) {
        return state(entry) == AIR_STATE_ID;
    }

    public static boolean isOpenSky(long entry) {
        return isAir(entry) && light(entry) == light(AIR);
    }

    private VoxelEntry() {
    }
}
