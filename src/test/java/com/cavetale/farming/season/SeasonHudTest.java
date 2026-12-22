package com.cavetale.farming.season;

import java.time.Duration;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class SeasonHudTest {
    @Test
    public void daysUntilOneDayIsLeftThenHours() {
        assertEquals("3 days", SeasonHud.remaining(Duration.ofHours(49)));
        assertEquals("2 days", SeasonHud.remaining(Duration.ofHours(48)));
        assertEquals("2 days", SeasonHud.remaining(Duration.ofHours(24).plusMinutes(1)));
        assertEquals("24 hours", SeasonHud.remaining(Duration.ofHours(24)));
        assertEquals("2 hours", SeasonHud.remaining(Duration.ofMinutes(61)));
        assertEquals("1 hour", SeasonHud.remaining(Duration.ofMinutes(30)));
        assertEquals("1 hour", SeasonHud.remaining(Duration.ZERO));
    }
}
