package com.eminus.mesh.occlusion;

import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.model.StateShade;
import com.eminus.model.baked.ModelMetadata;

public final class FaceCubic {
    private static final float FLUSH = 1.0E-4F;

    public static boolean isCubic(MeshModels models, int stateId, int metadata, float insetVoxels) {
        return !ModelMetadata.has(metadata, ModelMetadata.SLOPED)
                && (insetVoxels < FLUSH || StateShade.has(models.getShade(stateId), StateShade.FULL_COLLISION));
    }

    private FaceCubic() {
    }
}
