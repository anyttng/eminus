package com.eminus.model.client.game.quad;

import net.minecraft.client.renderer.block.model.BakedQuad;

public record LayeredQuad(BakedQuad quad, boolean isTranslucent, boolean isMipped, boolean isSmooth) {
}
