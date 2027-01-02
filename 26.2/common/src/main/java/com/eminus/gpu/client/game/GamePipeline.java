package com.eminus.gpu.client.game;

import java.util.Optional;

import com.eminus.gpu.Location;
import com.eminus.gpu.client.game.resource.GameTypes;
import com.eminus.gpu.pipeline.Binding;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.mixin.accessor.GlDeviceAccessor;
import com.eminus.mixin.accessor.VulkanDeviceAccessor;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.systems.GpuDeviceBackend;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vulkan.VulkanDevice;
import com.mojang.blaze3d.vulkan.VulkanRenderPipeline;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;

record GamePipeline(RenderPipeline pipeline, Location location) implements Pipeline {
    static GamePipeline of(PipelineSpec spec) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(GameTypes.identifier(spec.location()))
                .withVertexShader(GameTypes.identifier(spec.vertexShader()))
                .withFragmentShader(GameTypes.identifier(spec.fragmentShader()));

        if (!spec.bindings().isEmpty()) {
            builder.withBindGroupLayout(layout(spec));
        }

        for (PipelineSpec.Define define : spec.defines()) {
            switch (define.value()) {
                case null -> builder.withShaderDefine(define.name());
                case Integer value -> builder.withShaderDefine(define.name(), value);
                case Float value -> builder.withShaderDefine(define.name(), value);
                default -> throw new IllegalArgumentException("Define " + define.name() + " is neither int nor float");
            }
        }

        builder.withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false);
        PipelineSpec.ColorTarget color = spec.color();
        if (color != null) {
            builder.withColorTargetState(new ColorTargetState(
                    Optional.ofNullable(color.blend()).map(GameTypes::blend),
                    GameTypes.format(color.format()),
                    color.isWriting() ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE));
        }

        PipelineSpec.DepthTest depth = spec.depth();
        if (depth != null) {
            builder.withDepthStencilState(new DepthStencilState(GameTypes.compare(depth.compare()), depth.isWriting()));
        }

        return new GamePipeline(builder.build(), spec.location());
    }

    private static BindGroupLayout layout(PipelineSpec spec) {
        BindGroupLayout.Builder layout = BindGroupLayout.builder();
        for (Binding binding : spec.bindings()) {
            if (binding.kind() == Binding.Kind.SAMPLED) {
                layout.withSampler(binding.name());
            } else if (binding.format() == null) {
                layout.withUniform(binding.name(), GameTypes.uniformType(binding.kind()));
            } else {
                layout.withUniform(binding.name(), GameTypes.uniformType(binding.kind()),
                        GameTypes.format(binding.format()));
            }
        }
        return layout.build();
    }

    @Override
    public boolean isCompiled() {
        return RenderSystem.getDevice().precompilePipeline(pipeline).isValid();
    }

    @SuppressWarnings("ReferenceEquality")
    void release(GpuDeviceBackend backend) {
        if (backend instanceof VulkanDevice vulkan) {
            VulkanRenderPipeline compiled = ((VulkanDeviceAccessor) vulkan).eminus$pipelineCache().remove(pipeline);
            if (compiled != null) {
                vulkan.createCommandEncoder().queueForDestroy(compiled);
            }
        } else if (backend instanceof GlDeviceAccessor gl) {
            GlRenderPipeline compiled = gl.eminus$pipelineCache().remove(pipeline);
            if (compiled != null && compiled.program() != GlProgram.INVALID_PROGRAM) {
                compiled.program().close();
            }
        }
    }
}
