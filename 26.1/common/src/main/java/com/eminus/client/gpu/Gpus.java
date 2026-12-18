package com.eminus.client.gpu;

import java.util.OptionalLong;

import com.eminus.Eminus;
import com.eminus.client.gpu.opengl.OpenGlGpu;
import com.eminus.gpu.Gpu;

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
