package com.eminus.render.far;

import com.eminus.render.tree.view.CameraFrame;

import org.joml.Quaternionf;
import org.joml.Quaternionfc;

public final class TurnMargin {
    public static final float NO_TURN = 0.0F;

    private static final float SAME_ROTATION_DOT = 1.0F;
    private static final float QUATERNION_ANGLE_SCALE = 2.0F;

    private final Quaternionf drawnRotation = new Quaternionf();

    private boolean isDrawing;
    private float drawnTurnRadians;
    private float replacedTurnRadians;

    public void drawn(CameraFrame walkedWith) {
        replacedTurnRadians = drawnTurnRadians;
        drawnTurnRadians = NO_TURN;
        drawnRotation.set(walkedWith.rotation());
        isDrawing = true;
    }

    public float frame(Quaternionfc rotation) {
        if (!isDrawing) {
            return NO_TURN;
        }

        float turnedRadians = angleRadians(drawnRotation, rotation);
        drawnTurnRadians = Math.max(drawnTurnRadians, turnedRadians);
        return turnedRadians > NO_TURN ? Math.max(replacedTurnRadians, drawnTurnRadians) : NO_TURN;
    }

    static float angleRadians(Quaternionfc from, Quaternionfc to) {
        if (from.equals(to)) {
            return NO_TURN;
        }

        float dot = Math.min(SAME_ROTATION_DOT, Math.abs(dot(from, to)));
        return QUATERNION_ANGLE_SCALE * (float) Math.acos(dot);
    }

    private static float dot(Quaternionfc a, Quaternionfc b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z() + a.w() * b.w();
    }
}
