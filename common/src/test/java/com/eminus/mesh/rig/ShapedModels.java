package com.eminus.mesh.rig;

import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.FaceMip;
import com.eminus.model.tint.BiomeColors;

public final class ShapedModels {
    public static float[] createInsets() {
        return new float[BakedModel.FACE_COUNT];
    }

    public static float[] createSlopes() {
        return new float[BakedModel.SLOPES_LENGTH];
    }

    public static BakedModel of(float[] insets, float[] bounds, int metadata) {
        return of(insets, createSlopes(), bounds, metadata);
    }

    public static BakedModel of(float[] insets, float[] slopes, float[] bounds, int metadata) {
        return new BakedModel(new int[BakedModel.FACE_COUNT * BakedModel.FACE_TEXELS], BakedModel.untintedMask(),
                insets.clone(), slopes.clone(), bounds.clone(), metadata, BiomeColors.NO_ROW,
                FaceMip.uniform(FaceMip.MEAN), BakedModel.OWN_SHADES);
    }

    private ShapedModels() {
    }
}
