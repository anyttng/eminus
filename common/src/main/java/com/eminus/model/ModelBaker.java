package com.eminus.model;

import java.util.ArrayList;
import java.util.List;

import com.eminus.mixin.accessor.StairBlockAccessor;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.BakedState;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.baked.WeightedModel;
import com.eminus.model.port.BlockModel;
import com.eminus.model.port.BlockModels;
import com.eminus.model.port.BlockTints;
import com.eminus.model.port.ModelQuad;
import com.eminus.model.port.Variant;
import com.eminus.model.raster.BoxPieces;
import com.eminus.model.raster.FaceRasterizer;
import com.eminus.model.raster.GroundCoverPieces;
import com.eminus.model.raster.SpriteTexels;
import com.eminus.model.tint.BiomeColors;
import com.eminus.model.tint.TintSweep;
import com.eminus.settings.lod.GrassAndFlowers;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class ModelBaker implements StateBaker {
    private static final long BAKE_SEED = 0L;

    private final BlockModels blockModels;
    private final BlockTints blockTints;
    private final FluidBaker fluids;
    private final SpriteTexels sprites;
    private final BiomeColors colors;
    private final GrassAndFlowers grassAndFlowers;
    private final boolean hasFullShapes;
    private final FaceRasterizer rasterizer = new FaceRasterizer();
    private final CountingRandom random = new CountingRandom();
    private final List<ModelQuad> quads = new ArrayList<>();

    private boolean isSwept;

    public ModelBaker(BlockModels blockModels, BlockTints blockTints, FluidBaker fluids, SpriteTexels sprites,
            BiomeColors colors, GrassAndFlowers grassAndFlowers, boolean hasFullShapes) {
        this.blockModels = blockModels;
        this.blockTints = blockTints;
        this.fluids = fluids;
        this.sprites = sprites;
        this.colors = colors;
        this.grassAndFlowers = grassAndFlowers;
        this.hasFullShapes = hasFullShapes;
    }

    @Override
    public BakedState bake(BlockState state) {
        return bake(state, false, hasFullShapes);
    }

    @Override
    public @Nullable BakedState bakeCoarseTwin(BlockState state) {
        if (isLeafTwinned(state)) {
            return bake(state, true, false);
        }

        return isFullSplit(state) ? bake(state, false, false) : null;
    }

    @Override
    public void pick(BlockState state, RandomSource random, List<Object> parts) {
        blockModels.pick(shapeOf(state, hasFullShapes), random, parts);
    }

    @Override
    public BakedModel bakeParts(BlockState state, List<Object> picked) {
        return bakeParts(state, picked, false, hasFullShapes);
    }

    @Override
    public @Nullable BakedModel bakeCoarseTwinParts(BlockState state, List<Object> picked) {
        if (isLeafTwinned(state)) {
            return bakeParts(state, picked, true, false);
        }

        if (!hasFullShapes) {
            return null;
        }

        quads.clear();
        blockModels.quads(picked, quads);
        return isBoxSplit(shapeOf(state, true), quads) ? bakeParts(state, picked, false, false) : null;
    }

    private boolean isLeafTwinned(BlockState state) {
        BlockState shape = baseOf(state);
        return blockModels.shouldForceOpaqueWithOpaqueLeaves(shape) && !blockModels.shouldForceOpaque(shape);
    }

    private boolean isFullSplit(BlockState state) {
        if (!hasFullShapes) {
            return false;
        }

        if (!baseOf(state).equals(state)) {
            return true;
        }

        tryCollect(modelOf(state));
        return isBoxSplit(state, quads);
    }

    private BakedState bake(BlockState state, boolean isOpaque, boolean isFull) {
        sweepTintsOnce();
        BlockState shape = shapeOf(state, isFull);
        BlockModel model = modelOf(shape);
        boolean hasDrawn = tryCollect(model);
        FluidState fluid = state.getFluidState();

        if (quads.isEmpty()) {
            if (fluid.isEmpty()) {
                return new BakedState(BakedModel.empty(), null);
            }

            BakedModel surface = fluidModel(fluid, state);
            return new BakedState(surface, null, FluidBaker.submerged(surface));
        }

        BakedModel block = blockModel(shape, state, isOpaque, isFull);
        BakedModel surface = fluid.isEmpty() ? null : fluidModel(fluid, state);
        BakedModel submerged = surface == null ? null : FluidBaker.submerged(surface);
        if (!hasDrawn) {
            return new BakedState(block, surface, submerged);
        }

        List<WeightedModel> variants = variants(model, shape, state, isOpaque);
        return new BakedState(block, surface, submerged, variants, variants.isEmpty());
    }

    private void sweepTintsOnce() {
        if (!isSwept) {
            TintSweep.sweep(Block.BLOCK_STATE_REGISTRY, blockTints, fluids::tintSource,
                    state -> shapeOf(state, hasFullShapes), colors);
            isSwept = true;
        }
    }

    private BakedModel bakeParts(BlockState state, List<Object> picked, boolean isOpaque, boolean isFull) {
        BlockState shape = shapeOf(state, hasFullShapes);
        quads.clear();
        blockModels.quads(picked, quads);
        return quads.isEmpty() ? BakedModel.empty() : blockModel(shape, state, isOpaque, isFull);
    }

    private List<WeightedModel> variants(@Nullable BlockModel model, BlockState shape, BlockState state,
            boolean isOpaque) {
        if (model == null || SeedOverrides.isOverridden(state)) {
            return List.of();
        }

        List<Variant> entries = model.getVariants();
        if (entries.isEmpty()) {
            return List.of();
        }

        List<WeightedModel> baked = new ArrayList<>(entries.size());
        for (Variant entry : entries) {
            if (tryCollect(entry.model()) || quads.isEmpty()) {
                return List.of();
            }

            BakedModel variant = isHidden(shape) ? BakedModel.empty() : piece(quads, shape, state, isOpaque);
            if (!baked.isEmpty() && !baked.getFirst().model().hasSameGeometry(variant)) {
                return List.of();
            }

            baked.add(new WeightedModel(variant, entry.weight()));
        }

        return baked;
    }

    private BakedModel blockModel(BlockState shape, BlockState state, boolean isOpaque, boolean isFull) {
        if (isHidden(shape)) {
            return BakedModel.empty();
        }

        List<List<ModelQuad>> pieces = pieces(shape, quads, grassAndFlowers, isFull);
        BakedModel model = piece(pieces.getFirst(), shape, state, isOpaque);
        if (pieces.size() == 1) {
            return model;
        }

        List<BakedModel> rest = new ArrayList<>(pieces.size() - 1);
        for (List<ModelQuad> piece : pieces.subList(1, pieces.size())) {
            rest.add(piece(piece, shape, state, isOpaque));
        }

        return model.withPieces(rest);
    }

    private boolean isHidden(BlockState shape) {
        return !grassAndFlowers.isDrawn() && (FaceRasterizer.isBladed(quads) || isGroundCover(shape, quads));
    }

    private BakedModel piece(List<ModelQuad> pieceQuads, BlockState shape, BlockState state, boolean isOpaque) {
        BakedModel model = emissive(rasterize(pieceQuads, shape, isOpaque), state);
        boolean isSmooth = !pieceQuads.isEmpty() && pieceQuads.getFirst().isSmooth() && state.getLightEmission() == 0;
        return isSmooth ? model.withMetadata(model.metadata() | ModelMetadata.SMOOTH) : model;
    }

    private BakedModel rasterize(List<ModelQuad> pieceQuads, BlockState shape, boolean isOpaque) {
        return rasterizer.rasterize(pieceQuads, (quad, u, v) -> sprites.argb(quad.sprite(), u, v),
                layer -> colors.resolve(blockTints.source(shape, layer), shape),
                isOpaque || blockModels.shouldForceOpaque(shape));
    }

    @Override
    public boolean isFluidOverlaid(BlockState state) {
        FluidState fluid = state.getFluidState();
        return !fluid.isEmpty() && fluids.isOverlaid(fluid);
    }

    private BakedModel fluidModel(FluidState fluid, BlockState state) {
        return emissive(fluids.bake(fluid, colors.resolve(fluids.tintSource(fluid), state)), state);
    }

    private @Nullable BlockModel modelOf(BlockState shape) {
        return shape.getRenderShape() == RenderShape.INVISIBLE ? null : blockModels.getModel(shape);
    }

    private boolean tryCollect(@Nullable BlockModel model) {
        quads.clear();
        random.restart(BAKE_SEED);
        if (model != null) {
            model.quads(random, quads);
        }

        return random.hasDrawn();
    }

    static List<List<ModelQuad>> pieces(BlockState shape, List<ModelQuad> quads, GrassAndFlowers grassAndFlowers,
            boolean isFull) {
        if (isGroundCover(shape, quads)) {
            return grassAndFlowers.isSplittingGroundCover() ? GroundCoverPieces.split(quads) : List.of(quads);
        }

        return isFull && !FaceRasterizer.isBladed(quads) ? BoxPieces.split(quads) : List.of(quads);
    }

    static boolean isBoxSplit(BlockState shape, List<ModelQuad> quads) {
        return !quads.isEmpty() && !isGroundCover(shape, quads) && !FaceRasterizer.isBladed(quads)
                && BoxPieces.split(quads).size() > 1;
    }

    static boolean isGroundCover(BlockState state, List<ModelQuad> quads) {
        if (!VegetationBlocks.isVegetation(state.getBlock())
                || !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) {
            return false;
        }

        boolean isFlat = false;
        for (ModelQuad quad : quads) {
            Vector3fc normal = FaceRasterizer.normal(quad);
            if (FaceRasterizer.isHorizontal(normal)) {
                isFlat = true;
            } else if (!FaceRasterizer.isBlade(normal)) {
                return false;
            }
        }

        return isFlat;
    }

    private static BlockState shapeOf(BlockState state, boolean isFull) {
        return isFull ? state : baseOf(state);
    }

    private static BlockState baseOf(BlockState state) {
        return state.getBlock() instanceof StairBlock stairs
                ? ((StairBlockAccessor) stairs).eminus$baseState()
                : state;
    }

    private static BakedModel emissive(BakedModel model, BlockState state) {
        int baked = ModelMetadata.emission(model.metadata());
        int emission = Math.max(baked, state.getLightEmission());
        if (emission == baked) {
            return model;
        }

        return model.withMetadata(ModelMetadata.withEmission(model.metadata(), emission));
    }
}
