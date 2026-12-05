package com.eminus.client.render.far;

import com.eminus.client.gpu.game.GameGpu;

final class QuadIndexReserve {
    static void reserve(int maxIndexCount) {
        // On 26.2's Vulkan backend a shared index buffer grown inside a pass uploads nothing, and the GUI draws blank.
        GameGpu.reserveQuadIndices(maxIndexCount);
    }

    private QuadIndexReserve() {
    }
}
