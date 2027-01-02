package com.eminus.model.raster;

import java.util.Arrays;

import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.FaceMip;
import com.eminus.model.port.MipStrategy;
import com.eminus.model.port.ModelQuad;
import com.eminus.model.port.Sprite;

import net.minecraft.core.Direction;

import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

final class QuadPainter {
    static final float CENTER = 0.5F;
    static final float[] UNIT_FRAME = {0.0F, 1.0F, 0.0F, 1.0F};

    private static final float MIN_AREA = 1.0E-6F;
    private static final float SAME_PLANE = 1.0E-4F;
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int ALPHA_SHIFT = 24;
    private static final int FULL_ALPHA = 0xFF;
    private static final float TRANSLUCENT_CUTOUT = 0.1F;
    private static final int FRAME_U_FROM = 0;
    private static final int FRAME_U_SPAN = 1;
    private static final int FRAME_V_FROM = 2;
    private static final int FRAME_V_SPAN = 3;
    private static final int[][] TRIANGLES = {{0, 1, 2}, {0, 2, 3}};
    private static final int DIRECTION_COUNT = Direction.values().length;

    private final float[] cornerU = new float[ModelQuad.CORNER_COUNT];
    private final float[] cornerV = new float[ModelQuad.CORNER_COUNT];
    private final float[] cornerDepth = new float[ModelQuad.CORNER_COUNT];
    private final float[] textureU = new float[ModelQuad.CORNER_COUNT];
    private final float[] textureV = new float[ModelQuad.CORNER_COUNT];
    private final float[] depth = new float[BakedModel.FACE_TEXELS];
    private final Sprite[] sprites = new Sprite[BakedModel.FACE_TEXELS];
    private final Direction[] shades = new Direction[BakedModel.FACE_TEXELS];
    private final int[] shadeTexels = new int[DIRECTION_COUNT];
    private final int[] under = new int[BakedModel.FACE_TEXELS];
    private @Nullable Sprite overlay;
    private boolean shouldForceOpaque;
    private boolean isTranslucent;
    private boolean hasCutTexels;

    void opaque(boolean isOpaque) {
        shouldForceOpaque = isOpaque;
    }

    void clear() {
        Arrays.fill(depth, Float.MAX_VALUE);
        Arrays.fill(sprites, null);
        Arrays.fill(shades, null);
        Arrays.fill(under, 0);
        overlay = null;
        isTranslucent = false;
        hasCutTexels = false;
    }

    boolean isTranslucent() {
        return isTranslucent;
    }

    boolean isLayered() {
        return overlay != null;
    }

    FaceMip overlayMip() {
        Sprite painted = overlay;
        if (painted == null) {
            throw new IllegalStateException("No tinted cutout layer was painted over another on this face.");
        }
        return FaceMip.of(painted);
    }

    void copyUnder(int[] into, int offset) {
        System.arraycopy(under, 0, into, offset, BakedModel.FACE_TEXELS);
    }

    boolean isDrawn(int texel) {
        return depth[texel] != Float.MAX_VALUE;
    }

    float getDepthVoxels(int texel) {
        return depth[texel];
    }

    FaceMip mip() {
        FaceMip mip = FaceMip.drawnBy(sprites);
        return hasCutTexels && !isTranslucent ? mip.cutout() : mip;
    }

    Direction shade(Direction own) {
        Arrays.fill(shadeTexels, 0);
        Direction widest = own;
        int widestTexels = 0;

        for (Direction shade : shades) {
            if (shade == null) {
                continue;
            }

            int texelCount = ++shadeTexels[shade.get3DDataValue()];
            if (texelCount > widestTexels) {
                widest = shade;
                widestTexels = texelCount;
            }
        }

        return widest;
    }

    void paint(ModelQuad quad, Vector3fc normal, Vector3fc uAxis, Vector3fc vAxis, float[] frame, int[] faces,
            long[] tintMask, int offset, QuadTexels texels) {
        project(quad, normal, uAxis, vAxis, frame);
        for (int[] triangle : TRIANGLES) {
            fill(quad, triangle, faces, tintMask, offset, texels);
        }
    }

    private void project(ModelQuad quad, Vector3fc normal, Vector3fc uAxis, Vector3fc vAxis, float[] frame) {
        for (int vertex = 0; vertex < ModelQuad.CORNER_COUNT; vertex++) {
            Vector3fc position = quad.getCorner(vertex);
            cornerU[vertex] = (CENTER + along(position, uAxis) - frame[FRAME_U_FROM]) / frame[FRAME_U_SPAN]
                    * BakedModel.FACE_SIDE_TEXELS;
            cornerV[vertex] = (CENTER + along(position, vAxis) - frame[FRAME_V_FROM]) / frame[FRAME_V_SPAN]
                    * BakedModel.FACE_SIDE_TEXELS;
            cornerDepth[vertex] = CENTER - along(position, normal);

            textureU[vertex] = quad.getU(vertex);
            textureV[vertex] = quad.getV(vertex);
        }
    }

    private void fill(ModelQuad quad, int[] triangle, int[] faces, long[] tintMask, int offset, QuadTexels texels) {
        int a = triangle[0];
        int b = triangle[1];
        int c = triangle[2];

        float area = edge(cornerU[a], cornerV[a], cornerU[b], cornerV[b], cornerU[c], cornerV[c]);
        if (Math.abs(area) < MIN_AREA) {
            return;
        }

        boolean isTinted = quad.isTinted();
        int fromU = clampToFace((int) Math.floor(Math.min(cornerU[a], Math.min(cornerU[b], cornerU[c]))));
        int toU = clampToFace((int) Math.ceil(Math.max(cornerU[a], Math.max(cornerU[b], cornerU[c]))));
        int fromV = clampToFace((int) Math.floor(Math.min(cornerV[a], Math.min(cornerV[b], cornerV[c]))));
        int toV = clampToFace((int) Math.ceil(Math.max(cornerV[a], Math.max(cornerV[b], cornerV[c]))));

        for (int v = fromV; v <= toV; v++) {
            for (int u = fromU; u <= toU; u++) {
                float pointU = u + CENTER;
                float pointV = v + CENTER;
                float weightA = edge(cornerU[b], cornerV[b], cornerU[c], cornerV[c], pointU, pointV) / area;
                float weightB = edge(cornerU[c], cornerV[c], cornerU[a], cornerV[a], pointU, pointV) / area;
                float weightC = 1.0F - weightA - weightB;
                if (weightA < 0.0F || weightB < 0.0F || weightC < 0.0F) {
                    continue;
                }

                int texel = v * BakedModel.FACE_SIDE_TEXELS + u;
                float hit = weightA * cornerDepth[a] + weightB * cornerDepth[b] + weightC * cornerDepth[c];
                if (hit > depth[texel]) {
                    continue;
                }

                int argb = texels.argb(quad,
                        weightA * textureU[a] + weightB * textureU[b] + weightC * textureU[c],
                        weightA * textureV[a] + weightB * textureV[b] + weightC * textureV[c]);
                if (!shouldForceOpaque && (argb & ALPHA_MASK) == 0) {
                    continue;
                }

                if (!shouldForceOpaque && quad.isTranslucent()) {
                    int alpha = argb >>> ALPHA_SHIFT;
                    if (alpha < TRANSLUCENT_CUTOUT * FULL_ALPHA) {
                        hasCutTexels = true;
                        continue;
                    }

                    isTranslucent |= alpha != FULL_ALPHA;
                }

                if (isOverlaying(quad, isTinted, texel, hit) && !BakedModel.isTinted(tintMask, offset + texel)) {
                    under[texel] = faces[offset + texel];
                    overlay = quad.sprite();
                } else if (!isRepainting(quad, texel, hit)) {
                    under[texel] = 0;
                }
                faces[offset + texel] = argb;
                sprites[texel] = quad.sprite();
                shades[texel] = quad.shade();
                BakedModel.mark(tintMask, offset + texel, isTinted);
                depth[texel] = hit;
            }
        }
    }

    private boolean isOverlaying(ModelQuad quad, boolean isTinted, int texel, float hit) {
        Sprite sprite = quad.sprite();
        return isTinted && !shouldForceOpaque && sprite != null && sprite.mipStrategy() != MipStrategy.MEAN && isDrawn(texel)
                && Math.abs(hit - depth[texel]) <= SAME_PLANE;
    }

    private boolean isRepainting(ModelQuad quad, int texel, float hit) {
        Sprite painted = sprites[texel];
        return painted != null && painted.equals(quad.sprite()) && Math.abs(hit - depth[texel]) <= SAME_PLANE;
    }

    static float along(Vector3fc position, Vector3fc axis) {
        return (position.x() - CENTER) * axis.x()
                + (position.y() - CENTER) * axis.y()
                + (position.z() - CENTER) * axis.z();
    }

    private static float edge(float ax, float ay, float bx, float by, float pointX, float pointY) {
        return (bx - ax) * (pointY - ay) - (by - ay) * (pointX - ax);
    }

    private static int clampToFace(int coordinate) {
        return Math.clamp(coordinate, 0, BakedModel.FACE_SIDE_TEXELS - 1);
    }
}
