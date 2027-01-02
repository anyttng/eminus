package com.eminus.model.rig;

import java.util.ArrayList;
import java.util.List;

import com.eminus.model.port.ModelQuad;
import com.eminus.model.raster.ShapeDivergenceTest;

import org.joml.Vector3f;

public final class LecternQuads {
    static final float SIXTEENTH = 1.0F / 16.0F;
    public static final int TILTED_QUAD_COUNT = 4;

    private static final float CENTER = 0.5F;
    private static final float BASE_TOP = 2.0F * SIXTEENTH;
    private static final float POST_FROM = 4.0F * SIXTEENTH;
    private static final float POST_TO = 12.0F * SIXTEENTH;
    private static final float POST_TOP = 15.0F * SIXTEENTH;
    private static final float BOARD_FROM_X = 0.0125F * SIXTEENTH;
    private static final float BOARD_TO_X = 15.9875F * SIXTEENTH;
    private static final float BOARD_BOTTOM = 12.0F * SIXTEENTH;
    private static final float BOARD_FROM_Z = 3.0F * SIXTEENTH;
    private static final float BOARD_TILT_RADIANS = (float) Math.toRadians(-22.5);
    private static final int POST_FIRST_SIDE_QUAD = 2;
    private static final int CORNER_COMPONENTS = 3;

    private LecternQuads() {
    }

    public static List<ModelQuad> lectern() {
        List<ModelQuad> lectern = new ArrayList<>(ShapeDivergenceTest.box(0, 0, 0, 1, BASE_TOP, 1));
        List<ModelQuad> post = ShapeDivergenceTest.box(POST_FROM, BASE_TOP, POST_FROM, POST_TO, POST_TOP, POST_TO);
        lectern.addAll(post.subList(POST_FIRST_SIDE_QUAD, post.size()));
        for (ModelQuad quad : ShapeDivergenceTest.box(BOARD_FROM_X, BOARD_BOTTOM, BOARD_FROM_Z, BOARD_TO_X, 1, 1)) {
            lectern.add(tilted(quad));
        }

        return lectern;
    }

    private static ModelQuad tilted(ModelQuad quad) {
        float[] positions = new float[ModelQuad.CORNER_COUNT * CORNER_COMPONENTS];
        for (int corner = 0; corner < ModelQuad.CORNER_COUNT; corner++) {
            Vector3f turned = new Vector3f(quad.getCorner(corner)).sub(CENTER, CENTER, CENTER)
                    .rotateX(BOARD_TILT_RADIANS).add(CENTER, CENTER, CENTER);
            positions[corner * CORNER_COMPONENTS] = turned.x();
            positions[corner * CORNER_COMPONENTS + 1] = turned.y();
            positions[corner * CORNER_COMPONENTS + 2] = turned.z();
        }

        return ShapeDivergenceTest.quad(positions);
    }
}
