package com.eminus.render.far.client;

import java.util.OptionalDouble;

import com.eminus.Eminus;
import com.eminus.beam.client.BeamPass;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Location;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Blend;
import com.eminus.gpu.pipeline.DepthCompare;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;
import com.eminus.handoff.client.NearSectionTable;
import com.eminus.model.client.ModelPublisher;
import com.eminus.model.port.VariantDraw;
import com.eminus.render.arena.client.GeometryArena;
import com.eminus.render.backend.DepthConvention;
import com.eminus.render.far.client.pass.AlphaCut;
import com.eminus.render.far.client.pass.FarFrame;
import com.eminus.render.far.client.pass.FarQuads;
import com.eminus.render.far.client.pass.FarTarget;
import com.eminus.render.far.client.shadow.FarShadow;
import com.eminus.render.far.client.shadow.ShadowQuads;

import com.uber.nullaway.annotations.Initializer;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class FarDraw {
    private static final Location PACK_SHADER = new Location(Eminus.MODID, "core/far_pack");
    private static final float NO_CUTOUT = 0.0F;
    private static final String FRONT_DEPTH_CLEAR_LABEL = "eminus-pack-translucent-front-depth-clear";
    private static final String SCREEN_PROBE_CLEAR_LABEL = "eminus-pack-screen-probe-clear";
    private static final int SCREEN_PROBE_CORNERS = 3;

    private final Gpu gpu;
    private final DepthConvention depth;
    private final VariantDraw variantDraw;
    private final GeometryArena arena;
    private final ModelPublisher models;
    private final FarFrame frame;
    private final NearSectionTable nearSections;
    private final FarTarget target;
    private final BeamPass beams;
    private final ShadowQuads shadowQuads;
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f previousProjection = new Matrix4f();
    private final Matrix4f view = new Matrix4f();

    private Buffer commands;
    private int opaqueCount;
    private int translucentCount;
    private Texture lightmap;
    private Sampler atlas;
    private int farBlocks;

    public enum PackVertex {
        OURS,
        HOOK,
        PROGRAM,
        SHADOW_PROGRAM;

        public boolean isHook() {
            return this == HOOK;
        }
    }

    public enum TranslucentStep {
        FRONT_DEPTH,
        SECOND_DEPTH,
        BEHIND,
        FRONT,
        DEPTH;

        public boolean isDrawingColor() {
            return this == BEHIND || this == FRONT;
        }
    }

    FarDraw(Gpu gpu, DepthConvention depth, VariantDraw variantDraw, GeometryArena arena, ModelPublisher models,
            FarFrame frame, NearSectionTable nearSections, FarTarget target, BeamPass beams) {
        this.gpu = gpu;
        this.depth = depth;
        this.variantDraw = variantDraw;
        this.arena = arena;
        this.models = models;
        this.frame = frame;
        this.nearSections = nearSections;
        this.target = target;
        this.beams = beams;
        this.shadowQuads = ShadowQuads.of(gpu.getCapabilities());
    }

    @Initializer
    void frame(Buffer commands, int opaqueCount, int translucentCount, Texture lightmap, Sampler atlas,
            Matrix4fc projection, Matrix4fc view, int farBlocks) {
        previousProjection.set(this.projection);
        depth.forward(projection, this.projection);
        this.view.set(view);
        this.commands = commands;
        this.opaqueCount = opaqueCount;
        this.translucentCount = translucentCount;
        this.lightmap = lightmap;
        this.atlas = atlas;
        this.farBlocks = farBlocks;
    }

    public Gpu getGpu() {
        return gpu;
    }

    public FarTarget getTarget() {
        return target;
    }

    public Texture getLightmap() {
        return lightmap;
    }

    public Matrix4fc getProjection() {
        return projection;
    }

    public Matrix4fc getPreviousProjection() {
        return previousProjection;
    }

    public Matrix4fc getView() {
        return view;
    }

    public int getFarBlocks() {
        return farBlocks;
    }

    // mc/26.3: its pack host clears the screen probe to it on the game's GPU path.
    public double getFarthestDepth() {
        return depth.farthest();
    }

    public PipelineSpec packOpaquePipeline(Location location, PackVertex vertex, boolean isAnimated, boolean hasSeparateAo,
            @Nullable AlphaCut cut, boolean hasPackCuts) {
        PipelineSpec.Builder builder = defineDepth(coverage(pack(location, cut, null, true, depth.compare(), true,
                vertex, isAnimated), hasPackCuts));
        return hasSeparateAo ? builder.withDefine("SEPARATE_AO").build() : builder.build();
    }

    public PipelineSpec packTranslucentPipeline(Location location, TranslucentStep step, PackVertex vertex,
            boolean isAnimated, boolean hasSeparateAo, @Nullable AlphaCut cut) {
        PipelineSpec.Builder builder = switch (step) {
            case FRONT_DEPTH -> FarQuads.inFrontOfOpaque(
                    pack(location, cut, null, false, depth.compare(), true, vertex, isAnimated));
            case SECOND_DEPTH -> FarQuads.behindFront(
                    pack(location, cut, null, false, depth.compare(), true, vertex, isAnimated));
            case BEHIND -> FarQuads.behindFront(
                    pack(location, cut, Blend.TRANSLUCENT, true, depth.compare(), false, vertex, isAnimated));
            case FRONT -> pack(location, cut, Blend.TRANSLUCENT, true, DepthCompare.EQUAL, false, vertex, isAnimated);
            case DEPTH -> pack(location, cut, null, false, depth.compare(), true, vertex, isAnimated);
        };
        defineDepth(builder.withDefine("TRANSLUCENT_PASS"));
        return hasSeparateAo && step.isDrawingColor() ? builder.withDefine("SEPARATE_AO").build() : builder.build();
    }

    public PipelineSpec packBeamPipeline(Location location, boolean isGlowing, PackVertex vertex, boolean isAnimated) {
        return withVertex(BeamPass.packPipeline(location, isGlowing, depth), vertex, isAnimated).build();
    }

    public PipelineSpec packScreenProbePipeline(Location location, boolean isAnimated) {
        return pack(location, null, null, false, depth.compare(), true, PackVertex.HOOK, isAnimated)
                .withDefine("EMINUS_SCREEN_PROBE")
                .withDefine("EMINUS_PROBE_TEXELS", FarTarget.SCREEN_PROBE_TEXELS)
                .build();
    }

    private PipelineSpec.Builder pack(Location location, @Nullable AlphaCut cut, @Nullable Blend blend,
            boolean isWritingColor, DepthCompare compare, boolean isWritingDepth, PackVertex vertex, boolean isAnimated) {
        return withVertex(packShader(location, cut)
                .withColorTarget(FarTarget.COLOR_FORMAT, blend, isWritingColor)
                .withDepthTest(compare, isWritingDepth), vertex, isAnimated);
    }

    // Under a pack Iris clears the shadow depth to 1.0 and draws it forward, whatever the game's own direction.
    public PipelineSpec shadowPipeline(Location location, boolean isTranslucent, PackVertex vertex, boolean isAnimated,
            @Nullable AlphaCut cut, boolean hasPackCuts) {
        PipelineSpec.Builder builder = packShader(location, cut)
                .withColorTarget(FarTarget.COLOR_FORMAT, null, true)
                .withDepthTest(DepthConvention.of(depth.isZeroToOne(), false).compare(), true);
        builder = withVertex(isTranslucent ? builder.withDefine("TRANSLUCENT_PASS") : coverage(builder, hasPackCuts),
                vertex, isAnimated);
        if (vertex.isHook() && depth.isZeroToOne()) {
            builder.withDefine("SHADOW_ZERO_TO_ONE");
        }
        return shadowQuads.defineShadowPass(builder).build();
    }

    public boolean hasShadowPieces() {
        return shadowQuads.isPieces();
    }

    ShadowQuads getShadowQuads() {
        return shadowQuads;
    }

    private PipelineSpec.Builder packShader(Location location, @Nullable AlphaCut cut) {
        PipelineSpec.Builder builder = FarQuads.pipeline(location, PACK_SHADER,
                cut == null ? NO_CUTOUT : cut.reference(), gpu.getCapabilities(), variantDraw);
        return cut == null ? builder : cut.define(builder);
    }

    private PipelineSpec.Builder defineDepth(PipelineSpec.Builder builder) {
        return depth.isReversed() ? builder.withDefine("EMINUS_DEPTH_REVERSED") : builder;
    }

    private static PipelineSpec.Builder coverage(PipelineSpec.Builder builder, boolean hasPackCuts) {
        return hasPackCuts ? builder : builder.withDefine("FULL_COVERAGE");
    }

    private static PipelineSpec.Builder withVertex(PipelineSpec.Builder builder, PackVertex vertex, boolean isAnimated) {
        return switch (vertex) {
            case OURS -> builder;
            case HOOK -> isAnimated ? builder.withDefine("PACK_VERTEX")
                    : builder.withDefine("PACK_VERTEX").withDefine("STILL");
            case PROGRAM -> program(builder);
            case SHADOW_PROGRAM -> program(builder).withDefine("PACK_SHADOW_PROGRAM");
        };
    }

    private static PipelineSpec.Builder program(PipelineSpec.Builder builder) {
        return builder.withDefine("DH_PROGRAM");
    }

    public void bind(Pass pass) {
        FarQuads.bind(pass, arena, models, null, atlas, frame.getBuffer(), nearSections.getTexels());
    }

    public void bindOpaqueDepth(Pass pass) {
        FarQuads.bindOpaqueDepth(pass, target.getDepth());
    }

    public void bindFrontDepth(Pass pass) {
        FarQuads.bindFrontDepth(pass, target.getFrontDepth());
    }

    public void bindSecondDepth(Pass pass) {
        FarQuads.bindFrontDepth(pass, target.getSecondDepth());
    }

    public void clearFrontDepth() {
        gpu.pass(PassSpec.of(FRONT_DEPTH_CLEAR_LABEL, target.getColor(), null)
                .withDepth(target.getFrontDepth(), OptionalDouble.of(depth.farthest()))).close();
    }

    public void clearScreenProbe() {
        gpu.pass(PassSpec.of(SCREEN_PROBE_CLEAR_LABEL, target.getColor(), null)
                .withDepth(target.screenProbe(), OptionalDouble.of(depth.farthest()))).close();
    }

    public void bindShadow(Pass pass, FarShadow shadow) {
        FarQuads.bind(pass, arena, models, null, atlas, shadow.getFrameBuffer(), shadow.getNearTexels());
    }

    public void drawOpaque(Pass pass) {
        if (opaqueCount > 0) {
            pass.drawIndexedIndirect(commands, 0, opaqueCount);
        }
    }

    public void drawTranslucent(Pass pass) {
        if (translucentCount > 0) {
            pass.drawIndexedIndirect(commands, opaqueCount, translucentCount);
        }
    }

    public void drawScreenProbe(Pass pass) {
        pass.draw(FarTarget.SCREEN_PROBE_TEXELS * SCREEN_PROBE_CORNERS);
    }

    public boolean hasBeams() {
        return beams.isDrawingAny();
    }

    public void drawBeams(Pass pass) {
        beams.drawPack(pass, frame.getBuffer());
    }
}
