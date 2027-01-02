package com.eminus.mesh.placement;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.mesh.quad.PlaneAxes;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;

@SuppressWarnings("EnumOrdinal")
public record FaceRect(Direction.Axis normal, double blockPlane, double blockWidthFrom, double blockWidthTo,
        double blockHeightFrom, double blockHeightTo, boolean isExact, boolean isSolid) {
    private static final Direction[] FACES = Direction.values();
    private static final int INEXACT_FLAGS = ModelMetadata.SLOPED | ModelMetadata.FLUID;
    private static final int NOT_SOLID_FLAGS = ModelMetadata.TRANSLUCENT | ModelMetadata.MOVED;

    public static @Nullable FaceRect of(long quad, int placement, long key, CellFrame frame, BakedModel model) {
        if (Quad.isBlade(quad)) {
            return null;
        }

        int level = CellKey.level(key);
        int blocks = DetailLevel.blocksPerVoxel(level);
        Direction face = FACES[Quad.face(quad)];
        Direction.Axis normal = face.getAxis();
        Direction.Axis width = PlaneAxes.width(normal);
        Direction.Axis height = PlaneAxes.height(normal);
        boolean isSolid = isSolid(model, face);
        int[] origin = {CellFrame.originXOf(key), frame.originYOf(key), CellFrame.originZOf(key)};

        if ((model.metadata() & INEXACT_FLAGS) != 0) {
            int offset = QuadPlacement.offset(level, ModelMetadata.has(model.metadata(), ModelMetadata.FLUID),
                    placement);
            float[] voxel = {Quad.x(quad) + QuadOffset.x(offset), Quad.y(quad) + QuadOffset.y(offset),
                Quad.z(quad) + QuadOffset.z(offset)};
            float side = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? FacePlacement.CEILING
                    : FacePlacement.FLOOR;
            return new FaceRect(normal, block(origin, normal, voxel[normal.ordinal()] + side, blocks),
                    block(origin, width, voxel[width.ordinal()], blocks),
                    block(origin, width, voxel[width.ordinal()] + Quad.widthVoxels(quad), blocks),
                    block(origin, height, voxel[height.ordinal()], blocks),
                    block(origin, height, voxel[height.ordinal()] + Quad.heightVoxels(quad), blocks), false,
                    isSolid);
        }

        float[] from = FacePlacement.corner(quad, level, placement, model, FacePlacement.UNIT_START,
                FacePlacement.UNIT_START);
        float[] to = FacePlacement.corner(quad, level, placement, model, FacePlacement.UNIT_END,
                FacePlacement.UNIT_END);
        return new FaceRect(normal, block(origin, normal, from[normal.ordinal()], blocks),
                block(origin, width, from[width.ordinal()], blocks), block(origin, width, to[width.ordinal()], blocks),
                block(origin, height, from[height.ordinal()], blocks),
                block(origin, height, to[height.ordinal()], blocks), true, isSolid);
    }

    private static boolean isSolid(BakedModel model, Direction face) {
        return (model.metadata() & NOT_SOLID_FLAGS) == 0 && (model.solidFaces() & 1 << face.get3DDataValue()) != 0;
    }

    private static double block(int[] origin, Direction.Axis axis, float voxels, int blocks) {
        return origin[axis.ordinal()] + (double) voxels * blocks;
    }
}
