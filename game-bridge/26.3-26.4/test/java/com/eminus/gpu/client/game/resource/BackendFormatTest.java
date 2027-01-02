package com.eminus.gpu.client.game.resource;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.eminus.render.backend.client.BackendCheck;

import com.mojang.renderpearl.api.GpuFormat;

import org.junit.jupiter.api.Test;

class BackendFormatTest {
    @Test
    void theProbedDepthFormatHasNoStencilAspect() {
        GpuFormat depth = GameTypes.format(BackendCheck.DEPTH_FORMAT);
        assertFalse(depth.hasStencilAspect(), depth.name());
    }
}
