package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import org.junit.Test;
import java.time.LocalDate;
import static org.junit.Assert.*;

public class WindowsTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static void range(String start, String end, DateRange r) {
        assertEquals(d(start), r.start); assertEquals(d(end), r.end);
    }

    @Test public void calendarMonthIsWholeMonthIncludingLeapDay() {
        range("2028-02-01", "2028-02-29", Windows.calendarMonth(d("2028-02-10")));
        range("2027-02-01", "2027-02-28", Windows.calendarMonth(d("2027-02-28")));
    }
    @Test public void isoWeekRunsMondayToSundayAcrossTheYearEnd() {
        // 2026 has ISO week 53: Monday 28 Dec 2026 to Sunday 3 Jan 2027.
        range("2026-12-28", "2027-01-03", Windows.isoWeek(d("2026-12-31")));
        range("2026-12-28", "2027-01-03", Windows.isoWeek(d("2027-01-03")));
        range("2027-01-04", "2027-01-10", Windows.isoWeek(d("2027-01-04")));
    }
    @Test public void next7DaysAndNext12MonthsStartToday() {
        range("2026-12-14", "2026-12-20", Windows.next7Days(d("2026-12-14")));
        range("2026-01-31", "2027-01-30", Windows.next12Months(d("2026-01-31")));
        range("2028-02-29", "2029-02-27", Windows.next12Months(d("2028-02-29")));
    }
    @Test public void calendarYear() { range("2027-01-01", "2027-12-31", Windows.calendarYear(d("2027-06-15"))); }
    @Test public void monthSplitsIntoPassedAndRemaining() {
        assertFalse(Windows.monthPassed(d("2026-12-01")).isPresent());
        range("2026-12-01", "2026-12-13", Windows.monthPassed(d("2026-12-14")).get());
        range("2026-12-14", "2026-12-31", Windows.monthRemaining(d("2026-12-14")));
        range("2026-12-31", "2026-12-31", Windows.monthRemaining(d("2026-12-31")));
    }
    @Test public void windowsByName() {
        range("2026-12-01", "2026-12-31", Windows.of(Windows.MONTH, d("2026-12-14")));
        range("2026-12-14", "2027-12-13", Windows.of(Windows.NEXT_12_MONTHS, d("2026-12-14")));
    }
}
