package com.eminus.gpu.client.game;

import java.util.Optional;

import com.eminus.gpu.Format;
import com.eminus.gpu.Location;
import com.eminus.gpu.client.game.resource.GameTypes;
import com.eminus.gpu.pipeline.Binding;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.mixin.accessor.PipelineCacheAccessor;
import com.eminus.mixin.accessor.RenderSystemAccessor;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

import org.jspecify.annotations.Nullable;

record GamePipeline(RenderPipeline pipeline, RenderPassLayout.Subpass subpass, Location location) implements Pipeline {
    private static final int ONLY_SUBPASS = 0;

    static GamePipeline of(PipelineSpec spec) {
        PipelineSpec.DepthTest depth = spec.depth();
        PipelineSpec.ColorTarget color = spec.color();
        RenderPassLayout layout = GameLayouts.of(color == null ? null : color.format(),
                depth == null ? null : Format.D32_FLOAT);
        return new GamePipeline(renderPipeline(spec), layout.subpass(ONLY_SUBPASS), spec.location());
    }

    static RenderPipeline renderPipeline(PipelineSpec spec) {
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
                    color.isWriting() ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE));
        }

        PipelineSpec.DepthTest depth = spec.depth();
        if (depth != null) {
            builder.withDepthStencilState(new DepthStencilState(GameTypes.compare(depth.compare()), depth.isWriting()));
        }

        return builder.build();
    }

    private static BindGroupLayout layout(PipelineSpec spec) {
        BindGroupLayout.Builder layout = BindGroupLayout.builder();
        for (Binding binding : spec.bindings()) {
            if (binding.format() == null) {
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
        return RenderSystem.getCompiledPipelineNullable(pipeline, subpass) != null;
    }

    void release() {
        release(RenderSystemAccessor.eminus$currentPipelineCache());
        release(RenderSystemAccessor.eminus$fallbackPipelineCache());
    }

    private void release(@Nullable PipelineCache cache) {
        if (cache == null) {
            return;
        }

        ((PipelineCacheAccessor) cache).eminus$cache().entrySet().removeIf(entry -> {
            if (!entry.getKey().pipeline().equals(pipeline)) {
                return false;
            }

            entry.getValue().close();
            return true;
        });
    }
}
