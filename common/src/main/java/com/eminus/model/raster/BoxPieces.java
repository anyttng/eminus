package com.eminus.model.raster;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.eminus.model.baked.BakedModel;
import com.eminus.model.port.ModelQuad;

import net.minecraft.core.Direction;

import it.unimi.dsi.fastutil.floats.FloatAVLTreeSet;
import it.unimi.dsi.fastutil.floats.FloatSortedSet;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import org.joml.Vector3fc;

public final class BoxPieces {
    static final int NOT_ALIGNED = -1;

    private static final float ALIGNED = 1.0F - 1.0E-3F;
    private static final float PLANE_STEPS = 1024.0F;
    private static final Direction[] FACES = Direction.values();

    private record TiltedPlane(Vector3fc normal, Vector3fc point, int faces) {
    }

    private BoxPieces() {
    }

    public static List<List<ModelQuad>> split(List<ModelQuad> quads) {
        int[] faces = new int[quads.size()];
        float[] planes = new float[quads.size()];
        int[] tiltedPlaneOf = new int[quads.size()];
        List<TiltedPlane> tiltedPlanes = new ArrayList<>();
        FloatSortedSet[] facePlanes = new FloatSortedSet[BakedModel.FACE_COUNT];
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            facePlanes[face] = new FloatAVLTreeSet();
        }

        for (int index = 0; index < quads.size(); index++) {
            ModelQuad quad = quads.get(index);
            Vector3fc normal = FaceRasterizer.normal(quad);
            int face = alignedFace(normal);
            faces[index] = face;
            if (face == NOT_ALIGNED) {
                tiltedPlaneOf[index] = tiltedPlaneIndex(tiltedPlanes, normal, quad.getCorner(0));
            } else {
                planes[index] = planeOf(depthOf(quad, FACES[face]));
                facePlanes[face].add(planes[index]);
            }
        }

        float[][] sorted = new float[BakedModel.FACE_COUNT][];
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            sorted[face] = facePlanes[face].toFloatArray();
        }

        IntArrayList pieceFaces = alignedPieceFaces(sorted);
        int[] tiltedPiece = placeTiltedPlanes(tiltedPlanes, pieceFaces);
        if (pieceFaces.size() == 1) {
            return List.of(quads);
        }

        List<List<ModelQuad>> pieces = new ArrayList<>(pieceFaces.size());
        for (int piece = 0; piece < pieceFaces.size(); piece++) {
            pieces.add(new ArrayList<>());
        }

        for (int index = 0; index < quads.size(); index++) {
            int face = faces[index];
            int piece = face == NOT_ALIGNED ? tiltedPiece[tiltedPlaneOf[index]]
                    : Arrays.binarySearch(sorted[face], planes[index]);
            pieces.get(piece).add(quads.get(index));
        }

        return pieces;
    }

    private static int tiltedPlaneIndex(List<TiltedPlane> tiltedPlanes, Vector3fc normal, Vector3fc point) {
        for (int plane = 0; plane < tiltedPlanes.size(); plane++) {
            TiltedPlane known = tiltedPlanes.get(plane);
            if (FaceRasterizer.areCoplanar(known.normal(), known.point(), normal, point)) {
                return plane;
            }
        }

        tiltedPlanes.add(new TiltedPlane(normal, point, FaceRasterizer.facedFaces(normal)));
        return tiltedPlanes.size() - 1;
    }

    private static IntArrayList alignedPieceFaces(float[][] sorted) {
        IntArrayList pieceFaces = new IntArrayList();
        pieceFaces.add(0);
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            for (int piece = 0; piece < sorted[face].length; piece++) {
                if (piece == pieceFaces.size()) {
                    pieceFaces.add(0);
                }
                pieceFaces.set(piece, pieceFaces.getInt(piece) | 1 << face);
            }
        }

        return pieceFaces;
    }

    private static int[] placeTiltedPlanes(List<TiltedPlane> tiltedPlanes, IntArrayList pieceFaces) {
        int[] tiltedPiece = new int[tiltedPlanes.size()];
        for (int plane = 0; plane < tiltedPlanes.size(); plane++) {
            int planeFaces = tiltedPlanes.get(plane).faces();
            int piece = 0;
            while (piece < pieceFaces.size() && (pieceFaces.getInt(piece) & planeFaces) != 0) {
                piece++;
            }

            if (piece == pieceFaces.size()) {
                pieceFaces.add(0);
            }
            pieceFaces.set(piece, pieceFaces.getInt(piece) | planeFaces);
            tiltedPiece[plane] = piece;
        }

        return tiltedPiece;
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
