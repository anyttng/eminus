package com.eminus.render.arena;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ArenaPressureTest {
    private static final int SEGMENTS = 1000;
    private static final int HIGH = 850;
    private static final int BETWEEN = 800;
    private static final int LOW = 750;
    private static final int BELOW_LOW = 749;

    private final ArenaPressure pressure = new ArenaPressure();

    @Test
    void theHighWaterMarkStartsTheHold() {
        pressure.tryUpdate(HIGH - 1, SEGMENTS, false);
        assertFalse(pressure.isHolding());

        pressure.tryUpdate(HIGH, SEGMENTS, false);
        assertTrue(pressure.isHolding());
    }

    @Test
    void aRefusalStartsTheHoldBelowTheMark() {
        pressure.tryUpdate(BETWEEN, SEGMENTS, true);

        assertTrue(pressure.isHolding());
    }

    @Test
    void theHoldLastsUntilTheArenaFallsBelowTheLowWaterMark() {
        pressure.tryUpdate(HIGH, SEGMENTS, false);

        pressure.tryUpdate(BETWEEN, SEGMENTS, false);
        assertTrue(pressure.isHolding());

        pressure.tryUpdate(LOW, SEGMENTS, false);
        assertTrue(pressure.isHolding());

        pressure.tryUpdate(BELOW_LOW, SEGMENTS, false);
        assertFalse(pressure.isHolding());
    }

    @Test
    void betweenTheMarksAnArenaThatWasNotHoldingStaysFree() {
        pressure.tryUpdate(BETWEEN, SEGMENTS, false);

        assertFalse(pressure.isHolding());
    }

    @Test
    void theLowWaterMarkIsPastFromItsOwnSegmentWithoutAHold() {
        pressure.tryUpdate(BELOW_LOW, SEGMENTS, false);
        assertFalse(pressure.isPastLowWater());

        pressure.tryUpdate(LOW, SEGMENTS, false);
        assertTrue(pressure.isPastLowWater());
        assertFalse(pressure.isHolding());
    }

    @Test
    void onlyTheUpdateThatStartsTheHoldReportsIt() {
        assertFalse(pressure.tryUpdate(HIGH - 1, SEGMENTS, false));

        assertTrue(pressure.tryUpdate(HIGH, SEGMENTS, false));
        assertFalse(pressure.tryUpdate(HIGH, SEGMENTS, false));
        assertFalse(pressure.tryUpdate(BETWEEN, SEGMENTS, false));
    }

    @Test
    void aHoldStartedAgainAfterTheArenaFreedUpReportsItAgain() {
        pressure.tryUpdate(HIGH, SEGMENTS, false);
        pressure.tryUpdate(BELOW_LOW, SEGMENTS, false);

        assertTrue(pressure.tryUpdate(HIGH, SEGMENTS, false));
    }
}
