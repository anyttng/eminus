package com.eminus.compat.iris;

import com.eminus.gpu.client.Gpus;

public final class PackGpuPath {
    private PackGpuPath() {
    }

    public static boolean isContractDrawn() {
        return Gpus.isForeignOffered();
    }
}
