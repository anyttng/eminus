package com.eminus.model.client.game.sprite;

import com.eminus.mixin.accessor.SpriteContentsAccessor;
import com.eminus.model.port.Sprite;

import com.mojang.blaze3d.platform.NativeImage;

public final class SpriteMips {
    public static int[][] levels(Sprite sprite) {
        NativeImage[] images = ((SpriteContentsAccessor) ((GameSprite) sprite).sprite().contents())
                .eminus$byMipLevel();
        int[][] levels = new int[images.length][];

        for (int level = 0; level < images.length; level++) {
            NativeImage image = images[level];
            int widthTexels = image.getWidth();
            levels[level] = new int[widthTexels * image.getHeight()];
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < widthTexels; x++) {
                    levels[level][y * widthTexels + x] = image.getPixel(x, y);
                }
            }
        }

        return levels;
    }

    private SpriteMips() {
    }
}
