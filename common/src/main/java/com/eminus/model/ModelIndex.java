package com.eminus.model;

import com.eminus.cell.state.IdTable;
import com.eminus.cell.state.StateLayers;
import com.eminus.cell.state.StateTable;

import net.minecraft.world.level.block.state.BlockState;

public final class ModelIndex {
    private static final int INITIAL_CAPACITY = 256;

    private final StateTable states;
    private final ModelBakery bakery;
    private final IdTable modelIds = new IdTable(INITIAL_CAPACITY, ModelBakery.MISSING);
    private final IdTable fluidIds = new IdTable(INITIAL_CAPACITY, ModelBakery.MISSING);

    public ModelIndex(StateTable states, ModelBakery bakery) {
        this.states = states;
        this.bakery = bakery;
    }

    public int modelId(int stateId, Runnable whenBaked) {
        int known = modelIds.get(stateId);
        if (known != ModelBakery.MISSING) {
            return known;
        }

        return tryResolve(stateId, whenBaked) ? modelIds.get(stateId) : ModelBakery.MISSING;
    }

    public int fluidModelId(int stateId, Runnable whenBaked) {
        int known = fluidIds.get(stateId);
        if (known != ModelBakery.MISSING) {
            return known;
        }

        return tryResolve(stateId, whenBaked) ? fluidIds.get(stateId) : ModelBakery.MISSING;
    }

    public int positionalModelId(int stateId, int blockX, int blockY, int blockZ, Runnable whenBaked) {
        return bakery.positionalModelId(states.state(stateId), blockX, blockY, blockZ, whenBaked);
    }

    public int submergedModelId(int modelId) {
        return bakery.submergedModelId(modelId);
    }

    public int coarseModelId(int modelId) {
        return bakery.coarseModelId(modelId);
    }

    public int[] pieceIds(int modelId) {
        return bakery.pieceIds(modelId);
    }

    public int overlayModelId(int modelId) {
        return bakery.overlayModelId(modelId);
    }

    public int oneSidedModelId(int modelId) {
        return bakery.oneSidedModelId(modelId);
    }

    public int inwardModelId(int seabedModelId, int fluidModelId) {
        return bakery.inwardModelId(seabedModelId, fluidModelId);
    }

    public boolean isFluidOverlaid(int stateId) {
        return bakery.isFluidOverlaid(fluidHolder(stateId));
    }

    public BlockState state(int stateId) {
        return states.state(stateId);
    }

    public BlockState fluidHolder(int stateId) {
        return states.state(states.getLayerFluid(stateId));
    }

    public int layerBlocks(int stateId) {
        return states.getLayerBlocks(stateId);
    }

    private boolean tryResolve(int stateId, Runnable whenBaked) {
        BlockState state = states.state(stateId);
        int modelId = bakery.request(state, whenBaked);
        if (modelId == ModelBakery.MISSING) {
            return false;
        }

        int fluidId = states.getLayerBlocks(stateId) == StateLayers.NOT_LAYERED ? bakery.fluidModelId(state)
                : bakery.request(fluidHolder(stateId), whenBaked);
        if (fluidId == ModelBakery.MISSING) {
            return false;
        }

        fluidIds.put(stateId, fluidId);
        modelIds.put(stateId, bakery.isPositional(state) ? ModelBakery.POSITIONAL : modelId);
        return true;
    }
}
