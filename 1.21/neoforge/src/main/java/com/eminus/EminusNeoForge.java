package com.eminus;

import com.eminus.client.NeoForgeSessionHooks;
import com.eminus.client.model.game.GameModels;
import com.eminus.client.model.game.NeoForgeModels;
import com.eminus.compat.sable.SablePlots;
import com.eminus.platform.NeoForgePlatform;
import com.eminus.platform.Platforms;
import com.eminus.settings.SettingsService;
import com.eminus.client.settings.SettingsScreen;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Eminus.MODID, dist = Dist.CLIENT)
public class EminusNeoForge {
    public EminusNeoForge(ModContainer modContainer) {
        Eminus.LOGGER.info("Eminus initializing");
        Platforms.set(new NeoForgePlatform(modContainer));
        SettingsService.set(SettingsService.load(Platforms.get().getConfigDir()));
        GameModels.useLoader(new NeoForgeModels());
        SablePlots.register();
        modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                (container, modListScreen) -> new SettingsScreen(modListScreen));
        NeoForgeSessionHooks.register(NeoForge.EVENT_BUS);
        NeoForgeSessionHooks.registerReload(modContainer.getEventBus());
    }
}
