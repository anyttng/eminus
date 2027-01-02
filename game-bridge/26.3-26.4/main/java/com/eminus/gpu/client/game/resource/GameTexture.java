package com.eminus.gpu.client.game.resource;

import com.eminus.gpu.Format;
import com.eminus.gpu.texture.Texture;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

public final class GameTexture implements Texture {
    private static final int BASE_MIP = 0;

    private final GpuTexture texture;
    private final GpuTextureView view;
    private final Format format;
    private final boolean isOwned;

    private GameTexture(GpuTexture texture, GpuTextureView view, Format format, boolean isOwned) {
        this.texture = texture;
        this.view = view;
        this.format = format;
        this.isOwned = isOwned;
    }

    public static GameTexture owned(GpuTexture texture, GpuTextureView view, Format format) {
        return new GameTexture(texture, view, format, true);
    }

    public static GameTexture borrowed(GpuTextureView view) {
        return new GameTexture(view.texture(), view, GameTypes.format(view.texture().getFormat()), false);
    }

    public GpuTexture getTexture() {
        return texture;
    }

    public GpuTextureView getView() {
        return view;
    }

    @Override
    public int getWidthTexels() {
        return view.getWidth(BASE_MIP);
    }

    @Override
    public int getHeightTexels() {
        return view.getHeight(BASE_MIP);
    }

    @Override
    public Format getFormat() {
        return format;
    }

    @Override
    public void close() {
        if (isOwned) {
            view.close();
            texture.close();
        }
    }
}
