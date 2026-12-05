package com.eminus.ingest;

import net.minecraft.resources.ResourceKey;

public final class ResourceKeyIds {
    public static String toText(ResourceKey<?> key) {
        return key.identifier().toString();
    }

    private ResourceKeyIds() {
    }
}
