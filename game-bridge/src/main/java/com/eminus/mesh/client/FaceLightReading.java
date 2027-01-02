package com.eminus.mesh.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.quad.PlaneAxes;
import com.eminus.mesh.quad.Quad;
import com.eminus.model.client.ClientBakery;
import com.eminus.session.DimensionRuntime;
import com.eminus.session.EminusInstance;
import com.eminus.session.client.ClientSession;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;

public final class FaceLightReading {
    public static final int LEVEL = 0;
    public static final int CELL_X = 1;
    public static final int CELL_Y = 2;
    public static final int CELL_Z = 3;
    public static final int UP_QUADS = 4;
    public static final int UP_BLOCK_LIT = 5;
    public static final int UP_MAX_BLOCK_LIGHT = 6;
    public static final int SIDE_QUADS = 7;
    public static final int SIDE_BLOCK_LIT = 8;
    public static final int QUADS = 9;
    public static final int SKY_LIT = 10;
    public static final int MAX_SKY_LIGHT = 11;
    public static final int FIELD_COUNT = 12;

    private static final int TIMEOUT_SECONDS = 120;

    public static @Nullable CompletableFuture<List<int[]>> start(int level, int minX, int minY, int minZ, int maxX,
            int maxY, int maxZ) {
        DimensionRuntime runtime = ClientSession.getRuntime();
        EminusInstance instance = ClientSession.getInstance();
        if (runtime == null || instance == null) {
            return null;
        }

        CellFrame frame = runtime.getFrame();
        long[] keys = CellMeshing.keys(frame, level, level, minX, minY, minZ, maxX, maxY, maxZ);
        Box box = new Box(minX, minY, minZ, maxX, maxY, maxZ);
        ClientBakery baking = ClientBakery.start(Minecraft.getInstance());

        return CellMeshing.mesh(runtime, instance, baking, keys, TIMEOUT_SECONDS)
                .thenApply(meshes -> rows(frame, keys, meshes, box))
                .whenComplete((rows, failure) -> baking.stop());
    }

    private record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean isOverlapping(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
            return fromX <= maxX && toX >= minX && fromY <= maxY && toY >= minY && fromZ <= maxZ && toZ >= minZ;
        }
    }

    private static List<int[]> rows(CellFrame frame, long[] keys, Map<Long, CellMesh> meshes, Box box) {
        List<int[]> rows = new ArrayList<>(keys.length);
        for (long key : keys) {
            rows.add(row(frame, key, CellMeshing.meshOf(meshes, key), box));
        }

        return rows;
    }

    private static int[] row(CellFrame frame, long key, CellMesh mesh, Box box) {
        int level = CellKey.level(key);
        int voxelBlocks = DetailLevel.blocksPerVoxel(level);
        int[] row = new int[FIELD_COUNT];
        row[LEVEL] = level;
        row[CELL_X] = CellKey.x(key);
        row[CELL_Y] = CellKey.y(key);
        row[CELL_Z] = CellKey.z(key);

        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.isBlade(quad)) {
                continue;
            }

            Direction face = Direction.from3DDataValue(Quad.face(quad));
            int spanX = spanVoxels(Direction.Axis.X, face.getAxis(), quad);
            int spanY = spanVoxels(Direction.Axis.Y, face.getAxis(), quad);
            int spanZ = spanVoxels(Direction.Axis.Z, face.getAxis(), quad);
            int fromX = CellFrame.blockXOf(key, Quad.x(quad));
            int fromY = frame.blockYOf(key, Quad.y(quad));
            int fromZ = CellFrame.blockZOf(key, Quad.z(quad));
            if (!box.isOverlapping(fromX, fromY, fromZ, fromX + spanX * voxelBlocks - 1,
                    fromY + spanY * voxelBlocks - 1, fromZ + spanZ * voxelBlocks - 1)) {
                continue;
            }

            int skyLight = VoxelEntry.skyLightOf(Quad.light(quad));
            row[QUADS]++;
            row[MAX_SKY_LIGHT] = Math.max(row[MAX_SKY_LIGHT], skyLight);
            if (skyLight > 0) {
                row[SKY_LIT]++;
            }

            int blockLight = VoxelEntry.blockLightOf(Quad.light(quad));
            if (face == Direction.UP) {
                row[UP_QUADS]++;
                row[UP_MAX_BLOCK_LIGHT] = Math.max(row[UP_MAX_BLOCK_LIGHT], blockLight);
                if (blockLight > 0) {
                    row[UP_BLOCK_LIT]++;
                }
            } else if (face.getAxis().isHorizontal()) {
                row[SIDE_QUADS]++;
                if (blockLight > 0) {
                    row[SIDE_BLOCK_LIT]++;
                }
            }
        }

        return row;
    }

    private static int spanVoxels(Direction.Axis axis, Direction.Axis normal, long quad) {
        if (axis == PlaneAxes.width(normal)) {
            return Quad.widthVoxels(quad);
        }

        return axis == PlaneAxes.height(normal) ? Quad.heightVoxels(quad) : 1;
    }

    private FaceLightReading() {
    }
}
