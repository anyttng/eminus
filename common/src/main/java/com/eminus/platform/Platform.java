package com.eminus.platform;

import java.nio.file.Path;

public interface Platform {
    boolean isClient();

    String getModVersion();

    String loaderName();

    String loaderVersion();

    Path getConfigDir();

    boolean hasEnhancedBlockLighting();
}
