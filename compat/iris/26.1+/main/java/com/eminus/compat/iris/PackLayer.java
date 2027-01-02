package com.eminus.compat.iris;

import java.util.Optional;

import com.eminus.Eminus;
import com.eminus.cell.FarDistance;
import com.eminus.compat.iris.contract.ContractPath;
import com.eminus.compat.iris.dh.DhPath;
import com.eminus.compat.iris.mixin.ShaderPackAccessor;
import com.eminus.compat.iris.program.PackAlphaTest;
import com.eminus.compat.iris.program.PackPath;
import com.eminus.compat.iris.program.PackProgram;
import com.eminus.compat.iris.program.PackSlot;
import com.eminus.compat.iris.source.LodShadowReaders;
import com.eminus.compat.iris.state.IrisFarState;
import com.eminus.compat.iris.state.ShadowProjection;
import com.eminus.gpu.Foreign;
import com.eminus.gpu.texture.Texture;
import com.eminus.model.PackBlocks;
import com.eminus.render.far.client.FarDraw;
import com.eminus.render.far.client.FarRenderer;
import com.eminus.render.far.client.pass.AlphaCuts;
import com.eminus.render.far.client.pass.FarTarget;
import com.eminus.render.far.client.pass.MergedDepthPass;
import com.eminus.render.far.client.shadow.FarShadow;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;

import net.minecraft.client.Minecraft;

import it.unimi.dsi.fastutil.ints.IntSet;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

final class PackLayer {
    private static final int NO_REACH_CHUNKS = 0;
    private static final float HAND_DEPTH = 0.5F + HandRenderer.DEPTH * 0.5F;

    private static @Nullable PackLayer current;

    private final IrisRenderingPipeline pipeline;
    private final @Nullable PackPath path;
    private final @Nullable ProgramSet programSet;
    private final @Nullable ShaderProperties properties;
    private final AlphaCuts overFrame;
    private final boolean isLodShadowRead;
    private final boolean isWideLodShadowRead;

    private @Nullable FarRenderer builtFor;
    private @Nullable PackProgram opaque;
    private @Nullable PackProgram translucentFrontDepth;
    private @Nullable PackProgram translucentSecondDepth;
    private @Nullable PackProgram translucentBehind;
    private @Nullable PackProgram translucent;
    private @Nullable PackProgram translucentDepth;
    private @Nullable PackProgram shadow;
    private @Nullable PackProgram shadowTranslucent;
    private @Nullable PackProgram beam;
    private @Nullable PackProgram beamGlow;
    private @Nullable PackProgram screenProbe;
    private @Nullable GlFramebuffer opaqueFramebuffer;
    private @Nullable GlFramebuffer translucentFramebuffer;
    private @Nullable GlFramebuffer shadowFramebuffer;
    private @Nullable GlFramebuffer beamFramebuffer;
    private @Nullable GlFramebuffer beamGlowFramebuffer;
    private @Nullable FarDraw drawn;
    private @Nullable FarShadow shadowDrawn;
    private FarDraw.@Nullable PackVertex opaqueVertex;
    private final Matrix4f gameInverse = new Matrix4f();
    private final Matrix4f mergedProjection = new Matrix4f();
    private boolean isMergePending;

    private PackLayer(IrisRenderingPipeline pipeline, @Nullable ShaderPack pack, NamespacedId dimension) {
        this.pipeline = pipeline;
        if (pack == null) {
            path = null;
            programSet = null;
            properties = null;
            overFrame = AlphaCuts.OWN;
            isLodShadowRead = false;
            isWideLodShadowRead = false;
            return;
        }

        programSet = pack.getProgramSet(dimension);
        isLodShadowRead = LodShadowReaders.isReadBy(programSet);
        isWideLodShadowRead = LodShadowReaders.isWideReadBy(programSet);
        PackPath contract = ContractPath.detect(pack, dimension, programSet);
        path = contract != null ? contract : DhPath.detect(pack, pipeline, programSet);
        properties = ((ShaderPackAccessor) pack).eminus$shaderProperties();
        overFrame = PackAlphaTest.overFrame(programSet);
    }

    static AlphaCuts overFrameCuts() {
        return Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline iris
                ? of(iris).overFrame : AlphaCuts.OWN;
    }

    @SuppressWarnings("ReferenceEquality")
    static PackBlocks nextPackBlocks(PackBlocks rendered, boolean areLodAnimationsOn) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        if (pipeline == null) {
            return rendered;
        }

        if (!(pipeline instanceof IrisRenderingPipeline iris)) {
            return PackBlocks.NONE;
        }

        PackPath path = of(iris).path;
        if (path == null) {
            return PackBlocks.NONE;
        }

        PackBlocks pack = path.getPackBlocks(iris);
        if (pack == null) {
            return rendered;
        }

        IntSet moved = areLodAnimationsOn ? pack.moved() : IntSet.of();
        return pack.ids() == rendered.ids() && moved.equals(rendered.moved()) ? rendered
                : new PackBlocks(pack.ids(), moved);
    }

    static boolean tryPrepareFor(FarRenderer renderer) {
        boolean isReady = Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline
                && of(pipeline).tryBuild(renderer);
        if (!isReady) {
            IrisFarState.clear();
        }
        return isReady;
    }

    static boolean isDrawingThroughDhPrograms() {
        return current != null && current.path != null && current.path.isDistantHorizons();
    }

    static void draw(FarRenderer renderer, Object pipeline, PackSlot slot) {
        PackLayer layer = of((IrisRenderingPipeline) pipeline);
        if (slot == PackSlot.BEFORE_DEFERRED) {
            layer.drawOpaque(renderer);
        } else if (layer.path != null && layer.path.getTranslucentSlot() == slot) {
            layer.drawTranslucent();
        }
        if (slot == PackSlot.BEFORE_COMPOSITES) {
            layer.mergeDepth(renderer);
        }
    }

    static void drawShadow(FarRenderer renderer, Matrix4fc shadowView, Matrix4fc shadowProjection) {
        if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) {
            return;
        }

        PackLayer layer = of(pipeline);
        layer.shadowDrawn = null;
        if (!layer.tryBuild(renderer) || layer.shadow == null || layer.shadowFramebuffer == null
                || Boolean.getBoolean(IrisShaderPack.SHADOW_OFF_PROPERTY)) {
            return;
        }

        FarShadow drawn = renderer.shadowFrame(Minecraft.getInstance(), shadowView,
                ShadowProjection.toPackRange(shadowProjection));
        if (drawn == null) {
            return;
        }

        if (drawn.getOpaqueCount() > 0) {
            layer.shadow.drawShadow(renderer.getFarDraw(), drawn, layer.shadowFramebuffer, ShadowRenderer.RESOLUTION,
                    false);
        }
        layer.shadowDrawn = drawn;
    }

    static void drawShadowTranslucent(FarRenderer renderer) {
        if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) {
            return;
        }

        PackLayer layer = of(pipeline);
        FarShadow drawn = layer.shadowDrawn;
        layer.shadowDrawn = null;
        if (drawn == null || drawn.getTranslucentCount() == 0 || layer.shadowTranslucent == null
                || layer.shadowFramebuffer == null || layer.builtFor != renderer || Boolean.getBoolean(IrisShaderPack.SHADOW_TRANSLUCENT_OFF_PROPERTY)) {
            return;
        }

        pipeline.setPhase(WorldRenderingPhase.TERRAIN_TRANSLUCENT);
        try {
            layer.shadowTranslucent.drawShadow(renderer.getFarDraw(), drawn, layer.shadowFramebuffer,
                    ShadowRenderer.RESOLUTION, true);
        } finally {
            pipeline.setPhase(WorldRenderingPhase.NONE);
        }
    }

    static int shadowReachChunks(int irisChunks) {
        int ours = current == null || (current.shadow == null && !IrisFarState.isDistantHorizons()) ? NO_REACH_CHUNKS
                : Math.ceilDiv(IrisFarState.getRenderDistanceBlocks(), FarDistance.BLOCKS_PER_CHUNK);
        return Math.max(irisChunks, ours);
    }

    @SuppressWarnings("ReferenceEquality")
    static boolean isCastingShadow(FarRenderer renderer) {
        return current != null && current.builtFor == renderer && current.shadow != null && current.isLodShadowRead;
    }

    static boolean isWideLodShadowRead() {
        return current != null && current.isWideLodShadowRead;
    }

    @SuppressWarnings("ReferenceEquality")
    static void destroyed(Object pipeline) {
        if (current != null && current.pipeline == pipeline) {
            current.release();
            current = null;
            IrisFarState.clear();
        }
    }

    static void rendererStopped() {
        IrisFarState.clear();
        if (current != null) {
            current.builtFor = null;
            current.opaque = null;
            current.translucentFrontDepth = null;
            current.translucentSecondDepth = null;
            current.translucentBehind = null;
            current.translucent = null;
            current.translucentDepth = null;
            current.shadow = null;
            current.shadowTranslucent = null;
            current.beam = null;
            current.beamGlow = null;
            current.screenProbe = null;
            current.drawn = null;
            current.shadowDrawn = null;
        }
    }

    @SuppressWarnings("ReferenceEquality")
    private static PackLayer of(IrisRenderingPipeline pipeline) {
        if (current == null || current.pipeline != pipeline) {
            if (current != null) {
                current.release();
            }
            current = new PackLayer(pipeline, Iris.getCurrentPack().orElse(null), Iris.getCurrentDimension());
        }
        return current;
    }

    private boolean tryBuild(FarRenderer renderer) {
        if (path == null) {
            return false;
        }

        if (builtFor != renderer) {
            build(renderer, path);
        }
        return opaque != null && translucent != null;
    }

    private void build(FarRenderer renderer, PackPath chosen) {
        builtFor = renderer;
        forgetPrograms();
        FarDraw draw = renderer.getFarDraw();
        Optional<Foreign> foreign = draw.getGpu().getForeign();
        if (foreign.isEmpty()) {
            Eminus.LOGGER.warn("Shader pack file {} is not used: the far layer runs on the game's GPU path",
                    chosen.getFile());
            return;
        }

        PackProgram builtOpaque = program(draw, foreign.get(), PackProgram.Kind.OPAQUE, null);
        PackProgram builtFrontDepth = translucentProgram(draw, foreign.get(), FarDraw.TranslucentStep.FRONT_DEPTH,
                builtOpaque);
        PackProgram builtSecondDepth = translucentProgram(draw, foreign.get(), FarDraw.TranslucentStep.SECOND_DEPTH,
                builtFrontDepth);
        PackProgram builtBehind = translucentProgram(draw, foreign.get(), FarDraw.TranslucentStep.BEHIND,
                builtSecondDepth);
        PackProgram builtTranslucent = translucentProgram(draw, foreign.get(), FarDraw.TranslucentStep.FRONT,
                builtBehind);
        PackProgram builtDepth = translucentProgram(draw, foreign.get(), FarDraw.TranslucentStep.DEPTH,
                builtTranslucent);
        if (builtOpaque == null || builtFrontDepth == null || builtSecondDepth == null || builtBehind == null
                || builtTranslucent == null || builtDepth == null) {
            for (PackProgram program : new PackProgram[] {builtOpaque, builtFrontDepth, builtSecondDepth,
                    builtBehind, builtTranslucent}) {
                if (program != null) {
                    program.release();
                }
            }
            return;
        }

        createFramebuffers(builtOpaque, builtTranslucent);
        PackPath.Source opaqueSource = chosen.getSource(PackProgram.Kind.OPAQUE);
        opaqueVertex = opaqueSource == null ? null : opaqueSource.vertexStage();
        screenProbe = screenProbeProgram(draw, foreign.get(), opaqueSource);
        opaque = builtOpaque;
        translucentFrontDepth = builtFrontDepth;
        translucentSecondDepth = builtSecondDepth;
        translucentBehind = builtBehind;
        translucent = builtTranslucent;
        translucentDepth = builtDepth;
        buildShadow(draw, foreign.get());
        buildBeams(draw, foreign.get());
    }

    private void forgetPrograms() {
        opaque = null;
        translucentFrontDepth = null;
        translucentSecondDepth = null;
        translucentBehind = null;
        translucent = null;
        translucentDepth = null;
        shadow = null;
        shadowTranslucent = null;
        beam = null;
        beamGlow = null;
        screenProbe = null;
        shadowDrawn = null;
    }

    private void createFramebuffers(PackProgram builtOpaque, PackProgram builtTranslucent) {
        if (opaqueFramebuffer == null) {
            opaqueFramebuffer = pipeline.createDHFramebuffer(builtOpaque.getSource(), false);
        }
        if (translucentFramebuffer == null) {
            translucentFramebuffer = pipeline.createDHFramebuffer(builtTranslucent.getSource(), true);
        }
    }

    private void release() {
        for (PackProgram program : new PackProgram[] {opaque, translucentFrontDepth, translucentSecondDepth,
                translucentBehind, translucent, translucentDepth, shadow, shadowTranslucent, beam, beamGlow,
                screenProbe}) {
            if (program != null) {
                program.release();
            }
        }
        forgetPrograms();
    }

    private void buildShadow(FarDraw draw, Foreign foreign) {
        if (!pipeline.hasShadowRenderTargets()) {
            return;
        }

        PackProgram built = program(draw, foreign, PackProgram.Kind.SHADOW, null);
        if (built == null) {
            return;
        }

        if (shadowFramebuffer == null) {
            shadowFramebuffer = pipeline.createDHFramebufferShadow(built.getSource());
        }
        shadow = built;
        shadowTranslucent = program(draw, foreign, PackProgram.Kind.SHADOW_TRANSLUCENT, null);
    }

    private void buildBeams(FarDraw draw, Foreign foreign) {
        PackProgram builtBeam = program(draw, foreign, PackProgram.Kind.BEAM, null);
        PackProgram builtGlow = builtBeam == null ? null : program(draw, foreign, PackProgram.Kind.BEAM_GLOW, null);
        if (builtBeam == null || builtGlow == null) {
            if (builtBeam != null) {
                builtBeam.release();
            }
            return;
        }

        if (beamFramebuffer == null) {
            beamFramebuffer = pipeline.createDHFramebuffer(builtBeam.getSource(), false);
        }
        if (beamGlowFramebuffer == null) {
            beamGlowFramebuffer = pipeline.createDHFramebuffer(builtGlow.getSource(), true);
        }
        beam = builtBeam;
        beamGlow = builtGlow;
    }

    private @Nullable PackProgram translucentProgram(FarDraw draw, Foreign foreign, FarDraw.TranslucentStep step,
            @Nullable PackProgram before) {
        return before == null ? null : program(draw, foreign, PackProgram.Kind.TRANSLUCENT, step);
    }

    private @Nullable PackProgram screenProbeProgram(FarDraw draw, Foreign foreign, PackPath.@Nullable Source source) {
        if (source == null || !source.vertexStage().isHook() || programSet == null || properties == null) {
            return null;
        }

        return PackProgram.buildScreenProbe(draw, foreign, pipeline, programSet, properties, source,
                IrisShaderPack.areLodAnimationsChosen());
    }

    private @Nullable PackProgram program(FarDraw draw, Foreign foreign, PackProgram.Kind kind,
            FarDraw.@Nullable TranslucentStep step) {
        if (path == null || programSet == null || properties == null) {
            return null;
        }

        PackPath.Source source = path.getSource(kind);
        return source == null ? null
                : PackProgram.build(draw, foreign, pipeline, programSet, properties, source, kind, step,
                        IrisShaderPack.areLodAnimationsChosen());
    }

    private void drawOpaque(FarRenderer renderer) {
        drawn = null;
        if (path == null || !tryBuild(renderer) || opaque == null || opaqueFramebuffer == null) {
            IrisFarState.clear();
            return;
        }

        FarDraw draw = renderer.packFrame(Minecraft.getInstance());
        if (draw == null) {
            IrisFarState.clear();
            return;
        }

        Foreign foreign = draw.getGpu().getForeign().orElseThrow();
        FarTarget target = draw.getTarget();
        int depthTextureId = foreign.getTextureId(target.getDepth());
        IrisFarState.write(depthTextureId, foreign.getTextureId(target.opaqueDepth()), draw.getProjection(),
                draw.getPreviousProjection(), draw.getFarBlocks(), path.isDistantHorizons());
        opaqueFramebuffer.addDepthAttachmentBypass(depthTextureId);
        opaque.drawOpaque(draw, opaqueFramebuffer);
        if (opaqueVertex == FarDraw.PackVertex.OURS) {
            renderer.buildOcclusion();
        } else if (opaqueVertex == FarDraw.PackVertex.HOOK) {
            renderer.buildOccluderOcclusion(drawScreenProbe(draw, foreign, target, depthTextureId));
        }
        if (beam != null && beamFramebuffer != null && draw.hasBeams()) {
            beamFramebuffer.addDepthAttachmentBypass(depthTextureId);
            beam.drawBeams(draw, beamFramebuffer);
        }
        foreign.copyDepth(target.getColor(), target.getDepth(), target.opaqueDepth());
        mergeOpaqueDepth(renderer, foreign, target);
        drawn = draw;
    }

    private @Nullable Texture drawScreenProbe(FarDraw draw, Foreign foreign, FarTarget target, int depthTextureId) {
        if (screenProbe == null || opaqueFramebuffer == null) {
            return null;
        }

        Texture probe = target.screenProbe();
        draw.clearScreenProbe();
        opaqueFramebuffer.addDepthAttachmentBypass(foreign.getTextureId(probe));
        screenProbe.drawScreenProbe(draw, opaqueFramebuffer);
        opaqueFramebuffer.addDepthAttachmentBypass(depthTextureId);
        return probe;
    }

    private void mergeOpaqueDepth(FarRenderer renderer, Foreign foreign, FarTarget target) {
        Matrix4fc game = CapturedRenderingState.INSTANCE.getGbufferProjection();
        renderer.mergeOpaqueDepth(game.invert(gameInverse), IrisFarState.getProjectionInverse(), HAND_DEPTH);
        IrisFarState.writeMerged(foreign.getTextureId(target.mergedDepth()), foreign.getTextureId(target.mergedOpaqueDepth()),
                MergedDepthPass.projection(game, mergedProjection));
        isMergePending = true;
    }

    private void mergeDepth(FarRenderer renderer) {
        if (!isMergePending) {
            return;
        }

        isMergePending = false;
        renderer.mergeDepth(CapturedRenderingState.INSTANCE.getGbufferProjection().invert(gameInverse),
                IrisFarState.getProjectionInverse(), HAND_DEPTH);
    }

    private void drawTranslucent() {
        FarDraw draw = drawn;
        drawn = null;
        if (draw == null || translucentFrontDepth == null || translucentSecondDepth == null
                || translucentBehind == null || translucent == null || translucentDepth == null
                || translucentFramebuffer == null) {
            return;
        }

        Foreign foreign = draw.getGpu().getForeign().orElseThrow();
        FarTarget target = draw.getTarget();
        int depthTextureId = foreign.getTextureId(target.getDepth());
        if (beamGlow != null && beamGlowFramebuffer != null && draw.hasBeams()) {
            beamGlowFramebuffer.addDepthAttachmentBypass(depthTextureId);
            beamGlow.drawBeams(draw, beamGlowFramebuffer);
        }
        int frontDepthTextureId = foreign.getTextureId(target.getFrontDepth());
        int secondDepthTextureId = foreign.getTextureId(target.getSecondDepth());
        draw.clearFrontDepth();
        translucentFramebuffer.addDepthAttachmentBypass(frontDepthTextureId);
        translucentFrontDepth.drawTranslucent(draw, translucentFramebuffer, draw::bindOpaqueDepth);
        // A second depth sampler would take the pack program past the texture units the game tracks.
        foreign.copyDepth(target.getColor(), target.getDepth(), target.getSecondDepth());
        translucentFramebuffer.addDepthAttachmentBypass(secondDepthTextureId);
        translucentSecondDepth.drawTranslucent(draw, translucentFramebuffer, draw::bindFrontDepth);
        translucentFramebuffer.addDepthAttachmentBypass(depthTextureId);
        translucentBehind.drawTranslucent(draw, translucentFramebuffer, draw::bindSecondDepth);
        translucentFramebuffer.addDepthAttachmentBypass(secondDepthTextureId);
        translucent.drawTranslucent(draw, translucentFramebuffer, pass -> { });
        translucentFramebuffer.addDepthAttachmentBypass(frontDepthTextureId);
        translucent.drawTranslucent(draw, translucentFramebuffer, pass -> { });
        translucentFramebuffer.addDepthAttachmentBypass(depthTextureId);
        translucentDepth.drawTranslucent(draw, translucentFramebuffer, pass -> { });
    }
}
