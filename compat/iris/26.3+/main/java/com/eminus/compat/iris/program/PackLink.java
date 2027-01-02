package com.eminus.compat.iris.program;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.eminus.Eminus;
import com.eminus.compat.iris.source.PackSources;
import com.eminus.compat.iris.state.PackHeap;
import com.eminus.gpu.LinkedProgram;
import com.eminus.gpu.pipeline.Binding;
import com.eminus.gpu.pipeline.PipelineSpec;

import com.google.common.collect.ImmutableSet;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.gl.uniform.UniformType;
import net.irisshaders.iris.opengl.GlShaderBindings;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.PatchedShader;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.pipeline.transform.vulkan.VulkanShaderPatcher;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.ColorAttachmentPlan;
import net.irisshaders.iris.targets.WorldRenderTargets;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

record PackLink(ProgramSource source, DrawUniforms uniforms, ProgramSamplers resources, GlShaderBindings bindings,
        ColorAttachmentPlan.Program outputs, int textureUnitCount, int uniformBlockCount) {
    static final String MODEL_VIEW = "iris_ModelViewMatrix";
    static final String MODEL_VIEW_INVERSE = "iris_ModelViewMatrixInverse";
    static final String PROJECTION = "iris_ProjectionMatrix";
    static final String PROJECTION_INVERSE = "iris_ProjectionMatrixInverse";
    static final String NORMAL_MATRIX = "iris_NormalMatrix";
    static final String DRAW_PARAMETERS = "GL_ARB_shader_draw_parameters";

    private static final List<String> MAT4_UNIFORMS = List.of(MODEL_VIEW, MODEL_VIEW_INVERSE, PROJECTION,
            PROJECTION_INVERSE);
    private static final String LIGHTMAP_SET = "a pass sets its lightmap before it binds the program";
    private static final boolean HAS_GAME_TEXTURE = false;
    private static final boolean HAS_LIGHTMAP = true;
    private static final boolean HAS_OVERLAY = false;

    private static @Nullable GpuTextureView lightmap;

    record Stages(ProgramSource source, Map<PatchShaderType, String> patched, Map<PatchShaderType, String> own) {
    }

    static @Nullable PackLink link(IrisRenderingPipeline irisPipeline, PipelineSpec spec, PackPath.Source source,
            PackProgram.Kind kind, boolean hasDrawParameters, Supplier<Stages> stages) {
        String name = source.programName();
        DrawUniforms uniforms = null;
        GlShaderBindings bindings = null;
        try {
            Stages assembled = stages.get();
            Set<String> ours = spec.bindings().stream().map(Binding::name).collect(Collectors.toUnmodifiableSet());
            ShaderResourceLayout discovered = withoutOurs(VulkanShaderPatcher.discover(assembled.patched()).layout(),
                    ours);
            uniforms = new DrawUniforms(discovered);
            uniforms.useFrameUniforms(irisPipeline.getFrameUniforms());
            CommonUniforms.addDrawUniforms(uniforms);
            for (String matrix : MAT4_UNIFORMS) {
                uniforms.drawUniform(matrix, UniformType.MAT4);
            }
            uniforms.drawUniform(NORMAL_MATRIX, UniformType.MAT3);
            ProgramSamplers resources = resources(irisPipeline, discovered, kind, PackLink::addNoOwnSamplers);
            ColorAttachmentPlan.Program outputs = new ColorAttachmentPlan.Builder()
                    .program(name, assembled.source().getDirectives(), Set.of())
                    .build(GL11C.glGetInteger(GL30C.GL_MAX_COLOR_ATTACHMENTS)).program(name);
            PatchedShader patched = TransformPatcher.patchProgram(name, assembled.patched(), resources, uniforms,
                    outputs);
            uniforms.resolveLayout(patched.layout());
            ShaderResourceLayout layout = withoutOurs(patched.layout(), ours);
            bindings = new GlShaderBindings(name, new PatchedShader(
                    linkedStages(assembled, patched, hasDrawParameters), layout, patched.samplers(),
                    patched.writtenAttachments()));
            bindings.finishCompilation();
            return new PackLink(assembled.source(), uniforms, resources, bindings, outputs,
                    count(layout, ShaderResourceLayout.Kind.SAMPLER),
                    count(layout, ShaderResourceLayout.Kind.UNIFORM_BUFFER));
        } catch (RuntimeException refused) {
            Eminus.LOGGER.error("Shader pack file {} did not bind to the pack: {}", source.file(), refused.toString());
            if (bindings != null) {
                bindings.close();
            }
            if (uniforms != null) {
                uniforms.close();
            }
            return null;
        }
    }

    LinkedProgram program() {
        return new LinkedProgram(bindings.program, textureUnitCount, uniformBlockCount);
    }

    void bind(GpuTextureView passLightmap) {
        useLightmap(passLightmap);
        CommonUniforms.writeDrawUniforms(uniforms);
        bindings.bind(resources, uniforms);
    }

    void close() {
        bindings.close();
        uniforms.close();
    }

    static void useLightmap(GpuTextureView passLightmap) {
        lightmap = passLightmap;
    }

    static ProgramSamplers resources(IrisRenderingPipeline irisPipeline, ShaderResourceLayout layout,
            PackProgram.Kind kind, Consumer<ProgramSamplers> ownSamplers) {
        ProgramSamplers resources = new ProgramSamplers(irisPipeline.getPackSamplers(), layout);
        resources.setExternalBindings(unit -> new SamplerHolder.TextureBinding(PackHeap.LIGHTMAP_KEY,
                PackLink::lightmapView, () -> GlSampler.LINEAR));
        Supplier<ImmutableSet<Integer>> flipped = switch (kind) {
            case OPAQUE, BEAM -> irisPipeline::getFlippedAfterPrepare;
            case TRANSLUCENT, BEAM_GLOW -> irisPipeline::getFlippedAfterTranslucent;
            case SHADOW, SHADOW_TRANSLUCENT -> irisPipeline::getFlippedBeforeShadow;
        };
        irisPipeline.addGbufferOrShadowSamplers(resources, resources, flipped, kind.isShadow(), HAS_GAME_TEXTURE,
                HAS_LIGHTMAP, HAS_OVERLAY, switch (kind) {
                    case OPAQUE, BEAM -> WorldRenderTargets.Phase.OPAQUE;
                    case TRANSLUCENT, BEAM_GLOW -> WorldRenderTargets.Phase.TRANSLUCENT;
                    case SHADOW, SHADOW_TRANSLUCENT -> WorldRenderTargets.Phase.SHADOW;
                });
        ownSamplers.accept(resources);
        resources.finish();
        return resources;
    }

    private static void addNoOwnSamplers(ProgramSamplers resources) {
    }

    private static GpuTextureView lightmapView() {
        return Objects.requireNonNull(lightmap, LIGHTMAP_SET);
    }

    private static Map<PatchShaderType, String> linkedStages(Stages stages, PatchedShader patched,
            boolean hasDrawParameters) {
        Map<PatchShaderType, String> all = new EnumMap<>(PatchShaderType.class);
        all.putAll(stages.own());
        all.putAll(patched.sources());
        if (hasDrawParameters) {
            all.computeIfPresent(PatchShaderType.VERTEX,
                    (stage, vertex) -> PackSources.withExtension(vertex, DRAW_PARAMETERS));
        }
        return all;
    }

    private static ShaderResourceLayout withoutOurs(ShaderResourceLayout layout, Set<String> ours) {
        return new ShaderResourceLayout(layout.uniformBufferSize(), layout.uniforms(),
                layout.descriptors().stream().filter(descriptor -> !ours.contains(descriptor.name())).toList(),
                layout.pushUniforms());
    }

    private static int count(ShaderResourceLayout layout, ShaderResourceLayout.Kind kind) {
        return layout.descriptors().stream().filter(descriptor -> descriptor.kind() == kind)
                .mapToInt(ShaderResourceLayout.Descriptor::count).sum();
    }
}
