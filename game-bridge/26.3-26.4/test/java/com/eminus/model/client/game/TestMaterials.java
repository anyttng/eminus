package com.eminus.model.client.game;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;

public final class TestMaterials {
    public static BakedQuad.MaterialInfo of(ChunkSectionLayer layer, int tintIndex, int lightEmission) {
        return new BakedQuad.MaterialInfo(null, layer, null, null, null, tintIndex, null, lightEmission);
    }

    private TestMaterials() {
    }
}
