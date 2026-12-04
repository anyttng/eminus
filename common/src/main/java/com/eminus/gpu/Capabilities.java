package com.eminus.gpu;

import java.util.OptionalLong;

public record Capabilities(
        String backend,
        boolean isDepthZeroToOne,
        boolean isDepthReversed,
        boolean isLightmapHalfTexel,
        boolean canDrawIndirect,
        boolean canMultiDrawIndirect,
        boolean hasDrawParameters,
        boolean canMapPersistently,
        long maxAllocationBytes,
        OptionalLong texelElements,
        OptionalLong freeBytes) {
}
