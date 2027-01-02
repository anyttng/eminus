package com.eminus.model.client.game;

import java.util.List;

import com.eminus.model.client.game.quad.GameQuads;
import com.eminus.model.port.BlockModel;
import com.eminus.model.port.BlockModels;
import com.eminus.model.port.ModelQuad;
import com.eminus.model.port.VariantDraw;

import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

public record GameBlockModels(BlockStateModelSet models, boolean areLeavesSeeThrough) implements BlockModels {
    private static final boolean ARE_LEAVES_OPAQUE = false;

    @Override
    public BlockModel getModel(BlockState state) {
        return new GameBlockModel(models.get(state));
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void pick(BlockState state, RandomSource random, List<Object> parts) {
        models.get(state).collectParts(random, (List<BlockStateModelPart>) (List) parts);
    }

    @Override
    public void quads(List<Object> parts, List<ModelQuad> into) {
        GameQuads.gather(parts, into);
    }

    @Override
    public boolean shouldForceOpaque(BlockState state) {
        return ModelBlockRenderer.forceOpaque(areLeavesSeeThrough, state);
    }

    @Override
    public boolean shouldForceOpaqueWithOpaqueLeaves(BlockState state) {
        return ModelBlockRenderer.forceOpaque(ARE_LEAVES_OPAQUE, state);
    }

    @Override
    public VariantDraw getVariantDraw() {
        return GameBlockModel.VARIANT_DRAW;
    }
}
