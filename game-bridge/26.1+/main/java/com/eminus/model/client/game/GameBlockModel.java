package com.eminus.model.client.game;

import java.util.ArrayList;
import java.util.List;

import com.eminus.mixin.accessor.WeightedVariantsAccessor;
import com.eminus.model.client.game.quad.GameQuads;
import com.eminus.model.port.BlockModel;
import com.eminus.model.port.ModelQuad;
import com.eminus.model.port.Variant;
import com.eminus.model.port.VariantDraw;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weighted;

record GameBlockModel(BlockStateModel model) implements BlockModel {
    static final VariantDraw VARIANT_DRAW = VariantDraw.NEXT_INT;

    @Override
    public void quads(RandomSource random, List<ModelQuad> into) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(random, parts);
        GameQuads.gather(parts, into);
    }

    @Override
    public List<Variant> getVariants() {
        if (!(model instanceof WeightedVariants weighted)) {
            return List.of();
        }

        List<Weighted<BlockStateModel>> entries = ((WeightedVariantsAccessor) weighted).eminus$list().unwrap();
        List<Variant> variants = new ArrayList<>(entries.size());
        for (Weighted<BlockStateModel> entry : entries) {
            variants.add(new Variant(new GameBlockModel(entry.value()), entry.weight()));
        }

        return variants;
    }
}
