package com.eminus.render.tree.rig;

import com.eminus.handoff.NearField;
import com.eminus.render.tree.view.CameraFrame;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

public final class FakeCameras {
    public static final int THRESHOLD_PIXELS = 64;
    public static final float CLOSE_PIXELS_PER_BLOCK = 1_000.0F;
    public static final float FAR_PIXELS_PER_BLOCK = 0.001F;

    private static final float EVERYWHERE = 1.0e7F;
    private static final float FOV_RADIANS = (float) Math.toRadians(70.0);
    private static final float ASPECT = 1.0F;
    private static final float NEAR = 16.0F;
    private static final float FAR = 48_000.0F;

    private static final long FIRST_FRAME = 1L;
    private static final Quaternionfc FORWARD = new Quaternionf();
    private static final float NO_TURN = 0.0F;

    private static final Matrix4fc EVERYTHING = new Matrix4f()
            .ortho(-EVERYWHERE, EVERYWHERE, -EVERYWHERE, EVERYWHERE, -EVERYWHERE, EVERYWHERE);

    public static CameraFrame everything(double x, double y, double z, int farCells, float pixelsPerBlock) {
        return new CameraFrame(x, y, z, EVERYTHING, pixelsPerBlock, pixelsPerBlock, farCells, THRESHOLD_PIXELS,
                false, false, FIRST_FRAME, FORWARD, NO_TURN, NearField.NONE);
    }

    public static CameraFrame withNearField(CameraFrame frame, NearField field) {
        return new CameraFrame(frame.eyeX(), frame.eyeY(), frame.eyeZ(), frame.viewProjection(),
                frame.pixelsPerBlock(), frame.inViewPixelsPerBlock(), frame.farCells(), frame.subdivisionPixels(),
                frame.isUnderPressure(), frame.isPastLowWater(), frame.frame(), frame.rotation(),
                frame.turnMarginRadians(), field);
    }

    public static CameraFrame looking(double x, double y, double z, float dirX, float dirY, float dirZ, int farCells,
            float pixelsPerBlock) {
        Matrix4f viewProjection = new Matrix4f()
                .perspective(FOV_RADIANS, ASPECT, NEAR, FAR)
                .lookAlong(dirX, dirY, dirZ, 0.0F, 1.0F, 0.0F);
        return new CameraFrame(x, y, z, viewProjection, pixelsPerBlock, pixelsPerBlock, farCells, THRESHOLD_PIXELS,
                false, false, FIRST_FRAME, FORWARD, NO_TURN, NearField.NONE);
    }

    public static CameraFrame zoomed(CameraFrame frame, float inViewPixelsPerBlock) {
        return new CameraFrame(frame.eyeX(), frame.eyeY(), frame.eyeZ(), frame.viewProjection(),
                frame.pixelsPerBlock(), inViewPixelsPerBlock, frame.farCells(), frame.subdivisionPixels(),
                frame.isUnderPressure(), frame.isPastLowWater(), frame.frame(), frame.rotation(),
                frame.turnMarginRadians(), frame.nearField());
    }

    public static CameraFrame underPressure(CameraFrame frame) {
        return frame.underPressure();
    }

    public static CameraFrame pastLowWater(CameraFrame frame) {
        return frame.pastLowWater();
    }

    private FakeCameras() {
    }
}
