package com.eminus.compat.iris.program;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import com.eminus.Eminus;
import com.eminus.compat.iris.game.GameBindings;
import com.eminus.compat.iris.source.PackSources;
import com.eminus.gpu.GameObjects;
import com.eminus.gpu.pipeline.Blend;
import com.eminus.gpu.pipeline.PipelineSpec;

import com.google.common.primitives.Ints;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.backend.FramebufferDescription;
import net.irisshaders.iris.backend.GraphicsPipeline;
import net.irisshaders.iris.backend.GraphicsShader;
import net.irisshaders.iris.backend.PipelineState;
import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.gl.blending.BlendModeFunction;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.blending.BufferBlendInformation;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.PatchedShader;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.pipeline.transform.vulkan.VulkanShaderPatcher;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.ColorAttachmentPlan;
import net.irisshaders.iris.targets.RenderFramebuffer;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

record GamePackLink(ProgramSource source, DrawUniforms uniforms, ProgramSamplers resources, GameBindings bindings,
        GraphicsShader shader, GraphicsPipeline pipeline, @Nullable GpuBuffer zeroVertices, boolean isDepthOnly) {
    private static final String ZERO_VERTICES_LABEL = "Eminus pack zero vertex attributes";
    private static final String READ = "a spec on the game's GPU path names shader files the game reads";
    private static final String VERTEX = "a pack program keeps its vertex stage through patchProgram";
    private static final int NO_BYTES = 0;
    // Our shadow spec already compares forward; Iris's shadow flag would flip it and LOD would cast nothing.
    private static final boolean SHOULD_IRIS_FLIP_FOR_SHADOW = false;
    private static final BlendMode TRANSLUCENT = new BlendMode(BlendModeFunction.SRC_ALPHA.getGlId(),
            BlendModeFunction.ONE_MINUS_SRC_ALPHA.getGlId(), BlendModeFunction.ONE.getGlId(),
            BlendModeFunction.ONE_MINUS_SRC_ALPHA.getGlId());
    private static final BlendMode TRANSLUCENT_PREMULTIPLIED = new BlendMode(BlendModeFunction.ONE.getGlId(),
            BlendModeFunction.ONE_MINUS_SRC_ALPHA.getGlId(), BlendModeFunction.ONE.getGlId(),
            BlendModeFunction.ONE_MINUS_SRC_ALPHA.getGlId());
    private static final BlendMode MULTIPLY = new BlendMode(BlendModeFunction.ZERO.getGlId(),
            BlendModeFunction.SRC_COLOR.getGlId(), BlendModeFunction.ZERO.getGlId(), BlendModeFunction.ONE.getGlId());

    private record Compiled(ProgramSource source, ProgramSamplers resources, GameBindings bindings,
            ColorAttachmentPlan.Program outputs, GraphicsShader shader) {
    }

    static @Nullable GamePackLink link(GameObjects objects, PackProgram.LinkRequest request,
            Function<ProgramSource, RenderFramebuffer> framebufferOf,
            Function<RenderFramebuffer, GpuTextureView> depthOf) {
        DrawUniforms uniforms = null;
        Compiled compiled = null;
        GpuBuffer zeroVertices = null;
        GraphicsPipeline pipeline = null;
        try {
            PackLink.Stages assembled = request.stages().apply(Objects.requireNonNull(
                    objects.readSources(request.spec()), READ));
            Map<PatchShaderType, String> stages = PassMatrices.moveIntoBlock(joined(assembled,
                    request.hasDrawParameters()));
            ShaderResourceLayout discovered = VulkanShaderPatcher.discover(stages).layout();
            uniforms = new DrawUniforms(discovered);
            compiled = compile(request, assembled.source(), stages, discovered, uniforms);
            Object fixedState = objects.pipeline(request.spec());
            List<PipelineState.Attribute> attributes = GameFixedState.attributesOf(Objects.requireNonNull(
                    compiled.shader().getSource().sources().get(PatchShaderType.VERTEX), VERTEX), fixedState);
            zeroVertices = zeroVertices(attributes, GameFixedState.zeroBindingOf(fixedState));
            RenderFramebuffer framebuffer = framebufferOf.apply(compiled.source());
            List<GpuTextureView> colors = request.isDepthOnly() ? List.of() : framebuffer.getColorViews();
            List<BlendMode> blends = request.isDepthOnly() ? List.of()
                    : compiled.outputs().remapBlends(drawBufferBlends(compiled.source(), request.spec(),
                            request.blendOf().apply(compiled.source())));
            pipeline = compiled.shader().createPipeline(GameFixedState.pipelineState(
                    new FramebufferDescription(colors, depthOf.apply(framebuffer).texture().getFormat()), blends,
                    attributes, fixedState, SHOULD_IRIS_FLIP_FOR_SHADOW, zeroVertices));
            Iris.getRenderBackend().finishCompilation();
            return new GamePackLink(compiled.source(), uniforms, compiled.resources(), compiled.bindings(),
                    compiled.shader(), pipeline, zeroVertices, request.isDepthOnly());
        } catch (RuntimeException refused) {
            Eminus.LOGGER.error("Shader pack file {} did not bind to the pack: {}", request.source().file(),
                    refused.toString());
            if (pipeline != null) {
                pipeline.close();
            }
            if (zeroVertices != null) {
                zeroVertices.close();
            }
            if (compiled != null) {
                compiled.shader().close();
            }
            if (uniforms != null) {
                uniforms.close();
            }
            return null;
        }
    }

    private static Compiled compile(PackProgram.LinkRequest request, ProgramSource source,
            Map<PatchShaderType, String> stages, ShaderResourceLayout discovered, DrawUniforms uniforms) {
        String name = request.source().programName();
        uniforms.useFrameUniforms(request.irisPipeline().getFrameUniforms());
        CommonUniforms.addDrawUniforms(uniforms);
        GameBindings bindings = new GameBindings();
        ProgramSamplers resources = PackLink.resources(request.irisPipeline(), discovered, request.kind(),
                samplers -> bindings.register(request.spec().bindings(), samplers, uniforms));
        ColorAttachmentPlan.Program outputs = new ColorAttachmentPlan.Builder()
                .program(name, source.getDirectives(), Set.of())
                .build(GameFixedState.getMaxColorAttachments()).program(name);
        PatchedShader patched = TransformPatcher.patchProgram(name, stages, resources, uniforms, outputs);
        GraphicsShader shader = Iris.getRenderBackend().createGraphicsShader(name, patched, resources, uniforms);
        uniforms.resolveLayout(shader.getSource().layout());
        return new Compiled(source, resources, bindings, outputs, shader);
    }

    void close() {
        Iris.getRenderBackend().retire(pipeline::close);
        Iris.getRenderBackend().retire(shader::close);
        if (zeroVertices != null) {
            zeroVertices.close();
        }
        uniforms.close();
    }

    private static Map<PatchShaderType, String> joined(PackLink.Stages stages, boolean hasDrawParameters) {
        Map<PatchShaderType, String> all = new EnumMap<>(PatchShaderType.class);
        stages.own().forEach((stage, source) -> all.put(stage, PackPath.preprocessed(source)));
        all.putAll(stages.patched());
        if (hasDrawParameters) {
            all.computeIfPresent(PatchShaderType.VERTEX,
                    (stage, vertex) -> PackSources.withExtension(vertex, PackLink.DRAW_PARAMETERS));
        }
        return all;
    }

    private static @Nullable GpuBuffer zeroVertices(List<PipelineState.Attribute> attributes, int zeroBinding) {
        int sizeBytes = attributes.stream().filter(attribute -> attribute.binding() == zeroBinding)
                .mapToInt(attribute -> attribute.format().blockSize()).max().orElse(NO_BYTES);
        if (sizeBytes == NO_BYTES) {
            return null;
        }

        ByteBuffer zeros = MemoryUtil.memCalloc(sizeBytes);
        try {
            return RenderSystem.getDevice().createBuffer(() -> ZERO_VERTICES_LABEL, GpuBuffer.USAGE_VERTEX, zeros);
        } finally {
            MemoryUtil.memFree(zeros);
        }
    }

    private static List<BlendMode> drawBufferBlends(ProgramSource own, PipelineSpec spec,
            PackBlend<BlendModeOverride, BufferBlendInformation> blend) {
        int[] drawBuffers = own.getDirectives().getDrawBuffers();
        BlendMode base = blend.mode() != null ? blend.mode().blendMode()
                : specBlend(Objects.requireNonNull(spec.color(), "a pack program draws into color").blend());
        List<BlendMode> blends = new ArrayList<>(Collections.nCopies(drawBuffers.length, base));
        for (BufferBlendInformation information : blend.buffers()) {
            int output = Ints.indexOf(drawBuffers, information.index());
            if (output >= 0) {
                blends.set(output, information.blendMode());
            }
        }
        return blends;
    }

    private static @Nullable BlendMode specBlend(@Nullable Blend blend) {
        return blend == null ? null : switch (blend) {
            case TRANSLUCENT -> TRANSLUCENT;
            case TRANSLUCENT_PREMULTIPLIED -> TRANSLUCENT_PREMULTIPLIED;
            case MULTIPLY -> MULTIPLY;
        };
    }
}
