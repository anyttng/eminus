package com.eminus.mesh;

import net.minecraft.core.BlockPos;

public interface BiomeTints {
    int NO_COLOR = -1;

    boolean isPositional(int biomeId);

    int getConstant(int row);

    int color(int row, int biomeId, BlockPos position);
}
