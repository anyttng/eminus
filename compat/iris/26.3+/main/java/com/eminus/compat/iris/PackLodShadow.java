package com.eminus.compat.iris;

import com.eminus.compat.iris.state.IrisFarState;
import com.eminus.compat.iris.state.IrisFarViews;
import com.eminus.compat.iris.state.PackTextures;
import com.eminus.gpu.texture.Texture;
import com.eminus.render.far.client.FarRenderer;
import com.eminus.render.far.client.shadow.LodShadowMap;

import net.irisshaders.iris.shadows.ShadowRenderer;

import net.minecraft.client.Minecraft;

final class PackLodShadow {
    private PackLodShadow() {
    }

    static void draw(FarRenderer renderer) {
        LodShadowMap map = isRead(renderer)
                ? renderer.drawLodShadow(Minecraft.getInstance(), ShadowRenderer.MODELVIEW, ShadowRenderer.PROJECTION,
                        ShadowRenderer.RESOLUTION, PackLayer.isWideLodShadowRead())
                : renderer.clearLodShadow();
        if (map == null) {
            return;
        }

        PackTextures textures = PackTextures.of(renderer.getFarDraw().getGpu());
        Texture wide = map.getWide().getDepth();
        IrisFarViews.writeLodShadow(textures.getGameView(map.getDepth()),
                wide == null ? null : textures.getGameView(wide));
        IrisFarState.writeLodShadow(textures.getTextureId(map.getDepth()),
                wide == null ? IrisFarState.NO_TEXTURE : textures.getTextureId(wide), map.getWide().getMaxSideTexels(),
                map.getWide().getReachBlocks());
    }

    private static boolean isRead(FarRenderer renderer) {
        return !Boolean.getBoolean(IrisShaderPack.LOD_SHADOW_OFF_PROPERTY) && PackLayer.isCastingShadow(renderer);
    }
}
