package com.eminus.mesh;

import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.StateOpacity;
import com.eminus.cell.VoxelEntry;
import com.eminus.model.ModelMetadata;

import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;

public final class CellMesher implements FacePasses.Sink, GreedyMerger.Emitter {
    private static final int UNMERGED = ModelMetadata.SLOPED | ModelMetadata.MOVED;
    private static final int COARSE_UNMERGED = ModelMetadata.SLOPED;

    private final MeshScratch scratch;
    private final MeshModels models;
    private final QuadLight light;

    @SuppressWarnings("NullAway.Init")
    private Direction face;
    private int plane;
    private boolean isBorder;
    private int level;
    private boolean isCoarse;

    public CellMesher(MeshScratch scratch, MeshModels models, QuadLight light) {
        this.scratch = scratch;
        this.models = models;
        this.light = light;
    }

    public @Nullable CellMesh mesh(long key, int occupancy, StateOpacity opacity, MeshOcclusion occlusion,
            MeshBlades blades, Runnable whenBaked) {
        level = CellKey.level(key);
        isCoarse = level > DetailLevel.MIN;
        FacePasses passes = new FacePasses(scratch, opacity, models, level, occlusion.getCorners(level),
                occlusion.isWaterShadedAt(level), light, whenBaked, this);
        BladePass bladePass = new BladePass(scratch, models, key, occlusion.getCorners(level), blades, light,
                whenBaked);

        if (!passes.tryRun() || !bladePass.tryRun()) {
            scratch.reset();
            return null;
        }

        if (scratch.getBuffer().hasLostPlacements()) {
            scratch.getBuffer().resetReserving();
            passes.tryRun();
            bladePass.tryRun();
        }

        return scratch.getBuffer().freeze(key, occupancy);
    }

    @Override
    public void accept(Direction towards, int at, FacePlane quads, boolean isOnBorder) {
        face = towards;
        plane = at;
        isBorder = isOnBorder;
        scratch.getMerger().merge(quads, this);
    }

    @Override
    public void emit(int u, int v, int widthVoxels, int heightVoxels, long data, int occlusion) {
        int modelId = Quad.modelId(data);
        int group = isBorder ? QuadGroups.border(face) : QuadGroups.of(face, models.getMetadata(modelId));
        long quad = placed(data, u, v, widthVoxels, heightVoxels);
        add(group, quad, modelId, occlusion);

        int overlayId = models.getOverlayModelId(modelId);
        if (overlayId != MeshModels.NO_OVERLAY && Quad.canFitModelId(overlayId)
                && (ModelMetadata.present(models.getMetadata(overlayId)) & 1 << face.get3DDataValue()) != 0) {
            add(group, Quad.withModelId(quad, overlayId), overlayId, occlusion);
        }
    }

    private void add(int group, long quad, int modelId, int occlusion) {
        MeshBuffer buffer = scratch.getBuffer();
        if (group == QuadGroups.TRANSLUCENT) {
            buffer.addTranslucent(quad,
                    TranslucentOrder.of(quad, level, buffer.placementAt(Quad.colorIndex(quad)), models), occlusion);
        } else {
            buffer.add(group, quad, occlusion, (models.getSolidFaces(modelId) & 1 << face.get3DDataValue()) != 0);
        }
    }

    @Override
    public boolean canMerge(long data) {
        return !ModelMetadata.has(models.getMetadata(Quad.modelId(data)), isCoarse ? COARSE_UNMERGED : UNMERGED);
    }

    @Override
    public boolean canStack(long data) {
        int placement = scratch.getBuffer().placementAt(Quad.colorIndex(data));
        return !isCoarse || face.getAxis() == Direction.Axis.Y
                || (QuadPlacement.gaps(level, placement) == VoxelEntry.NO_GAPS
                        && models.isFillingHeight(Quad.modelId(data)));
    }

    private long placed(long data, int u, int v, int widthVoxels, int heightVoxels) {
        Direction.Axis normal = face.getAxis();
        return Quad.of(data, face.get3DDataValue(), PlaneAxes.x(normal, u, v, plane), PlaneAxes.y(normal, u, v, plane),
                PlaneAxes.z(normal, u, v, plane), widthVoxels, heightVoxels);
    }
}
