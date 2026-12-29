package com.cavetale.farming;

import java.time.Duration;
import java.time.Instant;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class PlanterNoteTest {
    @Test
    public void timesAreInWords() {
        assertEquals("just now", PlanterNote.ago(Duration.ofSeconds(-5)));
        assertEquals("just now", PlanterNote.ago(Duration.ofSeconds(59)));
        assertEquals("1 minute ago", PlanterNote.ago(Duration.ofSeconds(119)));
        assertEquals("23 hours ago", PlanterNote.ago(Duration.ofMinutes(24 * 60 - 1)));
        assertEquals("1 day ago", PlanterNote.ago(Duration.ofHours(47)));
        assertEquals("12 days ago", PlanterNote.ago(Duration.ofDays(12)));
    }

    @Test
    public void olderPlantsHaveNoNote() {
        assertNull(PlanterNote.of(FarmingTestData.tag(), Instant.now()));
    }
}
