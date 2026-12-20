package com.eminus.handoff;

public record NearBox(int minBlockX, int minBlockZ, int endBlockX, int endBlockZ) {
    public static final int MARGIN_BLOCKS = 1;

    public static NearBox around(int centerSectionX, int centerSectionZ, int radiusSections) {
        return new NearBox((centerSectionX - radiusSections) * NearSections.SECTION_BLOCKS,
                (centerSectionZ - radiusSections) * NearSections.SECTION_BLOCKS,
                (centerSectionX + radiusSections + 1) * NearSections.SECTION_BLOCKS,
                (centerSectionZ + radiusSections + 1) * NearSections.SECTION_BLOCKS);
    }

    public boolean isMeeting(int minX, int minZ, int sideBlocks) {
        return minX - MARGIN_BLOCKS < endBlockX && minX + sideBlocks + MARGIN_BLOCKS > minBlockX
                && minZ - MARGIN_BLOCKS < endBlockZ && minZ + sideBlocks + MARGIN_BLOCKS > minBlockZ;
    }
}
