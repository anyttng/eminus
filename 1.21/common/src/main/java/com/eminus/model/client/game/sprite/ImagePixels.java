package com.eminus.model.client.game.sprite;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.util.FastColor;

final class ImagePixels {
    static void setArgb(NativeImage image, int x, int y, int argb) {
        image.setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(argb));
    }

    private ImagePixels() {
    }
}
