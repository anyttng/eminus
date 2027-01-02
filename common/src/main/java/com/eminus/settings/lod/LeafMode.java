package com.eminus.settings.lod;

public enum LeafMode {
    SEE_THROUGH,
    OPAQUE;

    public boolean isSeeThrough() {
        return this == SEE_THROUGH;
    }

    public static LeafMode of(boolean isSeeThrough) {
        return isSeeThrough ? SEE_THROUGH : OPAQUE;
    }
}
