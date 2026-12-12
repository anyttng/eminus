package com.eminus.compat.iris;

import com.eminus.client.render.far.FarRenderer;
import com.eminus.client.render.far.LodShadowMap;

import net.irisshaders.iris.shadows.ShadowRenderer;

import net.minecraft.client.Minecraft;

final class PackLodShadow {
    private static final float HALVES_PER_WIDTH = 2.0F;

    private PackLodShadow() {
    }

    static void draw(FarRenderer renderer) {
        if (Boolean.getBoolean(IrisShaderPack.LOD_SHADOW_OFF_PROPERTY) || !PackLayer.isCastingShadow(renderer)) {
            return;
        }

        LodShadowMap map = renderer.drawLodShadow(Minecraft.getInstance(), ShadowRenderer.MODELVIEW,
                ShadowRenderer.PROJECTION, ShadowRenderer.RESOLUTION);
        if (map == null) {
            return;
        }

        PackTextures textures = PackTextures.of(renderer.getFarDraw().getGpu());
        IrisFarViews.writeLodShadow(textures.getGameView(map.getDepth()));
        IrisFarState.writeLodShadow(textures.getTextureId(map.getDepth()), map.getView(),
                ShadowProjection.toPackRange(map.getProjection()),
                Math.round(map.getTexelBlocks() * ShadowRenderer.RESOLUTION / HALVES_PER_WIDTH));
    }
}
