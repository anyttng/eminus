package com.eminus.model.raster;

import com.eminus.model.port.ModelQuad;

@FunctionalInterface
public interface QuadTexels {
    int argb(ModelQuad quad, float u, float v);
}
