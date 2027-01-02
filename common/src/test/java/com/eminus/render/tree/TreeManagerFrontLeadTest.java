package com.eminus.render.tree;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FarDistance;
import com.eminus.cell.OccupancyMask;
import com.eminus.mesh.MeshTask;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.rig.FakeBuilds;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.rig.TestTrees;
import com.eminus.render.tree.view.CameraFrame;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TreeManagerFrontLeadTest {
    private static final int RING_COLUMNS = 5;
    private static final int ONE_CELL = 1;
    private static final double EYE = FarDistance.BLOCKS_PER_TOP_LEVEL_CELL / 2.0;
    private static final double EYE_Y = 100.0;
    private static final long UNDER_EYE = CellKey.pack(DetailLevel.MAX, 0, 0, 0);

    private final FakeBuilds builds = new FakeBuilds();
    private final TreeManager manager =
            TestTrees.start(builds, new TreeExtent(new CellFrame(0), 1, DetailLevel.MAX - 1));

    @AfterEach
    void stopEverything() {
        manager.stop();
    }

    @Test
    void theBuildingCellThatHoldsTheFrontIsHandedToTheQueue() {
        manager.frame(close());
        Map<Long, Long> roots = takeRoots();

        assertEquals(new FakeBuilds.Lead(UNDER_EYE, roots.get(UNDER_EYE)), builds.takeLead());
    }

    @Test
    void theLeadIsWithdrawnOnceNoCellHoldsTheFront() {
        manager.frame(close());
        Map<Long, Long> roots = takeRoots();
        builds.takeLead();

        roots.forEach((key, request) -> manager.meshed(TestMeshes.of(key, OccupancyMask.EMPTY), request));
        manager.frame(close());

        assertEquals(MeshTask.NO_REQUEST, builds.takeLead().request());
    }

    private Map<Long, Long> takeRoots() {
        Map<Long, Long> roots = new HashMap<>();
        for (int column = 0; column < RING_COLUMNS; column++) {
            FakeBuilds.Call call = builds.take();
            roots.put(call.key(), call.request());
        }

        return roots;
    }

    private static CameraFrame close() {
        return FakeCameras.everything(EYE, EYE_Y, EYE, ONE_CELL, FakeCameras.CLOSE_PIXELS_PER_BLOCK);
    }
}
