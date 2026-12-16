package com.personal.weartracker.watch;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class WatchVibrationTest {
    private static final long INTERVAL = 60_000;

    @Test public void onTimePulseAdvancesOneSlot() {
        assertEquals(120_000, WatchVibration.nextAfter(60_000, 60_000, INTERVAL));
    }

    @Test public void latePulseSkipsMissedSlotsWithoutDrifting() {
        assertEquals(240_000, WatchVibration.nextAfter(60_000, 215_000, INTERVAL));
    }

    @Test public void pulseAtLaterBoundarySchedulesStrictlyInTheFuture() {
        assertEquals(240_000, WatchVibration.nextAfter(60_000, 180_000, INTERVAL));
    }
}
