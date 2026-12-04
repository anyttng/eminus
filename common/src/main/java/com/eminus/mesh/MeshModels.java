package com.eminus.mesh;

import com.eminus.model.ModelBakery;

import net.minecraft.core.Direction;

public interface MeshModels {
    int MISSING = ModelBakery.MISSING;
    int NO_FLUID = ModelBakery.NO_FLUID;
    int AIR = -3;
    int POSITIONAL = ModelBakery.POSITIONAL;
    int NO_OVERLAY = ModelBakery.NO_OVERLAY;

    int modelId(int stateId, Runnable whenBaked);

    int positionalModelId(int stateId, int blockX, int blockY, int blockZ, Runnable whenBaked);

    int fluidModelId(int stateId, Runnable whenBaked);

    int getSubmergedModelId(int modelId);

    int getOpaqueModelId(int modelId);

    int[] getPieceIds(int modelId);

    int getOverlayModelId(int modelId);

    int getOneSidedModelId(int modelId);

    int inwardModelId(int seabedModelId, int fluidModelId);

    int getMetadata(int modelId);

    float getInsetVoxels(int modelId, int face);

    int getSolidFaces(int modelId);

    boolean shouldSkipFace(int stateId, int facingStateId, Direction face);

    boolean isOverlayingFluid(int stateId, int facingStateId);

    int getTintRow(int modelId);

    boolean isFillingHeight(int modelId);

    int offset(int stateId, int blockX, int blockY, int blockZ);

    boolean hasFluid(int stateId);

    boolean isSameFluid(int stateId, int otherStateId);

    boolean isWater(int stateId);

    float getFluidHeightVoxels(int stateId);

    int getLayerBlocks(int stateId);

    boolean isSolid(int stateId);

    int getShade(int stateId);
}
