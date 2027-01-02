package com.eminus.cell.rig;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntPredicate;

import com.eminus.cell.state.StateLayers;

public final class FakeLayers implements StateLayers {
    private static final int FIRST_LAYERED = 1 << 24;

    private record Layer(int block, int fluid, int blocks) {
    }

    private final IntPredicate fluids;
    private final Map<Layer, Integer> ids = new ConcurrentHashMap<>();
    private final Map<Integer, Layer> layers = new ConcurrentHashMap<>();

    public FakeLayers(IntPredicate fluids) {
        this.fluids = fluids;
    }

    @Override
    public synchronized int layered(int blockStateId, int fluidStateId, int blocks) {
        Layer layer = new Layer(blockStateId, getLayerFluid(fluidStateId), blocks);
        return ids.computeIfAbsent(layer, key -> {
            int id = FIRST_LAYERED + layers.size();
            layers.put(id, key);
            return id;
        });
    }

    @Override
    public int getLayerBlocks(int stateId) {
        Layer layer = layers.get(stateId);
        return layer == null ? NOT_LAYERED : layer.blocks();
    }

    @Override
    public int getLayerBlock(int stateId) {
        Layer layer = layers.get(stateId);
        return layer == null ? stateId : layer.block();
    }

    @Override
    public int getLayerFluid(int stateId) {
        Layer layer = layers.get(stateId);
        return layer == null ? stateId : layer.fluid();
    }

    @Override
    public boolean hasFluid(int stateId) {
        return fluids.test(getLayerFluid(stateId));
    }
}
