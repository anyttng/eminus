package com.eminus.handoff;

import java.util.Arrays;

public final class NearSections {
    public static final int SECTION_BLOCKS = 16;
    public static final int BITS_PER_TEXEL = Integer.SIZE;
    public static final int TEXEL_SHIFT = Integer.numberOfTrailingZeros(BITS_PER_TEXEL);
    public static final int OUTSIDE = -1;

    private static final int BIT_MASK = BITS_PER_TEXEL - 1;
    private static final int SECTION_SHIFT = Integer.numberOfTrailingZeros(SECTION_BLOCKS);
    private static final int VIEW_DISTANCE_SLACK_CHUNKS = 1;

    private int originX;
    private int originY;
    private int originZ;
    private int sideSections;
    private int heightSections;
    private int texelCount;
    private int queriedCount;
    private int builtCount;
    private int[] owned = new int[0];
    private int[] asked = new int[0];

    public static int section(int block) {
        return block >> SECTION_SHIFT;
    }

    // Repeats ChunkTrackingView.isInViewDistance and SectionOcclusionGraph's vertical cut, which vanilla keeps out of reach.
    public static boolean isInVanillaViewDistance(int cameraSectionX, int cameraSectionY, int cameraSectionZ,
            int viewDistanceChunks, int sectionX, int sectionY, int sectionZ) {
        long dx = Math.max(0, Math.abs(sectionX - cameraSectionX) - VIEW_DISTANCE_SLACK_CHUNKS);
        long dz = Math.max(0, Math.abs(sectionZ - cameraSectionZ) - VIEW_DISTANCE_SLACK_CHUNKS);
        return dx * dx + dz * dz < (long) viewDistanceChunks * viewDistanceChunks
                && Math.abs(sectionY - cameraSectionY) <= viewDistanceChunks;
    }

    public void reset(int centerSectionX, int centerSectionZ, int radiusSections, int minSectionY, int sectionCount) {
        sideSections = 2 * radiusSections + 1;
        heightSections = sectionCount;
        originX = centerSectionX - radiusSections;
        originY = minSectionY;
        originZ = centerSectionZ - radiusSections;
        texelCount = Math.ceilDiv(sideSections * sideSections * heightSections, BITS_PER_TEXEL);
        queriedCount = 0;
        builtCount = 0;

        if (owned.length < texelCount) {
            owned = new int[texelCount];
            asked = new int[texelCount];
        } else {
            Arrays.fill(owned, 0, texelCount, 0);
            Arrays.fill(asked, 0, texelCount, 0);
        }
    }

    public int index(int sectionX, int sectionY, int sectionZ) {
        int dx = sectionX - originX;
        int dy = sectionY - originY;
        int dz = sectionZ - originZ;
        if (dx < 0 || dx >= sideSections || dy < 0 || dy >= heightSections || dz < 0 || dz >= sideSections) {
            return OUTSIDE;
        }

        return (dz * sideSections + dx) * heightSections + dy;
    }

    public boolean isContaining(int sectionX, int sectionY, int sectionZ) {
        return index(sectionX, sectionY, sectionZ) != OUTSIDE;
    }

    public boolean isOwned(int sectionX, int sectionY, int sectionZ) {
        int index = index(sectionX, sectionY, sectionZ);
        return index != OUTSIDE && (owned[index >>> TEXEL_SHIFT] & bit(index)) != 0;
    }

    public void queryBlocks(int minBlockX, int minBlockY, int minBlockZ, int endBlockX, int endBlockY, int endBlockZ,
            SectionQuery query) {
        int fromX = Math.max(section(minBlockX), originX);
        int fromY = Math.max(section(minBlockY), originY);
        int fromZ = Math.max(section(minBlockZ), originZ);
        int toX = Math.min(section(endBlockX - 1), originX + sideSections - 1);
        int toY = Math.min(section(endBlockY - 1), originY + heightSections - 1);
        int toZ = Math.min(section(endBlockZ - 1), originZ + sideSections - 1);

        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                for (int y = fromY; y <= toY; y++) {
                    ask(x, y, z, query);
                }
            }
        }
    }

    public int originBlockX() {
        return originX * SECTION_BLOCKS;
    }

    public int originBlockY() {
        return originY * SECTION_BLOCKS;
    }

    public int originBlockZ() {
        return originZ * SECTION_BLOCKS;
    }

    public int getSideSections() {
        return sideSections;
    }

    public int getHeightSections() {
        return heightSections;
    }

    public int getTexelCount() {
        return texelCount;
    }

    public int getQueriedCount() {
        return queriedCount;
    }

    public int getBuiltCount() {
        return builtCount;
    }

    public int[] getOwned() {
        return owned;
    }

    private void ask(int x, int y, int z, SectionQuery query) {
        int index = index(x, y, z);
        int texel = index >>> TEXEL_SHIFT;
        int bit = bit(index);
        if ((asked[texel] & bit) != 0) {
            return;
        }

        asked[texel] |= bit;
        queriedCount++;
        if (query.isBuilt(x, y, z)) {
            owned[texel] |= bit;
            builtCount++;
        }
    }

    private static int bit(int index) {
        return 1 << (index & BIT_MASK);
    }

    @FunctionalInterface
    public interface SectionQuery {
        boolean isBuilt(int sectionX, int sectionY, int sectionZ);
    }
}
