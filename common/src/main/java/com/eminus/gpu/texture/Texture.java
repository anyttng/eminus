package com.eminus.gpu.texture;

import com.eminus.gpu.Format;

public interface Texture extends AutoCloseable {
    int getWidthTexels();

    int getHeightTexels();

    Format getFormat();

    @Override
    void close();
}
