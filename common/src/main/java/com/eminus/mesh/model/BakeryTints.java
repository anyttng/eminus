package com.eminus.mesh.model;

import com.eminus.cell.state.Dictionary;
import com.eminus.cell.state.IdTable;
import com.eminus.model.tint.BiomeColors;

import net.minecraft.core.BlockPos;

public final class BakeryTints implements BiomeTints {
    private static final int INITIAL_CAPACITY = 256;
    private static final int UNRESOLVED = -2;

    private final BiomeColors colors;
    private final Dictionary<String> biomes;
    private final IdTable indexes = new IdTable(INITIAL_CAPACITY, UNRESOLVED);

    public BakeryTints(BiomeColors colors, Dictionary<String> biomes) {
        this.colors = colors;
        this.biomes = biomes;
    }

    @Override
    public boolean isPositional(int biomeId) {
        int index = index(biomeId);
        return index != BiomeColors.NO_BIOME && colors.isPositional(index);
    }

    @Override
    public int getConstant(int row) {
        return colors.constant(row);
    }

    @Override
    public int color(int row, int biomeId, BlockPos position) {
        int index = index(biomeId);
        if (index == BiomeColors.NO_BIOME || row < 0 || row >= colors.getRowCount()) {
            return NO_COLOR;
        }

        return colors.colorAt(row, index, position);
    }

    private int index(int biomeId) {
        int known = indexes.get(biomeId);
        if (known != UNRESOLVED) {
            return known;
        }

        String name = biomes.value(biomeId);
        if (name == null) {
            return BiomeColors.NO_BIOME;
        }

        int index = colors.biomeIndex(name);
        indexes.put(biomeId, index);
        return index;
    }
}
