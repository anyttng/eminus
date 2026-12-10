package com.eminus.compat.iris;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

import com.eminus.Eminus;
import com.eminus.client.render.far.FarDraw;
import com.eminus.client.render.far.FarShadow;
import com.eminus.client.render.far.FarTarget;
import com.eminus.gpu.Foreign;
import com.eminus.gpu.GameObjects;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Location;
import com.eminus.gpu.ShaderSources;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.blending.BufferBlendInformation;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.targets.RenderFramebuffer;

import org.jspecify.annotations.Nullable;

public final class PackProgram {
    private static final String LOCATION_PREFIX = "pack";
    private static final String NO_SUFFIX = "";
    private static final String STEPPED = "a translucent program names its step";
    private static final Pattern CORE_VERSION = Pattern.compile("#version\\s+(\\d+)\\s+compatibility");
    private static final String CORE_PROFILE = "#version $1 core";
    private static final String PATCHED = "patchDHTerrain returns every stage it was handed";
    private static final String SCREEN_PROBE_SUFFIX = "_screen_probe";
    private static final String HOOKED = "a screen probe runs the pack's vertex hook";
    private static final boolean IS_DEPTH_ONLY = true;
    private static final boolean CAN_PROBE_DRAW_ON_GAME = true;

    private final PackForm form;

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

    record LinkRequest(IrisRenderingPipeline irisPipeline, PipelineSpec spec, PackPath.Source source, Kind kind,
            boolean hasDrawParameters, boolean isDepthOnly, Function<ShaderSources, PackLink.Stages> stages,
            Function<ProgramSource, PackBlend<BlendModeOverride, BufferBlendInformation>> blendOf) {
    }

    private PackProgram(PackForm form) {
        this.form = form;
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

    static @Nullable PackProgram build(FarDraw draw, IrisRenderingPipeline irisPipeline, ProgramSet programSet,
            ShaderProperties properties, PackPath.Source source, Kind kind, FarDraw.@Nullable TranslucentStep step,
            PackFramebuffers framebuffers, boolean canDrawOnGame) {
        Location location = new Location(Eminus.MODID, LOCATION_PREFIX + source.file() + suffix(step));
        PipelineSpec spec = spec(draw, programSet, source, kind, step, location);
        boolean hasShadowPieces = kind.isShadow() && draw.hasShadowPieces();
        if (kind == Kind.SHADOW && !hasShadowPieces) {
            Eminus.LOGGER.warn("The device lacks {}: LOD keeps its joined faces whole in the shadow pass, and a"
                    + " shadow distortion opens gaps between them", PackLink.DRAW_PARAMETERS);
        }
        return bound(draw, framebuffers, canDrawOnGame && !kind.isShadow(), draw.getTarget().getDepth(),
                new LinkRequest(irisPipeline, spec, source, kind, hasShadowPieces, !IS_DEPTH_ONLY,
                        ours -> terrainStages(irisPipeline, programSet, properties, source, ours),
                        own -> blend(programSet, source, kind, own)));
    }

    static @Nullable PackProgram buildScreenProbe(FarDraw draw, IrisRenderingPipeline irisPipeline,
            ProgramSet programSet, ShaderProperties properties, PackPath.Source source,
            PackFramebuffers framebuffers) {
        Location location = new Location(Eminus.MODID, LOCATION_PREFIX + source.file() + SCREEN_PROBE_SUFFIX);
        PipelineSpec spec = draw.packScreenProbePipeline(location, IrisShaderPack.areLodAnimationsChosen());
        return bound(draw, framebuffers, CAN_PROBE_DRAW_ON_GAME, draw.getTarget().screenProbe(),
                new LinkRequest(irisPipeline, spec, source, Kind.OPAQUE, false, IS_DEPTH_ONLY,
                ours -> screenProbeStages(programSet, properties, source, ours),
                own -> blend(programSet, source, Kind.OPAQUE, own)));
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

    private static @Nullable PackProgram bound(FarDraw draw, PackFramebuffers framebuffers, boolean canDrawOnGame,
            Texture depth, LinkRequest request) {
        Gpu gpu = draw.getGpu();
        Optional<Foreign> foreign = gpu.getForeign();
        if (foreign.isPresent()) {
            OpenGlPackForm form = OpenGlPackForm.bind(foreign.get(), request);
            return form == null ? null : new PackProgram(form);
        }

        GameObjects objects = gpu.getGameObjects()
                .orElseThrow(() -> new IllegalStateException(PackTextures.NO_GPU_PATH));
        GamePackForm form = GamePackForm.link(gpu, objects, request, canDrawOnGame,
                own -> framebuffers.of(request.kind(), own),
                request.kind().isShadow() ? RenderFramebuffer::getDepthView
                        : framebuffer -> (GpuTextureView) objects.view(depth));
        return form == null ? null : new PackProgram(form);
    }

    private static String suffix(FarDraw.@Nullable TranslucentStep step) {
        return step == null || step == FarDraw.TranslucentStep.FRONT ? NO_SUFFIX
                : "_" + step.name().toLowerCase(Locale.ROOT);
    }

    ProgramSource getSource() {
        return form.getSource();
    }

    boolean canDraw() {
        return form.canDraw();
    }

    void release() {
        form.release();
    }

    void drawOpaque(FarDraw draw, RenderFramebuffer framebuffer, Texture depth) {
        drawOnTarget(draw, framebuffer, depth, farPass -> {
            draw.bind(farPass);
            draw.drawOpaque(farPass);
        });
    }

    void drawScreenProbe(FarDraw draw, RenderFramebuffer framebuffer) {
        PackTextures textures = PackTextures.of(draw.getGpu());
        Texture probe = draw.getTarget().screenProbe();
        form.draw(new PackForm.Target(framebuffer, textures.getGameView(probe), probe.getWidthTexels(),
                probe.getHeightTexels()), draw.getView(), draw.getProjection(),
                textures.getGameView(draw.getLightmap()), farPass -> {
                    draw.bind(farPass);
                    draw.drawScreenProbe(farPass);
                });
    }

    void drawTranslucent(FarDraw draw, RenderFramebuffer framebuffer, Texture depth, Consumer<Pass> bindDepth) {
        drawOnTarget(draw, framebuffer, depth, farPass -> {
            draw.bind(farPass);
            bindDepth.accept(farPass);
            draw.drawTranslucent(farPass);
        });
    }

    void drawBeams(FarDraw draw, RenderFramebuffer framebuffer, Texture depth) {
        drawOnTarget(draw, framebuffer, depth, draw::drawBeams);
    }

    void drawShadow(FarDraw draw, FarShadow shadow, RenderFramebuffer framebuffer, int resolution,
            boolean isTranslucent) {
        GpuTextureView lightmap = PackTextures.of(draw.getGpu()).getGameView(draw.getLightmap());
        form.draw(new PackForm.Target(framebuffer, framebuffer.getDepthView(), resolution, resolution),
                shadow.getView(), shadow.getProjection(), lightmap, farPass -> {
                    draw.bindShadow(farPass, shadow);
                    if (isTranslucent) {
                        shadow.drawTranslucent(farPass);
                    } else {
                        shadow.draw(farPass);
                    }
                });
    }

    private void drawOnTarget(FarDraw draw, RenderFramebuffer framebuffer, Texture depth, Consumer<Pass> commands) {
        PackTextures textures = PackTextures.of(draw.getGpu());
        FarTarget target = draw.getTarget();
        form.draw(new PackForm.Target(framebuffer, textures.getGameView(depth), target.getWidthPixels(),
                target.getHeightPixels()), draw.getView(), draw.getProjection(),
                textures.getGameView(draw.getLightmap()), commands);
    }

    private static PackBlend<BlendModeOverride, BufferBlendInformation> blend(ProgramSet programSet,
            PackPath.Source source, Kind kind, ProgramSource own) {
        Optional<ProgramSource> game = source.isFollowingGameBlend() ? GameProgram.resolve(programSet, kind)
                : Optional.empty();
        ProgramDirectives directives = own.getDirectives();
        return PackBlend.of(directives.getBlendModeOverride().orElse(null), directives.getBufferBlendOverrides(),
                game.flatMap(program -> program.getDirectives().getBlendModeOverride()).orElse(null),
                game.map(program -> program.getDirectives().getBufferBlendOverrides()).orElse(List.of()),
                BufferBlendInformation::index);
    }
}
