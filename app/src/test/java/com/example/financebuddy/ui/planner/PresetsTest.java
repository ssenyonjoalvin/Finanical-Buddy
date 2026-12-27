package com.example.financebuddy.ui.planner;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PresetsTest {
    @Test public void everyPresetMakesAValidPlanInUgxAndNeedsAmountsElsewhere() {
        for (Presets.LifeEvent e : Presets.LIFE_EVENTS) {
            List<QuickPlan.Row> ugx = e.rows("UGX");
            assertFalse(e.name, ugx.isEmpty());
            assertEquals(e.name, ugx.size(), QuickPlan.items(ugx, "UGX").size());   // all valid
            for (QuickPlan.Row r : e.rows("USD")) { assertTrue(r.amount.isEmpty()); assertFalse(r.name.isEmpty()); }
        }
        assertEquals("350000", Presets.LIFE_EVENTS.get(0).rows("UGX").get(0).amount);
    }
}
