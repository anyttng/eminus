package com.eminus.client.render.far;

import java.util.OptionalLong;

import com.eminus.client.mesh.MeshWiring;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Sparse;
import com.eminus.render.arena.ArenaSizing;
import com.eminus.render.tree.NodeTable;
import com.eminus.settings.Settings;

import net.minecraft.client.Minecraft;

import org.jspecify.annotations.Nullable;

record FarSizing(long arenaBytes, @Nullable Sparse sparse, int nodeCapacity) {
    static FarSizing of(Minecraft client, Gpu gpu, OptionalLong freeBytes, long replacedArenaBytes, int lowestLevel,
            Settings settings, int levelHeightBlocks) {
        long ceiling = ArenaBudget.ceiling(gpu.getCapabilities(), freeBytes, replacedArenaBytes);
        float focal = FarProjection.focalPixels(client.options.fov().get(), gpu.getMainColor().getHeightTexels());
        int subdivisionPixels = settings.detailDistance().getSubdivisionPixels();
        @Nullable Sparse sparse = ArenaBudget.sparse(gpu);
        long bytes = ArenaBudget.bytes(ArenaSizing.wanted(settings.farRenderCells(), subdivisionPixels, focal,
                lowestLevel, MeshWiring.occlusion(settings.lodQuality().cornerOcclusion())), ceiling, sparse);

        return new FarSizing(bytes, sparse, NodeTable.capacity(lowestLevel, focal, subdivisionPixels,
                settings.farRenderCells(), levelHeightBlocks));
    }
}
