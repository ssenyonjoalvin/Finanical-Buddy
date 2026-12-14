package com.example.financebuddy.domain;

import java.time.LocalDate;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecurrenceEngineTest {
    private static LocalDate d(String iso) { return LocalDate.parse(iso); }

    // ---- occurrence() ----------------------------------------------------------------------------

    @Test public void kZeroIsTheAnchor() {
        for (String f : new String[]{"DAILY", "WEEKLY", "MONTHLY", "YEARLY"})
            assertEquals(f, d("2026-01-31"), RecurrenceEngine.occurrence(d("2026-01-31"), f, 0));
    }

    @Test public void dailyAndWeeklyStepEvenly() {
        assertEquals(d("2026-03-01"), RecurrenceEngine.occurrence(d("2026-02-27"), "DAILY", 2));
        assertEquals(d("2027-01-07"), RecurrenceEngine.occurrence(d("2026-12-31"), "WEEKLY", 1));
    }

    /** The drift bug: a schedule on the 31st must return to the 31st after short months. */
    @Test public void monthlyAnchorOn31stNeverDrifts() {
        String[] expected = {"2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31", "2026-06-30",
                "2026-07-31", "2026-08-31", "2026-09-30", "2026-10-31", "2026-11-30", "2026-12-31", "2027-01-31"};
        for (int k = 0; k < expected.length; k++)
            assertEquals("k=" + k, d(expected[k]), RecurrenceEngine.occurrence(d("2026-01-31"), "MONTHLY", k));
    }

    @Test public void monthlyAnchorOn30thUsesFebruaryEndInLeapYear() {
        assertEquals(d("2028-02-29"), RecurrenceEngine.occurrence(d("2028-01-30"), "MONTHLY", 1));
        assertEquals(d("2028-03-30"), RecurrenceEngine.occurrence(d("2028-01-30"), "MONTHLY", 2));
    }

    @Test public void yearlyLeapDayReturnsInLeapYears() {
        assertEquals(d("2029-02-28"), RecurrenceEngine.occurrence(d("2028-02-29"), "YEARLY", 1));
        assertEquals(d("2032-02-29"), RecurrenceEngine.occurrence(d("2028-02-29"), "YEARLY", 4));
    }

    @Test public void farFutureOccurrenceIsComputedDirectly() {
        assertEquals(d("2126-01-31"), RecurrenceEngine.occurrence(d("2026-01-31"), "MONTHLY", 1200));
    }

    @Test(expected = IllegalArgumentException.class) public void unknownFrequencyIsRejected() {
        RecurrenceEngine.occurrence(d("2026-01-31"), "FORTNIGHTLY", 1);
    }

    @Test(expected = IllegalArgumentException.class) public void negativeIndexIsRejected() {
        RecurrenceEngine.occurrence(d("2026-01-31"), "MONTHLY", -1);
    }

    // ---- nextAfter / recoverAnchor (built on occurrence) ----------------------------------------

    @Test public void nextAfterFollowsTheAnchorNotThePreviousDate() {
        LocalDate anchor = d("2026-01-31");
        assertEquals(d("2026-02-28"), RecurrenceEngine.nextAfter(anchor, "MONTHLY", d("2026-01-31")));
        assertEquals(d("2026-03-31"), RecurrenceEngine.nextAfter(anchor, "MONTHLY", d("2026-02-28")));
        assertEquals(d("2026-04-30"), RecurrenceEngine.nextAfter(anchor, "MONTHLY", d("2026-03-31")));
    }

    @Test public void nextAfterBeforeAnchorIsTheAnchor() {
        assertEquals(d("2026-05-10"), RecurrenceEngine.nextAfter(d("2026-05-10"), "WEEKLY", d("2026-01-01")));
    }

    @Test public void nextOnOrAfterIncludesTheDateItself() {
        assertEquals(d("2026-03-31"), RecurrenceEngine.nextOnOrAfter(d("2026-01-31"), "MONTHLY", d("2026-03-31")));
    }

    @Test public void driftedScheduleRecoversItsAnchorAndCorrectsNextDate() {
        LocalDate[] repaired = RecurrenceEngine.recoverAnchor(d("2026-04-28"), d("2026-01-31"), "MONTHLY");
        assertEquals(d("2026-01-31"), repaired[0]);
        assertEquals(d("2026-04-30"), repaired[1]); // same month, anchored day; March is not posted twice
    }

    @Test public void deliberateEditIsTrustedAsTheNewAnchor() {
        // Moved from the 31st to the 5th: day 5 cannot be produced by drift, so the edit wins.
        LocalDate[] repaired = RecurrenceEngine.recoverAnchor(d("2026-04-05"), d("2026-01-31"), "MONTHLY");
        assertEquals(d("2026-04-05"), repaired[0]);
        assertEquals(d("2026-04-05"), repaired[1]);
    }

    @Test public void scheduleWithoutHistoryOrNonMonthlyKeepsItsNextDate() {
        assertArrayEquals(new LocalDate[]{d("2026-04-28"), d("2026-04-28")},
                RecurrenceEngine.recoverAnchor(d("2026-04-28"), null, "MONTHLY"));
        assertArrayEquals(new LocalDate[]{d("2026-04-28"), d("2026-04-28")},
                RecurrenceEngine.recoverAnchor(d("2026-04-28"), d("2026-01-31"), "WEEKLY"));
    }

    @Test public void countBetweenIsInclusiveAndAnchored() {
        assertEquals(3, RecurrenceEngine.countBetween(d("2026-01-31"), "MONTHLY", d("2026-02-28"), d("2026-04-30")));
        assertEquals(0, RecurrenceEngine.countBetween(d("2026-01-31"), "MONTHLY", d("2026-05-01"), d("2026-05-30")));
        assertEquals(368, RecurrenceEngine.countBetween(d("2025-01-01"), "DAILY", d("2025-01-01"), d("2026-01-03")));
    }

    @Test public void anchorFallsBackToNextDateWhenNotStored() {
        assertEquals(d("2026-02-01"), RecurrenceEngine.anchorOrDefault("", d("2026-02-01")));
        assertEquals(d("2026-01-31"), RecurrenceEngine.anchorOrDefault("2026-01-31", d("2026-02-28")));
    }
}
