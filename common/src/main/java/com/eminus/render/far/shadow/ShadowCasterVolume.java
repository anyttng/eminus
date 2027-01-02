package com.eminus.render.far.shadow;

import org.joml.Matrix3f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class ShadowCasterVolume {
    private static final int SIDE_COUNT = 4;
    private static final int[] SIDE_PLANES = {Matrix4fc.PLANE_NX, Matrix4fc.PLANE_NY, Matrix4fc.PLANE_PX,
            Matrix4fc.PLANE_PY};
    private static final int MAX_PLANES = SIDE_COUNT * 2;
    private static final int PLANE_FLOATS = 4;
    private static final float PARALLEL = 1.0E-6F;

    private final Vector3f[] sideNormals = new Vector3f[SIDE_COUNT];
    private final Vector3f[] edges = new Vector3f[SIDE_COUNT];
    private final float[] offsets = new float[SIDE_COUNT];
    private final float[] planes = new float[MAX_PLANES * PLANE_FLOATS];
    private final Vector4f plane = new Vector4f();
    private final Vector3f apex = new Vector3f();
    private final Vector3f forward = new Vector3f();
    private final Vector3f normal = new Vector3f();
    private final Matrix3f solve = new Matrix3f();

    private int planeCount;
    private float sampleReachBlocks = ShadowSquare.SAMPLE_REACH_BLOCKS;
    private ShadowSquare.@Nullable Inner inner;

    public ShadowCasterVolume() {
        for (int side = 0; side < SIDE_COUNT; side++) {
            sideNormals[side] = new Vector3f();
            edges[side] = new Vector3f();
        }
    }

    public ShadowCasterVolume set(Matrix4fc cameraViewProjection, Vector3fc lightTravel) {
        setSides(cameraViewProjection);
        setForward();
        setPlanes(lightTravel);
        return this;
    }

    public ShadowCasterVolume set(Matrix4fc cameraViewProjection, Vector3fc lightTravel, ShadowSquare square) {
        sampleReachBlocks = square.sampleReachBlocks();
        inner = square.inner();
        return set(cameraViewProjection, lightTravel);
    }

    private void setSides(Matrix4fc cameraViewProjection) {
        for (int side = 0; side < SIDE_COUNT; side++) {
            cameraViewProjection.frustumPlane(SIDE_PLANES[side], plane);
            sideNormals[side].set(plane.x, plane.y, plane.z);
            offsets[side] = plane.w;
        }

        solve.setRow(0, sideNormals[0]).setRow(1, sideNormals[1]).setRow(2, sideNormals[2]).invert()
                .transform(apex.set(-offsets[0], -offsets[1], -offsets[2]));
    }

    private void setForward() {
        forward.zero();
        for (int side = 0; side < SIDE_COUNT; side++) {
            Vector3f edge = sideNormals[side].cross(sideNormals[(side + 1) % SIDE_COUNT], edges[side]);
            if (sideNormals[(side + 2) % SIDE_COUNT].dot(edge) < 0.0F) {
                edge.negate();
            }
            forward.add(edge.normalize());
        }
    }

    private void setPlanes(Vector3fc lightTravel) {
        planeCount = 0;
        for (int side = 0; side < SIDE_COUNT; side++) {
            if (isBounding(side, lightTravel)) {
                add(sideNormals[side], offsets[side]);
            }

            int next = (side + 1) % SIDE_COUNT;
            if (isBounding(side, lightTravel) != isBounding(next, lightTravel)) {
                addEdgePlane(side, lightTravel);
            }
        }
    }

    private void addEdgePlane(int side, Vector3fc lightTravel) {
        edges[side].cross(lightTravel, normal);
        if (!(normal.lengthSquared() > PARALLEL)) {
            return;
        }

        if (normal.dot(forward) < 0.0F) {
            normal.negate();
        }
        add(normal, -normal.dot(apex));
    }

    public boolean canCast(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        for (int index = 0; index < planeCount * PLANE_FLOATS; index += PLANE_FLOATS) {
            float a = planes[index];
            float b = planes[index + 1];
            float c = planes[index + 2];
            if (a * (a > 0.0F ? maxX + sampleReachBlocks : minX - sampleReachBlocks)
                    + b * (b > 0.0F ? maxY + sampleReachBlocks : minY - sampleReachBlocks)
                    + c * (c > 0.0F ? maxZ + sampleReachBlocks : minZ - sampleReachBlocks) + planes[index + 3] < 0.0F) {
                return false;
            }
        }
        return inner == null || !isInside(inner, minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static boolean isInside(ShadowSquare.Inner inner, float minX, float minY, float minZ, float maxX,
            float maxY, float maxZ) {
        Matrix4fc view = inner.view();
        return farthest(view.m00(), view.m10(), view.m20(), view.m30(), minX, minY, minZ, maxX, maxY, maxZ)
                        <= inner.halfWidthBlocks()
                && farthest(view.m01(), view.m11(), view.m21(), view.m31(), minX, minY, minZ, maxX, maxY, maxZ)
                        <= inner.halfWidthBlocks();
    }

    private static float farthest(float a, float b, float c, float offset, float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ) {
        float middle = (a * (minX + maxX) + b * (minY + maxY) + c * (minZ + maxZ)) / 2.0F + offset;
        float half = (Math.abs(a) * (maxX - minX) + Math.abs(b) * (maxY - minY) + Math.abs(c) * (maxZ - minZ)) / 2.0F;
        return Math.abs(middle) + half;
    }

    private boolean isBounding(int side, Vector3fc lightTravel) {
        return sideNormals[side].dot(lightTravel) <= 0.0F;
    }

    private void add(Vector3fc inward, float offset) {
        int index = planeCount * PLANE_FLOATS;
        planes[index] = inward.x();
        planes[index + 1] = inward.y();
        planes[index + 2] = inward.z();
        planes[index + 3] = offset;
        planeCount++;
    }
}
