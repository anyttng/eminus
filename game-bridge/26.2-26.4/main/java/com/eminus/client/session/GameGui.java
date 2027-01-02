package com.eminus.client.session;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

final class GameGui {
    static boolean hasScreen(Minecraft minecraft) {
        return minecraft.gui.screen() != null;
    }

    static void addSystemMessage(Minecraft minecraft, Component message) {
        minecraft.gui.hud.getChat().addClientSystemMessage(message);
    }

    private GameGui() {
    }
}
