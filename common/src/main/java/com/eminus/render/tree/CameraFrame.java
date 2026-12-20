package com.eminus.render.tree;

import com.eminus.handoff.NearField;

import org.joml.Matrix4fc;
import org.joml.Quaternionfc;

public record CameraFrame(
        double eyeX,
        double eyeY,
        double eyeZ,
        Matrix4fc viewProjection,
        float pixelsPerBlock,
        float inViewPixelsPerBlock,
        int farCells,
        int subdivisionPixels,
        boolean isUnderPressure,
        boolean isPastLowWater,
        long frame,
        Quaternionfc rotation,
        float turnMarginRadians,
        NearField nearField) {
    public CameraFrame {
        inViewPixelsPerBlock = Math.max(inViewPixelsPerBlock, pixelsPerBlock);
    }

    boolean isZoomed() {
        return inViewPixelsPerBlock > pixelsPerBlock;
    }

    CameraFrame underPressure() {
        return new CameraFrame(eyeX, eyeY, eyeZ, viewProjection, pixelsPerBlock, inViewPixelsPerBlock, farCells,
                subdivisionPixels, true, isPastLowWater, frame, rotation, turnMarginRadians, nearField);
    }

    CameraFrame pastLowWater() {
        return new CameraFrame(eyeX, eyeY, eyeZ, viewProjection, pixelsPerBlock, inViewPixelsPerBlock, farCells,
                subdivisionPixels, isUnderPressure, true, frame, rotation, turnMarginRadians, nearField);
    }
}
