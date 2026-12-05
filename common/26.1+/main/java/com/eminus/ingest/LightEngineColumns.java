package com.eminus.ingest;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.lighting.LevelLightEngine;

final class LightEngineColumns {
    static boolean isLightOn(LevelLightEngine light, int chunkX, int chunkZ) {
        return light.lightOnInColumn(SectionPos.getZeroNode(chunkX, chunkZ));
    }

    private LightEngineColumns() {
    }
}
