package com.eminus.cell.state;

public interface StateLayers {
    int NOT_LAYERED = 0;

    int layered(int blockStateId, int fluidStateId, int blocks);

    int getLayerBlocks(int stateId);

    int getLayerBlock(int stateId);

    int getLayerFluid(int stateId);

    boolean hasFluid(int stateId);
}
