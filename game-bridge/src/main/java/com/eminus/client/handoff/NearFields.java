package com.eminus.client.handoff;

import com.eminus.compat.sodium.SodiumDrawnSections;
import com.eminus.compat.sodium.SodiumMixinPlugin;
import com.eminus.handoff.DrawnReach;
import com.eminus.handoff.NearField;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;

public final class NearFields {
    private static final int REACH_MARGIN_CHUNKS = 1;
    private static final boolean IS_SODIUM_PRESENT = SodiumMixinPlugin.isSodiumPresent();

    public static NearField read(ClientLevel level, double eyeX, double eyeY, double eyeZ, int renderDistanceChunks) {
        int sectionX = SectionPos.blockToSectionCoord(Mth.floor(eyeX));
        int sectionY = SectionPos.blockToSectionCoord(Mth.floor(eyeY));
        int sectionZ = SectionPos.blockToSectionCoord(Mth.floor(eyeZ));
        DrawnReach reach = IS_SODIUM_PRESENT ? SodiumDrawnSections.getReach()
                : new DrawnReach.ViewDistance(sectionX, sectionY, sectionZ, renderDistanceChunks);
        ClientChunkCache chunks = level.getChunkSource();
        return NearField.of(sectionX, sectionZ, renderDistanceChunks + REACH_MARGIN_CHUNKS, chunks::hasChunk, reach);
    }

    private NearFields() {
    }
}
