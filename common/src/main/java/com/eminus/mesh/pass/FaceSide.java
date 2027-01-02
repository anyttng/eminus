package com.eminus.mesh.pass;

import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.voxel.CellVoxels;
import com.eminus.mesh.voxel.LayerParts;

import net.minecraft.core.Direction;

final class FaceSide {
    final int edgePlane;

    @SuppressWarnings("NullAway.Init")
    Direction towards;
    long entry;
    long facing;
    int x;
    int y;
    int z;
    int model;
    int drawn;
    boolean isFace;
    boolean isBorder;

    FaceSide(int edgePlane) {
        this.edgePlane = edgePlane;
    }

    void at(CellVoxels voxels, int atX, int atY, int atZ) {
        x = atX;
        y = atY;
        z = atZ;
        entry = voxels.getEntry(atX, atY, atZ);
        facing = entry;
    }

    void part(boolean isLiquid, MeshModels models, int voxelBlocks) {
        facing = isLiquid || VoxelEntry.isAir(entry) ? entry
                : LayerParts.block(entry, models.getLayerBlocks(VoxelEntry.state(entry)), voxelBlocks);
    }
}
