package com.eminus.model;

public interface ModelSource {
    int getModelCount();

    BakedModel getModel(int modelId);

    AtlasFaces takeAtlasFaces(int modelId);
}
