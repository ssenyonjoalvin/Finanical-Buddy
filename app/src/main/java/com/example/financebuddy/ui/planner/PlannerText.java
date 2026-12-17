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

    /** "+86,000" / "−132,000" / "±0" from an already formatted absolute amount. */
    public static String signed(long delta, String absoluteFormatted) {
        return delta > 0 ? "+" + absoluteFormatted : delta < 0 ? "−" + absoluteFormatted : "±0";
    }
}
