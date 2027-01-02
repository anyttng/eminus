package com.eminus.mesh.rig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.eminus.cell.FaceMask;
import com.eminus.cell.state.StateLayers;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.model.StateShade;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.tint.BiomeColors;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

public final class FakeModels implements MeshModels {
    private static final int FIRST_DERIVED_MODEL = 1000;
    private static final float FLUSH = 0.0F;

    @FunctionalInterface
    public interface PositionalIds {
        int at(int blockX, int blockY, int blockZ);
    }

    private final Map<Integer, Integer> ids = new HashMap<>();
    private final Map<Integer, Integer> fluidIds = new HashMap<>();
    private final Map<Integer, Integer> submergedIds = new HashMap<>();
    private final Map<Integer, Integer> coarseIds = new HashMap<>();
    private final Map<Integer, int[]> pieceIds = new HashMap<>();
    private final Map<Integer, Integer> overlayIds = new HashMap<>();
    private final Map<Integer, Integer> words = new HashMap<>();
    private final Map<Integer, Integer> solidFaces = new HashMap<>();
    private final Map<Integer, Integer> tintRows = new HashMap<>();
    private final Map<Integer, BlockState> offsetStates = new HashMap<>();
    private final Map<Integer, PositionalIds> positional = new HashMap<>();
    private final Set<Integer> unbaked = new HashSet<>();
    private final Set<Integer> unbakedFluids = new HashSet<>();
    private final Map<Integer, Integer> fluidKinds = new HashMap<>();
    private final Set<Integer> waters = new HashSet<>();
    private final Map<Integer, Float> fluidHeights = new HashMap<>();
    private final Set<Integer> solids = new HashSet<>();
    private final Map<Integer, Integer> shades = new HashMap<>();
    private final Set<Integer> partialHeights = new HashSet<>();
    private final Map<List<Integer>, Float> insets = new HashMap<>();
    private final List<Runnable> waiters = new ArrayList<>();
    private final Map<Integer, Integer> oneSidedIds = new HashMap<>();
    private final Map<List<Integer>, Integer> inwardIds = new HashMap<>();
    private final Set<List<Integer>> skipped = new HashSet<>();
    private final Set<List<Integer>> overlaid = new HashSet<>();
    private final Map<Integer, Integer> layers = new HashMap<>();

    private int requestCount;
    private int nextDerived = FIRST_DERIVED_MODEL;
    private boolean shouldThrowOnMetadata;
    private boolean shouldErrorOnMetadata;

    public void define(int stateId, int modelId, int metadata) {
        ids.put(stateId, modelId);
        words.put(modelId, metadata);
    }

    public void positional(int stateId, PositionalIds ids) {
        positional.put(stateId, ids);
    }

    public void describe(int modelId, int metadata) {
        words.put(modelId, metadata);
    }

    public void solidFaces(int modelId, int faces) {
        solidFaces.put(modelId, faces);
    }

    public void tint(int modelId, int row) {
        tintRows.put(modelId, row);
    }

    public void offsetLike(int stateId, BlockState state) {
        offsetStates.put(stateId, state);
    }

    public void defineFluid(int stateId, int fluidModelId, int metadata) {
        fluidIds.put(stateId, fluidModelId);
        words.put(fluidModelId, metadata);
    }

    public void submerge(int surfaceModelId, int submergedModelId) {
        submergedIds.put(surfaceModelId, submergedModelId);
        words.put(submergedModelId, words.get(surfaceModelId));
    }

    public void coarseTwin(int modelId, int twinModelId, int metadata) {
        coarseIds.put(modelId, twinModelId);
        words.put(twinModelId, metadata);
    }

    public void pieces(int modelId, int... ids) {
        pieceIds.put(modelId, ids);
    }

    public void overlay(int modelId, int overlayModelId, int metadata) {
        overlayIds.put(modelId, overlayModelId);
        words.put(overlayModelId, metadata);
    }

    public void holds(int stateId, int fluid, float heightVoxels) {
        fluidKinds.put(stateId, fluid);
        fluidHeights.put(stateId, heightVoxels);
    }

    public void water(int stateId, float heightVoxels) {
        holds(stateId, 0, heightVoxels);
        waters.add(stateId);
    }

    public void layer(int stateId, int blocks) {
        layers.put(stateId, blocks);
    }

    public void skipBetween(int stateId, int facingStateId) {
        skipped.add(List.of(stateId, facingStateId));
        skipped.add(List.of(facingStateId, stateId));
    }

    public void overlayAgainst(int stateId, int facingStateId) {
        overlaid.add(List.of(stateId, facingStateId));
    }

    public void shadeAs(int stateId, int shade) {
        shades.put(stateId, shade);
    }

    public void makeSolid(int stateId) {
        solids.add(stateId);
    }

    public void partialHeight(int modelId) {
        partialHeights.add(modelId);
    }

    public void inset(int modelId, Direction face, float insetVoxels) {
        insets.put(List.of(modelId, face.get3DDataValue()), insetVoxels);
    }

    public void unbake(int stateId) {
        unbaked.add(stateId);
    }

    public void unbakeFluid(int stateId) {
        unbakedFluids.add(stateId);
    }

    public void throwOnMetadata() {
        shouldThrowOnMetadata = true;
    }

    public void errorOnMetadata() {
        shouldErrorOnMetadata = true;
    }

    public int getRequestCount() {
        return requestCount;
    }

    private int derive(int metadata, int heightFrom) {
        int id = nextDerived++;
        words.put(id, metadata);
        if (partialHeights.contains(heightFrom)) {
            partialHeights.add(id);
        }

        return id;
    }

    public int getWaitingCount() {
        return waiters.size();
    }

    public void bake(int stateId) {
        unbaked.remove(stateId);
    }

    public void publishBake() {
        waiters.removeFirst().run();
    }

    public void publishBakes() {
        List<Runnable> due = List.copyOf(waiters);
        waiters.clear();
        due.forEach(Runnable::run);
    }

    @Override
    public int modelId(int stateId, Runnable whenBaked) {
        if (unbaked.contains(stateId)) {
            requestCount++;
            waiters.add(whenBaked);
            return MISSING;
        }

        if (positional.containsKey(stateId)) {
            return POSITIONAL;
        }

        Integer modelId = ids.get(stateId);
        return modelId == null ? MISSING : modelId;
    }

    @Override
    public int positionalModelId(int stateId, int blockX, int blockY, int blockZ, Runnable whenBaked) {
        return positional.get(stateId).at(blockX, blockY, blockZ);
    }

    @Override
    public int fluidModelId(int stateId, Runnable whenBaked) {
        if (unbakedFluids.contains(stateId)) {
            requestCount++;
            waiters.add(whenBaked);
            return MISSING;
        }

        Integer fluidModelId = fluidIds.get(stateId);
        return fluidModelId == null ? NO_FLUID : fluidModelId;
    }

    @Override
    public int getSubmergedModelId(int modelId) {
        return submergedIds.getOrDefault(modelId, modelId);
    }

    @Override
    public int getCoarseModelId(int modelId) {
        return coarseIds.getOrDefault(modelId, modelId);
    }

    @Override
    public int[] getPieceIds(int modelId) {
        return pieceIds.getOrDefault(modelId, new int[0]);
    }

    @Override
    public int getOverlayModelId(int modelId) {
        return overlayIds.getOrDefault(modelId, NO_OVERLAY);
    }

    @Override
    public int getOneSidedModelId(int modelId) {
        return oneSidedIds.computeIfAbsent(modelId,
                id -> derive(words.getOrDefault(id, 0) | ModelMetadata.ONE_SIDED, id));
    }

    @Override
    public int inwardModelId(int seabedModelId, int fluidModelId) {
        return inwardIds.computeIfAbsent(List.of(seabedModelId, fluidModelId), pair -> {
            int id = derive(ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.NONE, 0,
                    ModelMetadata.FLUID | ModelMetadata.ONE_SIDED | ModelMetadata.INWARD), fluidModelId);
            tintRows.put(id, getTintRow(seabedModelId));
            return id;
        });
    }

    @Override
    public int getMetadata(int modelId) {
        if (shouldThrowOnMetadata) {
            throw new IllegalStateException("The fake model table refuses to answer.");
        }

        if (shouldErrorOnMetadata) {
            throw new LinkageError("The fake model table fails to link.");
        }

        return words.getOrDefault(modelId, 0);
    }

    @Override
    public float getInsetVoxels(int modelId, int face) {
        return insets.getOrDefault(List.of(modelId, face), FLUSH);
    }

    @Override
    public int getSolidFaces(int modelId) {
        return solidFaces.getOrDefault(modelId, FaceMask.NONE);
    }

    @Override
    public boolean shouldSkipFace(int stateId, int facingStateId, Direction face) {
        return skipped.contains(List.of(stateId, facingStateId));
    }

    @Override
    public boolean isOverlayingFluid(int stateId, int facingStateId) {
        return overlaid.contains(List.of(stateId, facingStateId));
    }

    @Override
    public int getTintRow(int modelId) {
        return tintRows.getOrDefault(modelId, BiomeColors.NO_ROW);
    }

    @Override
    public boolean isFillingHeight(int modelId) {
        return !partialHeights.contains(modelId);
    }

    @Override
    public int offset(int stateId, int blockX, int blockY, int blockZ) {
        BlockState state = offsetStates.get(stateId);
        return state == null ? QuadOffset.NONE : QuadOffset.of(state, blockX, blockY, blockZ);
    }

    @Override
    public boolean hasFluid(int stateId) {
        return fluidKinds.containsKey(stateId);
    }

    @Override
    public boolean isSameFluid(int stateId, int otherStateId) {
        Integer fluid = fluidKinds.get(stateId);
        return fluid != null && fluid.equals(fluidKinds.get(otherStateId));
    }

    @Override
    public boolean isWater(int stateId) {
        return waters.contains(stateId);
    }

    @Override
    public float getFluidHeightVoxels(int stateId) {
        return fluidHeights.getOrDefault(stateId, 0.0F);
    }

    @Override
    public int getLayerBlocks(int stateId) {
        return layers.getOrDefault(stateId, StateLayers.NOT_LAYERED);
    }

    @Override
    public boolean isSolid(int stateId) {
        return solids.contains(stateId);
    }

    @Override
    public int getShade(int stateId) {
        return shades.getOrDefault(stateId, StateShade.PERMEABLE);
    }
}
