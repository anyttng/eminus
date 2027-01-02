package com.eminus.mesh;

import com.eminus.Eminus;
import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.cache.CellAccess;
import com.eminus.cell.cache.CellHandle;
import com.eminus.cell.state.LevelOpacity;
import com.eminus.mesh.model.BiomeTints;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.occlusion.MeshOcclusion;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.pass.CellMesher;
import com.eminus.mesh.pass.MeshBlades;
import com.eminus.mesh.pass.MeshScratch;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.mesh.voxel.CellVoxels;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.mesh.voxel.TintBlend;
import com.eminus.work.WorkService;

import org.jspecify.annotations.Nullable;

public final class MeshService {
    private static final int STEPS_PER_AXIS = 3;
    private static final int[][] NEIGHBORS = neighbors();
    private static final int LAST = DetailLevel.VOXELS_PER_SIDE - 1;
    private static final String FAILED_BUILD =
            "Meshing cell {} at level {} ({}, {}, {}) threw, so the tree asks for it again: {}";

    private final WorkService<MeshScratch> work;
    private final CellAccess cells;
    private final ColumnCoverage coverage;
    private final CellFrame frame;
    private final MeshModels models;
    private final BiomeTints tints;
    private final int blendRadiusBlocks;
    private final LevelOpacity opacity;
    private final MeshOcclusion occlusion;
    private final MeshBlades blades;
    private final QuadLight light;
    private final MeshListener listener;
    private final int urgentWeight;
    private final MeshQueue queue = new MeshQueue();

    public MeshService(WorkService<MeshScratch> work, CellAccess cells, ColumnCoverage coverage, CellFrame frame,
            MeshModels models, BiomeTints tints, int blendRadiusBlocks, LevelOpacity opacity, MeshOcclusion occlusion,
            MeshBlades blades, QuadLight light, MeshListener listener, int urgentWeight) {
        this.work = work;
        this.urgentWeight = urgentWeight;
        this.cells = cells;
        this.coverage = coverage;
        this.frame = frame;
        this.models = models;
        this.tints = tints;
        this.blendRadiusBlocks = blendRadiusBlocks;
        this.opacity = opacity;
        this.occlusion = occlusion;
        this.blades = blades;
        this.light = light;
        this.listener = listener;
    }

    public void request(long key) {
        submit(MeshTask.fresh(key));
    }

    public void request(long key, @Nullable CellHandle held, int referenceCount, long request, float priority,
            boolean isFirstMesh, long waitingSinceNanos, boolean isDrawnByGame) {
        submit(MeshTask.carrying(key, held, referenceCount, request, priority, isFirstMesh, waitingSinceNanos,
                isDrawnByGame));
    }

    public void release(CellHandle held, int referenceCount) {
        work.enqueue(scratch -> {
            for (int reference = 0; reference < referenceCount; reference++) {
                cells.release(held);
            }
        });
    }

    public int getBacklog() {
        return queue.getSize();
    }

    public void leadBuild(long key, long request) {
        queue.leadTask(key, request);
    }

    public void urgent(boolean isUrgent) {
        if (isUrgent) {
            work.raise(urgentWeight);
        } else {
            work.lower();
        }
    }

    public void drop() {
        MeshTask task;
        while ((task = queue.poll()) != null) {
            CellHandle held = task.held();
            if (held != null) {
                release(held, task.referenceCount());
            }
        }
    }

    private void submit(MeshTask task) {
        queue.add(task);
        work.enqueue(this::take);
    }

    private void take(MeshScratch scratch) {
        MeshTask task = queue.poll();
        if (task != null) {
            build(task, scratch);
        }
    }

    void build(MeshTask task, MeshScratch scratch) {
        CellHandle[] handles = new CellHandle[1 + NEIGHBORS.length];
        CellHandle held = task.held();

        try {
            handles[0] = held == null ? cells.open(task.key()) : held;
            long[] grandchildren = new long[1];
            int occupancy = loadCell(handles[0], scratch, task.key(), grandchildren);
            loadNeighbors(task, handles, scratch.getVoxels());
            CellMesh mesh = mesh(task, scratch, occupancy);
            if (mesh != null) {
                CellMesh masked = mesh.withGrandchildren(grandchildren[0])
                        .readingBelow(scratch.getVoxels().isBelowLoaded());
                listener.meshed(coverage.hasMissingColumns(task.key()) ? masked.lackingColumns() : masked,
                        task.request());
            }
        } catch (Throwable failure) {
            fail(task, failure);
        } finally {
            release(handles);
            releaseCarried(held, task.referenceCount());
        }
    }

    private void fail(MeshTask task, Throwable failure) {
        long key = task.key();
        if (failure instanceof Error) {
            Eminus.LOGGER.warn(FAILED_BUILD, key, CellKey.level(key), CellKey.x(key), CellKey.y(key), CellKey.z(key),
                    failure.toString(), failure);
        } else {
            Eminus.LOGGER.warn(FAILED_BUILD, key, CellKey.level(key), CellKey.x(key), CellKey.y(key), CellKey.z(key),
                    failure.toString());
        }

        listener.failed(key, task.request());
    }

    private int loadCell(CellHandle handle, MeshScratch scratch, long key, long[] grandchildren) {
        int occupancy = handle.withCell(cell -> {
            scratch.getVoxels().load(cell);
            grandchildren[0] = cell.grandchildOccupancy();
            return cell.getOccupancy();
        });

        scratch.getVoxels().loadCoverage(coverage, key);
        return occupancy;
    }

    private void loadNeighbors(MeshTask task, CellHandle[] handles, CellVoxels voxels) {
        int radiusVoxels = TintBlend.radiusVoxels(blendRadiusBlocks, task.level());
        boolean isCornerLevel = task.level() == FluidCorners.LEVEL;
        int x = CellKey.x(task.key());
        int y = CellKey.y(task.key());
        int z = CellKey.z(task.key());

        for (int at = 0; at < NEIGHBORS.length; at++) {
            int[] step = NEIGHBORS[at];
            int stepX = step[0];
            int stepY = step[1];
            int stepZ = step[2];
            if (!shouldRead(voxels, stepX, stepY, stepZ, radiusVoxels, isCornerLevel)) {
                continue;
            }

            CellHandle handle = cells.open(CellKey.pack(task.level(), x + stepX, y + stepY, z + stepZ));
            handles[at + 1] = handle;
            handle.withCell(cell -> {
                voxels.loadRegion(stepX, stepY, stepZ, cell);
                if (stepX == 0 && stepY < 0 && stepZ == 0 && hasEdgeFluidAtBottom(voxels)) {
                    voxels.loadBelow(cell);
                }

                if (radiusVoxels > 0 && stepY == 0) {
                    voxels.loadBiomes(cell, stepX, stepZ, radiusVoxels);
                }

                return null;
            });
        }
    }

    private @Nullable CellMesh mesh(MeshTask task, MeshScratch scratch, int occupancy) {
        scratch.begin(frame, task.key(), tints, blendRadiusBlocks);

        BakeWait wait = new BakeWait(() -> submit(task.retry()));
        CellMesh mesh = new CellMesher(scratch, models, light).mesh(task.key(), occupancy,
                opacity.getOpacity(task.level()), occlusion, blades, wait);
        if (mesh == null) {
            wait.close(scratch.getVoxelModels().getAwaitedCount());
        }

        return mesh;
    }

    private static int[][] neighbors() {
        int[][] steps = new int[STEPS_PER_AXIS * STEPS_PER_AXIS * STEPS_PER_AXIS - 1][];
        int at = 0;
        for (int stepY = -1; stepY <= 1; stepY++) {
            for (int stepZ = -1; stepZ <= 1; stepZ++) {
                for (int stepX = -1; stepX <= 1; stepX++) {
                    if (stepX != 0 || stepY != 0 || stepZ != 0) {
                        steps[at++] = new int[] {stepX, stepY, stepZ};
                    }
                }
            }
        }

        return steps;
    }

    private boolean shouldRead(CellVoxels voxels, int stepX, int stepY, int stepZ, int radiusVoxels,
            boolean isCornerLevel) {
        int across = Math.abs(stepX) + Math.abs(stepY) + Math.abs(stepZ);
        if (across == 1) {
            return true;
        }

        if (stepY == 0 && (radiusVoxels > 0 || isCornerLevel)) {
            return true;
        }

        if (stepY > 0 && isCornerLevel && hasFluidOnTopEdge(voxels, stepX, stepZ)) {
            return true;
        }

        return voxels.hasVoxelsNear(stepX, stepY, stepZ);
    }

    private boolean hasFluidOnTopEdge(CellVoxels voxels, int stepX, int stepZ) {
        int fromX = stepX > 0 ? LAST : 0;
        int toX = stepX < 0 ? 0 : LAST;
        int fromZ = stepZ > 0 ? LAST : 0;
        int toZ = stepZ < 0 ? 0 : LAST;

        for (int z = fromZ; z <= toZ; z++) {
            for (int x = fromX; x <= toX; x++) {
                long entry = voxels.getEntry(x, LAST, z);
                if (!VoxelEntry.isAir(entry) && models.hasFluid(VoxelEntry.state(entry))) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean hasEdgeFluidAtBottom(CellVoxels voxels) {
        for (int z = 0; z <= LAST; z++) {
            for (int x = 0; x <= LAST; x++) {
                if (!voxels.isCovered(x, z) || !isBesideUncovered(voxels, x, z)) {
                    continue;
                }

                long entry = voxels.getEntry(x, 0, z);
                if (!VoxelEntry.isAir(entry) && models.hasFluid(VoxelEntry.state(entry))) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean isBesideUncovered(CellVoxels voxels, int x, int z) {
        return !voxels.isCovered(x - 1, z) || !voxels.isCovered(x + 1, z) || !voxels.isCovered(x, z - 1)
                || !voxels.isCovered(x, z + 1);
    }

    private void releaseCarried(@Nullable CellHandle held, int referenceCount) {
        if (held == null) {
            return;
        }

        for (int extra = 1; extra < referenceCount; extra++) {
            cells.release(held);
        }
    }

    private void release(CellHandle[] handles) {
        for (CellHandle handle : handles) {
            if (handle != null) {
                cells.release(handle);
            }
        }
    }
}
