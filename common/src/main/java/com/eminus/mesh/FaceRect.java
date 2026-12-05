package com.eminus.mesh;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.model.BakedModel;
import com.eminus.model.ModelMetadata;

import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;

@SuppressWarnings("EnumOrdinal")
public record FaceRect(Direction.Axis normal, double blockPlane, double blockWidthFrom, double blockWidthTo,
        double blockHeightFrom, double blockHeightTo, boolean isExact) {
    private static final Direction[] FACES = Direction.values();
    private static final int INEXACT_FLAGS = ModelMetadata.SLOPED | ModelMetadata.FLUID;

    public static @Nullable FaceRect of(long quad, int placement, long key, CellFrame frame, float[] insets,
            float[] bounds, int metadata) {
        if (Quad.isBlade(quad)) {
            return null;
        }

        int level = CellKey.level(key);
        int blocks = DetailLevel.blocksPerVoxel(level);
        Direction face = FACES[Quad.face(quad)];
        Direction.Axis normal = face.getAxis();
        Direction.Axis width = PlaneAxes.width(normal);
        Direction.Axis height = PlaneAxes.height(normal);
        int offset = QuadPlacement.offset(level, ModelMetadata.has(metadata, ModelMetadata.FLUID), placement);
        float[] voxel = {Quad.x(quad) + QuadOffset.x(offset), Quad.y(quad) + QuadOffset.y(offset),
            Quad.z(quad) + QuadOffset.z(offset)};
        int[] origin = {CellFrame.originXOf(key), frame.originYOf(key), CellFrame.originZOf(key)};
        float widthTo = voxel[width.ordinal()] + Quad.widthVoxels(quad);
        float heightTo = voxel[height.ordinal()] + Quad.heightVoxels(quad);

        if ((metadata & INEXACT_FLAGS) != 0) {
            float side = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? FacePlacement.CEILING
                    : FacePlacement.FLOOR;
            return new FaceRect(normal, block(origin, normal, voxel[normal.ordinal()] + side, blocks),
                    block(origin, width, voxel[width.ordinal()], blocks), block(origin, width, widthTo, blocks),
                    block(origin, height, voxel[height.ordinal()], blocks), block(origin, height, heightTo, blocks),
                    false);
        }

        int lowGapBlocks = QuadPlacement.lowGapBlocks(level, placement);
        int highGapBlocks = QuadPlacement.highGapBlocks(level, placement);
        float depthVoxels = FacePlacement.depthVoxels(face, insets[face.get3DDataValue()], lowGapBlocks,
                highGapBlocks, blocks, ModelMetadata.has(metadata, ModelMetadata.INWARD));
        float heightFrom = voxel[height.ordinal()];
        if (height == Direction.Axis.Y) {
            heightTo += FacePlacement.high(bounds[BakedModel.MAX_Y], highGapBlocks, blocks) - FacePlacement.CEILING;
            heightFrom += FacePlacement.low(bounds[BakedModel.MIN_Y], lowGapBlocks, blocks);
        } else {
            heightTo += bounds[BakedModel.MAX_X + height.ordinal()] - FacePlacement.CEILING;
            heightFrom += bounds[BakedModel.MIN_X + height.ordinal()];
        }

        return new FaceRect(normal, block(origin, normal, voxel[normal.ordinal()] + depthVoxels, blocks),
                block(origin, width, voxel[width.ordinal()] + bounds[BakedModel.MIN_X + width.ordinal()], blocks),
                block(origin, width, widthTo + bounds[BakedModel.MAX_X + width.ordinal()] - FacePlacement.CEILING,
                        blocks),
                block(origin, height, heightFrom, blocks), block(origin, height, heightTo, blocks), true);
    }

    private static double block(int[] origin, Direction.Axis axis, float voxels, int blocks) {
        return origin[axis.ordinal()] + (double) voxels * blocks;
    }
}
