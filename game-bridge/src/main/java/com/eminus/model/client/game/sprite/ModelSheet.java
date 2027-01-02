package com.eminus.model.client.game.sprite;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import com.eminus.model.baked.BakedModel;

import com.mojang.blaze3d.platform.NativeImage;

public final class ModelSheet {
    public static void write(List<BakedModel> models, Path file) throws IOException {
        if (models.isEmpty()) {
            return;
        }

        int widthPixels = BakedModel.FACE_COUNT * BakedModel.FACE_SIDE_TEXELS;
        int heightPixels = models.size() * BakedModel.FACE_SIDE_TEXELS;

        try (NativeImage sheet = new NativeImage(widthPixels, heightPixels, true)) {
            for (int row = 0; row < models.size(); row++) {
                paint(sheet, models.get(row), row * BakedModel.FACE_SIDE_TEXELS);
            }

            sheet.writeToFile(file);
        }
    }

    private static void paint(NativeImage sheet, BakedModel model, int top) {
        for (int face = 0; face < BakedModel.FACE_COUNT; face++) {
            int left = face * BakedModel.FACE_SIDE_TEXELS;

            for (int y = 0; y < BakedModel.FACE_SIDE_TEXELS; y++) {
                int row = BakedModel.FACE_SIDE_TEXELS - 1 - y;
                for (int x = 0; x < BakedModel.FACE_SIDE_TEXELS; x++) {
                    ImagePixels.setArgb(sheet, left + x, top + y,
                            model.argb(face, row * BakedModel.FACE_SIDE_TEXELS + x));
                }
            }
        }
    }

    private ModelSheet() {
    }
}
