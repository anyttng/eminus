package com.eminus.mesh.pass;

import com.eminus.cell.CellFrame;
import com.eminus.mesh.merge.FacePlane;
import com.eminus.mesh.merge.GreedyMerger;
import com.eminus.mesh.model.BiomeTints;
import com.eminus.mesh.model.VoxelModels;
import com.eminus.mesh.output.MeshBuffer;
import com.eminus.mesh.placement.VoxelPlacements;
import com.eminus.mesh.voxel.CellVoxels;
import com.eminus.mesh.voxel.RowMasks;
import com.eminus.mesh.voxel.TintBlend;

public final class MeshScratch {
    private final CellVoxels voxels = new CellVoxels();
    private final MeshBuffer buffer = new MeshBuffer();
    private final RowMasks masks = new RowMasks();
    private final FacePlane negative = new FacePlane();
    private final FacePlane positive = new FacePlane();
    private final FacePlane negativeFluid = new FacePlane();
    private final FacePlane positiveFluid = new FacePlane();
    private final FacePlane negativeBorder = new FacePlane();
    private final FacePlane positiveBorder = new FacePlane();
    private final FacePlane negativeInward = new FacePlane();
    private final FacePlane positiveInward = new FacePlane();
    private final GreedyMerger merger = new GreedyMerger();
    private final TintBlend blend = new TintBlend();
    private final VoxelPlacements placements = new VoxelPlacements();
    private final VoxelModels voxelModels = new VoxelModels();

    public CellVoxels getVoxels() {
        return voxels;
    }

    public MeshBuffer getBuffer() {
        return buffer;
    }

    public RowMasks getMasks() {
        return masks;
    }

    public FacePlane getNegativePlane() {
        return negative;
    }

    public FacePlane getPositivePlane() {
        return positive;
    }

    public FacePlane getNegativeFluidPlane() {
        return negativeFluid;
    }

    public FacePlane getPositiveFluidPlane() {
        return positiveFluid;
    }

    public FacePlane getNegativeBorderPlane() {
        return negativeBorder;
    }

    public FacePlane getPositiveBorderPlane() {
        return positiveBorder;
    }

    public FacePlane getNegativeInwardPlane() {
        return negativeInward;
    }

    public FacePlane getPositiveInwardPlane() {
        return positiveInward;
    }

    public GreedyMerger getMerger() {
        return merger;
    }

    public TintBlend getBlend() {
        return blend;
    }

    public VoxelPlacements getPlacements() {
        return placements;
    }

    public VoxelModels getVoxelModels() {
        return voxelModels;
    }

    public void begin(CellFrame frame, long key, BiomeTints tints, int blendRadiusBlocks) {
        buffer.reset();
        placements.begin(frame, key);
        voxelModels.begin(frame, key);
        blend.begin(voxels, tints, key, blendRadiusBlocks);
    }

    public void reset() {
        buffer.reset();
    }
}
