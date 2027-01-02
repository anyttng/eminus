package com.eminus.render.tree;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;

import com.eminus.Eminus;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.cache.CellHandle;
import com.eminus.handoff.NearField;
import com.eminus.ingest.merge.CellChangeListener;
import com.eminus.mesh.MeshListener;
import com.eminus.mesh.MeshTask;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.render.tree.evict.TreeChurn;
import com.eminus.render.tree.evict.TreeCleaner;
import com.eminus.render.tree.node.NodeRow;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.node.TreeRoots;
import com.eminus.render.tree.output.FrontState;
import com.eminus.render.tree.output.LevelState;
import com.eminus.render.tree.output.RenderList;
import com.eminus.render.tree.output.TreeBatch;
import com.eminus.render.tree.output.TreeBatches;
import com.eminus.render.tree.output.TreeState;
import com.eminus.render.tree.request.FailedBuilds;
import com.eminus.render.tree.request.ModelWaits;
import com.eminus.render.tree.request.RefusedMeshes;
import com.eminus.render.tree.request.TreeBuilds;
import com.eminus.render.tree.request.TreeChanges;
import com.eminus.render.tree.request.TreeDispatch;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.render.tree.view.NearFieldCells;
import com.eminus.render.tree.view.ProjectedSize;
import com.eminus.render.tree.view.TreeHorizon;
import com.eminus.render.tree.walk.TreeTraversal;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class TreeManager implements CellChangeListener, MeshListener {
    public static final String THREAD_NAME = "eminus-tree";
    public static final double STILL_BLOCKS = 0.5;

    private static final int THREAD_PRIORITY = Thread.NORM_PRIORITY - 1;
    private static final double STILL_BLOCKS_SQUARED = STILL_BLOCKS * STILL_BLOCKS;
    private static final float MATRIX_EPSILON = 1.0e-6F;
    private static final String PRESSURE_ON = "on";
    private static final String PRESSURE_OFF = "off";
    private static final int ONE_REFERENCE = 1;
    private static final long NO_LEAD_KEY = 0L;

    private final TreeBuilds builds;
    private final TreeExtent extent;
    private final NodeTable nodes;
    private final TreeRoots roots = new TreeRoots();
    private final TreeRoots.Columns columns = new Columns();
    private final TreeTraversal traversal;
    private final TreeCleaner cleaner = new TreeCleaner();
    private final TreeHorizon horizon = new TreeHorizon();
    private final TreeChurn churn = new TreeChurn();
    private final TreeDispatch dispatch;
    private final TreeChanges changes;
    private final BlockingQueue<TreeMessage> messages = new LinkedBlockingQueue<>();
    private final AtomicReference<CameraFrame> frames = new AtomicReference<>();
    private final TreeBatches batches = new TreeBatches();
    private final FailedBuilds failed;
    private final RefusedMeshes refused = new RefusedMeshes();
    private final ModelWaits modelWaits = new ModelWaits();
    private final Matrix4f lastViewProjection = new Matrix4f();
    private final Set<Class<? extends TreeMessage>> thrownKinds = new HashSet<>();
    private final Thread thread = new Thread(this::serve, THREAD_NAME);

    private TreeBatch batch = new TreeBatch();
    private boolean hasTreeChanged = true;
    private boolean hasMeshRevised;
    private int lastRequested;
    private boolean isLastWalkStarved;
    private int lastWaiting;
    private int lastArriving;
    private FrontState lastFront = FrontState.none(0, 0, 0);
    private int lastDrawn;
    private long pressureEvictionCount;
    private long leadKey = NO_LEAD_KEY;
    private long leadRequest = MeshTask.NO_REQUEST;
    private boolean isOutOfViewDue;
    private boolean isLastTableUnderPressure;
    private boolean isLastArenaUnderPressure;
    private boolean isLastPastLowWater;
    private boolean isUrgent;
    private @Nullable CameraFrame camera;
    private double lastEyeX;
    private double lastEyeY;
    private double lastEyeZ;

    private volatile long walkCount;
    private volatile boolean isHorizonBounded;
    private volatile boolean isRunning = true;

    private TreeManager(TreeBuilds builds, TreeExtent extent, int capacity, long retryNanos) {
        this.builds = builds;
        this.extent = extent;
        nodes = new NodeTable(capacity);
        traversal = new TreeTraversal(nodes, extent, horizon);
        dispatch = new TreeDispatch(builds, extent);
        changes = new TreeChanges(nodes, extent, builds, dispatch);
        failed = new FailedBuilds(retryNanos);
    }

    public static TreeManager start(TreeBuilds builds, TreeExtent extent) {
        return start(builds, extent, NodeTable.CAPACITY);
    }

    public static TreeManager start(TreeBuilds builds, TreeExtent extent, int capacity) {
        return start(builds, extent, capacity, FailedBuilds.RETRY_NANOS);
    }

    @SuppressWarnings("ThreadPriorityCheck")
    public static TreeManager start(TreeBuilds builds, TreeExtent extent, int capacity, long retryNanos) {
        TreeManager manager = new TreeManager(builds, extent, capacity, retryNanos);
        manager.thread.setDaemon(true);
        manager.thread.setPriority(THREAD_PRIORITY);
        manager.thread.start();
        return manager;
    }

    @Override
    public void changed(CellHandle handle, int faceMask, int edgeMask, int occupancy, long sequence) {
        messages.add(new TreeMessage.CellChanged(handle, faceMask, edgeMask, occupancy, sequence));
        if (!isRunning) {
            drainUnapplied();
        }
    }

    @Override
    public void covered(int chunkX, int chunkZ) {
        messages.add(new TreeMessage.ColumnCovered(chunkX, chunkZ));
    }

    @Override
    public void meshed(CellMesh mesh, long request) {
        messages.add(new TreeMessage.CellMeshed(mesh, request));
    }

    @Override
    public void failed(long key, long request) {
        messages.add(new TreeMessage.CellFailed(key, request));
    }

    public void modelsCovered(int count) {
        messages.add(new TreeMessage.ModelsCovered(count));
    }

    public void refused(long key, long request, boolean isKept) {
        messages.add(new TreeMessage.CellRefused(key, request, isKept));
    }

    public void frame(CameraFrame frame) {
        if (frames.getAndSet(frame) == null) {
            messages.add(new TreeMessage.FrameReady());
        }
    }

    public void resize(int capacity) {
        messages.add(new TreeMessage.Resize(capacity));
    }

    public CompletableFuture<List<long[]>> describe(List<long[]> rows) {
        CompletableFuture<List<long[]>> answer = new CompletableFuture<>();
        messages.add(new TreeMessage.Describe(rows, answer));
        return answer;
    }

    public TreeBatches getBatches() {
        return batches;
    }

    public long getWalkCount() {
        return walkCount;
    }

    public boolean isHorizonBounded() {
        return isHorizonBounded;
    }

    public CompletableFuture<TreeState> snapshot() {
        CompletableFuture<TreeState> answer = new CompletableFuture<>();
        messages.add(new TreeMessage.Snapshot(answer));
        return answer;
    }

    public CompletableFuture<Map<String, Long>> churn() {
        CompletableFuture<Map<String, Long>> answer = new CompletableFuture<>();
        messages.add(new TreeMessage.Churn(answer));
        return answer;
    }

    public void stop() {
        isRunning = false;
        thread.interrupt();

        try {
            thread.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }

        if (isUrgent) {
            isUrgent = false;
            builds.urgent(false);
        }

        drainUnapplied();
        for (TreeNode node : nodes.getAll()) {
            changes.release(node);
        }
    }

    private void drainUnapplied() {
        TreeMessage left;
        while ((left = messages.poll()) != null) {
            switch (left) {
                case TreeMessage.CellChanged changed -> builds.release(changed.handle(), ONE_REFERENCE);
                case TreeMessage.Snapshot snapshot -> snapshot.answer().completeExceptionally(stopped());
                case TreeMessage.Describe describe -> describe.answer().completeExceptionally(stopped());
                case TreeMessage.Churn churned -> churned.answer().completeExceptionally(stopped());
                default -> {
                }
            }
        }
    }

    private void serve() {
        while (isRunning) {
            TreeMessage message;

            try {
                message = messages.take();
            } catch (InterruptedException interrupted) {
                return;
            }

            do {
                try {
                    apply(message);
                    publish();
                } catch (Throwable failure) {
                    drop(message, failure);
                }
            } while ((message = messages.poll()) != null);
        }
    }

    private void drop(TreeMessage message, Throwable failure) {
        if (thrownKinds.add(message.getClass())) {
            Eminus.LOGGER.error("Applying a {} message to the tree threw; the message is dropped, and further throws"
                    + " of this kind are not logged.", message.getClass().getSimpleName(), failure);
        }

        switch (message) {
            case TreeMessage.Snapshot snapshot -> snapshot.answer().completeExceptionally(failure);
            case TreeMessage.Describe describe -> describe.answer().completeExceptionally(failure);
            case TreeMessage.Churn churned -> churned.answer().completeExceptionally(failure);
            default -> {
            }
        }

        hasTreeChanged = true;
    }

    private void apply(TreeMessage message) {
        switch (message) {
            case TreeMessage.CellChanged changed -> {
                if (changes.tryApplyChange(changed.handle(), changed.faceMask(), changed.edgeMask(), changed.occupancy(),
                        changed.sequence(), camera)) {
                    hasTreeChanged = true;
                }
            }
            case TreeMessage.CellMeshed meshed -> landMesh(meshed.mesh(), meshed.request());
            case TreeMessage.ModelsCovered covered -> coverModels(covered.count());
            case TreeMessage.CellFailed failure -> applyFailure(failure.key(), failure.request());
            case TreeMessage.CellRefused refusal -> applyRefusal(refusal.key(), refusal.request(), refusal.isKept());
            case TreeMessage.ColumnCovered covered -> changes.covered(covered.chunkX(), covered.chunkZ(), camera);
            case TreeMessage.FrameReady ready -> applyFrame();
            case TreeMessage.Resize resize -> {
                nodes.resize(resize.capacity());
                horizon.reset();
                hasTreeChanged = true;
            }
            case TreeMessage.Describe describe ->
                    describe.answer().complete(NodeRow.describe(nodes, describe.rows(), walkCount));
            case TreeMessage.Snapshot snapshot -> snapshot.answer().complete(state());
            case TreeMessage.Churn churned ->
                    churned.answer().complete(churn.reading(nodes.getSize(), nodes.getCapacity(), horizon));
        }
    }

    private static IllegalStateException stopped() {
        return new IllegalStateException("The far renderer stopped.");
    }

    private TreeState state() {
        int building = 0;
        int revising = 0;
        for (TreeNode node : nodes.getAll()) {
            if (node.isBuilding()) {
                building++;
            }

            if (node.isRevising()) {
                revising++;
            }
        }

        int backlog = builds.getBacklog();
        boolean isBatchWaiting = !batch.isEmpty() || batches.isWaiting();
        boolean isChangeWaiting = (!batch.isEmpty() && !batch.isRevisionOnly()) || batches.isChangeWaiting();
        boolean isSettled = isSettled(building - revising, isChangeWaiting);

        return new TreeState(walkCount, nodes.getSize(), nodes.free(), lastDrawn, backlog, building, revising,
                lastRequested, isLastWalkStarved, hasTreeChanged || hasMeshRevised, isBatchWaiting,
                pressureEvictionCount, isSettled, lastWaiting, lastArriving, lastFront, levels());
    }

    private List<LevelState> levels() {
        int[] levelNodes = new int[DetailLevel.COUNT];
        int[] levelMeshed = new int[DetailLevel.COUNT];
        int[] levelUndrawnMeshed = new int[DetailLevel.COUNT];
        long[] levelQuads = new long[DetailLevel.COUNT];
        NearField nearField = camera == null ? NearField.NONE : camera.nearField();

        for (TreeNode node : nodes.getAll()) {
            int level = node.getLevel() - DetailLevel.MIN;
            levelNodes[level]++;
            MeshSummary mesh = node.getMesh();
            if (mesh != null) {
                levelMeshed[level]++;
                levelQuads[level] += mesh.quadCount();
                levelUndrawnMeshed[level] += NearFieldCells.isDrawing(nearField, extent.frame(), node.getKey()) ? 0 : 1;
            }
        }

        List<LevelState> levels = new ArrayList<>(DetailLevel.COUNT);
        for (int level = 0; level < DetailLevel.COUNT; level++) {
            levels.add(new LevelState(level + DetailLevel.MIN, levelNodes[level], levelMeshed[level],
                    levelUndrawnMeshed[level], levelQuads[level]));
        }

        return List.copyOf(levels);
    }

    private boolean isSettled(int changingBuilds, boolean isChangeWaiting) {
        return changingBuilds == 0 && failed.isEmpty() && !hasTreeChanged && lastRequested == 0 && !isLastWalkStarved
                && !isChangeWaiting && horizon.isSettled();
    }

    private void landMesh(CellMesh mesh, long request) {
        if (modelWaits.isCovered(mesh)) {
            applyMesh(mesh, request);
            return;
        }

        modelWaits.park(mesh, request);
    }

    private void coverModels(int count) {
        for (ModelWaits.Waiting released : modelWaits.cover(count)) {
            applyMesh(released.mesh(), released.request());
        }
    }

    private void applyMesh(CellMesh mesh, long request) {
        TreeNode node = nodes.get(mesh.key());
        if (node == null || node.getRequest() != request) {
            return;
        }

        if (!node.isRoot()) {
            dispatch.settle(node);
        }

        boolean wasRevising = node.isRevising();
        MeshSummary before = node.getMesh();
        node.meshed(mesh.summary());
        boolean isRevision = wasRevising && before != null && isRevisionOf(before, node);
        pruneStaleChildren(node);
        batch.add(mesh, request, isRevision);
        if (isRevision) {
            hasMeshRevised = true;
        } else {
            hasTreeChanged = true;
        }

        if (!node.tryTakeRebuild()) {
            return;
        }

        if (node.hasGivenWay()) {
            changes.defer(node);
        } else {
            dispatch.build(node, dispatch.priority(node, camera), false);
        }
    }

    private static boolean isRevisionOf(MeshSummary before, TreeNode node) {
        MeshSummary after = node.getMesh();
        return after != null && node.hasWholeMesh() && after.occupancy() == before.occupancy()
                && after.grandchildren() == before.grandchildren() && node.getOccupancy() == after.occupancy();
    }

    private void applyFailure(long key, long request) {
        TreeNode node = nodes.get(key);
        if (node == null || node.getRequest() != request || !node.isBuilding()) {
            return;
        }

        if (!node.isRoot()) {
            dispatch.settle(node);
        }

        if (failed.tryAdd(node, node.buildFailed(), System.nanoTime()) || node.getMesh() != null) {
            return;
        }

        CellMesh empty = CellMesh.empty(key);
        node.meshed(empty.summary());
        batch.add(empty, request, false);
        hasTreeChanged = true;
    }

    private void applyRefusal(long key, long request, boolean isKept) {
        TreeNode node = nodes.get(key);
        if (node == null || node.getRequest() != request || node.isBuilding()) {
            return;
        }

        if (!isKept) {
            node.refused();
            hasTreeChanged = true;
        }

        refused.add(node);
    }

    private void rebuildRefused(CameraFrame camera) {
        for (TreeNode node : refused.take()) {
            if (nodes.get(node.getKey()) == node && !node.isBuilding()) {
                dispatch.build(node, dispatch.priority(node, camera), false);
            }
        }

        hasTreeChanged = true;
    }

    private void retryFailed() {
        for (TreeNode node : failed.take()) {
            if (nodes.get(node.getKey()) == node && !node.isBuilding()) {
                dispatch.build(node, dispatch.priority(node, camera), node.isOutOfViewBuild());
            }
        }

        hasTreeChanged = true;
    }

    private void applyFrame() {
        CameraFrame posted = frames.getAndSet(null);
        if (posted == null) {
            return;
        }

        CameraFrame camera = acceptFrame(posted);
        if (failed.isDue(System.nanoTime())) {
            retryFailed();
        }

        if (!camera.isUnderPressure() && !refused.isEmpty()) {
            rebuildRefused(camera);
        }

        boolean isStill = isStill(camera);
        boolean isRevisionWalk = !hasTreeChanged && isStill && !isOutOfViewDue;
        if (isRevisionWalk && !hasMeshRevised) {
            return;
        }

        boolean hasEvicted = tryEvictStale(camera);
        long walk = walkCount + 1;
        walkTree(camera, isStill, walk);
        dispatchRequested();
        list(camera, isRevisionWalk);
        leadFront();
        hasTreeChanged = hasEvicted;
        hasMeshRevised = false;
        remember(camera, walk);
    }

    private CameraFrame acceptFrame(CameraFrame posted) {
        this.camera = posted;
        if (roots.tryUpdate(posted.eyeX(), posted.eyeZ(), posted.farCells(), columns)) {
            hasTreeChanged = true;
        }

        if (posted.isUnderPressure() != isLastArenaUnderPressure) {
            isLastArenaUnderPressure = posted.isUnderPressure();
            hasTreeChanged = true;
        }

        boolean isTableUnderPressure = nodes.isUnderPressure();
        if (isTableUnderPressure != isLastTableUnderPressure) {
            isLastTableUnderPressure = isTableUnderPressure;
            hasTreeChanged = true;
            Eminus.LOGGER.info("[eminus/tree] table pressure={} nodes={} capacity={} walk={}",
                    isTableUnderPressure ? PRESSURE_ON : PRESSURE_OFF, nodes.getSize(), nodes.getCapacity(), walkCount);
        }

        boolean isPastLowWater = posted.isPastLowWater() || nodes.isPastLowWater();
        if (isPastLowWater != isLastPastLowWater) {
            isLastPastLowWater = isPastLowWater;
            hasTreeChanged = true;
        }

        CameraFrame pressed = isTableUnderPressure && !posted.isUnderPressure() ? posted.underPressure() : posted;
        CameraFrame camera = isPastLowWater && !pressed.isPastLowWater() ? pressed.pastLowWater() : pressed;
        this.camera = camera;
        dispatch.frame(camera.nearField());
        churn.moved(camera.eyeX(), camera.eyeZ());
        if (horizon.tryLift(camera, lastRequested == 0 && !isLastWalkStarved && dispatch.inFlight() == 0)) {
            hasTreeChanged = true;
        }

        return camera;
    }

    private boolean tryEvictStale(CameraFrame camera) {
        List<TreeNode> stale = cleaner.pick(nodes.getAll(), camera, extent.frame(), horizon);
        for (int index = 0; index < stale.size(); index++) {
            TreeNode node = stale.get(index);
            if (nodes.get(node.getKey()) == node) {
                churn.evicted(index < cleaner.getUnwantedPickedCount());
                evict(node, true);
                pressureEvictionCount += camera.isUnderPressure() ? 1 : 0;
            }
        }

        return !stale.isEmpty();
    }

    private void walkTree(CameraFrame camera, boolean isStill, long walk) {
        int free = nodes.free();
        int budget = dispatch.budget(free);
        int outOfViewBudget = isStill ? dispatch.outOfViewBudget(free) : 0;
        traversal.walk(nodes.getRoots(), camera, budget, outOfViewBudget, walk);
        lastRequested = traversal.getRequested().size() + traversal.getOutOfViewRequested().size();
        isLastWalkStarved = traversal.isStarved();
        lastWaiting = traversal.getWaitingInViewCount();
        lastArriving = traversal.getArrivingInViewCount();
        isOutOfViewDue = !isStill;
    }

    private void dispatchRequested() {
        List<TreeNode> requested = traversal.getRequested();
        List<TreeNode> outOfView = traversal.getOutOfViewRequested();
        for (int index = 0; index < requested.size(); index++) {
            churn.requested(requested.get(index));
            dispatch.build(requested.get(index), traversal.getRequestedPriority(index), false);
        }

        for (int index = 0; index < outOfView.size(); index++) {
            churn.requested(outOfView.get(index));
            dispatch.build(outOfView.get(index), ProjectedSize.outOfView(traversal.getOutOfViewSizePixels(index)), true);
        }
    }

    private void list(CameraFrame camera, boolean isRevisionWalk) {
        RenderList listed = traversal.list(camera);
        for (TreeNode node : traversal.getRebuilds()) {
            dispatch.build(node, dispatch.priority(node, camera), false);
        }

        lastFront = traversal.front(System.nanoTime());
        batch.renderList(listed, isRevisionWalk);
        lastDrawn = listed.meshes().size();
    }

    private void leadFront() {
        TreeNode holder = traversal.getFrontHolder();
        long key = NO_LEAD_KEY;
        long request = MeshTask.NO_REQUEST;
        if (holder != null && holder.isBuilding()) {
            key = holder.getKey();
            request = holder.getRequest();
        }

        if (key == leadKey && request == leadRequest) {
            return;
        }

        leadKey = key;
        leadRequest = request;
        builds.leadBuild(key, request);
    }

    private void remember(CameraFrame camera, long walk) {
        lastEyeX = camera.eyeX();
        lastEyeY = camera.eyeY();
        lastEyeZ = camera.eyeZ();
        lastViewProjection.set(camera.viewProjection());
        isHorizonBounded = horizon.isBounded();
        walkCount = walk;
    }

    private boolean isStill(CameraFrame camera) {
        double dx = camera.eyeX() - lastEyeX;
        double dy = camera.eyeY() - lastEyeY;
        double dz = camera.eyeZ() - lastEyeZ;

        return dx * dx + dy * dy + dz * dz < STILL_BLOCKS_SQUARED
                && camera.viewProjection().equals(lastViewProjection, MATRIX_EPSILON);
    }

    private void pruneStaleChildren(TreeNode node) {
        int stale = node.getRequestedOctants() & ~node.getOccupancy();

        while (stale != 0) {
            int octant = Integer.numberOfTrailingZeros(stale);
            TreeNode child = node.getChild(octant);
            if (child != null) {
                evict(child);
            } else {
                node.detach(octant);
            }

            stale &= stale - 1;
        }
    }

    private void evict(TreeNode node) {
        evict(node, false);
    }

    private void evict(TreeNode node, boolean isCleanerEviction) {
        nodes.remove(node, removed -> {
            if (isCleanerEviction) {
                churn.removed(removed);
            }

            if (removed.getMesh() != null) {
                batch.evict(removed.getKey());
            }

            if (removed.isBuilding() && !removed.isRoot()) {
                dispatch.settle(removed);
            }

            CellHandle pending = removed.getPending();
            if (pending != null) {
                builds.release(pending, removed.getPendingReferenceCount());
            }
        });
        hasTreeChanged = true;
    }

    private void publish() {
        if (!batch.isEmpty() && batches.tryOffer(batch)) {
            batch = new TreeBatch();
        }

        followRefining();
    }

    private void followRefining() {
        boolean isRefining = dispatch.isRefining();
        if (isRefining != isUrgent) {
            isUrgent = isRefining;
            builds.urgent(isRefining);
        }
    }

    private final class Columns implements TreeRoots.Columns {
        @Override
        public void added(int cellX, int cellZ) {
            for (int cellY = 0; cellY < extent.heightCells(); cellY++) {
                TreeNode root = nodes.root(CellKey.pack(DetailLevel.MAX, cellX, cellY, cellZ));
                if (root.getMesh() == null && !root.isBuilding()) {
                    dispatch.build(root, dispatch.priority(root, camera), false);
                }
            }

            hasTreeChanged = true;
        }

        @Override
        public void removed(int cellX, int cellZ) {
            for (int cellY = 0; cellY < extent.heightCells(); cellY++) {
                TreeNode root = nodes.get(CellKey.pack(DetailLevel.MAX, cellX, cellY, cellZ));
                if (root != null) {
                    evict(root);
                }
            }
        }
    }
}
