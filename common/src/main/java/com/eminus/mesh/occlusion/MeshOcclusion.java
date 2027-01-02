package com.eminus.mesh.occlusion;

import java.util.function.IntPredicate;

import com.eminus.cell.DetailLevel;

public record MeshOcclusion(IntPredicate levels, CornerRule rule, boolean isWaterShaded) {
    public static final MeshOcclusion EVERY_LEVEL = new MeshOcclusion(level -> true, CornerRule.VANILLA, false);
    public static final MeshOcclusion FINEST_LEVEL = new MeshOcclusion(level -> level == DetailLevel.MIN,
            CornerRule.VANILLA, false);
    public static final MeshOcclusion NONE = new MeshOcclusion(level -> false, CornerRule.VANILLA, false);

    public boolean isShadedAt(int level) {
        return levels.test(level);
    }

    public CornerRule getCorners(int level) {
        return isShadedAt(level) ? rule : CornerRule.NONE;
    }

    public boolean isWaterShadedAt(int level) {
        return isWaterShaded && isShadedAt(level);
    }

    public MeshOcclusion withRule(CornerRule corners) {
        return new MeshOcclusion(levels, corners, isWaterShaded);
    }

    public MeshOcclusion withWater(boolean isShaded) {
        return new MeshOcclusion(levels, rule, isShaded);
    }
}
