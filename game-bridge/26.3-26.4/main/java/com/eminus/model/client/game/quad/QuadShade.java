package com.eminus.model.client.game.quad;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;

final class QuadShade {
    static Direction face(BakedQuad.MaterialInfo material, Direction face) {
        Direction shade = material.shadeDirectionOverride();
        return shade == null ? face : shade;
    }

    private QuadShade() {
    }
}
