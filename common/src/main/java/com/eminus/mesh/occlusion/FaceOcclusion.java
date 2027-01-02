package com.eminus.mesh.occlusion;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.model.StateShade;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.PlaneAxes;
import com.eminus.mesh.voxel.CellVoxels;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

public final class FaceOcclusion {
    public static final Direction BLADE_FACING = Direction.NORTH;

    private static final int LOW = -1;
    private static final int HIGH = 1;
    private static final Direction[] FIRST_CORNER = firstCorners();

    private final CellVoxels voxels;
    private final MeshModels models;
    private final boolean isFinest;
    private final boolean isDrawn;
    private final boolean isOwnSide;
    private final boolean hasWater;

    private int baseX;
    private int baseY;
    private int baseZ;
    private int reachX;
    private int reachY;
    private int reachZ;
    private int uX;
    private int uY;
    private int uZ;
    private int vX;
    private int vY;
    private int vZ;

    public FaceOcclusion(CellVoxels voxels, MeshModels models, int level, CornerRule corners, boolean hasWater) {
        this.voxels = voxels;
        this.models = models;
        isFinest = level == DetailLevel.MIN;
        isDrawn = corners != CornerRule.NONE;
        isOwnSide = corners == CornerRule.OWN_SIDE;
        this.hasWater = hasWater;
    }

    public int face(Direction face, int x, int y, int z, int stateId, int metadata, float insetVoxels) {
        if (!isDrawn || !ModelMetadata.has(metadata, ModelMetadata.SMOOTH)) {
            return OcclusionWord.NONE;
        }

        return word(face, x, y, z, FaceCubic.isCubic(models, stateId, metadata, insetVoxels));
    }

    public int fluid(Direction face, int x, int y, int z, int stateId) {
        if (!isDrawn || !hasWater || !models.isWater(stateId)) {
            return OcclusionWord.NONE;
        }

        int outer = word(face, x, y, z, true);
        return face == Direction.UP ? OcclusionWord.of(outer, word(face, x, y, z, false)) : outer;
    }

    public int blade(int x, int y, int z, int metadata) {
        return isDrawn && ModelMetadata.has(metadata, ModelMetadata.SMOOTH)
                ? word(BLADE_FACING, x, y, z, false)
                : OcclusionWord.NONE;
    }

    private int word(Direction face, int x, int y, int z, boolean isCubic) {
        aim(face, x, y, z, isCubic);
        return bits(face);
    }

    private void aim(Direction face, int x, int y, int z, boolean isCubic) {
        int lift = isCubic ? 1 : 0;
        baseX = x + face.getStepX() * lift;
        baseY = y + face.getStepY() * lift;
        baseZ = z + face.getStepZ() * lift;
        int reachVoxels = isFinest || !isCubic ? 1 : 0;
        reachX = face.getStepX() * reachVoxels;
        reachY = face.getStepY() * reachVoxels;
        reachZ = face.getStepZ() * reachVoxels;

        Direction.Axis normal = face.getAxis();
        Direction.Axis width = PlaneAxes.width(normal);
        Direction.Axis height = PlaneAxes.height(normal);
        uX = width == Direction.Axis.X ? 1 : 0;
        uY = width == Direction.Axis.Y ? 1 : 0;
        uZ = width == Direction.Axis.Z ? 1 : 0;
        vX = height == Direction.Axis.X ? 1 : 0;
        vY = height == Direction.Axis.Y ? 1 : 0;
        vZ = height == Direction.Axis.Z ? 1 : 0;
    }

    private int bits(Direction face) {
        Direction.Axis width = PlaneAxes.width(face.getAxis());
        boolean isLowUDark = isDark(LOW, 0);
        boolean isHighUDark = isDark(HIGH, 0);
        boolean isLowVDark = isDark(0, LOW);
        boolean isHighVDark = isDark(0, HIGH);
        Direction first = FIRST_CORNER[face.get3DDataValue()];
        boolean isFirstOnWidth = first.getAxis() == width;
        boolean isFirstDark = isFirstOnWidth
                ? first.getAxisDirection() == Direction.AxisDirection.POSITIVE ? isHighUDark : isLowUDark
                : first.getAxisDirection() == Direction.AxisDirection.POSITIVE ? isHighVDark : isLowVDark;

        return (isDark(0, 0) ? OcclusionWord.FRONT : 0)
                | (isLowUDark ? OcclusionWord.LOW_U : 0)
                | (isHighUDark ? OcclusionWord.HIGH_U : 0)
                | (isLowVDark ? OcclusionWord.LOW_V : 0)
                | (isHighVDark ? OcclusionWord.HIGH_V : 0)
                | (isCornerDark(LOW, LOW, isFirstDark, isFirstOnWidth) ? OcclusionWord.LOW_U_LOW_V : 0)
                | (isCornerDark(HIGH, LOW, isFirstDark, isFirstOnWidth) ? OcclusionWord.HIGH_U_LOW_V : 0)
                | (isCornerDark(LOW, HIGH, isFirstDark, isFirstOnWidth) ? OcclusionWord.LOW_U_HIGH_V : 0)
                | (isCornerDark(HIGH, HIGH, isFirstDark, isFirstOnWidth) ? OcclusionWord.HIGH_U_HIGH_V : 0);
    }

    private boolean isCornerDark(int alongU, int alongV, boolean isFirstDark, boolean isFirstOnWidth) {
        if (isOwnSide) {
            if (!isPermeableBeside(alongU, 0) && !isPermeableBeside(0, alongV)) {
                return isFirstOnWidth ? isDark(alongU, 0) : isDark(0, alongV);
            }
            return isDark(alongU, alongV);
        }

        if (!isPermeable(alongU, 0) && !isPermeable(0, alongV)) {
            return isFirstDark;
        }

        return isDark(alongU, alongV);
    }

    private boolean isDark(int alongU, int alongV) {
        long entry = voxels.getEntry(baseX + uX * alongU + vX * alongV, baseY + uY * alongU + vY * alongV,
                baseZ + uZ * alongU + vZ * alongV);
        return isWhole(entry) && StateShade.has(models.getShade(VoxelEntry.state(entry)), StateShade.DARK);
    }

    private boolean isPermeable(int alongU, int alongV) {
        return isPassable(voxels.getEntry(baseX + reachX + uX * alongU + vX * alongV,
                baseY + reachY + uY * alongU + vY * alongV, baseZ + reachZ + uZ * alongU + vZ * alongV));
    }

    private boolean isPermeableBeside(int alongU, int alongV) {
        return isPassable(voxels.getEntry(baseX + uX * alongU + vX * alongV, baseY + uY * alongU + vY * alongV,
                baseZ + uZ * alongU + vZ * alongV));
    }

    private boolean isPassable(long entry) {
        return !isWhole(entry) || StateShade.has(models.getShade(VoxelEntry.state(entry)), StateShade.PERMEABLE);
    }

    private static boolean isWhole(long entry) {
        return !VoxelEntry.isAir(entry) && VoxelEntry.gaps(entry) == VoxelEntry.NO_GAPS;
    }

    private static Direction[] firstCorners() {
        Direction[] first = new Direction[Direction.values().length];
        first[Direction.DOWN.get3DDataValue()] = Direction.WEST;
        first[Direction.UP.get3DDataValue()] = Direction.EAST;
        first[Direction.NORTH.get3DDataValue()] = Direction.UP;
        first[Direction.SOUTH.get3DDataValue()] = Direction.WEST;
        first[Direction.WEST.get3DDataValue()] = Direction.UP;
        first[Direction.EAST.get3DDataValue()] = Direction.DOWN;
        return first;
    }
}
