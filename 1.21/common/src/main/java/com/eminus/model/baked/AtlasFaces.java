package com.eminus.model.baked;

import java.util.Arrays;

import com.eminus.model.port.MipBlend;
import com.eminus.model.texel.Mips;
import com.eminus.model.texel.Solidify;

@SuppressWarnings("ArrayRecordComponent")
public record AtlasFaces(int[][][] colorLevels, int[][][] tintLevels) {
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int RGB_MASK = 0x00FF_FFFF;

    public static AtlasFaces of(BakedModel model, MipBlend blend) {
        boolean isOpaque = ModelMetadata.has(model.metadata(), ModelMetadata.OPAQUE);
        int[][][] colors = new int[BakedModel.FACE_COUNT][][];
        int[][][] tints = new int[BakedModel.FACE_COUNT][][];
        for (int index = 0; index < BakedModel.FACE_COUNT; index++) {
            int[] face = Arrays.copyOfRange(model.faces(), index * BakedModel.FACE_TEXELS,
                    (index + 1) * BakedModel.FACE_TEXELS);
            tints[index] = Mips.maskChain(tintMask(model, index, face), BakedModel.FACE_SIDE_TEXELS);
            colors[index] = FaceMips.colorLevels(face, BakedModel.FACE_SIDE_TEXELS, model.mips()[index], isOpaque,
                    blend);
        }

        return new AtlasFaces(colors, tints);
    }

    private static int[] tintMask(BakedModel model, int index, int[] face) {
        int[] mask = new int[BakedModel.FACE_TEXELS];
        for (int texel = 0; texel < BakedModel.FACE_TEXELS; texel++) {
            mask[texel] = (face[texel] & ALPHA_MASK) | (model.isTinted(index, texel) ? RGB_MASK : 0);
        }

        Solidify.apply(mask, BakedModel.FACE_SIDE_TEXELS, BakedModel.FACE_SIDE_TEXELS);
        return mask;
    }

    public int getLevelCount() {
        return colorLevels[0].length;
    }
}
