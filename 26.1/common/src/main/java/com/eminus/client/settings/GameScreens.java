package com.eminus.client.settings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class GameScreens {
    private static final String APPLY_CHANGES_KEY = "gui.eminus.settings.apply_changes";
    static final Component APPLY_CHANGES = Component.translatable(APPLY_CHANGES_KEY);

    public static void open(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    private GameScreens() {
    }
}
