package com.eminus.render.tree.evict;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import com.eminus.cell.CellFrame;
import com.eminus.cell.FarDistance;
import com.eminus.cell.OccupancyMask;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.render.tree.view.CellBox;
import com.eminus.render.tree.view.ChildDemand;
import com.eminus.render.tree.view.ProjectedSize;
import com.eminus.render.tree.view.TreeHorizon;

import org.jspecify.annotations.Nullable;

public final class TreeCleaner {
    static final int PRESSURE_EVICTION_COUNT = 64;

    private static final Comparator<Candidate> OLDEST_FIRST = Comparator.comparingLong(Candidate::lastSeen)
            .thenComparingDouble(Candidate::sizePixels)
            .thenComparingLong(Candidate::getKey);
    private static final Comparator<Candidate> FARTHEST_FIRST =
            Comparator.comparingDouble(Candidate::reach).reversed().thenComparingLong(Candidate::getKey);

    private final List<Candidate> unwanted = new ArrayList<>();
    private final List<Candidate> far = new ArrayList<>();
    private final List<TreeNode> picked = new ArrayList<>();
    private final CellBox box = new CellBox();

    private int unwantedPickedCount;

    private record Candidate(TreeNode parent, long lastSeen, float sizePixels, double reach) {
        long getKey() {
            return parent.getKey();
        }
    }

    public List<TreeNode> pick(Collection<TreeNode> all, CameraFrame camera, CellFrame frame, TreeHorizon horizon) {
        picked.clear();
        unwantedPickedCount = 0;
        if (!camera.isUnderPressure() && !camera.isPastLowWater()) {
            return List.of();
        }

        unwanted.clear();
        far.clear();
        double farBlocks = (double) camera.farCells() * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;
        for (TreeNode node : all) {
            classify(node, camera, frame, horizon, farBlocks);
        }

        unwanted.sort(OLDEST_FIRST);
        take(unwanted, null);
        unwantedPickedCount = picked.size();
        if (camera.isUnderPressure()) {
            far.sort(FARTHEST_FIRST);
            take(far, horizon);
        }

        return List.copyOf(picked);
    }

    public int getUnwantedPickedCount() {
        return unwantedPickedCount;
    }

    private void classify(TreeNode parent, CameraFrame camera, CellFrame frame, TreeHorizon horizon,
            double farBlocks) {
        long lastSeen = 0;
        boolean isMeshed = false;

        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            TreeNode child = parent.getChild(octant);
            if (child != null) {
                lastSeen = Math.max(lastSeen, child.getLastSeen());
                isMeshed |= child.getMesh() != null;
            }
        }

        if (!isMeshed) {
            return;
        }

        float sizePixels = ProjectedSize.of(box.set(frame, parent.getKey(), camera), camera.pixelsPerBlock());
        double reach = TreeHorizon.key(box.horizontalDistanceBlocks(), parent.getLevel());
        Candidate candidate = new Candidate(parent, lastSeen, sizePixels, reach);
        if (ChildDemand.isWanted(box, sizePixels, camera.subdivisionPixels(), farBlocks, horizon)) {
            far.add(candidate);
        } else {
            unwanted.add(candidate);
        }
    }

    private void take(List<Candidate> candidates, @Nullable TreeHorizon lowered) {
        int taken = 0;

        while (taken < candidates.size() && picked.size() < PRESSURE_EVICTION_COUNT) {
            Candidate candidate = candidates.get(taken++);
            if (lowered != null) {
                lowered.lower(candidate.reach());
            }

            TreeNode parent = candidate.parent();
            for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
                TreeNode child = parent.getChild(octant);
                if (child != null) {
                    picked.add(child);
                }
            }
        }
    }
}
