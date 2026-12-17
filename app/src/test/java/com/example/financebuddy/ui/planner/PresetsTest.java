package com.example.financebuddy.ui.planner;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PresetsTest {
    @Test public void startersSkipNamesTheBudgetAlreadyHas() {
        List<String> missing = Presets.missingStarters(Arrays.asList("  transport ", "FOOD &  groceries", "Boda"));
        assertFalse(missing.contains("Transport"));
        assertFalse(missing.contains("Food & groceries"));
        assertEquals(Presets.STARTER_CATEGORIES.size() - 2, missing.size());
    }

    @Test public void everyPresetMakesAValidPlanInUgxAndNeedsAmountsElsewhere() {
        for (Presets.LifeEvent e : Presets.LIFE_EVENTS) {
            List<QuickPlan.Row> ugx = e.rows("UGX");
            assertFalse(e.name, ugx.isEmpty());
            assertEquals(e.name, ugx.size(), QuickPlan.items(ugx, "UGX").size());   // best <= realistic <= worst, all valid
            for (QuickPlan.Row r : e.rows("USD")) { assertTrue(r.realistic.isEmpty()); assertFalse(r.name.isEmpty()); }
        }
        assertEquals("350000", Presets.LIFE_EVENTS.get(0).rows("UGX").get(0).realistic);
    }
}
