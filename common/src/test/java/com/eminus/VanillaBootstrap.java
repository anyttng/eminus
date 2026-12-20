package com.eminus;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

public final class VanillaBootstrap {
    private static boolean isDone;

    public static synchronized void ensure() {
        if (isDone) {
            return;
        }

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        isDone = true;
    }

    private VanillaBootstrap() {
    }
}
