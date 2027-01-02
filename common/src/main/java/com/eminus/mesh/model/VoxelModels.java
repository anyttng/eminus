package com.eminus.mesh.model;

import java.util.Arrays;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;

import com.uber.nullaway.annotations.Initializer;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

public final class VoxelModels {
    private static final int COORDINATE_BITS = 8;
    private static final int COORDINATE_MASK = (1 << COORDINATE_BITS) - 1;
    private static final int APRON_VOXELS = 1;
    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE + 2 * APRON_VOXELS;
    private static final int UNRESOLVED = Integer.MIN_VALUE;

    private final int[] resolved = new int[SIDE_VOXELS * SIDE_VOXELS * SIDE_VOXELS];
    private final IntOpenHashSet missingStates = new IntOpenHashSet();
    private final IntOpenHashSet missingPositions = new IntOpenHashSet();

    private CellFrame frame;
    private long key;
    private boolean isCoarse;
    private int awaitedCount;

    @Initializer
    public void begin(CellFrame frame, long key) {
        this.frame = frame;
        this.key = key;
        isCoarse = CellKey.level(key) > DetailLevel.MIN;
        Arrays.fill(resolved, UNRESOLVED);
        missingStates.clear();
        missingPositions.clear();
        awaitedCount = 0;
    }

    public int at(MeshModels models, int stateId, int x, int y, int z, Runnable whenBaked) {
        if (!isHeld(x) || !isHeld(y) || !isHeld(z)) {
            return resolve(models, stateId, x, y, z, whenBaked);
        }

        int slot = ((y + APRON_VOXELS) * SIDE_VOXELS + z + APRON_VOXELS) * SIDE_VOXELS + x + APRON_VOXELS;
        int known = resolved[slot];
        if (known != UNRESOLVED) {
            return known;
        }

        int modelId = resolve(models, stateId, x, y, z, whenBaked);
        resolved[slot] = modelId;
        return modelId;
    }

    public boolean tryResolve(MeshModels models, int stateId, Runnable whenBaked) {
        if (missingStates.contains(stateId)) {
            return false;
        }

        if (models.modelId(stateId, whenBaked) != MeshModels.MISSING) {
            return true;
        }

        missed(stateId);
        return false;
    }

    public int fluid(MeshModels models, int stateId, Runnable whenBaked) {
        if (missingStates.contains(stateId)) {
            return MeshModels.MISSING;
        }

        int fluidModel = models.fluidModelId(stateId, whenBaked);
        return fluidModel == MeshModels.MISSING ? missed(stateId) : fluidModel;
    }

    public int getAwaitedCount() {
        return awaitedCount;
    }

    private static boolean isHeld(int at) {
        return at >= -APRON_VOXELS && at < SIDE_VOXELS - APRON_VOXELS;
    }

    private int resolve(MeshModels models, int stateId, int x, int y, int z, Runnable whenBaked) {
        if (missingStates.contains(stateId)) {
            return MeshModels.MISSING;
        }

        int modelId = models.modelId(stateId, whenBaked);
        if (modelId == MeshModels.MISSING) {
            return missed(stateId);
        }

        if (modelId == MeshModels.POSITIONAL) {
            modelId = positional(models, stateId, x, y, z, whenBaked);
        }

        return isCoarse ? models.getCoarseModelId(modelId) : modelId;
    }

    private int positional(MeshModels models, int stateId, int x, int y, int z, Runnable whenBaked) {
        int position = ((x & COORDINATE_MASK) << (2 * COORDINATE_BITS))
                | ((y & COORDINATE_MASK) << COORDINATE_BITS) | (z & COORDINATE_MASK);
        if (missingPositions.contains(position)) {
            return MeshModels.MISSING;
        }

        int modelId = models.positionalModelId(stateId, CellFrame.blockXOf(key, x), frame.blockYOf(key, y),
                CellFrame.blockZOf(key, z), whenBaked);
        if (modelId == MeshModels.MISSING) {
            missingPositions.add(position);
            awaitedCount++;
        }

        return modelId;
    }

    private int missed(int stateId) {
        missingStates.add(stateId);
        awaitedCount++;
        return MeshModels.MISSING;
    }
}
