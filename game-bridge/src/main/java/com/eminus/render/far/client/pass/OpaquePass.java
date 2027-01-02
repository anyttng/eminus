package com.eminus.render.far.client.pass;

import java.util.List;
import java.util.OptionalDouble;

import com.eminus.Eminus;
import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Location;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;
import com.eminus.model.client.ModelPublisher;
import com.eminus.model.port.VariantDraw;
import com.eminus.render.arena.client.GeometryArena;
import com.eminus.render.backend.DepthConvention;

import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class OpaquePass implements AutoCloseable {
    public static final float ALPHA_CUTOUT = 0.5F;

    private static final Location PIPELINE = new Location(Eminus.MODID, "far_opaque");
    private static final Location SOLID_PIPELINE = new Location(Eminus.MODID, "far_opaque_solid");
    private static final Location OCCLUDER_PIPELINE = new Location(Eminus.MODID, "far_occluders");
    private static final String PASS_LABEL = "eminus-far-opaque";
    private static final String OCCLUDER_LABEL = "eminus-far-occluders";
    private static final Vector4fc CLEAR_COLOR = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    private static final int FIRST_COMMAND = 0;

    private final Gpu gpu;
    private final Pipeline solid;
    private final Pipeline pipeline;
    private final Pipeline occluders;
    private final OcclusionPyramid pyramid;

    private OpaquePass(Gpu gpu, Pipeline solid, Pipeline pipeline, Pipeline occluders, OcclusionPyramid pyramid) {
        this.gpu = gpu;
        this.solid = solid;
        this.pipeline = pipeline;
        this.occluders = occluders;
        this.pyramid = pyramid;
    }

    public static OpaquePass create(Gpu gpu, DepthConvention depth, VariantDraw variantDraw) {
        gpu.assertRenderThread();
        Capabilities capabilities = gpu.getCapabilities();
        return new OpaquePass(gpu,
                gpu.pipeline(target(FarQuads.solidPipeline(SOLID_PIPELINE, capabilities, variantDraw), depth)),
                gpu.pipeline(target(FarQuads.pipeline(PIPELINE, capabilities, variantDraw)
                        .withDefine("NEAR_SECTIONS"), depth)),
                gpu.pipeline(FarQuads.solidPipeline(OCCLUDER_PIPELINE, capabilities, variantDraw)
                        .withDefine("DEPTH_ONLY")
                        .withColorTarget(FarTarget.COLOR_FORMAT, null, false)
                        .withDepthTest(depth.compare(), true)
                        .build()),
                OcclusionPyramid.create(gpu, depth));
    }

    public List<Pipeline> pipelines() {
        return List.of(solid, pipeline, occluders, pyramid.getPipeline());
    }

    public void draw(FarTarget target, GeometryArena arena, ModelPublisher models, Texture lightmap, Sampler atlas,
            Buffer commands, int solidCount, int drawCount, Buffer frame, TexelView nearSections) {
        gpu.assertRenderThread();

        try (Pass pass = gpu.pass(PassSpec.of(PASS_LABEL, target.getColor(), CLEAR_COLOR)
                .withDepth(target.getDepth(), OptionalDouble.empty()))) {
            if (solidCount > 0) {
                pass.pipeline(solid);
                FarQuads.bind(pass, arena, models, lightmap, atlas, frame, null);
                pass.drawIndexedIndirect(commands, FIRST_COMMAND, solidCount);
            }

            pass.pipeline(pipeline);
            FarQuads.bind(pass, arena, models, lightmap, atlas, frame, nearSections);
            if (drawCount > solidCount) {
                pass.drawIndexedIndirect(commands, solidCount, drawCount - solidCount);
            }
        }
    }

    public void drawOccluders(FarTarget target, Texture depth, GeometryArena arena, ModelPublisher models,
            Texture lightmap, Sampler atlas, Buffer commands, int solidCount, Buffer frame) {
        gpu.assertRenderThread();
        if (solidCount == 0) {
            return;
        }

        try (Pass pass = gpu.pass(PassSpec.of(OCCLUDER_LABEL, target.getColor(), null)
                .withDepth(depth, OptionalDouble.empty()))) {
            pass.pipeline(occluders);
            FarQuads.bind(pass, arena, models, lightmap, atlas, frame, null);
            pass.drawIndexedIndirect(commands, FIRST_COMMAND, solidCount);
        }
    }

    public void buildPyramid(Texture depth) {
        pyramid.build(depth);
    }

    @Nullable public Texture readLevel() {
        return pyramid.readLevel();
    }

    @Override
    public void close() {
        pyramid.close();
    }

    static PipelineSpec target(PipelineSpec.Builder builder, DepthConvention depth) {
        return depth.define(builder).withDefine("FULL_COVERAGE")
                .withColorTarget(FarTarget.COLOR_FORMAT, null, true)
                .withDepthTest(depth.compare(), true)
                .build();
    }
}
