package com.eminus.compat.sodium;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import com.eminus.compat.iris.IrisShaderPack;
import com.eminus.handoff.DrawnReach;

import net.minecraft.core.SectionPos;

public final class SodiumDrawnSections {
    private static final LongOpenHashSet VISITED = new LongOpenHashSet();
    private static final LongOpenHashSet DRAWN = new LongOpenHashSet();
    private static final LongOpenHashSet SHADOW_DRAWN = new LongOpenHashSet();

    private static DrawnReach pendingReach = DrawnReach.SearchDistance.NONE;
    private static DrawnReach publishedReach = DrawnReach.SearchDistance.NONE;

    public static void beginTraversal() {
        VISITED.clear();
    }

    public static void visited(int sectionX, int sectionY, int sectionZ) {
        VISITED.add(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    public static void traversal(int cameraX, int cameraY, int cameraZ, float fracX, float fracY, float fracZ,
            float searchDistanceBlocks) {
        pendingReach = new DrawnReach.SearchDistance(cameraX, cameraY, cameraZ, fracX, fracY, fracZ,
                searchDistanceBlocks, SodiumSphericalFog.isOn());
    }

    public static void resetReach() {
        pendingReach = DrawnReach.SearchDistance.NONE;
        publishedReach = DrawnReach.SearchDistance.NONE;
    }

    public static void publish() {
        boolean isShadow = IrisShaderPack.isRenderingShadowPass();
        LongOpenHashSet drawn = isShadow ? SHADOW_DRAWN : DRAWN;
        drawn.clear();
        drawn.addAll(VISITED);
        if (!isShadow) {
            publishedReach = pendingReach;
        }
    }

    public static DrawnReach getReach() {
        return publishedReach;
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
