package com.eminus.model.baked;

import java.util.List;

import org.jspecify.annotations.Nullable;

public record BakedState(BakedModel block, @Nullable BakedModel fluid, @Nullable BakedModel submerged,
        List<WeightedModel> variants, boolean isPositional) {
    public BakedState(BakedModel block, @Nullable BakedModel fluid) {
        this(block, fluid, null);
    }

    public BakedState(BakedModel block, @Nullable BakedModel fluid, @Nullable BakedModel submerged) {
        this(block, fluid, submerged, List.of(), false);
    }
}
