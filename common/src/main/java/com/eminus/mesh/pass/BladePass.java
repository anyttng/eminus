package com.eminus.mesh.pass;

import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.occlusion.CornerRule;
import com.eminus.mesh.occlusion.FaceCubic;
import com.eminus.mesh.occlusion.FaceOcclusion;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.mesh.voxel.CellVoxels;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

public final class BladePass {
    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int ONE_VOXEL = 1;
    private static final Direction[] FACES = Direction.values();

    private final MeshScratch scratch;
    private final MeshModels models;
    private final MeshBlades blades;
    private final Runnable whenBaked;
    private final int originX;
    private final int originY;
    private final int originZ;
    private final FaceOcclusion occlusion;
    private final QuadLight light;
    private final int level;

    public BladePass(MeshScratch scratch, MeshModels models, long key, CornerRule corners, MeshBlades blades,
            QuadLight light, Runnable whenBaked) {
        this.scratch = scratch;
        this.models = models;
        this.blades = blades;
        this.light = light;
        this.whenBaked = whenBaked;
        originX = CellKey.x(key) * SIDE_VOXELS;
        originY = CellKey.y(key) * SIDE_VOXELS;
        originZ = CellKey.z(key) * SIDE_VOXELS;
        level = CellKey.level(key);
        occlusion = new FaceOcclusion(scratch.getVoxels(), models, CellKey.level(key), corners, false);
    }

    public boolean tryRun() {
        CellVoxels voxels = scratch.getVoxels();
        boolean isModelMissing = false;

        for (int y = 0; y < SIDE_VOXELS; y++) {
            for (int z = 0; z < SIDE_VOXELS; z++) {
                for (int x = 0; x < SIDE_VOXELS; x++) {
                    long entry = voxels.getEntry(x, y, z);
                    if (VoxelEntry.isAir(entry)) {
                        continue;
                    }

                    int modelId = scratch.getVoxelModels().at(models, VoxelEntry.state(entry), x, y, z, whenBaked);
                    if (modelId == MeshModels.MISSING) {
                        isModelMissing = true;
                        continue;
                    }

                    int metadata = models.getMetadata(modelId);
                    if (ModelMetadata.has(metadata, ModelMetadata.BLADED)) {
                        blades(entry, metadata, modelId, x, y, z);
                    }

                    for (int pieceId : models.getPieceIds(modelId)) {
                        piece(entry, pieceId, x, y, z);
                    }
                }
            }
        }

        return !isModelMissing;
    }

    private void piece(long entry, int modelId, int x, int y, int z) {
        int metadata = models.getMetadata(modelId);
        if (ModelMetadata.has(metadata, ModelMetadata.BLADED)) {
            blades(entry, metadata, modelId, x, y, z);
        } else {
            faces(entry, metadata, modelId, x, y, z);
        }
    }

    private void blades(long entry, int metadata, int modelId, int x, int y, int z) {
        if (!Quad.canFitModelId(modelId)) {
            scratch.getBuffer().dropUnaddressable();
            return;
        }

        int colorIndex = QuadTint.of(scratch, models, entry, modelId, x, y, z);
        long data = Quad.data(light.of(entry, metadata), modelId, colorIndex);
        int group = QuadGroups.ofBlade(metadata);
        int word = occlusion.blade(x, y, z, metadata);

        boolean isSingleBlade = blades == MeshBlades.ONE;
        int first = isSingleBlade ? diagonal(originX + x, originY + y, originZ + z) : 0;
        int end = isSingleBlade ? first + 1 : Quad.BLADE_COUNT;
        for (int blade = first; blade < end; blade++) {
            scratch.getBuffer().add(group, Quad.of(data, Quad.bladeFace(blade), x, y, z, ONE_VOXEL, ONE_VOXEL), word);
        }
    }

    @SuppressWarnings("deprecation")
    static int diagonal(int x, int y, int z) {
        return (int) (Mth.getSeed(x, y, z) & 1L);
    }

    private void faces(long entry, int metadata, int modelId, int x, int y, int z) {
        if (!Quad.canFitModelId(modelId)) {
            scratch.getBuffer().dropUnaddressable();
            return;
        }

        CellVoxels voxels = scratch.getVoxels();
        int stateId = VoxelEntry.state(entry);
        int present = ModelMetadata.present(metadata);
        int solid = models.getSolidFaces(modelId);
        int colorIndex = QuadTint.of(scratch, models, entry, modelId, x, y, z);

        for (Direction face : FACES) {
            int index = face.get3DDataValue();
            if ((present & 1 << index) == 0) {
                continue;
            }

            float insetVoxels = models.getInsetVoxels(modelId, index);
            boolean isCubic = FaceCubic.isCubic(models, stateId, metadata, insetVoxels);
            long lit = isCubic ? voxels.getEntry(x + face.getStepX(), y + face.getStepY(), z + face.getStepZ()) : entry;
            long data = Quad.data(light.of(lit, metadata), modelId, colorIndex);
            int word = occlusion.face(face, x, y, z, stateId, metadata, insetVoxels);
            int group = QuadGroups.of(face, metadata);
            long quad = Quad.of(data, index, x, y, z, ONE_VOXEL, ONE_VOXEL);
            scratch.getBuffer().addOrdered(group, quad, word, (solid & 1 << index) != 0, level, models);

            int overlayId = models.getFaceOverlayId(modelId, index);
            if (overlayId != MeshModels.NO_OVERLAY) {
                scratch.getBuffer().addOrdered(group, Quad.withModelId(quad, overlayId), word,
                        (models.getSolidFaces(overlayId) & 1 << index) != 0, level, models);
            }
        }
    }
}
