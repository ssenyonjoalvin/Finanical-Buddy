package com.example.financebuddy.ui.planner;

import com.example.financebuddy.domain.WhatIf;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class WhatIfDraftTest {
    private static WhatIf.Plan plan() {
        return new WhatIf.Plan("UGX", LocalDate.of(2027, 1, 1), 31, 22, Collections.emptyList(),
                Arrays.asList(new WhatIf.Item("lunch", "Lunch", "Food", "DAILY", 1, 6000, 8000, 12000),
                        new WhatIf.Item("airtime", "Airtime", "Phone", "DAILY", 1, 1000, 1000, 1000)),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }

    @Test public void liveEditsBecomeDeltasAndUndoByTypingTheBaseValue() {
        WhatIfDraft d = new WhatIfDraft(plan());
        assertTrue(d.isEmpty());
        d.setRealistic("lunch", 5000L);
        d.setMonthlyDays(18);
        d.setRemoved("airtime", true);
        List<WhatIf.Delta> deltas = d.deltas();
        assertEquals(3, deltas.size());
        assertEquals(WhatIf.Type.SET_ITEM_AMOUNT, deltas.get(0).type);
        assertEquals("5000", deltas.get(0).values.get("amount"));
        assertEquals(WhatIf.Type.CHANGE_SCHEDULE, deltas.get(1).type);
        assertEquals(WhatIf.Type.REMOVE_ITEM, deltas.get(2).type);
        // a month of the engine: 18 lunches at 5,000 and no airtime
        WhatIf.Result r = WhatIf.apply(plan(), deltas);
        assertEquals(1, r.plan.items.size());
        assertEquals(5000, r.plan.items.get(0).realistic);
        d.setRealistic("lunch", 8000L);     // back to the base amount
        d.setMonthlyDays(22);               // back to the base days
        d.setRemoved("airtime", false);
        assertTrue(d.isEmpty());
    }

    @Test public void removingAnItemDropsItsAmountEditAndListedChangesKeepTheirOrder() {
        WhatIfDraft d = new WhatIfDraft(plan());
        d.setRealistic("airtime", 500L);
        d.setRemoved("airtime", true);
        d.listed.add(WhatIf.Delta.oneOff("School fees", LocalDate.of(2027, 1, 15), 250_000, 0));
        List<WhatIf.Delta> deltas = d.deltas();
        assertEquals(2, deltas.size());
        assertEquals(WhatIf.Type.REMOVE_ITEM, deltas.get(0).type);
        assertEquals(WhatIf.Type.ONE_OFF, deltas.get(1).type);
        try { d.setRealistic("gone", 1L); fail(); } catch (IllegalArgumentException expected) { }
    }
}
