package com.eminus.render.far.client.pass;

import java.util.List;

import com.eminus.Eminus;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.frame.client.TerrainFilter;
import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Location;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.Binding;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;
import com.eminus.handoff.NearSections;
import com.eminus.handoff.client.NearSectionTable;
import com.eminus.mesh.output.MeshBuffer;
import com.eminus.mesh.output.QuadPieces;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.client.ModelPublisher;
import com.eminus.model.client.ModelRecords;
import com.eminus.model.client.ModelVariants;
import com.eminus.model.port.VariantDraw;
import com.eminus.render.arena.ArenaAllocator;
import com.eminus.render.arena.client.GeometryArena;
import com.eminus.render.arena.client.MeshRecords;
import com.eminus.render.far.DrawCommands;

import org.jspecify.annotations.Nullable;

public final class FarQuads {
    static final int MAX_SAMPLES = 8;

    private static final int MAX_GROUP_INDICES = MeshBuffer.MAX_QUADS_PER_GROUP * DrawCommands.INDICES_PER_QUAD;
    private static final Location SHADER = new Location(Eminus.MODID, "core/far_quads");
    private static final String QUADS = "EminusQuads";
    private static final String MESH_RECORDS = "EminusMeshRecords";
    private static final String MODEL_RECORDS = "EminusModelRecords";
    private static final String MODEL_VARIANTS = "EminusModelVariants";
    private static final String NEAR_SECTIONS = "EminusNearSections";
    private static final String ATLAS = "EminusAtlas";
    private static final String TINT_MASK = "EminusTintMask";
    private static final String LIGHTMAP = "Lightmap";
    private static final String FRONT_DEPTH = "EminusFrontDepth";
    private static final String OPAQUE_DEPTH = "EminusOpaqueDepth";
    private static final String NEXT_LONG_MODULO = "VARIANT_NEXT_LONG_MODULO";
    private static final Binding FRAME_BINDING = Binding.uniform(FarFrame.BLOCK.getName());
    private static final Binding QUADS_BINDING = Binding.texel(QUADS, GeometryArena.QUAD_FORMAT);
    private static final Binding MESH_RECORDS_BINDING = Binding.texel(MESH_RECORDS, MeshRecords.TEXEL_FORMAT);
    private static final Binding MODEL_RECORDS_BINDING = Binding.texel(MODEL_RECORDS, ModelRecords.TEXEL_FORMAT);
    private static final Binding MODEL_VARIANTS_BINDING = Binding.texel(MODEL_VARIANTS, ModelVariants.TEXEL_FORMAT);
    private static final Binding NEAR_SECTIONS_BINDING = Binding.texel(NEAR_SECTIONS, NearSectionTable.TEXEL_FORMAT);
    private static final Binding ATLAS_BINDING = Binding.sampled(ATLAS);
    private static final Binding TINT_MASK_BINDING = Binding.sampled(TINT_MASK);
    private static final Binding OPAQUE_DEPTH_BINDING = Binding.sampled(OPAQUE_DEPTH);
    private static final Binding FRONT_DEPTH_BINDING = Binding.sampled(FRONT_DEPTH);
    static final List<Binding> PACK_BINDINGS = List.of(FRAME_BINDING, QUADS_BINDING, MESH_RECORDS_BINDING,
            MODEL_RECORDS_BINDING, MODEL_VARIANTS_BINDING, NEAR_SECTIONS_BINDING, ATLAS_BINDING, TINT_MASK_BINDING,
            OPAQUE_DEPTH_BINDING, FRONT_DEPTH_BINDING);

    static PipelineSpec.Builder pipeline(Location location, Capabilities capabilities, VariantDraw variantDraw) {
        return pipeline(location, SHADER, capabilities, variantDraw, true, true)
                .withBinding(Binding.sampled(LIGHTMAP));
    }

    public static PipelineSpec.Builder pipeline(Location location, Location shader, float alphaCutout,
            Capabilities capabilities, VariantDraw variantDraw) {
        return pipeline(location, shader, capabilities, variantDraw, true, true)
                .withDefine("ALPHA_CUTOUT", alphaCutout);
    }

    static PipelineSpec.Builder solidPipeline(Location location, Capabilities capabilities, VariantDraw variantDraw) {
        return pipeline(location, SHADER, capabilities, variantDraw, false, true)
                .withBinding(Binding.sampled(LIGHTMAP))
                .withDefine("SOLID");
    }

    public static PipelineSpec.Builder alphaDepthPipeline(Location location, Capabilities capabilities,
            VariantDraw variantDraw) {
        return pipeline(location, SHADER, capabilities, variantDraw, true, false)
                .withBinding(Binding.sampled(LIGHTMAP))
                .withDefine("DEPTH_ALPHA");
    }

    private static PipelineSpec.Builder pipeline(Location location, Location shader, Capabilities capabilities,
            VariantDraw variantDraw, boolean hasNearSections, boolean hasTintMask) {
        PipelineSpec.Builder builder = PipelineSpec.builder(location, shader, shader)
                .withBinding(FRAME_BINDING)
                .withBinding(QUADS_BINDING)
                .withBinding(MESH_RECORDS_BINDING)
                .withBinding(MODEL_RECORDS_BINDING)
                .withBinding(MODEL_VARIANTS_BINDING);
        if (hasNearSections) {
            builder.withBinding(NEAR_SECTIONS_BINDING);
        }

        builder.withBinding(ATLAS_BINDING);
        if (hasTintMask) {
            builder.withBinding(TINT_MASK_BINDING);
        }

        builder.withDefine("QUADS_PER_SEGMENT", ArenaAllocator.QUADS_PER_SEGMENT)
                .withDefine("PIECE_ENTRY_QUADS", QuadPieces.QUADS_PER_ENTRY)
                .withDefine("MESH_RECORD_TEXELS", MeshRecords.TEXELS)
                .withDefine("MESH_RECORD_INTS", MeshRecords.TEXEL_INTS)
                .withDefine("PIECE_SEARCH_STEPS", QuadPieces.SEARCH_STEP_COUNT)
                .withDefine("VOXELS_PER_SIDE", DetailLevel.VOXELS_PER_SIDE)
                .withDefine("MIN_HORIZONTAL", CellKey.MIN_HORIZONTAL)
                .withDefine("MIN_VERTICAL", CellKey.MIN_VERTICAL)
                .withDefine("MODEL_FACES", BakedModel.FACE_COUNT)
                .withDefine("FIRST_BLADE_FACE", Quad.FIRST_BLADE_FACE)
                .withDefine("FLUID_FLAG", ModelMetadata.FLUID)
                .withDefine("TRANSLUCENT_FLAG", ModelMetadata.TRANSLUCENT)
                .withDefine("ONE_SIDED_FLAG", ModelMetadata.ONE_SIDED)
                .withDefine("PRESENT_SHIFT", ModelMetadata.PRESENT_SHIFT)
                .withDefine("INWARD_FLAG", ModelMetadata.INWARD)
                .withDefine("EMISSION_SHIFT", ModelMetadata.EMISSION_SHIFT)
                .withDefine("EMISSION_BITS", Integer.bitCount(ModelMetadata.MAX_EMISSION))
                .withDefine("MAX_EMISSION", ModelMetadata.MAX_EMISSION)
                .withDefine("CORNER_STEPS", FluidCorners.STEPS)
                .withDefine("MAX_VARIANT_REJECTIONS", BakedModel.MAX_VARIANT_REJECTIONS)
                .withDefine("SHADE_BITS", BakedModel.SHADE_BITS)
                .withDefine("MAX_SAMPLES", MAX_SAMPLES)
                .withDefine("NEAR_SECTION_BLOCKS", NearSections.SECTION_BLOCKS)
                .withDefine("NEAR_TEXEL_BITS", NearSections.BITS_PER_TEXEL)
                .withDefine("NEAR_TEXEL_SHIFT", NearSections.TEXEL_SHIFT)
                .withDefine("MODEL_TEXELS", ModelRecords.TEXELS)
                .withDefine("METADATA_HALF_BITS", ModelRecords.METADATA_HALF_BITS)
                .withDefine("PACK_ID_TEXEL", ModelRecords.PACK_ID_TEXEL)
                .withDefine("SHADES_TEXEL", ModelRecords.SHADES_TEXEL)
                .withDefine("LAYER_TEXEL", ModelRecords.LAYER_TEXEL)
                .withDefine("OVERLAP_TEXEL", ModelRecords.OVERLAP_TEXEL)
                .withDefine("LAYER_KEPT_ALPHA", OpaquePass.ALPHA_CUTOUT);
        AlphaCut.compares(builder);
        cellKeyLayout(builder);
        quadLayout(builder);
        placementLayout(builder);
        occlusionLayout(builder);
        if (variantDraw == VariantDraw.NEXT_LONG_MODULO) {
            builder.withDefine(NEXT_LONG_MODULO);
        }

        return capabilities.isLightmapHalfTexel() ? builder.withDefine("LIGHTMAP_HALF_TEXEL") : builder;
    }

    private static void cellKeyLayout(PipelineSpec.Builder builder) {
        builder.withDefine("CELL_LEVEL_SHIFT", CellKey.LEVEL_SHIFT)
                .withDefine("CELL_LEVEL_BITS", CellKey.LEVEL_BITS)
                .withDefine("CELL_X_SHIFT", CellKey.X_SHIFT)
                .withDefine("CELL_Y_SHIFT", CellKey.Y_SHIFT)
                .withDefine("CELL_Z_SHIFT", CellKey.Z_SHIFT)
                .withDefine("CELL_HORIZONTAL_BITS", CellKey.HORIZONTAL_BITS)
                .withDefine("CELL_VERTICAL_BITS", CellKey.VERTICAL_BITS);
    }

    private static void quadLayout(PipelineSpec.Builder builder) {
        builder.withDefine("QUAD_FACE_SHIFT", Quad.FACE_SHIFT)
                .withDefine("QUAD_FACE_BITS", Quad.FACE_BITS)
                .withDefine("QUAD_X_SHIFT", Quad.X_SHIFT)
                .withDefine("QUAD_Y_SHIFT", Quad.Y_SHIFT)
                .withDefine("QUAD_Z_SHIFT", Quad.Z_SHIFT)
                .withDefine("QUAD_COORDINATE_BITS", Quad.COORDINATE_BITS)
                .withDefine("QUAD_WIDTH_SHIFT", Quad.WIDTH_SHIFT)
                .withDefine("QUAD_HEIGHT_SHIFT", Quad.HEIGHT_SHIFT)
                .withDefine("QUAD_SIDE_BITS", Quad.SIDE_BITS)
                .withDefine("QUAD_LIGHT_SHIFT", Quad.LIGHT_SHIFT)
                .withDefine("QUAD_LIGHT_BITS", Quad.LIGHT_BITS)
                .withDefine("QUAD_MODEL_SHIFT", Quad.MODEL_SHIFT)
                .withDefine("QUAD_MODEL_BITS", Quad.MODEL_BITS)
                .withDefine("QUAD_COLOR_SHIFT", Quad.COLOR_SHIFT)
                .withDefine("QUAD_COLOR_BITS", Quad.COLOR_BITS);
    }

    private static void placementLayout(PipelineSpec.Builder builder) {
        builder.withDefine("NIBBLE_BITS", VoxelEntry.NIBBLE_BITS)
                .withDefine("BLOCK_LIGHT_SHIFT", VoxelEntry.BLOCK_LIGHT_SHIFT)
                .withDefine("SKY_LIGHT_SHIFT", VoxelEntry.SKY_LIGHT_SHIFT)
                .withDefine("LOW_GAP_SHIFT", VoxelEntry.LOW_GAP_SHIFT)
                .withDefine("HIGH_GAP_SHIFT", VoxelEntry.HIGH_GAP_SHIFT)
                .withDefine("OFFSET_AXIS_BITS", QuadOffset.AXIS_BITS)
                .withDefine("OFFSET_X_SHIFT", QuadOffset.X_SHIFT)
                .withDefine("OFFSET_Y_SHIFT", QuadOffset.Y_SHIFT)
                .withDefine("OFFSET_Z_SHIFT", QuadOffset.Z_SHIFT)
                .withDefine("OFFSET_STEPS_PER_BLOCK", QuadOffset.STEPS_PER_BLOCK)
                .withDefine("TINT_CHANNEL_BITS", MeshBuffer.CHANNEL_BITS)
                .withDefine("TINT_RED_SHIFT", MeshBuffer.RED_SHIFT)
                .withDefine("TINT_GREEN_SHIFT", MeshBuffer.GREEN_SHIFT)
                .withDefine("TINT_BLUE_SHIFT", MeshBuffer.BLUE_SHIFT)
                .withDefine("CORNER_BITS", FluidCorners.BITS)
                .withDefine("CORNER_NORTH_WEST_SHIFT", FluidCorners.NORTH_WEST_SHIFT)
                .withDefine("CORNER_NORTH_EAST_SHIFT", FluidCorners.NORTH_EAST_SHIFT)
                .withDefine("CORNER_SOUTH_WEST_SHIFT", FluidCorners.SOUTH_WEST_SHIFT)
                .withDefine("CORNER_SOUTH_EAST_SHIFT", FluidCorners.SOUTH_EAST_SHIFT);
    }

    private static void occlusionLayout(PipelineSpec.Builder builder) {
        builder.withDefine("MESH_UNOCCLUDED_SHIFT", MeshRecords.UNOCCLUDED_SHIFT)
                .withDefine("MESH_INNER_OCCLUDED_SHIFT", MeshRecords.INNER_OCCLUDED_SHIFT)
                .withDefine("OCCLUSION_BITS", OcclusionWord.BITS)
                .withDefine("OCCLUSION_INNER_SHIFT", OcclusionWord.INNER_SHIFT)
                .withDefine("OCCLUSION_PER_SLOT", OcclusionWord.PER_SLOT)
                .withDefine("OCCLUSION_FRONT", OcclusionWord.FRONT)
                .withDefine("OCCLUSION_LOW_U", OcclusionWord.LOW_U)
                .withDefine("OCCLUSION_HIGH_U", OcclusionWord.HIGH_U)
                .withDefine("OCCLUSION_LOW_V", OcclusionWord.LOW_V)
                .withDefine("OCCLUSION_HIGH_V", OcclusionWord.HIGH_V)
                .withDefine("OCCLUSION_LOW_U_LOW_V", OcclusionWord.LOW_U_LOW_V)
                .withDefine("OCCLUSION_HIGH_U_LOW_V", OcclusionWord.HIGH_U_LOW_V)
                .withDefine("OCCLUSION_LOW_U_HIGH_V", OcclusionWord.LOW_U_HIGH_V)
                .withDefine("OCCLUSION_HIGH_U_HIGH_V", OcclusionWord.HIGH_U_HIGH_V);
    }

    public static PipelineSpec.Builder inFrontOfOpaque(PipelineSpec.Builder builder) {
        return builder.withDefine("IN_FRONT_OF_OPAQUE").withBinding(OPAQUE_DEPTH_BINDING);
    }

    public static PipelineSpec.Builder behindFront(PipelineSpec.Builder builder) {
        return builder.withDefine("BEHIND_FRONT").withBinding(FRONT_DEPTH_BINDING);
    }

    public static void bindOpaqueDepth(Pass pass, Texture opaqueDepth) {
        pass.bind(OPAQUE_DEPTH, opaqueDepth, Sampler.NEAREST);
    }

    public static void bindFrontDepth(Pass pass, Texture frontDepth) {
        pass.bind(FRONT_DEPTH, frontDepth, Sampler.NEAREST);
    }

    public static Sampler atlasSampler(TerrainFilter filter) {
        return filter == TerrainFilter.NEAREST ? Sampler.NEAREST_MIPPED : Sampler.LINEAR_MIPPED;
    }

    public static void bind(Pass pass, GeometryArena arena, ModelPublisher models, @Nullable Texture lightmap, Sampler atlas,
            Buffer frame, @Nullable TexelView hasNearSections) {
        bindUntinted(pass, arena, models, lightmap, atlas, frame, hasNearSections);
        pass.bind(TINT_MASK, models.getAtlas().getTintMask(), atlas);
    }

    public static void bindUntinted(Pass pass, GeometryArena arena, ModelPublisher models, @Nullable Texture lightmap,
            Sampler atlas, Buffer frame, @Nullable TexelView hasNearSections) {
        pass.bind(FarFrame.BLOCK.getName(), frame);
        pass.bind(QUADS, arena.getQuadTexels());
        pass.bind(MESH_RECORDS, arena.getRecords().getTexels());
        pass.bind(MODEL_RECORDS, models.getRecords().getTexels());
        pass.bind(MODEL_VARIANTS, models.getVariants().getTexels());
        if (hasNearSections != null) {
            pass.bind(NEAR_SECTIONS, hasNearSections);
        }
        pass.bind(ATLAS, models.getAtlas().getColor(), atlas);
        if (lightmap != null) {
            pass.bind(LIGHTMAP, lightmap, Sampler.LINEAR);
        }
        pass.quadIndices(MAX_GROUP_INDICES);
    }

    public static void reserveIndices() {
        QuadIndexReserve.reserve(MAX_GROUP_INDICES);
    }

    private FarQuads() {
    }
}
