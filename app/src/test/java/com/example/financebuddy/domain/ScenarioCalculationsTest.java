package com.example.financebuddy.domain;

import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

public class ScenarioCalculationsTest {
    private ScenarioCalculations.Schedule schedule(String start, int weekdays, int cap) {
        ScenarioCalculations.Schedule s = new ScenarioCalculations.Schedule();
        s.start = LocalDate.parse(start); s.weekdays = weekdays; s.monthlyDays = cap; return s;
    }
    private List<LocalDate> dates(ScenarioCalculations.Schedule s, String frequency, int interval, String from, String to) {
        return ScenarioCalculations.occurrences(s, frequency, interval, LocalDate.parse(from), LocalDate.parse(to));
    }
    @Test public void workingDayExampleUsesExactlyTwentyTwoDays() {
        ScenarioCalculations.Schedule s = schedule("2026-07-01", 31, 22);
        int count = dates(s, "DAILY", 1, "2026-07-01", "2026-07-31").size();
        assertEquals(22, count);
        assertEquals(308000, ScenarioCalculations.project(14000, count));
        assertEquals(192000, ScenarioCalculations.remaining(500000, 308000));
    }
    @Test public void weekendsAreOnlyIncludedWhenSelected() {
        ScenarioCalculations.Schedule s = schedule("2026-11-01", 96, 0);
        List<LocalDate> dates = dates(s, "DAILY", 1, "2026-11-01", "2026-11-30");
        assertEquals(9, dates.size());
        for (LocalDate d : dates) assertTrue(d.getDayOfWeek().getValue() >= 6);
    }
    @Test public void customDatesReplaceWeekdaySelectionAndDeduplicate() {
        ScenarioCalculations.Schedule s = schedule("2026-11-01", 31, 0);
        s.dates.add(LocalDate.parse("2026-11-07")); s.dates.add(LocalDate.parse("2026-11-21"));
        s.dates.add(LocalDate.parse("2026-11-21"));
        assertEquals(2, dates(s, "DAILY", 1, "2026-11-01", "2026-11-30").size());
    }
    @Test public void customIntervalCountsApplicableDaysAndKeepsAnchorAcrossRanges() {
        ScenarioCalculations.Schedule s = schedule("2026-11-02", 31, 0);
        assertEquals(Arrays.asList(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-05"), LocalDate.parse("2026-11-10")), dates(s, "CUSTOM", 3, "2026-11-02", "2026-11-10"));
        assertEquals(Collections.singletonList(LocalDate.parse("2026-11-10")), dates(s, "CUSTOM", 3, "2026-11-06", "2026-11-10"));
    }
    @Test public void onceIsNotRepeatedByProjectionWindow() {
        ScenarioCalculations.Schedule s = schedule("2026-11-01", 31, 0);
        assertEquals(Collections.singletonList(LocalDate.parse("2026-11-02")), dates(s, "ONCE", 1, "2026-11-01", "2026-12-31"));
        assertTrue(dates(s, "ONCE", 1, "2026-12-01", "2026-12-31").isEmpty());
    }
    @Test public void weeklyAndMonthlyOccurOnFirstApplicableDay() {
        ScenarioCalculations.Schedule s = schedule("2026-11-01", 31, 0);
        assertEquals(5, dates(s, "WEEKLY", 1, "2026-11-01", "2026-11-30").size());
        assertEquals(Arrays.asList(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-12-01")), dates(s, "MONTHLY", 1, "2026-11-01", "2026-12-31"));
    }
    @Test public void weeklyYearBoundaryDoesNotResetOccurrenceWithinSameIsoWeek() {
        ScenarioCalculations.Schedule s = schedule("2026-12-28", 127, 0);
        assertEquals(1, dates(s, "WEEKLY", 1, "2026-12-28", "2027-01-03").size());
    }
    @Test public void leapYearAndMonthlyLimitAreCalendarBased() {
        ScenarioCalculations.Schedule s = schedule("2028-02-01", 127, 22);
        assertEquals(44, dates(s, "DAILY", 1, "2028-02-01", "2028-03-31").size());
        s.monthlyDays = 0;
        assertEquals(29, dates(s, "DAILY", 1, "2028-02-01", "2028-02-29").size());
    }
    @Test public void currencyPrecisionUsesExistingMoneyRules() {
        assertEquals(14000, FinanceMath.parseMoney("14000", "UGX"));
        assertEquals(1234, FinanceMath.parseMoney("12.34", "USD"));
        assertEquals(1234, FinanceMath.parseMoney("1.234", "KWD"));
    }
    @Test(expected = ArithmeticException.class) public void overflowIsRejected() { ScenarioCalculations.project(Long.MAX_VALUE, 2); }
    @Test(expected = IllegalArgumentException.class) public void emptyScheduleIsRejected() { dates(schedule("2026-11-01", 0, 0), "DAILY", 1, "2026-11-01", "2026-11-30"); }
    @Test(expected = IllegalArgumentException.class) public void invalidIntervalIsRejected() { dates(schedule("2026-11-01", 31, 0), "CUSTOM", 0, "2026-11-01", "2026-11-30"); }
    @Test(expected = IllegalArgumentException.class) public void reversedRangeIsRejected() { dates(schedule("2026-11-01", 31, 0), "DAILY", 1, "2026-11-30", "2026-11-01"); }
    @Test(expected = ArithmeticException.class) public void unsupportedMinorUnitPrecisionIsRejected() { FinanceMath.parseMoney("12.34", "UGX"); }

    // ---- Phase 1 regressions (D10, D17, no five-year limit) ----------------------------------------
    /** D10: a weekly item starting mid-week is counted once in any 7-day window. */
    @Test public void weeklyItemCountsOnceInSevenDayWindowCrossingTwoIsoWeeks() {
        ScenarioCalculations.Schedule s = schedule("2026-12-02", 31, 0);   // Wednesday
        assertEquals(Collections.singletonList(LocalDate.parse("2026-12-02")), dates(s, "WEEKLY", 1, "2026-12-02", "2026-12-08"));
        assertEquals(Collections.singletonList(LocalDate.parse("2026-12-09")), dates(s, "WEEKLY", 1, "2026-12-05", "2026-12-11"));
    }
    /** D17: the monthly day cap limits DAILY items only. */
    @Test public void monthlyCapDoesNotChangeWeeklyOrCustomItems() {
        ScenarioCalculations.Schedule s = schedule("2026-11-01", 127, 4);
        assertEquals(5, dates(s, "WEEKLY", 1, "2026-11-01", "2026-11-30").size());
        assertEquals(10, dates(s, "CUSTOM", 3, "2026-11-01", "2026-11-30").size());
        assertEquals(4, dates(s, "DAILY", 1, "2026-11-01", "2026-11-30").size());
        assertEquals(2, dates(s, "DAILY", 1, "2026-11-03", "2026-11-30").size());   // 1–2 Nov already used two of the four
    }
    @Test public void oldPlansProjectWithoutAFiveYearLimit() {
        ScenarioCalculations.Schedule s = schedule("2015-01-01", 127, 0);
        assertEquals(365, dates(s, "DAILY", 1, "2027-01-01", "2027-12-31").size());
        assertEquals(12, dates(s, "MONTHLY", 1, "2027-01-01", "2027-12-31").size());
        assertTrue(dates(s, "ONCE", 1, "2027-01-01", "2027-12-31").isEmpty());
    }
    @Test public void customIntervalIsStableWhenTheWindowStartsLater() {
        ScenarioCalculations.Schedule s = schedule("2026-01-05", 31, 0);
        List<LocalDate> all = dates(s, "CUSTOM", 4, "2026-01-05", "2026-12-31");
        List<LocalDate> december = dates(s, "CUSTOM", 4, "2026-12-01", "2026-12-31");
        List<LocalDate> expected = new ArrayList<>();
        for (LocalDate x : all) if (!x.isBefore(LocalDate.parse("2026-12-01"))) expected.add(x);
        assertEquals(expected, december);
    }
    @Test public void explicitDatesWeeklyKeepsSevenDaysApart() {
        ScenarioCalculations.Schedule s = schedule("2026-11-01", 31, 0);
        for (String x : new String[]{"2026-11-02", "2026-11-04", "2026-11-09", "2026-11-12", "2026-11-17"}) s.dates.add(LocalDate.parse(x));
        assertEquals(Arrays.asList(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-09"), LocalDate.parse("2026-11-17")),
                dates(s, "WEEKLY", 1, "2026-11-01", "2026-11-30"));
    }
    @Test public void monthlyRespectsPlanStartInItsFirstMonth() {
        ScenarioCalculations.Schedule s = schedule("2026-11-18", 31, 0);
        assertEquals(Arrays.asList(LocalDate.parse("2026-11-18"), LocalDate.parse("2026-12-01")), dates(s, "MONTHLY", 1, "2026-11-01", "2026-12-31"));
    }
}
