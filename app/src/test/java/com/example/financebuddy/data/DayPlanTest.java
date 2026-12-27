package com.example.financebuddy.data;

import static org.junit.Assert.*;

import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;

/** Which plan a day's checklist comes from. January 2027: the 4th is a Monday, the 9th a Saturday. */
public class DayPlanTest {
    private static final LocalDate MONDAY = LocalDate.of(2027, 1, 4), SATURDAY = LocalDate.of(2027, 1, 9);
    private final List<ScenarioPlan> plans = new ArrayList<>();
    private final List<ScenarioItem> items = new ArrayList<>();
    private final List<DailyScenarioSession> sessions = new ArrayList<>();

    private ScenarioPlan plan(String name, int weekdays) {
        ScenarioPlan p = new ScenarioPlan(); p.id = plans.size() + 1; p.name = name; p.weekdays = weekdays; p.startDate = "2027-01-04"; plans.add(p);
        item(p, "DAILY"); return p;
    }
    private ScenarioItem item(ScenarioPlan p, String frequency) {
        ScenarioItem i = new ScenarioItem(); i.id = items.size() + 1; i.scenarioId = p.id; i.frequency = frequency; items.add(i); return i;
    }
    private List<String> on(LocalDate day) {
        List<String> names = new ArrayList<>(); for (ScenarioPlan p : DayPlan.forDay(plans, items, sessions, "UGX", day)) names.add(p.name); return names;
    }

    @Test public void theDaysSetOnAPlanDecide() {
        plan("Work day", 31); plan("Weekend", 96);
        assertEquals(Collections.singletonList("Work day"), on(MONDAY));
        assertEquals(Collections.singletonList("Weekend"), on(SATURDAY));
        assertEquals(Collections.emptyList(), on(MONDAY.minusDays(3)));   // before both start
    }
    @Test public void theMoreExactPlanComesFirst() {
        plan("Every day", 127); plan("Weekend", 96);
        ScenarioPlan trip = plan("Trip", 127); trip.customDates = SATURDAY.toString();
        assertEquals(Arrays.asList("Trip", "Weekend", "Every day"), on(SATURDAY));
        assertEquals(Collections.singletonList("Every day"), on(MONDAY));
    }
    @Test public void aPlanAlreadyBeingTickedStaysFirst() {
        ScenarioPlan every = plan("Every day", 127); plan("Weekend", 96);
        DailyScenarioSession s = new DailyScenarioSession(); s.scenarioId = every.id; s.date = SATURDAY.toString(); sessions.add(s);
        assertEquals(Arrays.asList("Every day", "Weekend"), on(SATURDAY));
    }
    @Test public void archivedWhatIfAndOtherCurrencyPlansAreLeftOut() {
        plan("Old", 127).archived = true; plan("What if", 127).kind = ScenarioPlan.VARIANT; plan("Dollars", 127).currency = "USD";
        assertEquals(Collections.emptyList(), on(MONDAY));
    }
    @Test public void onlyItemsOfThatDayAreListed() {
        ScenarioPlan p = plan("Work day", 31); item(p, "MONTHLY"); item(p, "DAILY").removed = true;
        assertEquals(2, DayPlan.itemsOn(p, items, MONDAY).size());               // the month's first planned day
        assertEquals(1, DayPlan.itemsOn(p, items, MONDAY.plusDays(1)).size());
    }
    @Test public void nextFindsTheFirstPlannedDay() {
        assertNull(DayPlan.next(plans, items, "UGX", MONDAY));
        plan("Work day", 31);
        assertEquals(MONDAY, DayPlan.next(plans, items, "UGX", LocalDate.of(2026, 12, 26)));
        assertEquals(LocalDate.of(2027, 1, 11), DayPlan.next(plans, items, "UGX", LocalDate.of(2027, 1, 8)));   // Friday → Monday
    }
    @Test public void aPlanThatCannotBeReadDoesNotHideTheOthers() {
        plan("Broken", 127).startDate = "soon"; plan("Work day", 31);
        assertEquals(Collections.singletonList("Work day"), on(MONDAY));
    }
}
