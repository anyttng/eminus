package com.eminus.client.gpu;

import java.util.OptionalLong;

import com.eminus.Eminus;
import com.eminus.client.gpu.game.GameGpu;
import com.eminus.client.gpu.opengl.OpenGlGpu;
import com.eminus.gpu.Gpu;

public final class Gpus {
    public static final String IMPLEMENTATION_PROPERTY = "eminus.gpu";
    public static final String GAME_IMPLEMENTATION = "game";

    private Gpus() {
    }

    public static boolean isForeignOffered() {
        return DeviceQueries.OPENGL.equals(GameGpu.backendName()) && !isGameImplementationForced();
    }

    public static Gpu create() {
        Gpu gpu = isForeignOffered() ? OpenGlGpu.create() : GameGpu.create();
        Eminus.LOGGER.info("[eminus/gl] implementation backend={} forced={} text={}", GameGpu.backendName(),
                isGameImplementationForced(), gpu.getCapabilities().backend());
        return gpu;
    }

    public static OptionalLong readFreeBytes() {
        return isForeignOffered() ? DeviceQueries.openGlFreeBytes() : GameGpu.readDeviceFreeBytes();
    }

    private static boolean isGameImplementationForced() {
        return GAME_IMPLEMENTATION.equals(System.getProperty(IMPLEMENTATION_PROPERTY));
    }
}
