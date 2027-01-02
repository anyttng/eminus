package com.eminus.render.far.client;

import java.util.Objects;

import com.eminus.Eminus;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.texture.Texture;
import com.eminus.handoff.client.NearMaskPass;
import com.eminus.handoff.client.NearSectionTable;
import com.eminus.model.PackBlocks;
import com.eminus.model.client.ClientBakery;
import com.eminus.model.client.ModelPublisher;
import com.eminus.render.arena.ArenaSizing;
import com.eminus.render.arena.client.GeometryArena;
import com.eminus.render.backend.BackendSupport;
import com.eminus.render.backend.client.BackendCheck;
import com.eminus.render.far.client.pass.CompositePass;
import com.eminus.render.far.client.pass.FarFrame;
import com.eminus.render.far.client.pass.FarTarget;
import com.eminus.render.far.client.pass.IndirectCommands;
import com.eminus.render.far.client.pass.OpaquePass;
import com.eminus.render.far.client.pass.TranslucentPass;
import com.eminus.session.DimensionRuntime;
import com.eminus.session.EminusInstance;
import com.eminus.settings.Settings;

import net.minecraft.client.Minecraft;

import org.jspecify.annotations.Nullable;

public record FarStart(@Nullable FarRenderer renderer, @Nullable String refusal,
        @Nullable ArenaCeilingWatch ceilingWatch) {

    public static FarStart start(Minecraft client, Gpu gpu, EminusInstance instance,
            DimensionRuntime runtime, int levelHeightBlocks, Settings settings, long replacedArenaBytes,
            PackBlocks packBlocks) {
        gpu.assertRenderThread();

        Texture main = gpu.getMainColor();
        FarSizing sizing = FarSizing.of(client, gpu, gpu.getCapabilities().freeBytes(), replacedArenaBytes,
                runtime.getLowestStoredLevel(), settings, levelHeightBlocks);
        BackendSupport support = BackendCheck.run(gpu, sizing.arenaBytes());
        GeometryArena arena = GeometryArena.create(gpu, support, sizing.arenaBytes(), sizing.sparse());
        if (arena == null) {
            gpu.close();
            return new FarStart(null, support.getReason(), sizing.arenaBytes() == ArenaSizing.REFUSED
                    ? sizing.ceilingWatch(ArenaSizing.REFUSED) : null);
        }

        ClientBakery baking = ClientBakery.start(client, packBlocks);
        NearMaskPass mask = NearMaskPass.create(gpu, FarTarget.COLOR_FORMAT, support.depth(),
                CompositePass.DEPTH_BIAS);
        OpaquePass opaque = OpaquePass.create(gpu, support.depth(), baking.variantDraw());
        TranslucentPass translucent = TranslucentPass.create(gpu, support.depth(), baking.variantDraw());
        CompositePass composite = CompositePass.create(gpu, support.depth());
        FarOverlays overlays = FarOverlays.create(gpu, support.depth());
        String refusal = FarPrograms.refusal(mask, opaque, translucent, composite, overlays);
        if (refusal != null) {
            return refused(refusal, gpu, arena, baking, mask, composite, overlays);
        }

        FarRenderer renderer = new FarRenderer(gpu, support.depth(), runtime, baking,
                ModelPublisher.start(gpu, baking.bakery(), FarRenderer.atlasFirstMip(settings.lodQuality())), arena,
                FarTarget.create(gpu, Objects.requireNonNull(support.depthFormat(), "an accepted backend names one"),
                        main.getWidthTexels(), main.getHeightTexels()), FarFrame.create(gpu),
                mask, NearSectionTable.create(gpu), opaque, translucent, composite, overlays,
                IndirectCommands.create(gpu, IndirectCommands.START_COMMANDS), levelHeightBlocks, sizing.nodeCapacity(),
                sizing.ceilingWatch(sizing.arenaBytes()));
        FarRenderer.wire(renderer, client, runtime, instance, baking);
        return started(renderer);
    }

    static FarStart started(FarRenderer renderer) {
        return new FarStart(renderer, null, null);
    }

    static FarStart refused(String refusal) {
        return new FarStart(null, refusal, null);
    }

    private static FarStart refused(String refusal, Gpu gpu, GeometryArena arena, ClientBakery baking,
            NearMaskPass mask, CompositePass composite, FarOverlays overlays) {
        Eminus.LOGGER.warn("Renderer disabled: {}", refusal);
        baking.stop();
        overlays.close();
        composite.close();
        mask.close();
        arena.close();
        gpu.close();
        return refused(refusal);
    }
}
