package com.eminus.mesh.output;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.eminus.cell.CellKey;
import com.eminus.mesh.placement.FacePlacement;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.model.ModelSource;
import com.eminus.model.baked.BakedModel;

import net.minecraft.core.Direction;

public final class ObjWriter {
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

    public static void write(CellMesh mesh, ModelSource source, Path file) throws IOException {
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
                    vertex = quad(out, quad, level, mesh.getPlacement(quad), source.getModel(Quad.modelId(quad)),
                            vertex);
                }
            }
        }
    }

    private static int quad(BufferedWriter out, long quad, int level, int placement, BakedModel model, int vertex)
            throws IOException {
        for (int[] step : CORNER_STEPS) {
            float[] corner = FacePlacement.corner(quad, level, placement, model, step[0], step[1]);
            out.write("v " + corner[X] + " " + corner[Y] + " " + corner[Z]);
            out.newLine();
        }

        out.write("f " + vertex + " " + (vertex + 1) + " " + (vertex + 2) + " " + (vertex + 3));
        out.newLine();
        return vertex + CORNER_STEPS.length;
    }

    private ObjWriter() {
    }
}
