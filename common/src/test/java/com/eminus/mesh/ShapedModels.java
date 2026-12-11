package com.eminus.mesh;

import com.eminus.model.BakedModel;
import com.eminus.model.BiomeColors;
import com.eminus.model.FaceMip;

final class ShapedModels {
    static final float[] NO_INSETS = new float[BakedModel.FACE_COUNT];
    static final float[] NO_SLOPES = new float[BakedModel.SLOPES_LENGTH];

    static BakedModel of(float[] insets, float[] bounds, int metadata) {
        return of(insets, NO_SLOPES, bounds, metadata);
    }

    static BakedModel of(float[] insets, float[] slopes, float[] bounds, int metadata) {
        return new BakedModel(new int[BakedModel.FACE_COUNT * BakedModel.FACE_TEXELS], BakedModel.untintedMask(),
                insets.clone(), slopes.clone(), bounds.clone(), metadata, BiomeColors.NO_ROW,
                FaceMip.uniform(FaceMip.MEAN), BakedModel.OWN_SHADES);
    }

    private ShapedModels() {
    }
}
