package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SavingsOpportunitiesTest {
    private static WhatIf.Plan plan() {   // Monday to Friday from Friday 1 January 2027
        return new WhatIf.Plan("UGX", LocalDate.parse("2027-01-01"), 31, 0, Collections.emptyList(),
                Arrays.asList(new WhatIf.Item("t", "Taxi", "Transport", "DAILY", 1, 10_000, 10_000, 10_000),
                        new WhatIf.Item("g", "Gym", "Health", "MONTHLY", 1, 30_000, 30_000, 30_000),
                        new WhatIf.Item("rent", "Rent", "Housing", "MONTHLY", 1, 210_000, 210_000, 210_000)),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }
    /** The least ever paid per item. */
    private static final Map<String, Long> BEST = new HashMap<>();
    static { BEST.put("t", 8_000L); BEST.put("g", 20_000L); BEST.put("rent", 210_000L); }
    private static DateRange january() { return new DateRange(LocalDate.parse("2027-01-01"), LocalDate.parse("2027-01-31")); }

    @Test public void eachCutTimesItsOccurrencesLargestFirst() {
        List<SavingsOpportunities.Idea> ideas = SavingsOpportunities.of(plan(), BEST, january(), 3);
        assertEquals(2, ideas.size());                       // rent never cost less than planned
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
        assertEquals(1, SavingsOpportunities.of(plan(), BEST, january(), 1).size());
        assertTrue(SavingsOpportunities.of(plan(), BEST, new DateRange(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31")), 3).isEmpty());
        assertTrue(SavingsOpportunities.of(plan(), Collections.emptyMap(), january(), 3).isEmpty());   // no records, no guesses
    }
}
