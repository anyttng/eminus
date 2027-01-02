package com.eminus.model.raster;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.eminus.model.port.ModelQuad;

import org.joml.Vector3fc;

public final class GroundCoverPieces {
    private static final float STEPS = 1024.0F;

    private record Axis(int x, int z) {
    }

    public static List<List<ModelQuad>> split(List<ModelQuad> quads) {
        Map<Integer, List<ModelQuad>> planes = new TreeMap<>(Comparator.reverseOrder());
        Map<Axis, List<ModelQuad>> stems = new LinkedHashMap<>();

        for (ModelQuad quad : quads) {
            Vector3fc normal = FaceRasterizer.normal(quad);
            if (FaceRasterizer.isHorizontal(normal)) {
                planes.computeIfAbsent(step(quad.getCorner(0).y()), heightStep -> new ArrayList<>()).add(quad);
            } else if (FaceRasterizer.isBlade(normal)) {
                stems.computeIfAbsent(axis(quad), at -> new ArrayList<>()).add(quad);
            } else {
                return List.of(quads);
            }
        }

        List<List<ModelQuad>> pieces = new ArrayList<>(planes.values());
        pieces.addAll(stems.values());
        return pieces.size() <= 1 ? List.of(quads) : pieces;
    }

    private static Axis axis(ModelQuad quad) {
        float x = 0.0F;
        float z = 0.0F;
        for (int corner = 0; corner < ModelQuad.CORNER_COUNT; corner++) {
            x += quad.getCorner(corner).x();
            z += quad.getCorner(corner).z();
        }

        return new Axis(step(x / ModelQuad.CORNER_COUNT), step(z / ModelQuad.CORNER_COUNT));
    }

    private static int step(float coordinate) {
        return Math.round(coordinate * STEPS);
    }

    private GroundCoverPieces() {
    }
}
