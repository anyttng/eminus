package com.eminus.compat.iris.program;

import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.irisshaders.iris.backend.FramebufferDescription;
import net.irisshaders.iris.backend.PipelineState;
import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.pipeline.transform.WorldShaderTransformer;

import org.jspecify.annotations.Nullable;

final class GameFixedState {
    private static final int NO_VERTEX_STRIDE = 0;

    private GameFixedState() {
    }

    static int getMaxColorAttachments() {
        return RenderSystem.getDevice().getDeviceInfo().limits().maxColorAttachments();
    }

    static List<PipelineState.Attribute> attributesOf(String vertex, Object fixedState) {
        return WorldShaderTransformer.attributes(vertex, ((RenderPipeline) fixedState).getVertexFormatBindings());
    }

    static int zeroBindingOf(Object fixedState) {
        return WorldShaderTransformer.fallbackVertexBinding(((RenderPipeline) fixedState).getVertexFormatBindings());
    }

    static PipelineState pipelineState(FramebufferDescription framebuffer, List<BlendMode> blends,
            List<PipelineState.Attribute> attributes, Object fixedState, boolean isShadow,
            @Nullable GpuBuffer zeroVertices) {
        return new PipelineState(framebuffer, blends, attributes, NO_VERTEX_STRIDE, (RenderPipeline) fixedState,
                isShadow, zeroVertices);
    }
}
