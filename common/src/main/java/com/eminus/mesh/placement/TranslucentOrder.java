package com.eminus.mesh.placement;

import com.eminus.cell.DetailLevel;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

public final class TranslucentOrder {
    private static final int FACE_SHIFT = 24;
    private static final int STEPS_PER_VOXEL = 1 << 16;
    private static final int MARGIN_VOXELS = 1;
    private static final int FARTHEST_PLANE = (DetailLevel.VOXELS_PER_SIDE + 2 * MARGIN_VOXELS) * STEPS_PER_VOXEL;

    public static int unplaced(long quad) {
        return Quad.face(quad) << FACE_SHIFT;
    }

    public static int of(long quad, int level, int placement, MeshModels models) {
        if (Quad.isBlade(quad)) {
            return unplaced(quad);
        }

        int face = Quad.face(quad);
        Direction direction = Direction.from3DDataValue(face);
        Direction.Axis axis = direction.getAxis();
        boolean isPositive = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        int modelId = Quad.modelId(quad);
        int metadata = models.getMetadata(modelId);
        boolean isFluid = ModelMetadata.has(metadata, ModelMetadata.FLUID);
        float insetVoxels = models.getInsetVoxels(modelId, face);

        float depthVoxels = FacePlacement.depthVoxels(direction, insetVoxels, QuadPlacement.lowGapBlocks(level, placement),
                QuadPlacement.highGapBlocks(level, placement), DetailLevel.blocksPerVoxel(level),
                ModelMetadata.has(metadata, ModelMetadata.INWARD));
        int offset = QuadPlacement.offset(level, isFluid, placement);
        depthVoxels += (float) axis.choose(QuadOffset.x(offset), QuadOffset.y(offset), QuadOffset.z(offset));

        int voxel = axis.choose(Quad.x(quad), Quad.y(quad), Quad.z(quad)) + MARGIN_VOXELS;
        int plane = voxel * STEPS_PER_VOXEL + Math.round(depthVoxels * STEPS_PER_VOXEL);
        return face << FACE_SHIFT | (isPositive ? plane : FARTHEST_PLANE - plane);
    }

    private TranslucentOrder() {
    }
}
