package com.eminus.compat.iris.state;

import net.irisshaders.iris.helpers.MatrixUtils;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class ShadowProjection {
    // Iris hands the callback the device's depth range and the pack's uniforms the -1..1 one.
    public static Matrix4fc toPackRange(Matrix4fc projection) {
        return MatrixUtils.toMinusOneToOne(new Matrix4f(projection));
    }

    private ShadowProjection() {
    }
}
