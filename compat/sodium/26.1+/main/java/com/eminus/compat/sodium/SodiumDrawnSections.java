package com.eminus.compat.sodium;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import com.eminus.compat.iris.IrisShaderPack;

import net.minecraft.core.SectionPos;

public final class SodiumDrawnSections {
    private static final LongOpenHashSet VISITED = new LongOpenHashSet();
    private static final LongOpenHashSet DRAWN = new LongOpenHashSet();

    private static boolean isRecording;

    public static void beginTraversal() {
        isRecording = !IrisShaderPack.isRenderingShadowPass();
        if (isRecording) {
            VISITED.clear();
        }
    }

    public static void visited(int sectionX, int sectionY, int sectionZ) {
        if (isRecording) {
            VISITED.add(SectionPos.asLong(sectionX, sectionY, sectionZ));
        }
    }

    public static void publish() {
        if (IrisShaderPack.isRenderingShadowPass()) {
            return;
        }

        DRAWN.clear();
        DRAWN.addAll(VISITED);
    }

    public static boolean isDrawn(int sectionX, int sectionY, int sectionZ) {
        return DRAWN.contains(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    private SodiumDrawnSections() {
    }
}
