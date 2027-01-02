package com.eminus.compat.iris.program;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.eminus.Eminus;
import com.eminus.compat.iris.source.PackSources;
import com.eminus.gpu.Foreign;
import com.eminus.gpu.Location;
import com.eminus.gpu.ShaderSources;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;
import com.eminus.render.far.client.FarDraw;
import com.eminus.render.far.client.pass.FarTarget;
import com.eminus.render.far.client.shadow.FarShadow;

import com.google.common.primitives.Ints;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.blending.BufferBlendInformation;
import net.irisshaders.iris.gl.blending.BufferBlendOverride;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.gl.program.ProgramImages;
import net.irisshaders.iris.gl.program.ProgramSamplers;
import net.irisshaders.iris.gl.program.ProgramUniforms;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.ShaderPrinter;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.samplers.IrisSamplers;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.uniforms.builtin.BuiltinReplacementUniforms;
import net.irisshaders.iris.uniforms.custom.CustomUniforms;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

public final class PackProgram {
    static final int FIRST_UNIT = IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS.stream()
            .mapToInt(Integer::intValue).max().orElseThrow() + 1;
    private static final String LOCATION_PREFIX = "pack";
    private static final String NO_SUFFIX = "";
    private static final String STEPPED = "a translucent program names its step";
    private static final String MODEL_VIEW = "iris_ModelViewMatrix";
    private static final String MODEL_VIEW_INVERSE = "iris_ModelViewMatrixInverse";
    private static final String PROJECTION = "iris_ProjectionMatrix";
    private static final String PROJECTION_INVERSE = "iris_ProjectionMatrixInverse";
    private static final String NORMAL_MATRIX = "iris_NormalMatrix";
    private static final String DH_EXTRA = "irisExtra";
    private static final String DH_POSITION = "vPosition";
    private static final int NO_PROGRAM = 0;
    private static final int ZERO = 0;
    private static final int MAT4_FLOATS = 16;
    private static final int MAT3_FLOATS = 9;
    private static final boolean SHOULD_TRANSPOSE = false;
    private static final Pattern CORE_VERSION = Pattern.compile("#version\\s+(\\d+)\\s+compatibility");
    private static final String CORE_PROFILE = "#version $1 core";
    private static final String DRAW_PARAMETERS = "GL_ARB_shader_draw_parameters";
    private static final String PATCHED = "patchDHTerrain returns every stage it was handed";
    private static final String SCREEN_PROBE_SUFFIX = "_screen_probe";
    private static final String HOOKED = "a screen probe runs the pack's vertex hook";

    private final Foreign foreign;
    private final Pipeline pipeline;
    private final ProgramSource source;
    private final Object pass;
    private final CustomUniforms customUniforms;
    private final ProgramUniforms uniforms;
    private final ProgramSamplers samplers;
    private final ProgramImages images;
    private final @Nullable BlendModeOverride blendMode;
    private final List<BufferBlendOverride> bufferBlends;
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

    private PackProgram(Foreign foreign, Pipeline pipeline, ProgramSource source, Object pass,
            CustomUniforms customUniforms, ProgramUniforms uniforms, ProgramSamplers samplers, ProgramImages images,
            PackBlend<BlendModeOverride, BufferBlendInformation> blend) {
        this.foreign = foreign;
        this.pipeline = pipeline;
        this.source = source;
        this.pass = pass;
        this.customUniforms = customUniforms;
        this.uniforms = uniforms;
        this.samplers = samplers;
        this.images = images;
        this.blendMode = blend.mode();
        this.bufferBlends = bufferBlends(source.getDirectives().getDrawBuffers(), blend.buffers());
        int program = foreign.getProgramId(pipeline);
        modelView = GL20C.glGetUniformLocation(program, MODEL_VIEW);
        modelViewInverse = GL20C.glGetUniformLocation(program, MODEL_VIEW_INVERSE);
        projection = GL20C.glGetUniformLocation(program, PROJECTION);
        projectionInverse = GL20C.glGetUniformLocation(program, PROJECTION_INVERSE);
        normalMatrix = GL20C.glGetUniformLocation(program, NORMAL_MATRIX);
        dhExtra = GL20C.glGetAttribLocation(program, DH_EXTRA);
        dhPosition = GL20C.glGetAttribLocation(program, DH_POSITION);
    }

    private static PipelineSpec spec(FarDraw draw, ProgramSet programSet, PackPath.Source source, Kind kind,
            FarDraw.@Nullable TranslucentStep step, boolean isAnimated, Location location) {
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

    public static @Nullable PackProgram build(FarDraw draw, Foreign foreign, IrisRenderingPipeline irisPipeline,
            ProgramSet programSet, ShaderProperties properties, PackPath.Source source, Kind kind,
            FarDraw.@Nullable TranslucentStep step, boolean isAnimated) {
        String name = source.programName();
        Location location = new Location(Eminus.MODID, LOCATION_PREFIX + source.file() + suffix(step));
        ProgramSource[] built = new ProgramSource[1];
        PipelineSpec spec = spec(draw, programSet, source, kind, step, isAnimated, location);
        boolean isShadow = kind == Kind.SHADOW || kind == Kind.SHADOW_TRANSLUCENT;
        boolean hasShadowPieces = isShadow && draw.hasShadowPieces();
        if (kind == Kind.SHADOW && !hasShadowPieces) {
            Eminus.LOGGER.warn("The device lacks {}: LOD keeps its joined faces whole in the shadow pass, and a"
                    + " shadow distortion opens gaps between them", DRAW_PARAMETERS);
        }
        Pipeline pipeline = foreign.pipeline(spec,
                FIRST_UNIT,
                ours -> {
                    String spliced = source.fragment().apply(ours.fragment());
                    String splicedVertex = source.vertex() == null ? null : source.vertex().apply(ours.vertex());
                    built[0] = new ProgramSource(name, null, null, null, null, spliced, programSet, properties, null);
                    // A vertex stage Iris patches carries its smooth outputs to our fragment divided by w.
                    boolean isHook = source.vertexStage().isHook();
                    Map<PatchShaderType, String> patched = TransformPatcher.patchDHTerrain(name,
                            isHook ? null : splicedVertex, null, null, null, spliced, irisPipeline.getTextureMap());
                    ShaderPrinter.printProgram(name).addSources(patched).print();
                    String vertex = splicedVertex == null ? ours.vertex()
                            : isHook ? CORE_VERSION.matcher(splicedVertex).replaceFirst(CORE_PROFILE)
                                    : Objects.requireNonNull(patched.get(PatchShaderType.VERTEX), PATCHED);
                    return new ShaderSources(hasShadowPieces ? PackSources.withExtension(vertex, DRAW_PARAMETERS) : vertex,
                            Objects.requireNonNull(patched.get(PatchShaderType.FRAGMENT), PATCHED));
                });
        return bound(foreign, irisPipeline, programSet, pipeline, built[0], source, kind);
    }

    public static @Nullable PackProgram buildScreenProbe(FarDraw draw, Foreign foreign, IrisRenderingPipeline irisPipeline,
            ProgramSet programSet, ShaderProperties properties, PackPath.Source source, boolean isAnimated) {
        String name = source.programName();
        Location location = new Location(Eminus.MODID, LOCATION_PREFIX + source.file() + SCREEN_PROBE_SUFFIX);
        ProgramSource[] built = new ProgramSource[1];
        Pipeline pipeline = foreign.pipeline(
                draw.packScreenProbePipeline(location, isAnimated),
                FIRST_UNIT,
                ours -> {
                    String splicedVertex = Objects.requireNonNull(source.vertex(), HOOKED).apply(ours.vertex());
                    built[0] = new ProgramSource(name, null, null, null, null, source.fragment().apply(ours.fragment()),
                            programSet, properties, null);
                    return new ShaderSources(CORE_VERSION.matcher(splicedVertex).replaceFirst(CORE_PROFILE),
                            ours.fragment());
                });
        return bound(foreign, irisPipeline, programSet, pipeline, built[0], source, Kind.OPAQUE);
    }

    private static @Nullable PackProgram bound(Foreign foreign, IrisRenderingPipeline irisPipeline,
            ProgramSet programSet, Pipeline pipeline, ProgramSource built, PackPath.Source source, Kind kind) {
        String name = source.programName();
        if (!pipeline.isCompiled()) {
            foreign.release(pipeline);
            return null;
        }

        int program = foreign.getProgramId(pipeline);
        Set<Integer> reserved = IntStream.range(0, foreign.getTextureUnitCount(pipeline)).boxed().collect(Collectors.toSet());
        GL20C.glUseProgram(program);
        try {
            ProgramUniforms.Builder uniforms = ProgramUniforms.builder(name, program);
            ProgramSamplers.Builder samplers = ProgramSamplers.builder(program, reserved);
            ProgramImages.Builder images = ProgramImages.builder(program);
            CustomUniforms customUniforms = irisPipeline.getCustomUniforms();
            CommonUniforms.addDynamicUniforms(uniforms, FogMode.PER_VERTEX);
            customUniforms.assignTo(uniforms);
            BuiltinReplacementUniforms.addBuiltinReplacementUniforms(uniforms);
            irisPipeline.addGbufferOrShadowSamplers(samplers, images, switch (kind) {
                case OPAQUE, BEAM -> irisPipeline::getFlippedAfterPrepare;
                case TRANSLUCENT, BEAM_GLOW -> irisPipeline::getFlippedAfterTranslucent;
                case SHADOW, SHADOW_TRANSLUCENT -> irisPipeline::getFlippedBeforeShadow;
            }, kind.isShadow(), false, true, false);
            Object pass = new Object();
            customUniforms.mapholderToPass(uniforms, pass);
            Optional<ProgramSource> game = source.isFollowingGameBlend() ? GameProgram.resolve(programSet, kind)
                    : Optional.empty();
            return new PackProgram(foreign, pipeline, built, pass, customUniforms, uniforms.buildUniforms(),
                    samplers.build(), images.build(), blend(built, game));
        } catch (RuntimeException refused) {
            Eminus.LOGGER.error("Shader pack file {} did not bind to the pack: {}", source.file(), refused.toString());
            foreign.release(pipeline);
            return null;
        } finally {
            GL20C.glUseProgram(NO_PROGRAM);
        }
    }

    private static String suffix(FarDraw.@Nullable TranslucentStep step) {
        return step == null || step == FarDraw.TranslucentStep.FRONT ? NO_SUFFIX
                : "_" + step.name().toLowerCase(Locale.ROOT);
    }

    public ProgramSource getSource() {
        return source;
    }

    public void release() {
        foreign.release(pipeline);
    }

    public void drawOpaque(FarDraw draw, GlFramebuffer framebuffer) {
        FarTarget target = draw.getTarget();
        try (Pass farPass = open(framebuffer, target.getWidthPixels(), target.getHeightPixels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.bind(farPass);
            draw.drawOpaque(farPass);
        } finally {
            restore();
        }
    }

    public void drawScreenProbe(FarDraw draw, GlFramebuffer framebuffer) {
        Texture probe = draw.getTarget().screenProbe();
        try (Pass farPass = open(framebuffer, probe.getWidthTexels(), probe.getHeightTexels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.bind(farPass);
            draw.drawScreenProbe(farPass);
        } finally {
            restore();
        }
    }

    public void drawTranslucent(FarDraw draw, GlFramebuffer framebuffer, Consumer<Pass> bindDepth) {
        FarTarget target = draw.getTarget();
        try (Pass farPass = open(framebuffer, target.getWidthPixels(), target.getHeightPixels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.bind(farPass);
            bindDepth.accept(farPass);
            draw.drawTranslucent(farPass);
        } finally {
            restore();
        }
    }

    public void drawBeams(FarDraw draw, GlFramebuffer framebuffer) {
        FarTarget target = draw.getTarget();
        try (Pass farPass = open(framebuffer, target.getWidthPixels(), target.getHeightPixels())) {
            use(farPass, draw.getView(), draw.getProjection(), draw.getLightmap());
            draw.drawBeams(farPass);
        } finally {
            restore();
        }
    }

    public void drawShadow(FarDraw draw, FarShadow shadow, GlFramebuffer framebuffer, int resolution, boolean isTranslucent) {
        try (Pass farPass = open(framebuffer, resolution, resolution)) {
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

    private Pass open(GlFramebuffer framebuffer, int widthPixels, int heightPixels) {
        return foreign.pass(framebuffer.getId(), widthPixels, heightPixels, source.getDirectives().getDrawBuffers().length);
    }

    private void use(Pass farPass, Matrix4fc view, Matrix4fc projection, Texture lightmap) {
        farPass.pipeline(pipeline);
        samplers.update();
        uniforms.update();
        customUniforms.push(pass);
        images.update();
        matrices(view, projection);
        zeroAttribute(dhExtra);
        zeroAttribute(dhPosition);
        IrisRenderSystem.bindTextureToUnit(GL11C.GL_TEXTURE_2D, IrisSamplers.LIGHTMAP_TEXTURE_UNIT,
                foreign.getTextureId(lightmap));
        if (blendMode != null) {
            blendMode.apply();
        }
        bufferBlends.forEach(BufferBlendOverride::apply);
    }

    private static void restore() {
        ProgramUniforms.clearActiveUniforms();
        ProgramSamplers.clearActiveSamplers();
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

    private static List<BufferBlendOverride> bufferBlends(int[] drawBuffers,
            List<BufferBlendInformation> informations) {
        List<BufferBlendOverride> overrides = new ArrayList<>();
        informations.forEach(information -> {
            int index = Ints.indexOf(drawBuffers, information.index());
            if (index >= 0) {
                overrides.add(new BufferBlendOverride(index, information.blendMode()));
            }
        });
        return overrides;
    }
}
