package com.eminus.model.raster;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;

import com.eminus.cell.FaceMask;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.FaceMip;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.port.ModelQuad;
import com.eminus.model.tint.BiomeColors;
import com.eminus.model.tint.Tint;

import net.minecraft.core.Direction;

import org.joml.GeometryUtils;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class FaceRasterizer {
    public static final int BLADE_COUNT = 2;

    private static final float CENTER = QuadPainter.CENTER;
    private static final float FLUSH = 1.0F / 256.0F;
    private static final float MIN_FACING = 1.0E-3F;
    private static final float DIAGONAL = 0.70710677F;
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final float ALIGNED = 1.0F - 1.0E-3F;
    private static final float COPLANAR = 1.0E-4F;

    private static final Direction[] FACES = Direction.values();
    private static final Vector3fc[] FACE_NORMALS = axes(FACES);
    private static final Vector3fc[] U_AXES = axes(new Direction[] {
        Direction.EAST, Direction.EAST, Direction.WEST, Direction.EAST, Direction.SOUTH, Direction.NORTH});
    private static final Vector3fc[] V_AXES = axes(new Direction[] {
        Direction.SOUTH, Direction.NORTH, Direction.UP, Direction.UP, Direction.UP, Direction.UP});

    private static final Vector3fc[] BLADE_NORMALS = {
        new Vector3f(DIAGONAL, 0.0F, -DIAGONAL), new Vector3f(DIAGONAL, 0.0F, DIAGONAL)};
    private static final Vector3fc BLADE_U_AXIS = FaceNormals.of(Direction.EAST);
    private static final Vector3fc BLADE_V_AXIS = FaceNormals.of(Direction.UP);

    private record Facing(ModelQuad quad, Vector3fc normal) {
    }

    private final QuadPainter painter = new QuadPainter();
    private final FaceMip[] mips = new FaceMip[BakedModel.FACE_COUNT];
    private final @Nullable FaceMip[] overlayMips = new FaceMip[BakedModel.FACE_COUNT];
    private final int[] under = new int[BakedModel.FACE_COUNT * BakedModel.FACE_TEXELS];
    private final Direction[] shades = new Direction[BakedModel.FACE_COUNT];
    private final Vector3f planeNormal = new Vector3f();
    private final Vector3f planePoint = new Vector3f();
    private final Vector3f[] planeNormals = vectors();
    private final Vector3f[] planeOrigins = vectors();
    private int present;
    private int occluding;
    private int occludable;
    private boolean shouldForceOpaque;
    private boolean isTranslucent;

    public BakedModel rasterize(List<ModelQuad> quads, QuadTexels texels, IntFunction<Tint> tints) {
        return rasterize(quads, texels, tints, false);
    }

    public BakedModel rasterize(List<ModelQuad> quads, QuadTexels texels, IntFunction<Tint> tints, boolean isOpaque) {
        reset(isOpaque);
        List<Facing> facings = facings(quads);
        return isBladed(quads) ? blades(quads, facings, texels, tints) : box(quads, facings, texels, tints);
    }

    private void reset(boolean isOpaque) {
        shouldForceOpaque = isOpaque;
        isTranslucent = false;
        painter.opaque(isOpaque);
        Arrays.fill(mips, FaceMip.MEAN);
        Arrays.fill(overlayMips, null);
        Arrays.fill(under, 0);
        Arrays.fill(shades, null);
    }

    private static List<Facing> facings(List<ModelQuad> quads) {
        List<Facing> facings = new ArrayList<>(quads.size());
        for (ModelQuad quad : quads) {
            facings.add(new Facing(quad, normal(quad)));
        }

        return facings;
    }

    private BakedModel box(List<ModelQuad> quads, List<Facing> facings, QuadTexels texels,
            IntFunction<Tint> tints) {
        int[] faces = new int[BakedModel.FACE_COUNT * BakedModel.FACE_TEXELS];
        long[] tintMask = BakedModel.untintedMask();
        float[] insets = new float[BakedModel.FACE_COUNT];
        float[] slopes = new float[BakedModel.SLOPES_LENGTH];

        int flags = boxFaces(facings, 0, faces, tintMask, insets, slopes, texels);
        return model(quads, faces, tintMask, insets, slopes, bounds(reaching(facings)), tints, flags);
    }

    private BakedModel blades(List<ModelQuad> quads, List<Facing> facings, QuadTexels texels,
            IntFunction<Tint> tints) {
        int[] faces = new int[BakedModel.FACE_COUNT * BakedModel.FACE_TEXELS];
        long[] tintMask = BakedModel.untintedMask();
        float[] insets = new float[BakedModel.FACE_COUNT];
        Arrays.fill(insets, BakedModel.EMPTY_INSET_VOXELS);
        float[] bounds = bounds(quads);
        float[] frame = {bounds[BakedModel.MIN_X], bounds[BakedModel.MAX_X] - bounds[BakedModel.MIN_X],
                bounds[BakedModel.MIN_Y], bounds[BakedModel.MAX_Y] - bounds[BakedModel.MIN_Y]};
        paintBlades(facings, frame, faces, tintMask, insets, texels);

        float[] slopes = new float[BakedModel.SLOPES_LENGTH];
        int flags = boxFaces(planes(facings), BakedModel.FIRST_SIDE_FACE, faces, tintMask, insets, slopes, texels);
        return model(quads, faces, tintMask, insets, slopes, bounds, tints, flags | ModelMetadata.BLADED);
    }

    private static List<Facing> planes(List<Facing> facings) {
        List<Facing> planes = new ArrayList<>();
        for (Facing facing : facings) {
            if (!isBlade(facing.normal())) {
                planes.add(facing);
            }
        }

        return planes;
    }

    private void paintBlades(List<Facing> facings, float[] frame, int[] faces, long[] tintMask, float[] insets,
            QuadTexels texels) {
        for (int blade = 0; blade < BLADE_COUNT; blade++) {
            painter.clear();
            int offset = blade * BakedModel.FACE_TEXELS;

            for (Facing facing : facings) {
                if (isBlade(facing.normal()) && isFacing(facing, BLADE_NORMALS[blade])) {
                    painter.paint(facing.quad(), BLADE_NORMALS[blade], BLADE_U_AXIS, BLADE_V_AXIS, frame, faces,
                            tintMask, offset, texels);
                }
            }

            insets[blade] = CENTER;
            mips[blade] = painter.mip();
            isTranslucent |= painter.isTranslucent();
            shades[blade] = painter.shade(FACES[blade]);
        }
    }

    private int boxFaces(List<Facing> quads, int firstFace, int[] faces, long[] tintMask, float[] insets,
            float[] slopes, QuadTexels texels) {
        clearMasks();
        int sloped = FaceMask.NONE;

        for (int face = firstFace; face < BakedModel.FACE_COUNT; face++) {
            boxFace(quads, face, faces, tintMask, insets, texels);
            if ((present & bit(face)) != 0 && tryMeasureSlope(quads, face, insets, slopes)) {
                sloped |= bit(face);
            }
        }

        dropRepeatedPlanes(sloped, faces, tintMask, insets, slopes);
        return sloped == FaceMask.NONE ? 0 : ModelMetadata.SLOPED;
    }

    private void dropRepeatedPlanes(int sloped, int[] faces, long[] tintMask, float[] insets, float[] slopes) {
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            for (int other = face + 1; other < BakedModel.FACE_COUNT; other++) {
                if ((sloped & present & bit(face)) == 0 || (sloped & present & bit(other)) == 0
                        || !isSamePlane(face, other)) {
                    continue;
                }

                boolean isOtherLeaningMore = planeNormals[face].dot(FACE_NORMALS[other])
                        > planeNormals[face].dot(FACE_NORMALS[face]) + MIN_FACING;
                drop(isOtherLeaningMore ? face : other, faces, tintMask, insets, slopes);
            }
        }
    }

    private boolean isSamePlane(int face, int other) {
        return areCoplanar(planeNormals[face], planeOrigins[face], planeNormals[other], planeOrigins[other]);
    }

    static boolean areCoplanar(Vector3fc normal, Vector3fc point, Vector3fc otherNormal, Vector3fc otherPoint) {
        float offset = normal.x() * (otherPoint.x() - point.x()) + normal.y() * (otherPoint.y() - point.y())
                + normal.z() * (otherPoint.z() - point.z());
        return normal.dot(otherNormal) >= ALIGNED && Math.abs(offset) <= COPLANAR;
    }

    static int facedFaces(Vector3fc normal) {
        int faced = FaceMask.NONE;
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            if (normal.dot(FACE_NORMALS[face]) > MIN_FACING) {
                faced |= bit(face);
            }
        }

        return faced;
    }

    private void drop(int face, int[] faces, long[] tintMask, float[] insets, float[] slopes) {
        int offset = face * BakedModel.FACE_TEXELS;
        for (int texel = 0; texel < BakedModel.FACE_TEXELS; texel++) {
            faces[offset + texel] = 0;
            BakedModel.mark(tintMask, offset + texel, false);
        }

        int index = BakedModel.slopeIndex(face);
        slopes[index] = 0.0F;
        slopes[index + 1] = 0.0F;
        insets[face] = BakedModel.EMPTY_INSET_VOXELS;
        mips[face] = FaceMip.MEAN;
        overlayMips[face] = null;
        Arrays.fill(under, offset, offset + BakedModel.FACE_TEXELS, 0);
        present &= ~bit(face);
    }

    private boolean tryMeasureSlope(List<Facing> quads, int face, float[] insets, float[] slopes) {
        ModelQuad first = null;

        for (Facing quad : quads) {
            if (!isFacing(quad, FACE_NORMALS[face])) {
                continue;
            }

            if (first == null) {
                first = quad.quad();
                planeNormal.set(quad.normal());
            } else if (!isCoplanar(quad, first)) {
                return false;
            }
        }

        if (first == null) {
            return false;
        }

        float atOrigin = depthOnPlane(face, first.getCorner(0), 0.0F, 0.0F);
        float alongWidth = depthOnPlane(face, first.getCorner(0), 1.0F, 0.0F) - atOrigin;
        float alongHeight = depthOnPlane(face, first.getCorner(0), 0.0F, 1.0F) - atOrigin;
        if (Math.abs(alongWidth) <= COPLANAR && Math.abs(alongHeight) <= COPLANAR) {
            return false;
        }

        int index = BakedModel.slopeIndex(face);
        insets[face] = atOrigin;
        slopes[index] = alongWidth;
        slopes[index + 1] = alongHeight;
        planeNormals[face].set(planeNormal);
        planeOrigins[face].set(first.getCorner(0));
        return true;
    }

    private boolean isCoplanar(Facing quad, ModelQuad first) {
        return areCoplanar(planeNormal, first.getCorner(0), quad.normal(), quad.quad().getCorner(0));
    }

    @SuppressWarnings("EnumOrdinal")
    private float depthOnPlane(int face, Vector3fc origin, float widthVoxels, float heightVoxels) {
        Direction.Axis normal = FACES[face].getAxis();
        int normalAxis = normal.ordinal();
        int widthAxis = (normal == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X).ordinal();
        int heightAxis = (normal == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y).ordinal();

        float across = planeNormal.get(widthAxis) * (widthVoxels - origin.get(widthAxis))
                + planeNormal.get(heightAxis) * (heightVoxels - origin.get(heightAxis));
        planePoint.setComponent(widthAxis, widthVoxels);
        planePoint.setComponent(heightAxis, heightVoxels);
        planePoint.setComponent(normalAxis, origin.get(normalAxis) - across / planeNormal.get(normalAxis));
        return CENTER - QuadPainter.along(planePoint, FACE_NORMALS[face]);
    }

    private void boxFace(List<Facing> quads, int face, int[] faces, long[] tintMask, float[] insets,
            QuadTexels texels) {
        painter.clear();
        int offset = face * BakedModel.FACE_TEXELS;

        for (Facing quad : quads) {
            if (isFacing(quad, FACE_NORMALS[face])) {
                painter.paint(quad.quad(), FACE_NORMALS[face], U_AXES[face], V_AXES[face], QuadPainter.UNIT_FRAME,
                        faces, tintMask, offset, texels);
            }
        }

        mips[face] = painter.mip();
        isTranslucent |= painter.isTranslucent();
        shades[face] = painter.shade(FACES[face]);
        if (painter.isLayered()) {
            overlayMips[face] = painter.overlayMip();
            painter.copyUnder(under, offset);
        }
        measureFace(face, faces, insets, offset);
    }

    private void measureFace(int face, int[] faces, float[] insets, int offset) {
        float nearest = Float.MAX_VALUE;
        float furthest = 0.0F;
        int drawn = 0;
        int opaque = 0;

        for (int texel = 0; texel < BakedModel.FACE_TEXELS; texel++) {
            if (!painter.isDrawn(texel)) {
                continue;
            }

            drawn++;
            nearest = Math.min(nearest, painter.getDepthVoxels(texel));
            furthest = Math.max(furthest, painter.getDepthVoxels(texel));
            if (shouldForceOpaque || (faces[offset + texel] & ALPHA_MASK) == ALPHA_MASK) {
                opaque++;
            }
        }

        if (drawn == 0) {
            insets[face] = BakedModel.EMPTY_INSET_VOXELS;
            return;
        }

        insets[face] = nearest;
        present |= bit(face);
        if (furthest <= FLUSH) {
            occludable |= bit(face);
            if (opaque == BakedModel.FACE_TEXELS) {
                occluding |= bit(face);
            }
        }
    }

    private void clearMasks() {
        present = FaceMask.NONE;
        occluding = FaceMask.NONE;
        occludable = FaceMask.NONE;
    }

    private BakedModel model(List<ModelQuad> quads, int[] faces, long[] tintMask, float[] insets, float[] slopes,
            float[] bounds, IntFunction<Tint> tints, int extraFlags) {
        padPastBounds(faces, tintMask, bounds);
        int tintLayer = tintLayer(quads);
        Tint tint = tintLayer == ModelQuad.NO_TINT ? null : tints.apply(tintLayer);
        int tintRow = BiomeColors.NO_ROW;
        if (tint != null) {
            tint.apply(tintMask);
            tintRow = tint.row();
        }

        int emission = emission(quads);
        int flags = (tintRow == BiomeColors.NO_ROW ? 0 : ModelMetadata.TINTED) | extraFlags
                | (isTranslucent ? ModelMetadata.TRANSLUCENT : 0) | (shouldForceOpaque ? ModelMetadata.OPAQUE : 0);
        BakedModel overlay = splitOverlay(faces, tintMask, insets, slopes, bounds, emission, flags, tintRow);
        int metadata = ModelMetadata.pack(present, occluding, occludable, emission, flags);
        BakedModel model = new BakedModel(faces, tintMask, insets, slopes, bounds, metadata, tintRow, mips.clone(),
                BakedModel.packShades(shades));
        return overlay == null ? model : model.withOverlay(overlay);
    }

    private @Nullable BakedModel splitOverlay(int[] faces, long[] tintMask, float[] insets, float[] slopes,
            float[] bounds, int emission, int flags, int tintRow) {
        int layered = FaceMask.NONE;
        int[] overlayFaces = new int[faces.length];
        long[] overlayTint = BakedModel.untintedMask();
        FaceMip[] layerMips = mips.clone();

        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            FaceMip mip = overlayMips[face];
            if (mip == null) {
                continue;
            }

            layered |= bit(face);
            layerMips[face] = mip;
            for (int index = face * BakedModel.FACE_TEXELS; index < (face + 1) * BakedModel.FACE_TEXELS; index++) {
                if (under[index] != 0) {
                    overlayFaces[index] = faces[index];
                    BakedModel.mark(overlayTint, index, BakedModel.isTinted(tintMask, index));
                    faces[index] = under[index];
                    BakedModel.mark(tintMask, index, false);
                }
            }
        }

        if (layered == FaceMask.NONE) {
            return null;
        }

        int metadata = ModelMetadata.pack(layered, occluding & layered, FaceMask.NONE, emission, flags);
        return new BakedModel(overlayFaces, overlayTint, insets.clone(), slopes.clone(), bounds.clone(), metadata,
                tintRow, layerMips, BakedModel.packShades(shades)).asLayer();
    }

    private void padPastBounds(int[] faces, long[] tintMask, float[] bounds) {
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            if ((present & bit(face)) != 0) {
                FacePadding.pad(face, U_AXES[face], V_AXES[face], bounds, faces, tintMask, under);
            }
        }
    }

    public static boolean isBladed(List<ModelQuad> quads) {
        boolean hasBlades = false;

        for (ModelQuad quad : quads) {
            Vector3fc normal = normal(quad);
            if (isBlade(normal)) {
                hasBlades = true;
            } else if (Math.abs(normal.y()) > DIAGONAL) {
                return false;
            }
        }

        return hasBlades;
    }

    public static boolean isBlade(Vector3fc normal) {
        return Math.abs(normal.y()) <= MIN_FACING
                && Math.abs(Math.abs(normal.x()) - Math.abs(normal.z())) <= MIN_FACING;
    }

    public static boolean isHorizontal(Vector3fc normal) {
        return Math.abs(normal.y()) >= ALIGNED;
    }

    private static boolean isFacing(Facing quad, Vector3fc normal) {
        return quad.normal().dot(normal) > MIN_FACING;
    }

    public static Vector3fc normal(ModelQuad quad) {
        Vector3f normal = new Vector3f();
        GeometryUtils.normal(quad.getCorner(0), quad.getCorner(1), quad.getCorner(2), normal);
        return normal;
    }

    private static Vector3fc[] axes(Direction[] directions) {
        Vector3fc[] axes = new Vector3fc[directions.length];
        for (int index = 0; index < directions.length; index++) {
            axes[index] = FaceNormals.of(directions[index]);
        }

        return axes;
    }

    private static Vector3f[] vectors() {
        Vector3f[] vectors = new Vector3f[BakedModel.FACE_COUNT];
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            vectors[face] = new Vector3f();
        }

        return vectors;
    }

    private static int bit(int face) {
        return 1 << face;
    }

    private static int tintLayer(List<ModelQuad> quads) {
        for (ModelQuad quad : quads) {
            if (quad.isTinted()) {
                return quad.tintLayer();
            }
        }

        return ModelQuad.NO_TINT;
    }

    private static int emission(List<ModelQuad> quads) {
        int emission = 0;

        for (ModelQuad quad : quads) {
            emission = Math.max(emission, quad.emission());
        }

        return Math.min(emission, ModelMetadata.MAX_EMISSION);
    }

    private static List<ModelQuad> reaching(List<Facing> facings) {
        List<ModelQuad> reaching = new ArrayList<>(facings.size());
        for (Facing facing : facings) {
            if (isReachingImage(facing)) {
                reaching.add(facing.quad());
            }
        }

        return reaching;
    }

    private static boolean isReachingImage(Facing facing) {
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            if (isFacing(facing, FACE_NORMALS[face]) && isInsideAlong(facing.quad(), U_AXES[face])
                    && isInsideAlong(facing.quad(), V_AXES[face])) {
                return true;
            }
        }

        return false;
    }

    private static boolean isInsideAlong(ModelQuad quad, Vector3fc axis) {
        float from = Float.MAX_VALUE;
        float to = -Float.MAX_VALUE;
        for (int vertex = 0; vertex < ModelQuad.CORNER_COUNT; vertex++) {
            float at = QuadPainter.along(quad.getCorner(vertex), axis);
            from = Math.min(from, at);
            to = Math.max(to, at);
        }

        return to > COPLANAR - CENTER && from < CENTER - COPLANAR;
    }

    static float[] bounds(List<ModelQuad> quads) {
        float[] bounds = new float[BakedModel.BOUNDS_LENGTH];
        if (quads.isEmpty()) {
            return bounds;
        }

        Arrays.fill(bounds, BakedModel.MIN_X, BakedModel.MAX_X, Float.MAX_VALUE);
        Arrays.fill(bounds, BakedModel.MAX_X, BakedModel.BOUNDS_LENGTH, -Float.MAX_VALUE);

        for (ModelQuad quad : quads) {
            for (int vertex = 0; vertex < ModelQuad.CORNER_COUNT; vertex++) {
                Vector3fc position = quad.getCorner(vertex);
                bounds[BakedModel.MIN_X] = Math.min(bounds[BakedModel.MIN_X], position.x());
                bounds[BakedModel.MIN_Y] = Math.min(bounds[BakedModel.MIN_Y], position.y());
                bounds[BakedModel.MIN_Z] = Math.min(bounds[BakedModel.MIN_Z], position.z());
                bounds[BakedModel.MAX_X] = Math.max(bounds[BakedModel.MAX_X], position.x());
                bounds[BakedModel.MAX_Y] = Math.max(bounds[BakedModel.MAX_Y], position.y());
                bounds[BakedModel.MAX_Z] = Math.max(bounds[BakedModel.MAX_Z], position.z());
            }
        }

        return bounds;
    }
}
