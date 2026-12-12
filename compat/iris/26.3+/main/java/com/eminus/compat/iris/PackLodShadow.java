package com.eminus.compat.iris;

import com.eminus.client.render.far.FarRenderer;
import com.eminus.client.render.far.LodShadowMap;

import net.irisshaders.iris.shadows.ShadowRenderer;

import net.minecraft.client.Minecraft;

final class PackLodShadow {
    private PackLodShadow() {
    }

    static void draw(FarRenderer renderer) {
        LodShadowMap map = isRead(renderer)
                ? renderer.drawLodShadow(Minecraft.getInstance(), ShadowRenderer.MODELVIEW, ShadowRenderer.PROJECTION,
                        ShadowRenderer.RESOLUTION)
                : renderer.clearLodShadow();
        if (map == null) {
            return;
        }

        PackTextures textures = PackTextures.of(renderer.getFarDraw().getGpu());
        IrisFarViews.writeLodShadow(textures.getGameView(map.getDepth()));
        IrisFarState.writeLodShadow(textures.getTextureId(map.getDepth()));
    }

    private static boolean isRead(FarRenderer renderer) {
        return !Boolean.getBoolean(IrisShaderPack.LOD_SHADOW_OFF_PROPERTY) && PackLayer.isCastingShadow(renderer);
    }
}
