package com.eminus.model;

import com.eminus.cell.FaceMask;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.FaceMip;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.port.FluidModel;
import com.eminus.model.port.FluidModels;
import com.eminus.model.port.Sprite;
import com.eminus.model.port.TintSource;
import com.eminus.model.raster.SpriteTexels;
import com.eminus.model.tint.BiomeColors;
import com.eminus.model.tint.Tint;

import net.minecraft.core.Direction;
import net.minecraft.world.level.material.FluidState;

import org.jspecify.annotations.Nullable;

public final class FluidBaker {
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int UP = Direction.UP.get3DDataValue();
    private static final float FULL_HEIGHT_VOXELS = 1.0F;

    private final FluidModels models;
    private final SpriteTexels sprites;

    public FluidBaker(FluidModels models, SpriteTexels sprites) {
        this.models = models;
        this.sprites = sprites;
    }

    public @Nullable TintSource tintSource(FluidState fluid) {
        return models.getModel(fluid).tint();
    }

    public boolean isOverlaid(FluidState fluid) {
        return models.getModel(fluid).hasOverlay();
    }

    public BakedModel bake(FluidState fluid, @Nullable Tint tint) {
        FluidModel model = models.getModel(fluid);
        int[] side = still(model.still());
        int[] faces = new int[BakedModel.FACE_COUNT * BakedModel.FACE_TEXELS];

        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            System.arraycopy(side, 0, faces, face * BakedModel.FACE_TEXELS, BakedModel.FACE_TEXELS);
        }

        boolean isTranslucent = model.isTranslucent();
        long[] tintMask = tint == null ? BakedModel.untintedMask() : BakedModel.tintedMask();
        int tintRow = BiomeColors.NO_ROW;
        if (tint != null) {
            tint.apply(tintMask);
            tintRow = tint.row();
        }

        int flags = ModelMetadata.FLUID
                | (isTranslucent ? ModelMetadata.TRANSLUCENT : 0)
                | (tintRow == BiomeColors.NO_ROW ? 0 : ModelMetadata.TINTED);
        float heightVoxels = fluid.getOwnHeight();
        float[] bounds = surfaceBounds(heightVoxels);
        int metadata = ModelMetadata.pack(FaceMask.ALL, occluding(bounds, isSeeThrough(flags, faces)),
                occludable(bounds), 0, flags);

        return new BakedModel(faces, tintMask, surfaceInsets(heightVoxels), bounds, metadata, tintRow,
                FaceMip.uniform(FaceMip.of(model.still())));
    }

    public static BakedModel submerged(BakedModel surface) {
        int word = surface.metadata();
        float[] bounds = BakedModel.fullBounds();
        int metadata = ModelMetadata.pack(ModelMetadata.present(word),
                occluding(bounds, isSeeThrough(word, surface.faces())), occludable(bounds), ModelMetadata.emission(word), word & ModelMetadata.FLAGS);

        return new BakedModel(surface.faces(), surface.tintMask(), new float[BakedModel.FACE_COUNT], bounds,
                metadata, surface.tintRow(), surface.mips());
    }

    static float[] surfaceInsets(float heightVoxels) {
        float[] insets = new float[BakedModel.FACE_COUNT];
        insets[UP] = 1.0F - heightVoxels;
        return insets;
    }

    static float[] surfaceBounds(float heightVoxels) {
        float[] bounds = BakedModel.fullBounds();
        bounds[BakedModel.MAX_Y] = heightVoxels;
        return bounds;
    }

    static int occluding(float[] bounds, boolean isSeeThrough) {
        if (isSeeThrough) {
            return FaceMask.NONE;
        }

        return isReachingTop(bounds) ? FaceMask.ALL : FaceMask.DOWN;
    }

    static int occludable(float[] bounds) {
        return isReachingTop(bounds) ? FaceMask.ALL : FaceMask.ALL & ~FaceMask.UP;
    }

    private static boolean isReachingTop(float[] bounds) {
        return bounds[BakedModel.MAX_Y] >= FULL_HEIGHT_VOXELS;
    }

    private int[] still(Sprite sprite) {
        int[] side = new int[BakedModel.FACE_TEXELS];

        for (int row = 0; row < BakedModel.FACE_SIDE_TEXELS; row++) {
            float v = between(sprite.getV0(), sprite.getV1(), row);
            for (int column = 0; column < BakedModel.FACE_SIDE_TEXELS; column++) {
                float u = between(sprite.getU0(), sprite.getU1(), column);
                side[row * BakedModel.FACE_SIDE_TEXELS + column] = sprites.argb(sprite, u, v);
            }
        }

        return side;
    }

    private static float between(float start, float end, int step) {
        return start + (end - start) * (step + 0.5F) / BakedModel.FACE_SIDE_TEXELS;
    }

    private static boolean isSeeThrough(int flags, int[] faces) {
        return ModelMetadata.has(flags, ModelMetadata.TRANSLUCENT) || !isOpaque(faces);
    }

    private static boolean isOpaque(int[] texels) {
        for (int texel : texels) {
            if ((texel & ALPHA_MASK) != ALPHA_MASK) {
                return false;
            }
        }

        return true;
    }
}
