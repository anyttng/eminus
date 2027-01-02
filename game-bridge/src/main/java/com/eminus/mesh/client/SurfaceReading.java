package com.eminus.mesh.client;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.placement.FacePlacement;
import com.eminus.mesh.placement.QuadPlacement;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.model.ModelBakery;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.client.ClientBakery;
import com.eminus.session.DimensionRuntime;
import com.eminus.session.EminusInstance;
import com.eminus.session.client.ClientSession;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;

public final class SurfaceReading {
    public static final float NO_SURFACE = Float.NaN;

    private static final int TIMEOUT_SECONDS = 300;
    private static final int UP = Direction.UP.get3DDataValue();

    public static @Nullable CompletableFuture<float[][]> start(int minX, int minZ, int sideBlocks, int minY, int maxY) {
        DimensionRuntime runtime = ClientSession.getRuntime();
        EminusInstance instance = ClientSession.getInstance();
        if (runtime == null || instance == null) {
            return null;
        }

        CellFrame frame = runtime.getFrame();
        long[] keys = CellMeshing.keys(frame, DetailLevel.MIN, DetailLevel.MAX, minX, minY, minZ, minX + sideBlocks - 1, maxY,
                minZ + sideBlocks - 1);
        ClientBakery baking = ClientBakery.start(Minecraft.getInstance());

        return CellMeshing.mesh(runtime, instance, baking, keys, TIMEOUT_SECONDS)
                .thenApply(meshes -> tops(frame, baking.bakery(), meshes, minX, minZ, sideBlocks))
                .whenComplete((tops, failure) -> baking.stop());
    }

    private static float[][] tops(CellFrame frame, ModelBakery bakery, Map<Long, CellMesh> meshes, int minX, int minZ,
            int sideBlocks) {
        float[][] tops = new float[DetailLevel.COUNT][sideBlocks * sideBlocks];
        for (float[] level : tops) {
            Arrays.fill(level, NO_SURFACE);
        }

        for (CellMesh mesh : meshes.values()) {
            long key = mesh.key();
            int level = CellKey.level(key);
            int voxelBlocks = DetailLevel.blocksPerVoxel(level);

            for (int index = 0; index < mesh.getQuadCount(); index++) {
                long quad = mesh.getQuad(index);
                if (Quad.face(quad) != UP) {
                    continue;
                }

                float top = frame.blockYOf(key, Quad.y(quad)) + upFaceHeightBlocks(mesh, quad, bakery, level);
                int fromX = CellFrame.blockXOf(key, Quad.x(quad));
                int fromZ = CellFrame.blockZOf(key, Quad.z(quad));
                int toX = fromX + Quad.widthVoxels(quad) * voxelBlocks;
                int toZ = fromZ + Quad.heightVoxels(quad) * voxelBlocks;

                for (int x = Math.max(fromX, minX); x < Math.min(toX, minX + sideBlocks); x++) {
                    for (int z = Math.max(fromZ, minZ); z < Math.min(toZ, minZ + sideBlocks); z++) {
                        int column = (x - minX) * sideBlocks + (z - minZ);
                        tops[level][column] = higher(tops[level][column], top);
                    }
                }
            }
        }

        return tops;
    }

    private static float higher(float known, float top) {
        return Float.isNaN(known) || top > known ? top : known;
    }

    private static float upFaceHeightBlocks(CellMesh mesh, long quad, ModelBakery bakery, int level) {
        BakedModel model = bakery.getModel(Quad.modelId(quad));
        float[] bounds = model.bounds();
        int placement = mesh.getPlacement(quad);
        int voxelBlocks = DetailLevel.blocksPerVoxel(level);
        int highGapBlocks = QuadPlacement.highGapBlocks(level, placement);

        if (ModelMetadata.has(model.metadata(), ModelMetadata.FLUID)) {
            float surface = fluidTop(QuadPlacement.corners(level, true, placement), bounds[BakedModel.MAX_Y]);
            return FacePlacement.high(surface, highGapBlocks, voxelBlocks) * voxelBlocks;
        }

        float widthFrom = bounds[BakedModel.MIN_X];
        float widthTo = Quad.widthVoxels(quad) - 1 + bounds[BakedModel.MAX_X];
        float heightFrom = bounds[BakedModel.MIN_Z];
        float heightTo = Quad.heightVoxels(quad) - 1 + bounds[BakedModel.MAX_Z];
        float alongWidth = model.getSlopeAlongWidth(UP);
        float alongHeight = model.getSlopeAlongHeight(UP);
        float insetVoxels = model.insets()[UP]
                + Math.min(alongWidth * widthFrom, alongWidth * widthTo)
                + Math.min(alongHeight * heightFrom, alongHeight * heightTo);

        return FacePlacement.high(FacePlacement.CEILING - insetVoxels, highGapBlocks, voxelBlocks) * voxelBlocks
                + QuadOffset.y(QuadPlacement.offset(level, false, placement));
    }

    private static float fluidTop(int corners, float flatHeightVoxels) {
        if (corners == FluidCorners.FLAT) {
            return Math.round(flatHeightVoxels * FluidCorners.STEPS) / (float) FluidCorners.STEPS;
        }

        int highest = Math.max(Math.max(FluidCorners.northWest(corners), FluidCorners.northEast(corners)),
                Math.max(FluidCorners.southWest(corners), FluidCorners.southEast(corners)));
        return highest / (float) FluidCorners.STEPS;
    }

    private SurfaceReading() {
    }
}
