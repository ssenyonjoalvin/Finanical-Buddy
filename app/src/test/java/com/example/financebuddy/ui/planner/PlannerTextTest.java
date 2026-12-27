package com.example.financebuddy.ui.planner;

import static org.junit.Assert.*;

import com.example.financebuddy.data.entity.ScenarioPlan;
import java.util.*;
import org.junit.Test;

public class PlannerTextTest {
    @Test public void daysDescribeTheSchedule() {
        assertEquals("Every day", PlannerText.days(127, 0, ""));
        assertEquals("Mon–Fri", PlannerText.days(31, 0, ""));
        assertEquals("Sat, Sun", PlannerText.days(96, 0, ""));
        assertEquals("Mon, Wed, Fri", PlannerText.days(1 | 4 | 16, 0, ""));
        assertEquals("Mon–Wed, Sat", PlannerText.days(1 | 2 | 4 | 32, 0, ""));
        assertEquals("Mon–Fri · up to 18 days/month", PlannerText.days(31, 18, ""));
        assertEquals("Chosen dates", PlannerText.days(0, 0, "2027-01-05"));
    }

    private static ScenarioPlan plan(long id, String name, String kind, Long base, boolean archived) {
        ScenarioPlan p = new ScenarioPlan(); p.id = id; p.name = name; p.kind = kind; p.baseScenarioId = base; p.archived = archived; return p;
    }

    @Test public void basesFirstWithTheirVariantsArchivedOnlyWhenAsked() {
        List<ScenarioPlan> plans = Arrays.asList(
                plan(1, "trip", ScenarioPlan.STANDALONE, null, false),
                plan(2, "Work month", ScenarioPlan.BASE, null, false),
                plan(3, "Lifts", ScenarioPlan.VARIANT, 2L, false),
                plan(4, "Boda only", ScenarioPlan.VARIANT, 2L, false),
                plan(5, "Old base", ScenarioPlan.BASE, null, true),
                plan(6, "Orphan", ScenarioPlan.VARIANT, 5L, false),
                plan(7, "Old idea", ScenarioPlan.VARIANT, 2L, true));
        List<String> seen = new ArrayList<>();
        for (PlannerText.Group g : PlannerText.groups(plans, false)) {
            StringBuilder b = new StringBuilder(g.plan.name);
            for (ScenarioPlan v : g.variants) b.append(" > ").append(v.name);
            seen.add(b.toString());
        }
        // the variant of an archived base gets its own card so it never disappears
        assertEquals(Arrays.asList("Work month > Boda only > Lifts", "trip", "Orphan"), seen);
        seen.clear();
        for (PlannerText.Group g : PlannerText.groups(plans, true)) seen.add(g.plan.name + "/" + g.variants.size());
        assertEquals(Arrays.asList("Old base/1", "Work month/3", "trip/0"), seen);
    }

    @Test public void signedDeltas() {
        assertEquals("+86,000", PlannerText.signed(86_000, "86,000"));
        assertEquals("−132,000", PlannerText.signed(-132_000, "132,000"));
        assertEquals("±0", PlannerText.signed(0, "0"));
    }
    @Test public void frequencies() {
        assertEquals("Every planned day", PlannerText.frequency("DAILY", 1));
        assertEquals("Every 3 planned days", PlannerText.frequency("CUSTOM", 3));
        assertEquals("Once", PlannerText.frequency("ONCE", 1));
    }

    @Test public void windowsHoldTheChosenDay() {
        java.time.LocalDate wed = java.time.LocalDate.of(2026, 12, 16);
        assertEquals("2026-12-16", PlannerText.window(0, wed).start.toString());
        assertEquals("2026-12-14", PlannerText.window(1, wed).start.toString());   // Monday
        assertEquals("2026-12-20", PlannerText.window(1, wed).end.toString());     // Sunday
        assertEquals("2026-12-31", PlannerText.window(2, wed).end.toString());
        assertEquals("2026-01-01", PlannerText.window(3, wed).start.toString());
        assertEquals("This week", PlannerText.windowTitle(1, wed, wed));
        assertEquals("2026-12-01 – 2026-12-31", PlannerText.windowTitle(2, wed, wed.plusDays(1)));
    }
    @Test public void versionChanges() {
        assertEquals("+12,000 a month · 1 item added", PlannerText.versionChange(100_000, 112_000, 3, 4, v -> String.format(java.util.Locale.US, "%,d", v)));
        assertEquals("−5,000 a month · 2 items removed", PlannerText.versionChange(10_000, 5_000, 4, 2, v -> String.format(java.util.Locale.US, "%,d", v)));
        assertEquals("Same totals (names, order or schedule changed)", PlannerText.versionChange(1, 1, 2, 2, v -> ""));
    }
    @Test public void savingsIdeaWording() {
        assertEquals("Cut Lunch by 2,000 · 23 times → save 46,000", PlannerText.savingsIdea("Lunch", "2,000", 23, "46,000"));
        assertEquals("Cut Rent by 50,000 → save 50,000", PlannerText.savingsIdea("Rent", "50,000", 1, "50,000"));
    }
    @Test public void deltasAreSpelledOut() {
        assertEquals("+84,000 higher ▲", PlannerText.deltaWords(84_000, "84,000"));
        assertEquals("−66,000 lower ▼", PlannerText.deltaWords(-66_000, "66,000"));
        assertEquals("same", PlannerText.deltaWords(0, "0"));
    }
}
