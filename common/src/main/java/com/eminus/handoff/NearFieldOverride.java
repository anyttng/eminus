package com.eminus.handoff;

public final class NearFieldOverride {
    private static boolean isApplied;

    public static void apply() {
        isApplied = true;
    }

    public static void skip() {
        isApplied = false;
    }

    // The last extract's decision, because work inside the next extract runs before the override is written again.
    public static boolean isApplied() {
        return isApplied;
    }

    private NearFieldOverride() {
    }
}
