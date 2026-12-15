package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

/** Stage 3.6 (spec §9.4): "You planned 420,000, you spent 465,000 (+45,000). Transport ran over on 9 of 21 days." */
public class ForecastVsActualTest {
    private static final DateRange JAN = new DateRange(LocalDate.parse("2027-01-01"), LocalDate.parse("2027-01-31"));   // 21 working days
    private static WhatIf.Plan plan() {
        return new WhatIf.Plan("UGX", LocalDate.parse("2027-01-01"), 31, 0, Collections.emptyList(),
                Arrays.asList(new WhatIf.Item("t", "Taxi", "Transport", "DAILY", 1, 8_000, 10_000, 14_000),
                        new WhatIf.Item("rent", "Rent", "Housing", "MONTHLY", 1, 210_000, 210_000, 210_000)),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }

    @Test public void specExampleSentence() {
        List<ForecastVsActual.Actual> paid = new ArrayList<>();
        List<LocalDate> days = ScenarioCalculations.occurrences(plan().schedule(), "DAILY", 1, JAN.start, JAN.end);
        for (int n = 0; n < days.size(); n++) paid.add(new ForecastVsActual.Actual(days.get(n), "transport", n < 9 ? 15_000 : 10_000));
        paid.add(new ForecastVsActual.Actual(LocalDate.parse("2027-01-01"), "Housing", 210_000));
        ForecastVsActual f = ForecastVsActual.of(plan(), 1, JAN, paid);
        assertEquals(420_000, f.planned);
        assertEquals(465_000, f.actual);
        assertEquals(45_000, f.difference());
        ForecastVsActual.Line over = f.mostOver();
        assertEquals("Transport", over.category);              // matched case-insensitively, shown with the plan's name
        assertEquals(9, over.daysOver); assertEquals(21, over.plannedDays);
    }

    @Test public void onlyPassedDaysAndUnplannedCategories() {
        DateRange soFar = new DateRange(JAN.start, LocalDate.parse("2027-01-08"));   // 6 working days
        ForecastVsActual f = ForecastVsActual.of(plan(), 1, soFar, Arrays.asList(
                new ForecastVsActual.Actual(LocalDate.parse("2027-01-05"), "Gifts", 30_000),
                new ForecastVsActual.Actual(LocalDate.parse("2027-01-20"), "Transport", 99_000)));   // after the window
        assertEquals(60_000 + 210_000, f.planned);
        assertEquals(30_000, f.actual);
        ForecastVsActual.Line gifts = f.lines.get(f.lines.size() - 1);
        assertEquals("Gifts", gifts.category); assertEquals(0, gifts.plannedDays);
        assertNull(f.mostOver());
    }
}
