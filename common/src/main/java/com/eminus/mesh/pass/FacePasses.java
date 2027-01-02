package com.eminus.mesh.pass;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.StateOpacity;
import com.eminus.cell.state.StateTable;
import com.eminus.mesh.merge.FacePlane;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.occlusion.CornerRule;
import com.eminus.mesh.occlusion.FaceCubic;
import com.eminus.mesh.occlusion.FaceOcclusion;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.PlaneAxes;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.mesh.voxel.CellVoxels;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.mesh.voxel.LayerParts;
import com.eminus.mesh.voxel.RowMasks;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;

import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

public final class FacePasses {
    @FunctionalInterface
    public interface Sink {
        void accept(Direction face, int plane, FacePlane quads, boolean isBorder);
    }

    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int FIRST_PLANE = 0;
    private static final int LAST_PLANE = SIDE_VOXELS - 1;
    private static final int NO_METADATA = 0;

    private final MeshScratch scratch;
    private final StateOpacity opacity;
    private final MeshModels models;
    private final DrawnModels drawnModels;
    private final Runnable whenBaked;
    private final Sink sink;
    private final @Nullable FluidCorners corners;
    private final FaceOcclusion occlusion;
    private final QuadLight light;
    private final int voxelBlocks;
    private final IntOpenHashSet opaqueFluidStates = new IntOpenHashSet();
    private final FaceSide low = new FaceSide(FIRST_PLANE);
    private final FaceSide high = new FaceSide(LAST_PLANE);

    @SuppressWarnings("NullAway.Init")
    private Direction.Axis axis;
    private int plane;
    private int u;
    private int v;
    private int x;
    private int y;
    private int z;
    private long whole;
    private long owner;
    private int stateId;
    private int layer;
    private int sourceModel;
    private int drawn;
    private int metadata;
    private boolean isLiquid;
    @SuppressWarnings("NullAway.Init")
    private FacePlane negativeFaces;
    @SuppressWarnings("NullAway.Init")
    private FacePlane positiveFaces;
    private boolean isShapeComputed;
    private int shape;
    private boolean isModelMissing;

    public FacePasses(MeshScratch scratch, StateOpacity opacity, MeshModels models, int level, CornerRule cornerRule,
            boolean water, QuadLight light, Runnable whenBaked, Sink sink) {
        this.scratch = scratch;
        this.opacity = opacity;
        this.models = models;
        drawnModels = new DrawnModels(scratch, models, whenBaked);
        this.whenBaked = whenBaked;
        this.sink = sink;
        this.light = light;
        corners = level == FluidCorners.LEVEL ? new FluidCorners(scratch.getVoxels(), models) : null;
        occlusion = new FaceOcclusion(scratch.getVoxels(), models, level, cornerRule, water);
        voxelBlocks = DetailLevel.blocksPerVoxel(level);
    }

    public boolean tryRun() {
        isModelMissing = false;
        findOpaqueFluidStates();
        for (Direction.Axis along : Direction.Axis.values()) {
            axis = along;
            low.towards = Direction.get(Direction.AxisDirection.NEGATIVE, along);
            high.towards = Direction.get(Direction.AxisDirection.POSITIVE, along);
            scratch.getMasks().build(scratch.getVoxels(), opacity, models, voxelBlocks, along);
            scratch.getMasks().findPlacing(scratch.getVoxels(), opaqueFluidStates, along);

            for (plane = 0; plane < SIDE_VOXELS; plane++) {
                clearPlanes();
                fill();

                if (!isModelMissing) {
                    flush();
                }
            }
        }

        return !isModelMissing;
    }

    private void findOpaqueFluidStates() {
        opaqueFluidStates.clear();
        IntList states = scratch.getVoxels().getPaletteStates();
        for (int at = 0; at < states.size(); at++) {
            int state = states.getInt(at);
            if ((opacity.getOpacity(state) >= StateTable.FULL_OPACITY || opacity.isCover(state))
                    && scratch.getVoxelModels().fluid(models, state, whenBaked) != MeshModels.NO_FLUID) {
                opaqueFluidStates.add(state);
            }
        }
    }

    private void clearPlanes() {
        scratch.getNegativePlane().clear();
        scratch.getPositivePlane().clear();
        scratch.getNegativeFluidPlane().clear();
        scratch.getPositiveFluidPlane().clear();
        scratch.getNegativeBorderPlane().clear();
        scratch.getPositiveBorderPlane().clear();
        scratch.getNegativeInwardPlane().clear();
        scratch.getPositiveInwardPlane().clear();
    }

    private void flush() {
        send(low.towards, scratch.getNegativePlane(), false);
        send(high.towards, scratch.getPositivePlane(), false);
        send(low.towards, scratch.getNegativeFluidPlane(), false);
        send(high.towards, scratch.getPositiveFluidPlane(), false);
        send(low.towards, scratch.getNegativeBorderPlane(), true);
        send(high.towards, scratch.getPositiveBorderPlane(), true);
        send(low.towards, scratch.getNegativeInwardPlane(), false);
        send(high.towards, scratch.getPositiveInwardPlane(), false);
    }

    private void send(Direction face, FacePlane quads, boolean isBorder) {
        if (!quads.isEmpty()) {
            sink.accept(face, plane, quads, isBorder);
        }
    }

    private void fill() {
        RowMasks masks = scratch.getMasks();

        for (int atV = 0; atV < SIDE_VOXELS; atV++) {
            for (int left = masks.getPlacing(plane, atV); left != 0; left &= left - 1) {
                int atU = Integer.numberOfTrailingZeros(left);
                int row = atV * SIDE_VOXELS + atU;
                enter(atU, atV);
                int modelId = drawnModels.at(stateId, x, y, z);
                if (modelId == MeshModels.MISSING) {
                    askSides(row);
                    isModelMissing = true;
                    continue;
                }

                boolean isBlockPlaced = tryPlaceBlockFaces(row, modelId);
                boolean isFluidPlaced = tryPlaceFluidFaces();
                isModelMissing |= !isBlockPlaced || !isFluidPlaced;
            }
        }
    }

    private void askSides(int row) {
        if (!scratch.getMasks().isOpaque(row, plane)) {
            drawnModels.facing(low.facing, low.x, low.y, low.z);
            drawnModels.facing(high.facing, high.x, high.y, high.z);
        }
    }

    private void enter(int atU, int atV) {
        CellVoxels voxels = scratch.getVoxels();
        u = atU;
        v = atV;
        x = PlaneAxes.x(axis, atU, atV, plane);
        y = PlaneAxes.y(axis, atU, atV, plane);
        z = PlaneAxes.z(axis, atU, atV, plane);
        whole = voxels.getEntry(x, y, z);
        stateId = VoxelEntry.state(whole);
        layer = models.getLayerBlocks(stateId);
        owner = LayerParts.block(whole, layer, voxelBlocks);

        Direction step = high.towards;
        low.at(voxels, x - step.getStepX(), y - step.getStepY(), z - step.getStepZ());
        high.at(voxels, x + step.getStepX(), y + step.getStepY(), z + step.getStepZ());
    }

    private boolean tryPlaceBlockFaces(int row, int modelId) {
        if (!Quad.canFitModelId(modelId)) {
            scratch.getBuffer().dropUnaddressable();
            return true;
        }

        int drawnId = drawnModels.drawn(modelId, x, y, z);
        if (drawnId == MeshModels.MISSING) {
            askSides(row);
            return false;
        }

        if (!Quad.canFitModelId(drawnId)) {
            scratch.getBuffer().dropUnaddressable();
            return true;
        }

        source(modelId, drawnId, false, scratch.getNegativePlane(), scratch.getPositivePlane());

        RowMasks masks = scratch.getMasks();
        if (masks.isOpaque(row, plane)) {
            low.isFace = masks.isFacingNegative(row, plane);
            high.isFace = masks.isFacingPositive(row, plane);
            low.drawn = MeshModels.AIR;
            high.drawn = MeshModels.AIR;
            low.isBorder = isBorder(low);
            high.isBorder = isBorder(high);
            place(false);
            return true;
        }

        low.model = drawnModels.facing(low.facing, low.x, low.y, low.z);
        high.model = drawnModels.facing(high.facing, high.x, high.y, high.z);
        return tryPlaceSides();
    }

    private boolean tryPlaceFluidFaces() {
        int fluidModel = scratch.getVoxelModels().fluid(models, stateId, whenBaked);
        if (fluidModel == MeshModels.MISSING) {
            return false;
        }

        if (fluidModel == MeshModels.NO_FLUID) {
            return true;
        }

        if (!Quad.canFitModelId(fluidModel)) {
            scratch.getBuffer().dropUnaddressable();
            return true;
        }

        owner = LayerParts.fluid(whole, layer);
        low.model = drawnModels.facingFluid(low.facing, low.x, low.y, low.z);
        high.model = drawnModels.facingFluid(high.facing, high.x, high.y, high.z);
        if (low.model == MeshModels.MISSING || high.model == MeshModels.MISSING) {
            return false;
        }

        int drawnId = drawnModels.drawn(fluidModel, x, y, z);
        if (drawnId == MeshModels.MISSING) {
            return false;
        }

        if (!Quad.canFitModelId(drawnId)) {
            scratch.getBuffer().dropUnaddressable();
            return true;
        }

        source(fluidModel, drawnId, true, scratch.getNegativeFluidPlane(), scratch.getPositiveFluidPlane());
        return tryPlaceSides();
    }

    private void source(int modelId, int drawnId, boolean isFluid, FacePlane negative, FacePlane positive) {
        sourceModel = modelId;
        drawn = drawnId;
        metadata = models.getMetadata(drawnId);
        isLiquid = isFluid || ModelMetadata.has(metadata, ModelMetadata.FLUID);
        negativeFaces = negative;
        positiveFaces = positive;
        isShapeComputed = false;
        low.part(isLiquid, models, voxelBlocks);
        high.part(isLiquid, models, voxelBlocks);
    }

    private boolean tryPlaceSides() {
        if (low.model == MeshModels.MISSING || high.model == MeshModels.MISSING) {
            return false;
        }

        low.drawn = drawnModels.drawn(low.model, low.x, low.y, low.z);
        high.drawn = drawnModels.drawn(high.model, high.x, high.y, high.z);
        if (low.drawn == MeshModels.MISSING || high.drawn == MeshModels.MISSING) {
            return false;
        }

        decide(low);
        decide(high);
        place(true);
        return !isLiquid || tryPlaceInward();
    }

    private void decide(FaceSide side) {
        boolean isCovered = isCovered(owner, side.facing, side.towards);
        boolean isKept = !(isCovered && isFacingSameTranslucent(side))
                && !(isCovered && isSkippedByGame(side))
                && !(isCovered && isFacingSameFluid(side.drawn))
                && !(isLiquid && isSlopingInto(side.facing));
        side.isFace = isKept && isVisible(metadata, occludingFaces(side.facing, side.drawn), side.towards, isCovered)
                && !isShielded(side.facing, side.towards);
        side.isBorder = isBorder(side);
    }

    private boolean isBorder(FaceSide side) {
        return !side.isFace && plane == side.edgePlane && isBordered(metadata, side.towards);
    }

    private void place(boolean isSidedBlock) {
        placeFace(low, negativeFaces, isSidedBlock);
        placeFace(high, positiveFaces, isSidedBlock);
        placeBorder(low, scratch.getNegativeBorderPlane());
        placeBorder(high, scratch.getPositiveBorderPlane());
    }

    private void placeFace(FaceSide side, FacePlane quads, boolean isSidedBlock) {
        if (!side.isFace) {
            return;
        }

        if (isLiquid) {
            if (isShown(side, occludingFaces(side.facing, side.drawn))) {
                quads.set(u, v, fluidData(fluidLight(side), sided(drawn, side), shape()), fluidOccluded(side));
            }

            return;
        }

        boolean isCubic = FaceCubic.isCubic(models, stateId, metadata, models.getInsetVoxels(drawn, side.towards.get3DDataValue()));
        long lit = isCubic ? side.facing : owner;
        quads.set(u, v, data(lit, metadata, isSidedBlock ? sided(drawn, side) : drawn), occluded(side));
    }

    private void placeBorder(FaceSide side, FacePlane quads) {
        if (!side.isBorder) {
            return;
        }

        long lit = borderLit(side);
        if (isLiquid) {
            if (isShown(side, FaceMask.NONE)) {
                quads.set(u, v, fluidData(light.of(lit, metadata), sided(drawn, side), shape()),
                        fluidOccluded(side));
            }

            return;
        }

        quads.set(u, v, data(lit, metadata, drawn), occluded(side));
    }

    private int occluded(FaceSide side) {
        return occlusion.face(side.towards, x, y, z, stateId, metadata,
                models.getInsetVoxels(drawn, side.towards.get3DDataValue()));
    }

    private int fluidOccluded(FaceSide side) {
        return occlusion.fluid(side.towards, x, y, z, stateId);
    }

    private boolean isShown(FaceSide side, int facingOccluding) {
        return side.towards != Direction.UP || !(FluidCorners.isFull(shape()) && (facingOccluding & FaceMask.DOWN) != 0);
    }

    private int occludingFaces(long facing, int facingDrawn) {
        return opacity.getOpacity(VoxelEntry.state(facing)) >= StateTable.FULL_OPACITY
                ? FaceMask.ALL
                : ModelMetadata.occluding(metadataOf(facingDrawn));
    }

    private boolean tryPlaceInward() {
        boolean isLowCut = low.isFace && isCut(low);
        boolean isHighCut = high.isFace && isCut(high);
        if ((!isLowCut && !isHighCut) || !ModelMetadata.has(metadata, ModelMetadata.TRANSLUCENT)) {
            return true;
        }

        int seabed = drawnModels.seabed(x, y, z);
        if (seabed == MeshModels.MISSING) {
            return false;
        }

        if (seabed == DrawnModels.NO_SEABED) {
            return true;
        }

        int inward = models.inwardModelId(seabed, drawn);
        long quad = fluidData(light.of(drawnModels.getSeabedLight(), models.getMetadata(inward)), inward, shape());
        if (isLowCut) {
            scratch.getPositiveInwardPlane().set(u, v, quad, OcclusionWord.NONE);
        }

        if (isHighCut) {
            scratch.getNegativeInwardPlane().set(u, v, quad, OcclusionWord.NONE);
        }

        return true;
    }

    private long borderLit(FaceSide side) {
        CellVoxels voxels = scratch.getVoxels();
        for (int up = side.y + 1; up < SIDE_VOXELS; up++) {
            long entry = voxels.getEntry(side.x, up, side.z);
            if (isOpen(entry)) {
                return entry;
            }
        }

        return VoxelEntry.AIR;
    }

    private static boolean isOpen(long entry) {
        return VoxelEntry.isAir(entry) || VoxelEntry.gaps(entry) != VoxelEntry.NO_GAPS;
    }

    private static boolean isBordered(int metadata, Direction face) {
        return (ModelMetadata.present(metadata) & FaceMask.bit(face)) != 0
                && !ModelMetadata.has(metadata, ModelMetadata.TRANSLUCENT);
    }

    private int shape() {
        if (!isShapeComputed) {
            FluidCorners sloping = corners;
            shape = sloping != null && drawn == sourceModel ? sloping.of(stateId, x, y, z) : FluidCorners.FLAT;
            isShapeComputed = true;
        }

        return shape;
    }

    private int sided(int modelId, FaceSide side) {
        return (ModelMetadata.has(metadata, ModelMetadata.TRANSLUCENT) && isCut(side)) || isOverlaid(side)
                ? models.getOneSidedModelId(modelId)
                : modelId;
    }

    private boolean isOverlaid(FaceSide side) {
        return isLiquid && axis != Direction.Axis.Y && !VoxelEntry.isAir(side.facing)
                && models.isOverlayingFluid(stateId, VoxelEntry.state(side.facing));
    }

    private boolean isCut(FaceSide side) {
        return axis != Direction.Axis.Y && !scratch.getVoxels().isCovered(side.x, side.z);
    }

    private boolean isSlopingInto(long facing) {
        return corners != null && isSharingFluid(facing);
    }

    private boolean isSharingFluid(long facing) {
        return !VoxelEntry.isAir(facing) && models.isSameFluid(stateId, VoxelEntry.state(facing));
    }

    private int metadataOf(int modelId) {
        return modelId == MeshModels.AIR ? NO_METADATA : models.getMetadata(modelId);
    }

    private boolean isFacingSameTranslucent(FaceSide side) {
        if (!ModelMetadata.has(metadata, ModelMetadata.TRANSLUCENT)) {
            return false;
        }

        int fluid = models.getSubmergedModelId(sourceModel);
        return fluid == models.getSubmergedModelId(side.model)
                || fluid == models.getSubmergedModelId(drawnModels.facingFluid(side.facing, side.x, side.y, side.z));
    }

    private boolean isSkippedByGame(FaceSide side) {
        return !isLiquid && ModelMetadata.has(metadata, ModelMetadata.TRANSLUCENT) && !VoxelEntry.isAir(side.facing)
                && models.shouldSkipFace(stateId, VoxelEntry.state(side.facing), side.towards);
    }

    private boolean isFacingSameFluid(int facingDrawn) {
        return drawn == facingDrawn && models.getSubmergedModelId(sourceModel) != sourceModel;
    }

    private long data(long facing, int quadMetadata, int modelId) {
        int colorIndex = QuadTint.of(scratch, models, owner, modelId, x, y, z);
        return Quad.data(light.of(facing, quadMetadata), modelId, colorIndex);
    }

    private long fluidData(int light, int modelId, int surface) {
        int colorIndex = QuadTint.ofFluid(scratch, models, owner, modelId, surface, x, y, z);
        return Quad.data(light, modelId, colorIndex);
    }

    private int fluidLight(FaceSide side) {
        if (isCut(side)) {
            return light.of(side.facing, metadata);
        }

        long other = side.towards == Direction.DOWN ? side.facing : scratch.getVoxels().getEntry(x, y + 1, z);
        return light.ofFluid(owner, other, metadata);
    }

    private static boolean isCovered(long owner, long facing, Direction face) {
        return switch (face) {
            case UP -> VoxelEntry.highGapBlocks(owner) == 0 && VoxelEntry.lowGapBlocks(facing) == 0;
            case DOWN -> VoxelEntry.lowGapBlocks(owner) == 0 && VoxelEntry.highGapBlocks(facing) == 0;
            default -> VoxelEntry.lowGapBlocks(facing) <= VoxelEntry.lowGapBlocks(owner)
                    && VoxelEntry.highGapBlocks(facing) <= VoxelEntry.highGapBlocks(owner);
        };
    }

    private boolean isShielded(long facing, Direction face) {
        return face.getAxis() != Direction.Axis.Y
                && (ModelMetadata.occludable(metadata) & FaceMask.bit(face)) != 0
                && opacity.isCoveringGround(facing, voxelBlocks)
                && VoxelEntry.lowGapBlocks(facing) <= VoxelEntry.lowGapBlocks(owner)
                && (VoxelEntry.highGapBlocks(facing) < VoxelEntry.highGapBlocks(owner)
                        || (VoxelEntry.state(facing) == VoxelEntry.state(owner)
                                && VoxelEntry.highGapBlocks(facing) == VoxelEntry.highGapBlocks(owner)));
    }

    private static boolean isVisible(int metadata, int facingOccluding, Direction face, boolean isCovered) {
        int bit = FaceMask.bit(face);
        if ((ModelMetadata.present(metadata) & bit) == 0) {
            return false;
        }

        if ((ModelMetadata.occludable(metadata) & bit) == 0 || !isCovered) {
            return true;
        }

        return (facingOccluding & FaceMask.bit(face.getOpposite())) == 0;
    }
}
