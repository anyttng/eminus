package com.eminus.gpu.client;

import java.util.OptionalLong;

import com.eminus.Eminus;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.client.opengl.OpenGlGpu;

public final class Gpus {
    private Gpus() {
    }

    public static boolean isForeignOffered() {
        return true;
    }

    public static Gpu create() {
        Gpu gpu = OpenGlGpu.create();
        Eminus.LOGGER.info("[eminus/gl] implementation text={}", gpu.getCapabilities().backend());
        return gpu;
    }

    public static OptionalLong readFreeBytes() {
        return DeviceQueries.openGlFreeBytes();
    }
}
