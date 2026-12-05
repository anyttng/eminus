package com.eminus.client.session;

import com.eminus.session.DimensionRuntime;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

final class StoreUpgradeNotice {
    private static final String MESSAGE_KEY = "chat.eminus.lod_version_changed";

    private static boolean isPending;
    private static boolean isNoticed;

    private StoreUpgradeNotice() {
    }

    static void opened(DimensionRuntime runtime) {
        if (runtime.isStoreUpgraded() && !isNoticed) {
            isNoticed = true;
            isPending = true;
        }
    }

    static void post(Minecraft minecraft) {
        if (!isPending || minecraft.player == null || GameGui.hasScreen(minecraft)) {
            return;
        }

        isPending = false;
        GameGui.addSystemMessage(minecraft, ChatPrefix.prefixed(Component.translatable(MESSAGE_KEY)));
    }

    static void forget() {
        isPending = false;
        isNoticed = false;
    }
}
