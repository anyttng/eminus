package com.eminus.compat.iris;

import com.eminus.client.render.far.FarRenderer;
import com.eminus.client.render.far.LodShadowMap;
import com.eminus.gpu.Foreign;
import com.eminus.gpu.texture.Texture;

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

        Foreign foreign = renderer.getFarDraw().getGpu().getForeign().orElseThrow();
        Texture wide = map.getWide().getDepth();
        IrisFarState.writeLodShadow(foreign.getTextureId(map.getDepth()),
                wide == null ? IrisFarState.NO_TEXTURE : foreign.getTextureId(wide), map.getWide().getMaxSideTexels(),
                map.getWide().getReachBlocks());
    }

    private static boolean isRead(FarRenderer renderer) {
        return !Boolean.getBoolean(IrisShaderPack.LOD_SHADOW_OFF_PROPERTY) && PackLayer.isCastingShadow(renderer);
    }
}
