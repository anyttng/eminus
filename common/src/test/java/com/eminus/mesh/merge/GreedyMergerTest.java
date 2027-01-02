package com.eminus.mesh.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import com.eminus.cell.DetailLevel;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.Quad;

import org.junit.jupiter.api.Test;

class GreedyMergerTest {
    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final long STONE = Quad.data(0xF0, 7, 3);
    private static final long GLASS = Quad.data(0xF0, 9, 3);

    private record Run(int u, int v, int widthVoxels, int heightVoxels, long data) {
    }

    private record Lit(int widthVoxels, int heightVoxels, int occlusion) {
    }

    @Test
    void aFloorBesideAWallMergesIntoOneQuadThatKeepsTheWallEdge() {
        int wall = OcclusionWord.LOW_V | OcclusionWord.LOW_U_LOW_V | OcclusionWord.HIGH_U_LOW_V;
        FacePlane plane = new FacePlane();
        plane.clear();
        for (int u = 0; u < 3; u++) {
            plane.set(u, 0, STONE, wall);
            plane.set(u, 1, STONE, OcclusionWord.NONE);
        }

        List<Lit> quads = new ArrayList<>();
        new GreedyMerger().merge(plane,
                (u, v, widthVoxels, heightVoxels, data, occlusion) -> quads.add(new Lit(widthVoxels, heightVoxels, occlusion)));

        assertEquals(List.of(new Lit(3, 2, wall)), quads);
    }

    @Test
    void aWallEndingInsideARowSplitsIt() {
        int wall = OcclusionWord.LOW_V | OcclusionWord.LOW_U_LOW_V | OcclusionWord.HIGH_U_LOW_V;
        FacePlane plane = new FacePlane();
        plane.clear();
        plane.set(0, 0, STONE, wall);
        plane.set(1, 0, STONE, OcclusionWord.NONE);

        assertEquals(2, merge(plane).size());
    }

    @Test
    void oneFaceComesBackAsOneQuadOfASingleVoxel() {
        FacePlane plane = new FacePlane();
        plane.clear();
        plane.set(5, 6, STONE, OcclusionWord.NONE);

        assertEquals(List.of(new Run(5, 6, 1, 1, STONE)), merge(plane));
    }

    @Test
    void aFullPlaneComesBackAsFourQuadsOfSixteenBySixteen() {
        FacePlane plane = filled(STONE);
        List<Run> runs = merge(plane);

        assertEquals(4, runs.size());
        for (Run run : runs) {
            assertEquals(Quad.MAX_SIDE_VOXELS, run.widthVoxels());
            assertEquals(Quad.MAX_SIDE_VOXELS, run.heightVoxels());
            assertEquals(STONE, run.data());
        }
    }

    @Test
    void aRunStopsWhereTheDataChanges() {
        FacePlane plane = new FacePlane();
        plane.clear();
        for (int u = 0; u < 6; u++) {
            plane.set(u, 0, u < 4 ? STONE : GLASS, OcclusionWord.NONE);
        }

        assertEquals(
                List.of(new Run(0, 0, 4, 1, STONE), new Run(4, 0, 2, 1, GLASS)),
                merge(plane));
    }

    @Test
    void aRunStopsAtAHoleAndPicksUpAfterIt() {
        FacePlane plane = new FacePlane();
        plane.clear();
        plane.set(0, 0, STONE, OcclusionWord.NONE);
        plane.set(1, 0, STONE, OcclusionWord.NONE);
        plane.set(3, 0, STONE, OcclusionWord.NONE);

        assertEquals(
                List.of(new Run(0, 0, 2, 1, STONE), new Run(3, 0, 1, 1, STONE)),
                merge(plane));
    }

    @Test
    void aColumnTallerThanSixteenRowsBreaksIntoTwoQuads() {
        FacePlane plane = new FacePlane();
        plane.clear();
        for (int v = 0; v < 20; v++) {
            plane.set(0, v, STONE, OcclusionWord.NONE);
        }

        assertEquals(
                List.of(new Run(0, 0, 1, Quad.MAX_SIDE_VOXELS, STONE), new Run(0, 16, 1, 4, STONE)),
                merge(plane));
    }

    @Test
    void rowsOfDifferentWidthsDoNotMerge() {
        FacePlane plane = new FacePlane();
        plane.clear();
        plane.set(0, 0, STONE, OcclusionWord.NONE);
        plane.set(1, 0, STONE, OcclusionWord.NONE);
        plane.set(0, 1, STONE, OcclusionWord.NONE);

        assertEquals(
                List.of(new Run(0, 0, 2, 1, STONE), new Run(0, 1, 1, 1, STONE)),
                merge(plane));
    }

    @Test
    void dataThatDoesNotStackStillMergesAlongTheRow() {
        FacePlane plane = new FacePlane();
        plane.clear();
        for (int v = 0; v < 2; v++) {
            plane.set(0, v, STONE, OcclusionWord.NONE);
            plane.set(1, v, STONE, OcclusionWord.NONE);
        }

        List<Run> runs = new ArrayList<>();
        new GreedyMerger().merge(plane, new GreedyMerger.Emitter() {
            @Override
            public void emit(int u, int v, int widthVoxels, int heightVoxels, long data, int occlusion) {
                runs.add(new Run(u, v, widthVoxels, heightVoxels, data));
            }

            @Override
            public boolean canStack(long data) {
                return false;
            }
        });

        assertEquals(List.of(new Run(0, 0, 2, 1, STONE), new Run(0, 1, 2, 1, STONE)), runs);
    }

    private static FacePlane filled(long data) {
        FacePlane plane = new FacePlane();
        plane.clear();

        for (int v = 0; v < SIDE_VOXELS; v++) {
            for (int u = 0; u < SIDE_VOXELS; u++) {
                plane.set(u, v, data, OcclusionWord.NONE);
            }
        }

        return plane;
    }

    private static List<Run> merge(FacePlane plane) {
        List<Run> runs = new ArrayList<>();
        new GreedyMerger().merge(plane,
                (u, v, widthVoxels, heightVoxels, data, occlusion) -> runs.add(new Run(u, v, widthVoxels, heightVoxels, data)));
        return runs;
    }
}
