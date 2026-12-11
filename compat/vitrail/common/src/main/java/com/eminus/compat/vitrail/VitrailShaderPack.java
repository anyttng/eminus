package com.eminus.compat.vitrail;

import com.eminus.compat.vitrail.mixin.PackChainInvoker;

public final class VitrailShaderPack {
    private static final boolean IS_VITRAIL_PRESENT = VitrailMixinPlugin.isVitrailPresent();

    public static boolean isInUse() {
        return IS_VITRAIL_PRESENT && Chain.isDrawingPack();
    }

    // Holds the only reference to Vitrail's classes, so this class loads without Vitrail installed.
    private static final class Chain {
        static boolean isDrawingPack() {
            return PackChainInvoker.eminus$drawingPack();
        }
    }

    private VitrailShaderPack() {
    }
}
