package com.eminus.client.settings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class GameScreens {
    static final Component APPLY_CHANGES = Component.translatable("menu.multiplayerOptions.applyChanges");

    public static void open(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }

    private GameScreens() {
    }
}
