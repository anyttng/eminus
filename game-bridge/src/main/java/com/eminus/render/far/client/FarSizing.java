package com.eminus.render.far.client;

import java.util.OptionalLong;

import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Sparse;
import com.eminus.mesh.client.MeshWiring;
import com.eminus.render.arena.ArenaSizing;
import com.eminus.render.far.client.pass.FarProjection;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.settings.Settings;

import net.minecraft.client.Minecraft;

import org.jspecify.annotations.Nullable;

record FarSizing(long arenaBytes, long wantedBytes, @Nullable Sparse sparse, int nodeCapacity, Capabilities device) {
    static FarSizing of(Minecraft client, Gpu gpu, OptionalLong freeBytes, long replacedArenaBytes, int lowestLevel,
            Settings settings, int levelHeightBlocks) {
        Capabilities device = gpu.getCapabilities();
        long ceiling = ArenaBudget.ceiling(device, freeBytes, replacedArenaBytes);
        ArenaBudget.logCeiling(ceiling, device, freeBytes, replacedArenaBytes);
        float focal = FarProjection.focalPixels(client.options.fov().get(), gpu.getMainColor().getHeightTexels());
        int subdivisionPixels = settings.detailDistance().getSubdivisionPixels();
        @Nullable Sparse sparse = ArenaBudget.sparse(gpu);
        long wanted = ArenaSizing.wanted(settings.farRenderCells(), subdivisionPixels, focal, lowestLevel,
                MeshWiring.occlusion(settings.lodQuality().cornerOcclusion()));
        ArenaBudget.logBounds(wanted, ceiling, sparse);

        return new FarSizing(ArenaBudget.bytes(wanted, ceiling, sparse), wanted, sparse,
                NodeTable.capacity(lowestLevel, focal, subdivisionPixels, settings.farRenderCells(), levelHeightBlocks),
                device);
    }

    @Nullable ArenaCeilingWatch ceilingWatch(long heldArenaBytes) {
        return ArenaCeilingWatch.of(device, wantedBytes, sparse, heldArenaBytes);
    }
}
