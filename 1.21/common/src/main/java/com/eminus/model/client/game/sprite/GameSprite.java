package com.eminus.model.client.game.sprite;

import com.eminus.mixin.accessor.SpriteContentsAccessor;
import com.eminus.model.port.MipStrategy;
import com.eminus.model.port.Sprite;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.FastColor;

public record GameSprite(TextureAtlasSprite sprite, boolean isMipped) implements Sprite {
    private static final int BASE_MIP_LEVEL = 0;
    private static final int ALPHA_MASK = 0xFF00_0000;

    @Override
    public int getWidthTexels() {
        return sprite.contents().width();
    }

    @Override
    public int getHeightTexels() {
        return sprite.contents().height();
    }

    @Override
    public float getU0() {
        return sprite.getU0();
    }

    @Override
    public float getU1() {
        return sprite.getU1();
    }

    @Override
    public float getV0() {
        return sprite.getV0();
    }

    @Override
    public float getV1() {
        return sprite.getV1();
    }

    @Override
    public int[] readArgb() {
        SpriteContents contents = sprite.contents();
        NativeImage image = ((SpriteContentsAccessor) contents).eminus$byMipLevel()[BASE_MIP_LEVEL];
        int widthTexels = contents.width();
        int heightTexels = contents.height();
        int[] texels = new int[widthTexels * heightTexels];

        for (int y = 0; y < heightTexels; y++) {
            for (int x = 0; x < widthTexels; x++) {
                texels[y * widthTexels + x] = FastColor.ABGR32.fromArgb32(image.getPixelRGBA(x, y));
            }
        }

        return texels;
    }

    @Override
    public MipStrategy mipStrategy() {
        NativeImage image = ((SpriteContentsAccessor) sprite.contents()).eminus$byMipLevel()[BASE_MIP_LEVEL];
        // MipmapGenerator picks its cutout blend from a clear texel anywhere in the sheet, every frame included.
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getPixelRGBA(x, y) & ALPHA_MASK) == 0) {
                    return MipStrategy.CUTOUT;
                }
            }
        }

        return MipStrategy.MEAN;
    }
}
