package com.example.financebuddy.ui.planner;

import com.example.financebuddy.data.entity.ScenarioPlan;
import java.util.*;

/** Plain-Java helpers for the planner screens: how the scenario list is grouped and how a schedule is described. */
public final class PlannerText {
    private PlannerText() {}

    private static final String[] DAY = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    /** "Every day", "Mon–Fri", "Sat–Sun", "Mon, Wed, Fri", or "Chosen dates"; "· up to 18 days/month" when capped. Bit 0 is Monday. */
    public static String days(int weekdays, int monthlyDays, String customDates) {
        String text;
        if (weekdays == 0) text = customDates == null || customDates.trim().isEmpty() ? "No days chosen" : "Chosen dates";
        else if (weekdays == 127) text = "Every day";
        else {
            List<int[]> runs = new ArrayList<>();
            for (int d = 0; d < 7; d++) {
                if ((weekdays & (1 << d)) == 0) continue;
                if (!runs.isEmpty() && runs.get(runs.size() - 1)[1] == d - 1) runs.get(runs.size() - 1)[1] = d; else runs.add(new int[]{d, d});
            }
            List<String> parts = new ArrayList<>();
            for (int[] r : runs) {
                if (r[1] - r[0] >= 2) parts.add(DAY[r[0]] + "–" + DAY[r[1]]);
                else for (int d = r[0]; d <= r[1]; d++) parts.add(DAY[d]);
            }
            text = String.join(", ", parts);
        }
        return monthlyDays > 0 ? text + " · up to " + monthlyDays + " days/month" : text;
    }

    /** A card in the scenario list: a base or standalone plan, with the variants that belong to it. */
    public static final class Group {
        public final ScenarioPlan plan; public final List<ScenarioPlan> variants = new ArrayList<>();
        Group(ScenarioPlan plan) { this.plan = plan; }
    }

    /**
     * Bases first, then standalone plans, each by name; every variant under its base. A variant whose base
     * is not listed (archived, or missing) gets its own card so it is never hidden. Archived plans only when asked.
     */
    public static List<Group> groups(List<ScenarioPlan> plans, boolean showArchived) {
        Map<Long, Group> byId = new LinkedHashMap<>();
        List<ScenarioPlan> heads = new ArrayList<>(), variants = new ArrayList<>();
        for (ScenarioPlan p : plans) {
            if (p.archived && !showArchived) continue;
            if (ScenarioPlan.VARIANT.equals(p.kind)) variants.add(p); else heads.add(p);
        }
        heads.sort(Comparator.comparing((ScenarioPlan p) -> ScenarioPlan.BASE.equals(p.kind) ? 0 : 1)
                .thenComparing(p -> p.name.toLowerCase(Locale.ROOT)).thenComparingLong(p -> p.id));
        List<Group> result = new ArrayList<>();
        for (ScenarioPlan p : heads) { Group g = new Group(p); byId.put(p.id, g); result.add(g); }
        variants.sort(Comparator.comparing((ScenarioPlan p) -> p.name.toLowerCase(Locale.ROOT)).thenComparingLong(p -> p.id));
        for (ScenarioPlan v : variants) {
            Group g = v.baseScenarioId == null ? null : byId.get(v.baseScenarioId);
            if (g != null) g.variants.add(v); else result.add(new Group(v));
        }
        return result;
    }

    /** How often an item repeats, in words: "Every planned day", "Weekly", "Every 3 planned days"… */
    public static String frequency(String frequency, int customInterval) {
        switch (frequency) {
            case "ONCE": return "Once";
            case "DAILY": return "Every planned day";
            case "WEEKLY": return "Weekly";
            case "MONTHLY": return "Monthly";
            case "CUSTOM": return customInterval <= 1 ? "Every planned day" : "Every " + customInterval + " planned days";
            default: return frequency;
        }
    }

    /** The scenario page's window switch: index 0–3 = Day, Week, Month, Year. */
    public static final String[] WINDOWS = {"Day", "Week", "Month", "Year"};

    /** The window that holds asOf: the day itself, its Mon–Sun week, its calendar month or its calendar year. */
    public static com.example.financebuddy.domain.FinanceMath.DateRange window(int index, java.time.LocalDate asOf) {
        switch (index) {
            case 0: return new com.example.financebuddy.domain.FinanceMath.DateRange(asOf, asOf);
            case 1: return com.example.financebuddy.domain.Windows.isoWeek(asOf);
            case 3: return com.example.financebuddy.domain.Windows.calendarYear(asOf);
            default: return com.example.financebuddy.domain.Windows.calendarMonth(asOf);
        }
    }

    /** "Today", "This week", "This month", "This year" for windows that hold today; otherwise the dates. */
    public static String windowTitle(int index, java.time.LocalDate asOf, java.time.LocalDate today) {
        if (asOf.equals(today)) return new String[]{"Today", "This week", "This month", "This year"}[Math.max(0, Math.min(3, index))];
        com.example.financebuddy.domain.FinanceMath.DateRange w = window(index, asOf);
        return w.start.equals(w.end) ? w.start.toString() : w.start + " – " + w.end;
    }

    /**
     * One history line: how a saved version differs from the one before it, e.g.
     * "Realistic +12,000 a month · 1 item added". {@code format} turns an absolute amount into text.
     */
    public static String versionChange(long totalBefore, long totalAfter, int itemsBefore, int itemsAfter, java.util.function.LongFunction<String> format) {
        List<String> parts = new ArrayList<>();
        long d = totalAfter - totalBefore;
        if (d != 0) parts.add("Realistic " + signed(d, format.apply(Math.abs(d))) + " a month");
        int i = itemsAfter - itemsBefore;
        if (i != 0) parts.add(Math.abs(i) + (Math.abs(i) == 1 ? " item " : " items ") + (i > 0 ? "added" : "removed"));
        return parts.isEmpty() ? "Same totals (names, order or schedule changed)" : String.join(" · ", parts);
    }

    /**
     * S8: may a checklist chip save at once? Only for a first outcome (corrections need a reason) on an open day,
     * and, for a payment, only when no expense already recorded that day could be this one (it might need linking).
     */
    public static boolean oneTap(boolean payment, int recordVersion, boolean dayClosed, int possibleMatches) {
        if (recordVersion > 0 || dayClosed) return false;
        return !payment || possibleMatches == 0;
    }

    /** S8's summary line: "Spent 12,000 of 15,000 planned · 2 pending". */
    public static String daySummary(String spent, String planned, int pending) {
        return "Spent " + spent + " of " + planned + " planned" + (pending == 0 ? " · all done" : " · " + pending + " pending");
    }

    /** 4.5: "Cut Lunch by 2,000 · 23 times → save 46,000". */
    public static String savingsIdea(String name, String cut, int times, String saving) {
        return "Cut " + name + " by " + cut + (times == 1 ? "" : " · " + times + " times") + " → save " + saving;
    }

    /** "+86,000" / "−132,000" / "±0" from an already formatted absolute amount. */
    public static String signed(long delta, String absoluteFormatted) {
        return delta > 0 ? "+" + absoluteFormatted : delta < 0 ? "−" + absoluteFormatted : "±0";
    }
}
