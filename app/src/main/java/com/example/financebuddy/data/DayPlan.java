package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.ScenarioEngine;
import java.time.LocalDate;
import java.util.*;

/** Which plan a day's checklist comes from, decided by the days set on each plan. No Android types, so every rule is unit-tested. */
public final class DayPlan {
    private DayPlan() {}

    /** How far ahead {@link #next} looks. */
    static final int LOOK_AHEAD_DAYS = 366;

    /** Plans that can be a day's checklist: what-if copies are only for comparing. */
    public static boolean usable(ScenarioPlan p, String currency) {
        return !p.archived && !ScenarioPlan.VARIANT.equals(p.kind) && p.currency.equals(currency);
    }

    /** The plan's items that fall on {@code day}. */
    public static List<ScenarioItem> itemsOn(ScenarioPlan plan, List<ScenarioItem> items, LocalDate day) {
        List<ScenarioItem> result = new ArrayList<>();
        try {
            com.example.financebuddy.domain.ScenarioCalculations.Schedule schedule = ScenarioRepository.schedule(plan);
            for (ScenarioItem i : items)
                if (i.scenarioId == plan.id && !i.removed && ScenarioEngine.occursOn(schedule, i.frequency, i.customInterval, day)) result.add(i);
        } catch (RuntimeException unreadable) { return new ArrayList<>(); }   // one broken plan must not hide the others
        return result;
    }

    /**
     * The plans for {@code day}, best first: one already being ticked that day, then chosen dates, then the plan made for the
     * fewest weekdays (a Saturday plan before an every-day plan), then the newest.
     */
    public static List<ScenarioPlan> forDay(List<ScenarioPlan> plans, List<ScenarioItem> items, List<DailyScenarioSession> sessions, String currency, LocalDate day) {
        Set<Long> started = new HashSet<>();
        for (DailyScenarioSession s : sessions) if (s.scenarioId != null && s.date.equals(day.toString())) started.add(s.scenarioId);
        List<ScenarioPlan> result = new ArrayList<>();
        for (ScenarioPlan p : plans)
            if (usable(p, currency) && (started.contains(p.id) || !itemsOn(p, items, day).isEmpty())) result.add(p);
        result.sort(Comparator.comparing((ScenarioPlan p) -> !started.contains(p.id))
                .thenComparing(p -> p.customDates.trim().isEmpty())
                .thenComparing(p -> Integer.bitCount(p.weekdays))
                .thenComparing(p -> -p.id));
        return result;
    }

    /** The first day after {@code day} that has a plan, or null. */
    public static LocalDate next(List<ScenarioPlan> plans, List<ScenarioItem> items, String currency, LocalDate day) {
        for (int n = 1; n <= LOOK_AHEAD_DAYS; n++)
            if (!forDay(plans, items, Collections.emptyList(), currency, day.plusDays(n)).isEmpty()) return day.plusDays(n);
        return null;
    }
}
