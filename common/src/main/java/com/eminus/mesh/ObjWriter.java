package com.eminus.mesh;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.model.ModelMetadata;

import net.minecraft.core.Direction;

public final class ObjWriter {
    private static final Direction[] FACES = Direction.values();
    private static final String[] GROUP_NAMES = {
        "down", "up", "north", "south", "west", "east", "double-sided", "translucent", "border-down", "border-up",
        "border-north", "border-south", "border-west", "border-east"};
    private static final int[][] CORNER_STEPS = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
    private static final String MODEL_PREFIX = "usemtl m";

    @SuppressWarnings("EnumOrdinal")
    private static final int X = Direction.Axis.X.ordinal();
    @SuppressWarnings("EnumOrdinal")
    private static final int Y = Direction.Axis.Y.ordinal();
    @SuppressWarnings("EnumOrdinal")
    private static final int Z = Direction.Axis.Z.ordinal();

    public static void write(CellMesh mesh, MeshModels models, Path file) throws IOException {
        int level = CellKey.level(mesh.key());

        try (BufferedWriter out = Files.newBufferedWriter(file)) {
            int vertex = 1;

            for (int group = 0; group < QuadGroups.COUNT; group++) {
                int count = mesh.getGroupCount(group);
                if (count == 0) {
                    continue;
                }

                out.write("g " + GROUP_NAMES[group]);
                out.newLine();
                int start = mesh.getGroupStart(group);

                for (int index = start; index < start + count; index++) {
                    long quad = mesh.getQuad(index);
                    out.write(MODEL_PREFIX + Quad.modelId(quad));
                    out.newLine();
                    boolean isFluid = ModelMetadata.has(models.getMetadata(Quad.modelId(quad)), ModelMetadata.FLUID);
                    vertex = quad(out, quad, new Placed(level, isFluid, mesh.getPlacement(quad)), vertex);
                }
            }
        }
    }

    private record Placed(int offset, int corners, float bottom, float top) {
        Placed(int level, boolean isFluid, int placement) {
            this(QuadPlacement.offset(level, isFluid, placement), QuadPlacement.corners(level, isFluid, placement),
                    FacePlacement.low(FacePlacement.FLOOR, QuadPlacement.lowGapBlocks(level, placement),
                            DetailLevel.blocksPerVoxel(level)),
                    FacePlacement.high(FacePlacement.CEILING, QuadPlacement.highGapBlocks(level, placement),
                            DetailLevel.blocksPerVoxel(level)));
        }
    }

    @SuppressWarnings("EnumOrdinal")
    private static int quad(BufferedWriter out, long quad, Placed placed, int vertex) throws IOException {
        float[] origin = {
            Quad.x(quad) + QuadOffset.x(placed.offset()), Quad.y(quad) + QuadOffset.y(placed.offset()),
            Quad.z(quad) + QuadOffset.z(placed.offset())};
        int widthVoxels = Quad.widthVoxels(quad);
        int heightVoxels = Quad.heightVoxels(quad);

        if (Quad.isBlade(quad)) {
            blade(out, Quad.face(quad) - Quad.FIRST_BLADE_FACE, origin, heightVoxels, placed);
            return face(out, vertex);
        }

        Direction face = FACES[Quad.face(quad)];
        Direction.Axis normal = face.getAxis();
        boolean isPositive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        int across = PlaneAxes.width(normal).ordinal();
        int up = PlaneAxes.height(normal).ordinal();

        for (int[] step : CORNER_STEPS) {
            float[] corner = origin.clone();
            corner[normal.ordinal()] += isPositive ? 1 : 0;
            corner[across] += step[0] * widthVoxels;
            corner[up] += step[1] * heightVoxels;

            boolean isOnTop = normal == Direction.Axis.Y ? isPositive : step[1] == 1;
            float rise = normal == Direction.Axis.Y ? 1 : heightVoxels;
            corner[Y] = isOnTop ? origin[Y] + rise - 1 + placed.top() : origin[Y] + placed.bottom();
            if (isOnTop && placed.corners() != FluidCorners.FLAT) {
                corner[Y] = origin[Y] + rise - 1 + FluidCorners.heightVoxels(placed.corners(), corner[X] > origin[X],
                        corner[Z] > origin[Z]);
            }

            corner(out, corner[X], corner[Y], corner[Z]);
        }

        return face(out, vertex);
    }

    private static void blade(BufferedWriter out, int blade, float[] origin, int heightVoxels, Placed placed)
            throws IOException {
        float near = blade == 0 ? origin[X] : origin[X] + 1;
        float far = blade == 0 ? origin[X] + 1 : origin[X];
        float bottom = origin[Y] + placed.bottom();
        float top = origin[Y] + heightVoxels - 1 + placed.top();

        corner(out, near, bottom, origin[Z]);
        corner(out, far, bottom, origin[Z] + 1);
        corner(out, far, top, origin[Z] + 1);
        corner(out, near, top, origin[Z]);
    }

    private static int face(BufferedWriter out, int vertex) throws IOException {
        out.write("f " + vertex + " " + (vertex + 1) + " " + (vertex + 2) + " " + (vertex + 3));
        out.newLine();
        return vertex + CORNER_STEPS.length;
    }

    private static void corner(BufferedWriter out, float x, float y, float z) throws IOException {
        out.write("v " + x + " " + y + " " + z);
        out.newLine();
    }

    private ObjWriter() {
    }
}
