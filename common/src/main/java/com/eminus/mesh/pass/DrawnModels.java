package com.eminus.mesh.pass;

import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.voxel.CellVoxels;

final class DrawnModels {
    static final int NO_SEABED = -5;

    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int FIRST_LAYER = 0;
    private static final int LAST_LAYER = SIDE_VOXELS - 1;
    private static final int LAYER_BELOW = -1;
    private static final int LAYER_ABOVE = SIDE_VOXELS;

    private final MeshScratch scratch;
    private final MeshModels models;
    private final Runnable whenBaked;

    private long seabedLight;

    DrawnModels(MeshScratch scratch, MeshModels models, Runnable whenBaked) {
        this.scratch = scratch;
        this.models = models;
        this.whenBaked = whenBaked;
    }

    int at(int state, int atX, int atY, int atZ) {
        return scratch.getVoxelModels().at(models, state, atX, atY, atZ, whenBaked);
    }

    int facing(long entry, int atX, int atY, int atZ) {
        return VoxelEntry.isAir(entry) ? MeshModels.AIR : at(VoxelEntry.state(entry), atX, atY, atZ);
    }

    int facingFluid(long entry, int atX, int atY, int atZ) {
        if (VoxelEntry.isAir(entry)) {
            return MeshModels.AIR;
        }

        int state = VoxelEntry.state(entry);
        int fluidModel = scratch.getVoxelModels().fluid(models, state, whenBaked);
        return fluidModel == MeshModels.NO_FLUID ? at(state, atX, atY, atZ) : fluidModel;
    }

    int drawn(int surfaceModel, int atX, int atY, int atZ) {
        int submergedModel = models.getSubmergedModelId(surfaceModel);
        if (submergedModel == surfaceModel) {
            return surfaceModel;
        }

        if (!isHeld(atX, atY + 1, atZ)) {
            return surfaceModel;
        }

        long above = scratch.getVoxels().getEntry(atX, atY + 1, atZ);
        int aboveModel = facingFluid(above, atX, atY + 1, atZ);
        if (aboveModel == MeshModels.MISSING) {
            return MeshModels.MISSING;
        }

        return models.getSubmergedModelId(aboveModel) == submergedModel ? submergedModel : surfaceModel;
    }

    int seabed(int atX, int atY, int atZ) {
        CellVoxels voxels = scratch.getVoxels();
        long above = voxels.getEntry(atX, atY, atZ);
        for (int down = atY - 1; down >= FIRST_LAYER; down--) {
            long entry = voxels.getEntry(atX, down, atZ);
            if (isSolid(entry)) {
                seabedLight = above;
                return at(VoxelEntry.state(entry), atX, down, atZ);
            }

            above = entry;
        }

        if (!voxels.isBelowLoaded()) {
            return NO_SEABED;
        }

        for (int down = LAST_LAYER; down >= FIRST_LAYER; down--) {
            long entry = voxels.getBelow(atX, down, atZ);
            if (isSolid(entry)) {
                seabedLight = above;
                return at(VoxelEntry.state(entry), atX, down - SIDE_VOXELS, atZ);
            }

            above = entry;
        }

        return NO_SEABED;
    }

    long getSeabedLight() {
        return seabedLight;
    }

    private boolean isSolid(long entry) {
        return !VoxelEntry.isAir(entry) && models.isSolid(VoxelEntry.state(entry));
    }

    private static boolean isHeld(int atX, int atY, int atZ) {
        return outside(atX) + outside(atY) + outside(atZ) <= 1 && isWithinReach(atX) && isWithinReach(atY) && isWithinReach(atZ);
    }

    private static int outside(int at) {
        return at < 0 || at >= SIDE_VOXELS ? 1 : 0;
    }

    private static boolean isWithinReach(int at) {
        return at >= LAYER_BELOW && at <= LAYER_ABOVE;
    }
}
