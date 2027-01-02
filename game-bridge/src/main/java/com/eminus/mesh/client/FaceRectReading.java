package com.eminus.mesh.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.eminus.cell.CellFrame;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.placement.FaceRect;
import com.eminus.mesh.quad.PlaneAxes;
import com.eminus.mesh.quad.Quad;
import com.eminus.model.ModelSource;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.client.ClientBakery;
import com.eminus.session.DimensionRuntime;
import com.eminus.session.EminusInstance;
import com.eminus.session.client.ClientSession;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;

public final class FaceRectReading {
    public static final int MIN_X = 0;
    public static final int MIN_Y = 1;
    public static final int MIN_Z = 2;
    public static final int MAX_X = 3;
    public static final int MAX_Y = 4;
    public static final int MAX_Z = 5;
    public static final int EXACT = 6;
    public static final int SOLID = 7;
    public static final int LENGTH = 8;

    private static final int TIMEOUT_SECONDS = 60;
    private static final double YES = 1.0;
    private static final double NO = 0.0;

    public static @Nullable CompletableFuture<List<double[]>> start(int level, int blockX, int blockY, int blockZ) {
        DimensionRuntime runtime = ClientSession.getRuntime();
        EminusInstance instance = ClientSession.getInstance();
        if (runtime == null || instance == null) {
            return null;
        }

        long key = runtime.getFrame().keyAt(level, blockX, blockY, blockZ);
        ClientBakery baking = ClientBakery.start(Minecraft.getInstance());
        return CellMeshing.mesh(runtime, instance, baking, new long[] {key}, TIMEOUT_SECONDS)
                .thenApply(meshes -> rows(CellMeshing.meshOf(meshes, key), baking.bakery(), runtime.getFrame()))
                .whenComplete((rows, failure) -> baking.stop());
    }

    private static List<double[]> rows(CellMesh mesh, ModelSource source, CellFrame frame) {
        List<double[]> rows = new ArrayList<>(mesh.getQuadCount());
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            BakedModel model = source.getModel(Quad.modelId(quad));
            FaceRect rect = model == null ? null : FaceRect.of(quad, mesh.getPlacement(quad), mesh.key(), frame,
                    model);
            if (rect != null) {
                rows.add(row(rect));
            }
        }

        return rows;
    }

    @SuppressWarnings("EnumOrdinal")
    private static double[] row(FaceRect rect) {
        double[] row = new double[LENGTH];
        for (Direction.Axis axis : Direction.Axis.values()) {
            row[MIN_X + axis.ordinal()] = blockFrom(rect, axis);
            row[MAX_X + axis.ordinal()] = blockTo(rect, axis);
        }
        row[EXACT] = rect.isExact() ? YES : NO;
        row[SOLID] = rect.isSolid() ? YES : NO;
        return row;
    }

    private static double blockFrom(FaceRect rect, Direction.Axis axis) {
        if (axis == rect.normal()) {
            return rect.blockPlane();
        }
        return axis == PlaneAxes.width(rect.normal()) ? rect.blockWidthFrom() : rect.blockHeightFrom();
    }

    private static double blockTo(FaceRect rect, Direction.Axis axis) {
        if (axis == rect.normal()) {
            return rect.blockPlane();
        }
        return axis == PlaneAxes.width(rect.normal()) ? rect.blockWidthTo() : rect.blockHeightTo();
    }

    private FaceRectReading() {
    }
}
