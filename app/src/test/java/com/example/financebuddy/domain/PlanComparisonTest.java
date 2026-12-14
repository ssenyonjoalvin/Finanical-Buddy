package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

/** Stage 3.4 (R1.5): spec §6 and acceptance criterion 6. */
public class PlanComparisonTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static final DateRange JUNE = Windows.calendarMonth(d("2027-06-15"));   // 22 working days
    private static WhatIf.Plan plan(String currency, String start, long lunch, boolean income) {
        return new WhatIf.Plan(currency, d(start), 31, 0, Collections.emptyList(),
                Arrays.asList(new WhatIf.Item("lunch", "Lunch", "Food", "DAILY", 1, lunch / 2, lunch, lunch * 2),
                        new WhatIf.Item("taxi", "Taxi", "Transport", "DAILY", 1, 10_000, 10_000, 10_000)),
                income ? Collections.singletonList(new ScenarioEngine.IncomeLine("s", "Salary", "MONTHLY", 25, 700_000, 800_000, 900_000)) : Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
    }
    private static PlanComparison.Row row(PlanComparison c, String label) {
        for (PlanComparison.Row r : c.rows) if (r.label.equals(label)) return r;
        throw new AssertionError("no row " + label);
    }

    @Test public void deltasAreMeasuredAgainstTheChosenPlan() {
        WhatIf.Plan base = plan("UGX", "2027-01-01", 8_000, true);
        WhatIf.Plan cheaperLunch = WhatIf.apply(base, Collections.singletonList(WhatIf.Delta.setItemAmount("lunch", "ALL", 5_000))).plan;
        WhatIf.Plan rent = WhatIf.apply(base, Collections.singletonList(WhatIf.Delta.addItem("rent", "Rent", "Housing", "MONTHLY", 200_000, 200_000, 200_000))).plan;
        PlanComparison c = PlanComparison.of(Arrays.asList("Now", "Cheaper lunch", "Rent 200k"), Arrays.asList(base, cheaperLunch, rent), JUNE, 1, 0);
        assertArrayEquals(new long[]{396_000, 330_000, 596_000}, row(c, "Total spending").values);
        assertArrayEquals(new long[]{0, -66_000, 200_000}, row(c, "Δ vs Now").values);
        assertArrayEquals(new long[]{0, 0, 200_000}, row(c, "Housing").values);          // categories from every column
        assertArrayEquals(new long[]{22, 22, 22}, row(c, "Planned days").values);
        assertArrayEquals(new long[]{404_000, 470_000, 204_000}, row(c, "Income left").values);
        assertArrayEquals(new long[]{0, 66_000, -200_000}, row(c, "Income left · Δ vs Now").values);
        PlanComparison vsRent = PlanComparison.of(Arrays.asList("Now", "Cheaper lunch", "Rent 200k"), Arrays.asList(base, cheaperLunch, rent), JUNE, 1, 2);
        assertArrayEquals(new long[]{-200_000, -266_000, 0}, row(vsRent, "Δ vs Rent 200k").values);
    }

    @Test public void everyColumnUsesTheSameWindowAndCase() {
        PlanComparison c = PlanComparison.of(Arrays.asList("From June", "From mid-June"),
                Arrays.asList(plan("UGX", "2027-01-01", 8_000, false), plan("UGX", "2027-06-16", 8_000, false)), JUNE, 2, 0);
        assertArrayEquals(new long[]{22, 11}, row(c, "Planned days").values);            // 16–30 June: 11 working days
        assertEquals(22 * (16_000 + 10_000), row(c, "Total spending").values[0]);       // worst case
        assertFalse(c.rows.stream().anyMatch(r -> r.label.equals("Income")));           // no income rows without income
    }

    @Test public void currenciesAreNeverMixed() {
        List<WhatIf.Plan> mixed = Arrays.asList(plan("UGX", "2027-01-01", 8_000, false), plan("USD", "2027-01-01", 800, false), plan("UGX", "2027-01-01", 9_000, false));
        try { PlanComparison.of(Arrays.asList("a", "b", "c"), mixed, JUNE, 1, 0); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(Arrays.asList(0, 2), PlanComparison.sameCurrency(mixed, "UGX"));
        try { PlanComparison.of(Collections.singletonList("a"), Collections.singletonList(mixed.get(0)), JUNE, 1, 0); fail("one plan"); } catch (IllegalArgumentException expected) { }
        List<WhatIf.Plan> five = Collections.nCopies(5, mixed.get(0));
        try { PlanComparison.of(Arrays.asList("a", "b", "c", "d", "e"), five, JUNE, 1, 0); fail("five plans"); } catch (IllegalArgumentException expected) { }
    }

    @Test public void lowestBalanceStartsFromTodayAndTodaysCash() {
        WhatIf.Plan base = plan("UGX", "2027-01-01", 8_000, true);
        WhatIf.Plan rent = WhatIf.apply(base, Collections.singletonList(WhatIf.Delta.addItem("rent", "Rent", "Housing", "MONTHLY", 200_000, 200_000, 200_000))).plan;
        List<String> names = Arrays.asList("Now", "Rent");
        PlanComparison c = PlanComparison.of(names, Arrays.asList(base, rent), JUNE, 1, 0, new PlanComparison.Cash(500_000, d("2027-06-10"), Collections.emptyList()));
        // 10–24 June: 11 working days × 18,000 before the 25th pay day; rent fell on 1 June, before today
        assertArrayEquals(new long[]{500_000 - 11 * 18_000, 500_000 - 11 * 18_000}, row(c, "Lowest balance").values);
        assertEquals(d("2027-06-24"), c.lowestDates.get(0));
        PlanComparison past = PlanComparison.of(names, Arrays.asList(base, rent), JUNE, 1, 0, new PlanComparison.Cash(500_000, d("2027-07-01"), Collections.emptyList()));
        assertTrue(past.lowestDates.isEmpty());
        assertTrue(c.toCsv().contains("\"Lowest balance date\",\"2027-06-24\""));
    }

    @Test public void deltasAreSpelledOut() {
        assertEquals("+84,000 higher ▲", PlanComparison.deltaWords(84_000, "84,000"));
        assertEquals("−66,000 lower ▼", PlanComparison.deltaWords(-66_000, "66,000"));
        assertEquals("same", PlanComparison.deltaWords(0, "0"));
    }

    @Test public void csvKeepsNegativeNumbersNumericAndNeutralisesFormulas() {
        WhatIf.Plan a = plan("USD", "2027-01-01", 1_000, false), b = plan("USD", "2027-01-01", 750, false);
        String csv = PlanComparison.of(Arrays.asList("=HYPERLINK(1)", "Cheaper"), Arrays.asList(a, b), JUNE, 1, 0).toCsv();
        assertTrue(csv, csv.contains("\"'=HYPERLINK(1)\""));
        assertTrue(csv, csv.contains("\"Δ vs =HYPERLINK(1)\",\"0.00\",\"-55.00\""));   // 22 × −2.50, two decimals, numeric
        assertTrue(csv, csv.contains("\"Planned days\",\"22\",\"22\""));
    }
}
