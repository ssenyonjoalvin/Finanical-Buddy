package com.example.financebuddy.ui.common;

import static org.junit.Assert.*;

import java.time.LocalDate;
import java.util.Locale;
import org.junit.*;

public class DatesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    private Locale before;
    @Before public void english() { before = Locale.getDefault(); Locale.setDefault(Locale.US); }
    @After public void restore() { Locale.setDefault(before); }

    @Test public void theYearShowsOnlyWhenItIsNeeded() {
        assertEquals("1 Dec", Dates.day("2026-12-01", TODAY));
        assertEquals("14 Jan", Dates.day("2027-01-14", TODAY));          // three weeks away: no doubt which January
        assertEquals("31 Dec 2028", Dates.day("2028-12-31", TODAY));
        assertEquals("14 Jan 2025", Dates.day("2025-01-14", TODAY));
        assertEquals("not a date", Dates.day("not a date", TODAY));   // an old bad record is shown, never a crash
    }
    @Test public void ranges() {
        assertEquals("1 – 26 Dec", Dates.range(LocalDate.of(2026, 12, 1), TODAY, TODAY));
        assertEquals("28 Nov – 26 Dec", Dates.range(LocalDate.of(2026, 11, 28), TODAY, TODAY));
        assertEquals("28 Dec 2025 – 3 Jan", Dates.range(LocalDate.of(2025, 12, 28), LocalDate.of(2026, 1, 3), TODAY));
    }
    /** What a date field shows must read back as the same date, or saving would change or reject it. */
    @Test public void fieldTextReadsBackAndIsoStillWorks() {
        for (int m = 1; m <= 12; m++) { LocalDate d = LocalDate.of(2027, m, 28); assertEquals(d, Dates.parse(Dates.field(d))); }
        assertEquals(TODAY, Dates.parse("2026-12-26"));
    }
    @Test public void typeScaleAndCodes() {
        assertEquals(12, Ui.type(11)); assertEquals(14, Ui.type(13)); assertEquals(16, Ui.type(15)); assertEquals(20, Ui.type(18)); assertEquals(24, Ui.type(26)); assertEquals(32, Ui.type(30));
        assertEquals("Spending summary", Ui.label("SPENDING_SUMMARY"));
        assertEquals("SACCO", Ui.label("SACCO"));
    }
}
