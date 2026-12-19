package com.eminus.mesh;

import com.eminus.cell.FaceMask;
import com.eminus.model.BakedModel;
import com.eminus.model.BiomeColors;
import com.eminus.model.ModelIndex;
import com.eminus.model.ModelMetadata;
import com.eminus.model.ModelSource;

import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.material.FluidState;

public record BakeryModels(ModelIndex index, ModelSource models) implements MeshModels {
    private static final int NO_METADATA = 0;

    @Override
    public int modelId(int stateId, Runnable whenBaked) {
        return index.modelId(stateId, whenBaked);
    }

    @Override
    public int positionalModelId(int stateId, int blockX, int blockY, int blockZ, Runnable whenBaked) {
        return index.positionalModelId(stateId, blockX, blockY, blockZ, whenBaked);
    }

    @Override
    public int fluidModelId(int stateId, Runnable whenBaked) {
        return index.fluidModelId(stateId, whenBaked);
    }

    @Override
    public int getSubmergedModelId(int modelId) {
        return index.submergedModelId(modelId);
    }

    @Override
    public int getCoarseModelId(int modelId) {
        return index.coarseModelId(modelId);
    }

    @Override
    public int[] getPieceIds(int modelId) {
        return index.pieceIds(modelId);
    }

    @Override
    public int getOverlayModelId(int modelId) {
        return index.overlayModelId(modelId);
    }

    @Override
    public int getOneSidedModelId(int modelId) {
        return index.oneSidedModelId(modelId);
    }

    @Override
    public int inwardModelId(int seabedModelId, int fluidModelId) {
        return index.inwardModelId(seabedModelId, fluidModelId);
    }

    @Override
    public int getMetadata(int modelId) {
        BakedModel model = models.getModel(modelId);
        return model == null ? NO_METADATA : model.metadata();
    }

    @Override
    public float getInsetVoxels(int modelId, int face) {
        BakedModel model = models.getModel(modelId);
        return model == null ? BakedModel.EMPTY_INSET_VOXELS : model.insets()[face];
    }

    @Override
    public int getSolidFaces(int modelId) {
        BakedModel model = models.getModel(modelId);
        return model == null || ModelMetadata.has(model.metadata(), ModelMetadata.MOVED) ? FaceMask.NONE
                : model.solidFaces();
    }

    @Override
    public boolean shouldSkipFace(int stateId, int facingStateId, Direction face) {
        return index.state(stateId).skipRendering(index.state(facingStateId), face);
    }

    @Override
    public boolean isOverlayingFluid(int stateId, int facingStateId) {
        Block facing = index.state(facingStateId).getBlock();
        return index.isFluidOverlaid(stateId) && (facing instanceof HalfTransparentBlock || facing instanceof LeavesBlock);
    }

    @Override
    public int getTintRow(int modelId) {
        BakedModel model = models.getModel(modelId);
        return model == null ? BiomeColors.NO_ROW : model.tintRow();
    }

    @Override
    public boolean isFillingHeight(int modelId) {
        BakedModel model = models.getModel(modelId);
        return model == null || model.isFillingHeight();
    }

    @Override
    public int offset(int stateId, int blockX, int blockY, int blockZ) {
        return QuadOffset.of(index.state(stateId), blockX, blockY, blockZ);
    }

    @Override
    public boolean hasFluid(int stateId) {
        return !index.fluidHolder(stateId).getFluidState().isEmpty();
    }

    @Override
    public boolean isSameFluid(int stateId, int otherStateId) {
        FluidState fluid = index.fluidHolder(stateId).getFluidState();
        return !fluid.isEmpty() && FluidKinds.isSame(fluid, index.fluidHolder(otherStateId).getFluidState());
    }

    @Override
    public boolean isWater(int stateId) {
        return index.fluidHolder(stateId).getFluidState().is(FluidTags.WATER);
    }

    @Override
    public float getFluidHeightVoxels(int stateId) {
        return index.fluidHolder(stateId).getFluidState().getOwnHeight();
    }

    @Override
    public int getLayerBlocks(int stateId) {
        return index.layerBlocks(stateId);
    }

    @Override
    public boolean isSolid(int stateId) {
        return index.state(stateId).isSolid();
    }

    @Override
    public int getShade(int stateId) {
        return StateShade.of(index.state(stateId));
    }

    @Override
    public int getModelCount() {
        return models.getModelCount();
    }
}
