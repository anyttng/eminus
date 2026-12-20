package com.eminus.model.port;

import net.minecraft.core.Direction;

import org.joml.Vector3fc;

@SuppressWarnings("ArrayRecordComponent")
public record ModelQuad(Vector3fc[] corners, float[] uvs, Sprite sprite, int tintLayer, boolean isTranslucent,
        int emission, Direction face, Direction shade, boolean isSmooth) {
    public static final int CORNER_COUNT = 4;
    public static final int NO_TINT = -1;

    public Vector3fc getCorner(int corner) {
        return corners[corner];
    }

    public float getU(int corner) {
        return uvs[corner * 2];
    }

    public float getV(int corner) {
        return uvs[corner * 2 + 1];
    }

    public boolean isTinted() {
        return tintLayer != NO_TINT;
    }
}
