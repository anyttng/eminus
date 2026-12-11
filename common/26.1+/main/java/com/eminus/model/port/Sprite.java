package com.eminus.model.port;

public interface Sprite {
    int getWidthTexels();

    int getHeightTexels();

    float getU0();

    float getU1();

    float getV0();

    float getV1();

    int[] readArgb();

    MipStrategy mipStrategy();

    float alphaCutoffBias();

    default int index(float u, float v) {
        return texel(v, getV0(), getV1(), getHeightTexels()) * getWidthTexels() + texel(u, getU0(), getU1(), getWidthTexels());
    }

    private static int texel(float coordinate, float start, float end, int sizeTexels) {
        float span = end - start;
        int index = span == 0.0F ? 0 : (int) ((coordinate - start) / span * sizeTexels);
        return Math.clamp(index, 0, sizeTexels - 1);
    }
}
