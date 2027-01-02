package com.eminus.mesh.placement;

import com.eminus.cell.DetailLevel;
import com.eminus.mesh.quad.PlaneAxes;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

public final class FacePlacement {
    public static final float FLOOR = 0.0F;
    public static final float CEILING = 1.0F;
    public static final float UNIT_START = 0.0F;
    public static final float UNIT_END = 1.0F;

    private static final Direction[] FACES = Direction.values();
    private static final float HALF_UNIT = 0.5F;

    @SuppressWarnings("EnumOrdinal")
    private static final int X = Direction.Axis.X.ordinal();
    @SuppressWarnings("EnumOrdinal")
    private static final int Y = Direction.Axis.Y.ordinal();
    @SuppressWarnings("EnumOrdinal")
    private static final int Z = Direction.Axis.Z.ordinal();

    public static float low(float model, int lowGapBlocks, int blocks) {
        return (lowGapBlocks + model) / blocks;
    }

    public static float high(float model, int highGapBlocks, int blocks) {
        return (blocks - 1 - highGapBlocks + model) / blocks;
    }

    public static float depthVoxels(Direction face, float insetVoxels, int lowGapBlocks, int highGapBlocks, int blocks, boolean isInward) {
        if (face == Direction.DOWN) {
            return low(insetVoxels, lowGapBlocks, blocks);
        }

        if (face == Direction.UP) {
            return high(CEILING - insetVoxels, highGapBlocks, blocks);
        }

        float sideDepthVoxels = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? CEILING - insetVoxels : insetVoxels;
        return isInward ? CEILING - sideDepthVoxels : sideDepthVoxels;
    }

    public static float[] corner(long quad, int level, int placement, BakedModel model, float unitWidth,
            float unitHeight) {
        boolean isFluid = ModelMetadata.has(model.metadata(), ModelMetadata.FLUID);
        int offset = QuadPlacement.offset(level, isFluid, placement);
        float[] corner = {
            Quad.x(quad) + QuadOffset.x(offset), Quad.y(quad) + QuadOffset.y(offset),
            Quad.z(quad) + QuadOffset.z(offset)};
        Drawn drawn = Drawn.of(level, placement, model.bounds());

        if (Quad.isBlade(quad)) {
            bladeCorner(corner, quad, model.bounds(), drawn, unitWidth, unitHeight);
        } else {
            faceCorner(corner, quad, model, drawn, QuadPlacement.corners(level, isFluid, placement), unitWidth,
                    unitHeight);
        }

        return corner;
    }

    @SuppressWarnings("EnumOrdinal")
    private static void faceCorner(float[] corner, long quad, BakedModel model, Drawn drawn, int fluidCorners,
            float unitWidth, float unitHeight) {
        Direction face = FACES[Quad.face(quad)];
        Direction.Axis width = PlaneAxes.width(face.getAxis());
        Direction.Axis height = PlaneAxes.height(face.getAxis());
        float[] bounds = model.bounds();
        int index = face.get3DDataValue();
        int metadata = model.metadata();
        boolean isInward = ModelMetadata.has(metadata, ModelMetadata.INWARD);

        float extentWidth = unitWidth * (Quad.widthVoxels(quad) - 1)
                + mix(bounds[BakedModel.MIN_X + width.ordinal()], bounds[BakedModel.MAX_X + width.ordinal()], unitWidth);
        float extentHeight = unitHeight * (Quad.heightVoxels(quad) - 1) + mix(
                bounds[BakedModel.MIN_X + height.ordinal()], bounds[BakedModel.MAX_X + height.ordinal()], unitHeight);
        float insetVoxels = model.insets()[index] + model.getSlopeAlongWidth(index) * extentWidth
                + model.getSlopeAlongHeight(index) * extentHeight;
        float placedHeight = height == Direction.Axis.Y
                ? drawn.placedHeight(Quad.heightVoxels(quad), unitHeight, drawn.top())
                : extentHeight;

        if (ModelMetadata.has(metadata, ModelMetadata.FLUID) && face != Direction.DOWN) {            float surface = surfaceVoxels(fluidCorners, bounds[BakedModel.MAX_Y],
                    isInward ? face.getOpposite() : face, unitWidth, unitHeight);
            if (face == Direction.UP) {
                insetVoxels = CEILING - surface;
            } else {
                placedHeight = drawn.placedHeight(Quad.heightVoxels(quad), unitHeight,
                        high(surface, drawn.highGapBlocks(), drawn.blocks()));
            }
        }

        corner[face.getAxis().ordinal()] += depthVoxels(face, insetVoxels, drawn.lowGapBlocks(),
                drawn.highGapBlocks(), drawn.blocks(), isInward);
        corner[width.ordinal()] += extentWidth;
        corner[height.ordinal()] += placedHeight;
    }

    private static void bladeCorner(float[] corner, long quad, float[] bounds, Drawn drawn, float unitWidth,
            float unitHeight) {
        float slide = mix(bounds[BakedModel.MIN_X], bounds[BakedModel.MAX_X], unitWidth);
        boolean isFirstBlade = Quad.face(quad) == Quad.FIRST_BLADE_FACE;

        corner[X] += isFirstBlade ? slide : bounds[BakedModel.MIN_X] + bounds[BakedModel.MAX_X] - slide;
        corner[Y] += drawn.placedHeight(Quad.heightVoxels(quad), unitHeight, drawn.top());
        corner[Z] += mix(bounds[BakedModel.MIN_Z], bounds[BakedModel.MAX_Z], unitWidth);
    }

    private static float surfaceVoxels(int fluidCorners, float flatVoxels, Direction face, float unitWidth,
            float unitHeight) {
        if (fluidCorners == FluidCorners.FLAT) {
            return FluidCorners.step(flatVoxels) / (float) FluidCorners.STEPS;
        }

        boolean isWidthEnd = unitWidth > HALF_UNIT;
        return switch (face) {
            case UP -> FluidCorners.heightVoxels(fluidCorners, isWidthEnd, unitHeight > HALF_UNIT);
            case NORTH -> FluidCorners.heightVoxels(fluidCorners, isWidthEnd, false);
            case SOUTH -> FluidCorners.heightVoxels(fluidCorners, isWidthEnd, true);
            case WEST -> FluidCorners.heightVoxels(fluidCorners, false, isWidthEnd);
            default -> FluidCorners.heightVoxels(fluidCorners, true, isWidthEnd);
        };
    }

    private static float mix(float from, float to, float unit) {
        return from + (to - from) * unit;
    }

    private record Drawn(int blocks, int lowGapBlocks, int highGapBlocks, float bottom, float top) {
        static Drawn of(int level, int placement, float[] bounds) {
            int blocks = DetailLevel.blocksPerVoxel(level);
            int lowGapBlocks = QuadPlacement.lowGapBlocks(level, placement);
            int highGapBlocks = QuadPlacement.highGapBlocks(level, placement);
            return new Drawn(blocks, lowGapBlocks, highGapBlocks, low(bounds[BakedModel.MIN_Y], lowGapBlocks, blocks),
                    high(bounds[BakedModel.MAX_Y], highGapBlocks, blocks));
        }

        float placedHeight(int heightVoxels, float unitHeight, float drawnTop) {
            return unitHeight * (heightVoxels - 1) + mix(bottom, drawnTop, unitHeight);
        }
    }

    private FacePlacement() {
    }
}
