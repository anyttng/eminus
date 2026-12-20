package com.eminus.compat.iris;

import com.eminus.client.gpu.Gpus;

public final class PackGpuPath {
    private PackGpuPath() {
    }

    public static boolean isContractDrawn() {
        return Gpus.isForeignOffered();
    }
}
