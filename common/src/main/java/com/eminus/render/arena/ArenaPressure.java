package com.eminus.render.arena;

public final class ArenaPressure {
    public static final int HIGH_WATER_PERCENT = 85;
    public static final int LOW_WATER_PERCENT = 75;

    private static final int WHOLE_PERCENT = 100;

    private boolean isHolding;
    private boolean isPastLowWater;

    public boolean isHolding() {
        return isHolding;
    }

    public boolean isPastLowWater() {
        return isPastLowWater;
    }

    public boolean tryUpdate(int usedSegments, int segmentCount, boolean hasRefused) {
        boolean wasHolding = isHolding;
        long usedPercentOfSegments = (long) usedSegments * WHOLE_PERCENT;
        isPastLowWater = usedPercentOfSegments >= (long) segmentCount * LOW_WATER_PERCENT;
        if (hasRefused || usedPercentOfSegments >= (long) segmentCount * HIGH_WATER_PERCENT) {
            isHolding = true;
        } else if (usedPercentOfSegments < (long) segmentCount * LOW_WATER_PERCENT) {
            isHolding = false;
        }

        return isHolding && !wasHolding;
    }
}
