package com.eminus.mesh.client;

import com.eminus.compat.sodium.SodiumMixinPlugin;
import com.eminus.mesh.MeshListener;
import com.eminus.mesh.MeshService;
import com.eminus.mesh.model.BakeryModels;
import com.eminus.mesh.model.BakeryTints;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.occlusion.CornerRule;
import com.eminus.mesh.occlusion.MeshOcclusion;
import com.eminus.mesh.pass.MeshBlades;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.model.ModelIndex;
import com.eminus.model.client.ClientBakery;
import com.eminus.platform.Platforms;
import com.eminus.session.DimensionRuntime;
import com.eminus.session.EminusInstance;
import com.eminus.settings.SettingsService;
import com.eminus.settings.lod.CornerOcclusion;
import com.eminus.settings.lod.GrassAndFlowers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class MeshWiring {
    public static MeshService service(Minecraft client, DimensionRuntime runtime, EminusInstance instance,
            ClientBakery baking, MeshListener listener) {
        return new MeshService(instance.build(), runtime.getCells(), runtime.getCoverage(), runtime.getFrame(),
                models(runtime, baking), new BakeryTints(baking.colors(), runtime.getBiomes()),
                client.options.biomeBlendRadius().get(), baking.opacity(runtime.getStates()),
                occlusion(SettingsService.get().getSettings().lodQuality().cornerOcclusion()),
                blades(baking.grassAndFlowers()), light(client), listener, EminusInstance.URGENT_BUILD_WEIGHT);
    }

    public static MeshBlades blades(GrassAndFlowers grassAndFlowers) {
        return grassAndFlowers == GrassAndFlowers.SIMPLIFIED ? MeshBlades.ONE : MeshBlades.BOTH;
    }

    public static QuadLight light(Minecraft client) {
        ClientLevel level = client.level;
        return QuadLight.in(level == null || level.dimensionType().hasSkyLight());
    }

    public static MeshModels models(DimensionRuntime runtime, ClientBakery baking) {
        return new BakeryModels(new ModelIndex(runtime.getStates(), baking.bakery()), baking.bakery());
    }

    public static MeshOcclusion occlusion(CornerOcclusion occlusion) {
        MeshOcclusion levels = switch (occlusion) {
            case EVERY_LEVEL -> MeshOcclusion.EVERY_LEVEL;
            case FINEST_LEVEL -> MeshOcclusion.FINEST_LEVEL;
            case OFF -> MeshOcclusion.NONE;
        };
        return levels.withRule(cornerRule()).withWater(SodiumMixinPlugin.isSodiumPresent());
    }

    public static CornerRule cornerRule() {
        return SodiumMixinPlugin.isSodiumPresent() || Platforms.get().hasEnhancedBlockLighting()
                ? CornerRule.OWN_SIDE
                : CornerRule.VANILLA;
    }

    private MeshWiring() {
    }
}
