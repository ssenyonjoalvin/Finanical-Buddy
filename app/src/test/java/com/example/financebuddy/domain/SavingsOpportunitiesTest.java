package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SavingsOpportunitiesTest {
    private static WhatIf.Plan plan() {   // Monday to Friday from Friday 1 January 2027
        return new WhatIf.Plan("UGX", LocalDate.parse("2027-01-01"), 31, 0, Collections.emptyList(),
                Arrays.asList(new WhatIf.Item("t", "Taxi", "Transport", "DAILY", 1, 8_000, 10_000, 14_000),
                        new WhatIf.Item("g", "Gym", "Health", "MONTHLY", 1, 20_000, 30_000, 30_000),
                        new WhatIf.Item("rent", "Rent", "Housing", "MONTHLY", 1, 210_000, 210_000, 210_000)),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }
    private static DateRange january() { return new DateRange(LocalDate.parse("2027-01-01"), LocalDate.parse("2027-01-31")); }

    @Test public void eachCutTimesItsOccurrencesLargestFirst() {
        List<SavingsOpportunities.Idea> ideas = SavingsOpportunities.of(plan(), january(), 3);
        assertEquals(2, ideas.size());                       // rent has no lower best case
        SavingsOpportunities.Idea taxi = ideas.get(0);
        assertEquals("Taxi", taxi.name);
        assertEquals(21, taxi.times);                        // weekdays in January 2027
        assertEquals(2_000, taxi.cut());
        assertEquals(42_000, taxi.saving);
        assertEquals(10_000, ideas.get(1).saving);
        assertEquals(1, ideas.get(1).times);
        assertEquals(52_000, SavingsOpportunities.total(ideas));
    }

    @Test public void limitedAndEmptyOutsideThePlan() {
        assertEquals(1, SavingsOpportunities.of(plan(), january(), 1).size());
        assertTrue(SavingsOpportunities.of(plan(), new DateRange(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31")), 3).isEmpty());
    }
}
