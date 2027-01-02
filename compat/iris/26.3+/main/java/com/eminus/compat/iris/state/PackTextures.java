package com.eminus.compat.iris.state;

import com.eminus.gpu.Foreign;
import com.eminus.gpu.GameObjects;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.texture.Texture;
import com.eminus.render.far.client.FarDraw;

import com.mojang.renderpearl.api.textures.GpuTextureView;

public interface PackTextures {
    String NO_GPU_PATH = "a GPU offers either the foreign path or the game's objects";

    static PackTextures of(Gpu gpu) {
        return gpu.getForeign().<PackTextures>map(ForeignTextures::new)
                .orElseGet(() -> new GameTextures(gpu.getGameObjects()
                        .orElseThrow(() -> new IllegalStateException(NO_GPU_PATH))));
    }

    GpuTextureView getGameView(Texture texture);

    int getTextureId(Texture texture);

    void copyDepth(Texture color, Texture from, Texture to);

    void clearScreenProbe(FarDraw draw);

    record ForeignTextures(Foreign foreign) implements PackTextures {
        @Override
        public GpuTextureView getGameView(Texture texture) {
            return (GpuTextureView) foreign.getGameView(texture);
        }

        @Override
        public int getTextureId(Texture texture) {
            return foreign.getTextureId(texture);
        }

        @Override
        public void copyDepth(Texture color, Texture from, Texture to) {
            foreign.copyDepth(color, from, to);
        }

        @Override
        public void clearScreenProbe(FarDraw draw) {
            draw.clearScreenProbe();
        }
    }

    record GameTextures(GameObjects objects) implements PackTextures {
        @Override
        public GpuTextureView getGameView(Texture texture) {
            return (GpuTextureView) objects.view(texture);
        }

        @Override
        public int getTextureId(Texture texture) {
            return IrisFarState.NO_TEXTURE;
        }

        @Override
        public void copyDepth(Texture color, Texture from, Texture to) {
            objects.copyDepth(from, to);
        }

        @Override
        public void clearScreenProbe(FarDraw draw) {
            objects.clearDepth(draw.getTarget().screenProbe(), draw.getFarthestDepth());
        }
    }
}
