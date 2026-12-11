package com.eminus.compat.sodium;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import com.eminus.compat.iris.IrisShaderPack;

import net.minecraft.core.SectionPos;

public final class SodiumDrawnSections {
    private static final LongOpenHashSet VISITED = new LongOpenHashSet();
    private static final LongOpenHashSet DRAWN = new LongOpenHashSet();
    private static final LongOpenHashSet SHADOW_DRAWN = new LongOpenHashSet();

    public static void beginTraversal() {
        VISITED.clear();
    }

    public static void visited(int sectionX, int sectionY, int sectionZ) {
        VISITED.add(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    public static void publish() {
        LongOpenHashSet drawn = IrisShaderPack.isRenderingShadowPass() ? SHADOW_DRAWN : DRAWN;
        drawn.clear();
        drawn.addAll(VISITED);
    }

    public static boolean isDrawn(int sectionX, int sectionY, int sectionZ) {
        return DRAWN.contains(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    public static boolean isShadowDrawn(int sectionX, int sectionY, int sectionZ) {
        return SHADOW_DRAWN.contains(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    private SodiumDrawnSections() {
    }
}
