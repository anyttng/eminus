package com.eminus.render.far.client.shadow;

import java.util.EnumSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;

import com.eminus.Eminus;
import com.eminus.cell.CellFrame;
import com.eminus.frame.client.GameFrame;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Location;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.DepthCompare;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;
import com.eminus.handoff.client.NearSectionTable;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.model.client.ModelPublisher;
import com.eminus.model.port.VariantDraw;
import com.eminus.render.arena.MeshSlots;
import com.eminus.render.arena.client.GeometryArena;
import com.eminus.render.far.client.pass.FarQuads;
import com.eminus.render.far.shadow.SnappedLightView;

import it.unimi.dsi.fastutil.longs.Long2IntFunction;

import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class LodShadowMap implements AutoCloseable {
    private static final Location PIPELINE = new Location(Eminus.MODID, "far_lod_shadow");
    private static final String LABEL = "eminus-lod-shadow";
    private static final Set<TextureUsage> USAGE = EnumSet.of(TextureUsage.ATTACHMENT, TextureUsage.SAMPLED);
    private static final int MIP_COUNT = 1;
    private static final double CLEARED_DEPTH = 1.0;
    private static final ShadowQuads QUADS = ShadowQuads.WHOLE;

    private final Gpu gpu;
    private final Format depthFormat;
    private final Pipeline pipeline;
    private final FarShadow casters;
    private final NearSectionTable unownedNear;
    private final SnappedLightView light = new SnappedLightView();
    private final WideLodShadows wide;

    private boolean hasCasters;
    private @Nullable Texture depth;

    private LodShadowMap(Gpu gpu, Format depthFormat, Pipeline pipeline, FarShadow casters,
            NearSectionTable unownedNear, WideLodShadows wide) {
        this.gpu = gpu;
        this.depthFormat = depthFormat;
        this.pipeline = pipeline;
        this.casters = casters;
        this.unownedNear = unownedNear;
        this.wide = wide;
    }

    public static LodShadowMap create(Gpu gpu, Format depthFormat, VariantDraw variantDraw) {
        gpu.assertRenderThread();
        return new LodShadowMap(gpu, depthFormat,
                gpu.pipeline(QUADS.defineShadowPass(FarQuads.alphaDepthPipeline(PIPELINE, gpu.getCapabilities(),
                                variantDraw))
                        .withDepthTest(DepthCompare.LESS_OR_EQUAL, true)
                        .build()),
                FarShadow.create(gpu, QUADS), NearSectionTable.createUnowned(gpu),
                new WideLodShadows(gpu, depthFormat, QUADS));
    }

    public boolean tryWrite(List<MeshSummary> meshes, Long2IntFunction borderFaces, MeshSlots slots, CellFrame cells,
            GameFrame game, ModelPublisher models, Matrix4fc cameraViewProjection, Matrix4fc packView,
            Matrix4fc packProjection, int resolutionTexels, int wideReachBlocks) {
        if (!light.trySnap(packView, packProjection, resolutionTexels, game.eyeX(), game.eyeY(), game.eyeZ())) {
            return false;
        }

        hasCasters = casters.tryWrite(meshes, List.of(), borderFaces, slots, cells, game, models.getAtlas(),
                unownedNear, cameraViewProjection, light.getView(), packProjection);
        wide.write(meshes, borderFaces, slots, cells, game, models.getAtlas(), unownedNear, cameraViewProjection,
                light.getView(), packProjection, resolutionTexels, wideReachBlocks);
        return true;
    }

    public boolean tryDraw(GeometryArena arena, ModelPublisher models, Sampler atlas, int resolutionTexels) {
        gpu.assertRenderThread();
        if (!pipeline.isCompiled()) {
            return false;
        }

        try (Pass pass = gpu.pass(PassSpec.depthOnly(LABEL, target(resolutionTexels), OptionalDouble.of(CLEARED_DEPTH)))) {
            if (hasCasters) {
                draw(pass, casters, arena, models, atlas);
            }
        }
        wide.draw((pass, square) -> draw(pass, square, arena, models, atlas));
        return true;
    }

    private void draw(Pass pass, FarShadow square, GeometryArena arena, ModelPublisher models, Sampler atlas) {
        pass.pipeline(pipeline);
        FarQuads.bindUntinted(pass, arena, models, gpu.getLightmap(), atlas, square.getFrameBuffer(),
                square.getNearTexels());
        square.draw(pass);
    }

    public boolean tryClear() {
        gpu.assertRenderThread();
        if (depth == null) {
            return false;
        }

        gpu.pass(PassSpec.depthOnly(LABEL, depth, OptionalDouble.of(CLEARED_DEPTH))).close();
        wide.clear();
        return true;
    }

    public Texture getDepth() {
        if (depth == null) {
            throw new IllegalStateException("The LOD shadow map is read only after it was drawn");
        }
        return depth;
    }

    public Matrix4fc getView() {
        return casters.getView();
    }

    public Matrix4fc getProjection() {
        return casters.getProjection();
    }

    public float getTexelBlocks() {
        return light.getTexelBlocks();
    }

    public WideLodShadows getWide() {
        return wide;
    }

    private Texture target(int resolutionTexels) {
        if (depth != null && depth.getWidthTexels() == resolutionTexels) {
            return depth;
        }

        if (depth != null) {
            depth.close();
        }
        depth = gpu.texture(LABEL, USAGE, depthFormat, resolutionTexels, resolutionTexels, MIP_COUNT);
        return depth;
    }

    @Override
    public void close() {
        casters.close();
        wide.close();
        unownedNear.close();
        if (depth != null) {
            depth.close();
        }
    }
}
