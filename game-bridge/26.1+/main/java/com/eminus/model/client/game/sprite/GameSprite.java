package com.eminus.model.client.game.sprite;

import com.eminus.mixin.accessor.SpriteContentsAccessor;
import com.eminus.model.port.MipStrategy;
import com.eminus.model.port.Sprite;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

public record GameSprite(TextureAtlasSprite sprite) implements Sprite {
    private static final int BASE_MIP_LEVEL = 0;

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
                texels[y * widthTexels + x] = image.getPixel(x, y);
            }
        }

        return texels;
    }

    @Override
    public MipStrategy mipStrategy() {
        SpriteContents contents = sprite.contents();
        return switch (((SpriteContentsAccessor) contents).eminus$mipmapStrategy()) {
            case AUTO -> contents.transparency().hasTransparent() ? MipStrategy.CUTOUT : MipStrategy.MEAN;
            case MEAN -> MipStrategy.MEAN;
            case CUTOUT -> MipStrategy.CUTOUT;
            case STRICT_CUTOUT -> MipStrategy.STRICT_CUTOUT;
            case DARK_CUTOUT -> MipStrategy.DARK_CUTOUT;
        };
    }

    @Override
    public float alphaCutoffBias() {
        return ((SpriteContentsAccessor) sprite.contents()).eminus$alphaCutoffBias();
    }
}
