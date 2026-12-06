package com.eminus.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.eminus.model.port.ModelQuad;

import net.minecraft.core.Direction;

import it.unimi.dsi.fastutil.floats.FloatAVLTreeSet;
import it.unimi.dsi.fastutil.floats.FloatSortedSet;

import org.joml.Vector3fc;

final class BoxPieces {
    static final int NOT_ALIGNED = -1;

    private static final float ALIGNED = 1.0F - 1.0E-3F;
    private static final float PLANE_STEPS = 1024.0F;
    private static final int NEAREST_LAYER = 0;
    private static final Direction[] FACES = Direction.values();

    private BoxPieces() {
    }

    static List<List<ModelQuad>> split(List<ModelQuad> quads) {
        int[] faces = new int[quads.size()];
        float[] planes = new float[quads.size()];
        FloatSortedSet[] facePlanes = new FloatSortedSet[BakedModel.FACE_COUNT];
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            facePlanes[face] = new FloatAVLTreeSet();
        }

        for (int index = 0; index < quads.size(); index++) {
            ModelQuad quad = quads.get(index);
            int face = alignedFace(FaceRasterizer.normal(quad));
            faces[index] = face;
            if (face != NOT_ALIGNED) {
                planes[index] = planeOf(depthOf(quad, FACES[face]));
                facePlanes[face].add(planes[index]);
            }
        }

        float[][] sorted = new float[BakedModel.FACE_COUNT][];
        int layerCount = 1;
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            sorted[face] = facePlanes[face].toFloatArray();
            layerCount = Math.max(layerCount, sorted[face].length);
        }

        if (layerCount == 1) {
            return List.of(quads);
        }

        List<List<ModelQuad>> layers = new ArrayList<>(layerCount);
        for (int layer = 0; layer < layerCount; layer++) {
            layers.add(new ArrayList<>());
        }

        for (int index = 0; index < quads.size(); index++) {
            int face = faces[index];
            int layer = face == NOT_ALIGNED ? NEAREST_LAYER : Arrays.binarySearch(sorted[face], planes[index]);
            layers.get(layer).add(quads.get(index));
        }

        return layers;
    }

    static int alignedFace(Vector3fc normal) {
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            if (normal.dot(FaceNormals.of(FACES[face])) > ALIGNED) {
                return face;
            }
        }

        return NOT_ALIGNED;
    }

    static float depthOf(ModelQuad quad, Direction face) {
        Vector3fc corner = quad.getCorner(0);
        float along = (float) face.getAxis().choose(corner.x(), corner.y(), corner.z());
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F - along : along;
    }

    static float planeOf(float depth) {
        return Math.round(depth * PLANE_STEPS) / PLANE_STEPS;
    }
}
