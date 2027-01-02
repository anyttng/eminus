package com.eminus.model;

import com.eminus.model.baked.AtlasFaces;
import com.eminus.model.baked.BakedModel;

public interface ModelSource {
    int getModelCount();

    BakedModel getModel(int modelId);

    AtlasFaces takeAtlasFaces(int modelId);
}
