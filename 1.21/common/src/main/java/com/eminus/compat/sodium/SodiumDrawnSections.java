package com.eminus.compat.sodium;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import com.eminus.compat.iris.IrisShaderPack;
import com.eminus.handoff.DrawnReach;

import net.minecraft.core.SectionPos;

public final class SodiumDrawnSections {
    private static final LongOpenHashSet VISITED = new LongOpenHashSet();

    private static DrawnReach pending = DrawnReach.SearchDistance.NONE;
    private static DrawnReach published = DrawnReach.SearchDistance.NONE;

    public static void traversal(int cameraX, int cameraY, int cameraZ, float fracX, float fracY, float fracZ,
            float searchDistanceBlocks) {
        if (!IrisShaderPack.isRenderingShadowPass()) {
            pending = new DrawnReach.SearchDistance(cameraX, cameraY, cameraZ, fracX, fracY, fracZ,
                    searchDistanceBlocks, false);
        }
    }

    public static void visited(int sectionX, int sectionY, int sectionZ, boolean isBuilt) {
        if (isBuilt) {
            VISITED.add(SectionPos.asLong(sectionX, sectionY, sectionZ));
        }
    }

    public static void removed(int sectionX, int sectionY, int sectionZ) {
        VISITED.remove(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    public static void reset() {
        VISITED.clear();
        pending = DrawnReach.SearchDistance.NONE;
        published = DrawnReach.SearchDistance.NONE;
    }

    public static void publish() {
        if (IrisShaderPack.isRenderingShadowPass()) {
            return;
        }

        published = pending;
    }

    public static boolean isDrawn(int sectionX, int sectionY, int sectionZ) {
        return VISITED.contains(SectionPos.asLong(sectionX, sectionY, sectionZ))
                && published.isCovering(sectionX, sectionY, sectionZ);
    }

    public static DrawnReach getReach() {
        return published;
    }

    private SodiumDrawnSections() {
    }
}
