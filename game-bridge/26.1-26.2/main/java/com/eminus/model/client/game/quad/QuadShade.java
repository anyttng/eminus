package com.eminus.model.client.game.quad;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;

final class QuadShade {
    static Direction face(BakedQuad.MaterialInfo material, Direction face) {
        return material.shade() ? face : Direction.UP;
    }

    private QuadShade() {
    }
}
