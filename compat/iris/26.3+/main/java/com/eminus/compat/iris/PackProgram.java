package com.eminus.compat.iris;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import com.eminus.Eminus;
import com.eminus.client.render.far.FarDraw;
import com.eminus.client.render.far.FarShadow;
import com.eminus.client.render.far.FarTarget;
import com.eminus.gpu.Foreign;
import com.eminus.gpu.Location;
import com.eminus.gpu.ShaderSources;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;

import com.google.common.primitives.Ints;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.blending.BlendModeStorage;
import net.irisshaders.iris.gl.blending.BufferBlendInformation;
import net.irisshaders.iris.opengl.GlRenderBackend;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.targets.ColorAttachmentPlan;
import net.irisshaders.iris.targets.RenderFramebuffer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

public final class PackProgram {
    private static final String LOCATION_PREFIX = "pack";
    private static final String NO_SUFFIX = "";
    private static final String STEPPED = "a translucent program names its step";
    private static final String DH_EXTRA = "irisExtra";
    private static final String DH_POSITION = "vPosition";
    private static final int ZERO = 0;
    private static final int MAT4_FLOATS = 16;
    private static final int MAT3_FLOATS = 9;
    private static final boolean SHOULD_TRANSPOSE = false;
    private static final Pattern CORE_VERSION = Pattern.compile("#version\\s+(\\d+)\\s+compatibility");
    private static final String CORE_PROFILE = "#version $1 core";
    private static final String PATCHED = "patchDHTerrain returns every stage it was handed";
    private static final String SCREEN_PROBE_SUFFIX = "_screen_probe";
    private static final String HOOKED = "a screen probe runs the pack's vertex hook";

    private final Foreign foreign;
    private final Pipeline pipeline;
    private final PackLink linked;
    private final @Nullable BlendModeOverride blendMode;
    private final List<AttachmentBlend> attachmentBlends;
    private final int[] drawBuffers;
    private final int modelView;
    private final int modelViewInverse;
    private final int projection;
    private final int projectionInverse;
    private final int normalMatrix;
    private final int dhExtra;
    private final int dhPosition;
    private final Matrix4f inverse = new Matrix4f();
    private final Matrix3f normal = new Matrix3f();

    public enum Kind {
        OPAQUE,
        TRANSLUCENT,
        SHADOW,
        SHADOW_TRANSLUCENT,
        BEAM,
        BEAM_GLOW;

        boolean isShadow() {
            return this == SHADOW || this == SHADOW_TRANSLUCENT;
        }
    }

    private record AttachmentBlend(int attachment, @Nullable BlendMode mode) {
    }

    private PackProgram(Foreign foreign, Pipeline pipeline, PackLink linked,
            PackBlend<BlendModeOverride, BufferBlendInformation> blend) {
        this.foreign = foreign;
        this.pipeline = pipeline;
        this.linked = linked;
        this.blendMode = blend.mode();
        this.attachmentBlends = attachmentBlends(linked.source().getDirectives().getDrawBuffers(), linked.outputs(),
                blend.buffers());
        this.drawBuffers = IntStream.range(0, linked.outputs().attachmentCount())
                .map(attachment -> GL30C.GL_COLOR_ATTACHMENT0 + attachment).toArray();
        int program = foreign.getProgramId(pipeline);
        modelView = GL20C.glGetUniformLocation(program, PackLink.MODEL_VIEW);
        modelViewInverse = GL20C.glGetUniformLocation(program, PackLink.MODEL_VIEW_INVERSE);
        projection = GL20C.glGetUniformLocation(program, PackLink.PROJECTION);
        projectionInverse = GL20C.glGetUniformLocation(program, PackLink.PROJECTION_INVERSE);
        normalMatrix = GL20C.glGetUniformLocation(program, PackLink.NORMAL_MATRIX);
        dhExtra = GL20C.glGetAttribLocation(program, DH_EXTRA);
        dhPosition = GL20C.glGetAttribLocation(program, DH_POSITION);
    }

    static GpuTextureView gameView(Foreign foreign, Texture texture) {
        return (GpuTextureView) foreign.getGameView(texture);
    }

    private static PipelineSpec spec(FarDraw draw, ProgramSet programSet, PackPath.Source source, Kind kind,
            FarDraw.@Nullable TranslucentStep step, Location location) {
        boolean isAnimated = IrisShaderPack.areLodAnimationsChosen();
        boolean isCutByPack = source.cutout() == PackPath.Cutout.PACK;
        return switch (kind) {
            case SHADOW, SHADOW_TRANSLUCENT -> draw.shadowPipeline(location, kind == Kind.SHADOW_TRANSLUCENT,
                    source.vertexStage(), isAnimated, PackAlphaTest.cut(programSet, kind, source.cutout()), isCutByPack);
            case BEAM, BEAM_GLOW -> draw.packBeamPipeline(location, kind == Kind.BEAM_GLOW, source.vertexStage(),
                    isAnimated);
            case OPAQUE -> draw.packOpaquePipeline(location, source.vertexStage(), isAnimated,
                    programSet.getPackDirectives().shouldUseSeparateAo(),
                    PackAlphaTest.cut(programSet, kind, source.cutout()), isCutByPack);
            case TRANSLUCENT -> draw.packTranslucentPipeline(location, Objects.requireNonNull(step, STEPPED),
                    source.vertexStage(), isAnimated, programSet.getPackDirectives().shouldUseSeparateAo(),
                    PackAlphaTest.cut(programSet, kind, source.cutout()));
        };
    }

    static @Nullable PackProgram build(FarDraw draw, Foreign foreign, IrisRenderingPipeline irisPipeline,
            ProgramSet programSet, ShaderProperties properties, PackPath.Source source, Kind kind,
            FarDraw.@Nullable TranslucentStep step) {
        Location location = new Location(Eminus.MODID, LOCATION_PREFIX + source.file() + suffix(step));
        PipelineSpec spec = spec(draw, programSet, source, kind, step, location);
        boolean hasShadowPieces = kind.isShadow() && draw.hasShadowPieces();
        if (kind == Kind.SHADOW && !hasShadowPieces) {
            Eminus.LOGGER.warn("The device lacks {}: LOD keeps its joined faces whole in the shadow pass, and a"
                    + " shadow distortion opens gaps between them", PackLink.DRAW_PARAMETERS);
        }
        return bound(foreign, irisPipeline, programSet, spec, source, kind, hasShadowPieces,
                ours -> terrainStages(irisPipeline, programSet, properties, source, ours));
    }

    static @Nullable PackProgram buildScreenProbe(FarDraw draw, Foreign foreign, IrisRenderingPipeline irisPipeline,
            ProgramSet programSet, ShaderProperties properties, PackPath.Source source) {
        Location location = new Location(Eminus.MODID, LOCATION_PREFIX + source.file() + SCREEN_PROBE_SUFFIX);
        PipelineSpec spec = draw.packScreenProbePipeline(location, IrisShaderPack.areLodAnimationsChosen());
        return bound(foreign, irisPipeline, programSet, spec, source, Kind.OPAQUE, false,
                ours -> screenProbeStages(programSet, properties, source, ours));
    }

    private static PackLink.Stages terrainStages(IrisRenderingPipeline irisPipeline, ProgramSet programSet,
            ShaderProperties properties, PackPath.Source source, ShaderSources ours) {
        String name = source.programName();
        String spliced = source.fragment().apply(ours.fragment());
        String splicedVertex = source.vertex() == null ? null : source.vertex().apply(ours.vertex());
        ProgramSource built = new ProgramSource(name, null, null, null, null, spliced, programSet, properties, null);
        // A vertex stage Iris patches as terrain carries its smooth outputs to our fragment divided by w.
        boolean isHook = source.vertexStage().isHook();
        Map<PatchShaderType, String> terrain = TerrainPatch.patch(name, isHook ? null : splicedVertex, spliced,
                irisPipeline);
        Map<PatchShaderType, String> patched = new EnumMap<>(PatchShaderType.class);
        Map<PatchShaderType, String> own = new EnumMap<>(PatchShaderType.class);
        patched.put(PatchShaderType.FRAGMENT, Objects.requireNonNull(terrain.get(PatchShaderType.FRAGMENT), PATCHED));
        if (splicedVertex == null) {
            own.put(PatchShaderType.VERTEX, ours.vertex());
        } else {
            patched.put(PatchShaderType.VERTEX, isHook ? core(splicedVertex)
                    : Objects.requireNonNull(terrain.get(PatchShaderType.VERTEX), PATCHED));
        }
        return new PackLink.Stages(built, patched, own);
    }

    private static PackLink.Stages screenProbeStages(ProgramSet programSet, ShaderProperties properties,
            PackPath.Source source, ShaderSources ours) {
        String splicedVertex = Objects.requireNonNull(source.vertex(), HOOKED).apply(ours.vertex());
        ProgramSource built = new ProgramSource(source.programName(), null, null, null, null,
                source.fragment().apply(ours.fragment()), programSet, properties, null);
        Map<PatchShaderType, String> patched = new EnumMap<>(PatchShaderType.class);
        Map<PatchShaderType, String> own = new EnumMap<>(PatchShaderType.class);
        patched.put(PatchShaderType.VERTEX, core(splicedVertex));
        own.put(PatchShaderType.FRAGMENT, ours.fragment());
        return new PackLink.Stages(built, patched, own);
    }

    private static String core(String vertex) {
        return CORE_VERSION.matcher(vertex).replaceFirst(CORE_PROFILE);
    }

    private static @Nullable PackProgram bound(Foreign foreign, IrisRenderingPipeline irisPipeline,
            ProgramSet programSet, PipelineSpec spec, PackPath.Source source, Kind kind, boolean hasDrawParameters,
            Function<ShaderSources, PackLink.Stages> stages) {
        PackLink[] linked = new PackLink[1];
        Pipeline pipeline = foreign.pipeline(spec, ours -> {
            linked[0] = PackLink.link(irisPipeline, spec, source, kind, hasDrawParameters, () -> stages.apply(ours));
            return linked[0] == null ? null : linked[0].program();
        });
        PackLink built = linked[0];
        if (built == null || !pipeline.isCompiled()) {
            foreign.release(pipeline);
            return null;
        }

        Optional<ProgramSource> game = source.isFollowingGameBlend() ? GameProgram.resolve(programSet, kind)
                : Optional.empty();
        return new PackProgram(foreign, pipeline, built, blend(built.source(), game));
    }

    private static String suffix(FarDraw.@Nullable TranslucentStep step) {
        return step == null || step == FarDraw.TranslucentStep.FRONT ? NO_SUFFIX
                : "_" + step.name().toLowerCase(Locale.ROOT);
    }

    ProgramSource getSource() {
        return linked.source();
    }

    void release() {
        foreign.release(pipeline);
        linked.close();
    }

    void drawOpaque(FarDraw draw, RenderFramebuffer framebuffer, Texture depth) {
        FarTarget target = draw.getTarget();
        try (Pass farPass = open(framebuffer, depth, target.getWidthPixels(), target.getHeightPixels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.bind(farPass);
            draw.drawOpaque(farPass);
        } finally {
            restore();
        }
    }

    void drawScreenProbe(FarDraw draw, RenderFramebuffer framebuffer) {
        Texture probe = draw.getTarget().screenProbe();
        try (Pass farPass = open(framebuffer, probe, probe.getWidthTexels(), probe.getHeightTexels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.bind(farPass);
            draw.drawScreenProbe(farPass);
        } finally {
            restore();
        }
    }

    void drawTranslucent(FarDraw draw, RenderFramebuffer framebuffer, Texture depth, Consumer<Pass> bindDepth) {
        FarTarget target = draw.getTarget();
        try (Pass farPass = open(framebuffer, depth, target.getWidthPixels(), target.getHeightPixels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.bind(farPass);
            bindDepth.accept(farPass);
            draw.drawTranslucent(farPass);
        } finally {
            restore();
        }
    }

    void drawBeams(FarDraw draw, RenderFramebuffer framebuffer, Texture depth) {
        FarTarget target = draw.getTarget();
        try (Pass farPass = open(framebuffer, depth, target.getWidthPixels(), target.getHeightPixels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.drawBeams(farPass);
        } finally {
            restore();
        }
    }

    void drawShadow(FarDraw draw, FarShadow shadow, RenderFramebuffer framebuffer, int resolution,
            boolean isTranslucent) {
        try (Pass farPass = open(framebuffer, framebuffer.getDepthView(), resolution, resolution)) {
            use(farPass, shadow.getView(), shadow.getProjection(), draw.getLightmap());
            draw.bindShadow(farPass, shadow);
            if (isTranslucent) {
                shadow.drawTranslucent(farPass);
            } else {
                shadow.draw(farPass);
            }
        } finally {
            restore();
        }
    }

    private Pass open(RenderFramebuffer framebuffer, Texture depth, int widthPixels, int heightPixels) {
        return open(framebuffer, gameView(foreign, depth), widthPixels, heightPixels);
    }

    private Pass open(RenderFramebuffer framebuffer, GpuTextureView depth, int widthPixels, int heightPixels) {
        int id = GlRenderBackend.getFramebuffer(framebuffer.getColorViews(), depth);
        Pass farPass = foreign.pass(id, widthPixels, heightPixels, drawBuffers.length);
        IrisRenderSystem.drawBuffers(id, drawBuffers);
        return farPass;
    }

    private void use(Pass farPass, Matrix4fc view, Matrix4fc projection, Texture lightmap) {
        farPass.pipeline(pipeline);
        linked.bind(gameView(foreign, lightmap));
        matrices(view, projection);
        zeroAttribute(dhExtra);
        zeroAttribute(dhPosition);
        if (blendMode != null) {
            blendMode.apply();
        }
        attachmentBlends.forEach(blend -> BlendModeStorage.overrideBufferBlend(blend.attachment(), blend.mode()));
    }

    private void restore() {
        BlendModeOverride.restore();
    }

    private void matrices(Matrix4fc view, Matrix4fc farProjection) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer matrix = stack.mallocFloat(MAT4_FLOATS);
            matrix4(modelView, view, matrix);
            matrix4(modelViewInverse, view.invert(inverse), matrix);
            matrix4(projection, farProjection, matrix);
            matrix4(projectionInverse, farProjection.invert(inverse), matrix);
            if (normalMatrix >= 0) {
                GL20C.glUniformMatrix3fv(normalMatrix, SHOULD_TRANSPOSE,
                        view.invert(inverse).transpose3x3(normal).get(stack.mallocFloat(MAT3_FLOATS)));
            }
        }
    }

    // Iris's _vert_init reads iris_TexId from these; with no array bound, zero keeps dh_hasTexture() false.
    private static void zeroAttribute(int location) {
        if (location >= 0) {
            GL30C.glVertexAttribI4ui(location, ZERO, ZERO, ZERO, ZERO);
        }
    }

    private static void matrix4(int location, Matrix4fc value, FloatBuffer scratch) {
        if (location >= 0) {
            GL20C.glUniformMatrix4fv(location, SHOULD_TRANSPOSE, value.get(scratch));
        }
    }

    private static PackBlend<BlendModeOverride, BufferBlendInformation> blend(ProgramSource own,
            Optional<ProgramSource> game) {
        ProgramDirectives directives = own.getDirectives();
        return PackBlend.of(directives.getBlendModeOverride().orElse(null), directives.getBufferBlendOverrides(),
                game.flatMap(program -> program.getDirectives().getBlendModeOverride()).orElse(null),
                game.map(program -> program.getDirectives().getBufferBlendOverrides()).orElse(List.of()),
                BufferBlendInformation::index);
    }

    private static List<AttachmentBlend> attachmentBlends(int[] packDrawBuffers, ColorAttachmentPlan.Program outputs,
            List<BufferBlendInformation> informations) {
        List<AttachmentBlend> blends = new ArrayList<>();
        informations.forEach(information -> {
            int attachment = outputs.attachment(Ints.indexOf(packDrawBuffers, information.index()));
            if (attachment >= 0) {
                blends.add(new AttachmentBlend(attachment, information.blendMode()));
            }
        });
        return blends;
    }
}
