package com.eminus.render.far.shadow;

import com.eminus.cell.FarDistance;
import com.eminus.render.arena.ArenaDemand;
import com.eminus.settings.LodShadows;
import com.eminus.settings.Settings;

public final class WideShadowReach {
    public static final int NONE = 0;

    private static final int WHOLE_BLOCK_LEVEL = 0;

    private WideShadowReach() {
    }

    public static int blocks(Settings settings, float focalPixels) {
        if (settings.lodShadows() != LodShadows.FAR || settings.lodQuality().storedLevel() != WHOLE_BLOCK_LEVEL) {
            return NONE;
        }

        double endBlocks = ArenaDemand.subdivisionRadiusBlocks(WHOLE_BLOCK_LEVEL + 1, focalPixels,
                settings.detailDistance().getSubdivisionPixels());
        return (int) Math.min(Math.round(endBlocks), FarDistance.cellsToBlocks(settings.farRenderCells()));
    }
}
