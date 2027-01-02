package com.eminus.mesh.output;

import com.eminus.mesh.quad.Quad;

public final class QuadPieces {
    public static final int QUADS_PER_ENTRY = 8;
    public static final int MAX_ENTRIES = Math.ceilDiv(MeshBuffer.MAX_QUADS, QUADS_PER_ENTRY);
    public static final int SEARCH_STEP_COUNT = Integer.SIZE - Integer.numberOfLeadingZeros(MAX_ENTRIES - 1);

    private QuadPieces() {
    }

    public static int of(long quad) {
        return Quad.widthVoxels(quad) * Quad.heightVoxels(quad);
    }

    public static int[] before(long[] quadCount, int count) {
        int[] before = new int[count + 1];
        for (int quad = 0; quad < count; quad++) {
            before[quad + 1] = before[quad] + of(quadCount[quad]);
        }
        return before;
    }

    public static int[] entries(int[] before, int quadCount) {
        int[] entries = new int[Math.ceilDiv(quadCount, QUADS_PER_ENTRY)];
        for (int entry = 0; entry < entries.length; entry++) {
            entries[entry] = before[entry * QUADS_PER_ENTRY];
        }
        return entries;
    }
}
