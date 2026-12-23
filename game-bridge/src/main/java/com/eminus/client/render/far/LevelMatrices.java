package com.eminus.client.render.far;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class LevelMatrices {
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f fold = new Matrix4f();
    private final Matrix4f inverse = new Matrix4f();
    private final Matrix4f view = new Matrix4f();

    public void captureProjection(Matrix4fc levelProjection, Matrix4fc cameraProjection) {
        projection.set(levelProjection);
        cameraProjection.invert(inverse).mul(levelProjection, fold);
    }

    public void captureView(Matrix4fc levelView) {
        view.set(levelView);
    }

    public Matrix4fc getProjection() {
        return projection;
    }

    public Matrix4fc getFold() {
        return fold;
    }

    public Matrix4fc getView() {
        return view;
    }
}
