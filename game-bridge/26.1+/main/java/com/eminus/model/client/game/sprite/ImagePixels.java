package com.eminus.model.client.game.sprite;

import com.mojang.blaze3d.platform.NativeImage;

final class ImagePixels {
    static void setArgb(NativeImage image, int x, int y, int argb) {
        image.setPixel(x, y, argb);
    }

    private ImagePixels() {
    }
}
