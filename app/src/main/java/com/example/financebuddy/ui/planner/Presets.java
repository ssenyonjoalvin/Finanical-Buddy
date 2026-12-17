package com.example.financebuddy.ui.planner;

import java.util.*;

/**
 * Phase 4.5 (R2.8): opt-in starter categories and life-event presets. Everything here only fills a form or a
 * checklist; the user edits it and nothing is saved until they choose to. Default amounts are typical Kampala
 * figures in UGX; other currencies get the rows without amounts.
 */
public final class Presets {
    private Presets() {}

    public static final List<String> STARTER_CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            "Food & groceries", "Transport", "Rent & housing", "Utilities", "Airtime & data", "School fees",
            "Health", "Family support", "Church & giving", "Savings (SACCO)", "Personal care", "Entertainment"));

    /** Starter names the budget doesn't have yet (names compared ignoring case and spacing). */
    public static List<String> missingStarters(Collection<String> existing) {
        Set<String> have = new HashSet<>();
        for (String name : existing) have.add(normal(name));
        List<String> out = new ArrayList<>();
        for (String s : STARTER_CATEGORIES) if (!have.contains(normal(s))) out.add(s);
        return out;
    }
    private static String normal(String s) { return s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT); }

    public static final class LifeEvent {
        public final String name, description;
        /** Mon = 1 … Sun = 64, as in the plan's weekday chips. */
        public final int weekdays;
        /** {category, name, frequency, best, realistic, worst} with whole UGX amounts. */
        final String[][] rows;
        LifeEvent(String name, String description, int weekdays, String[][] rows) { this.name = name; this.description = description; this.weekdays = weekdays; this.rows = rows; }

        /** Editable rows; amounts only when the plan is in UGX. */
        public List<QuickPlan.Row> rows(String currency) {
            boolean ugx = "UGX".equals(currency);
            List<QuickPlan.Row> out = new ArrayList<>();
            for (String[] r : rows) out.add(new QuickPlan.Row(r[0], r[1], ugx ? r[3] : "", ugx ? r[4] : "", ugx ? r[5] : "", r[2]));
            return out;
        }
    }

    public static final List<LifeEvent> LIFE_EVENTS = Collections.unmodifiableList(Arrays.asList(
            new LifeEvent("Rent & bills", "Monthly rent, power, water and rubbish collection", 127, new String[][]{
                    {"Rent & housing", "Rent", "MONTHLY", "300000", "350000", "400000"},
                    {"Utilities", "Power (Yaka)", "MONTHLY", "40000", "50000", "70000"},
                    {"Utilities", "Water", "MONTHLY", "15000", "20000", "30000"},
                    {"Utilities", "Rubbish collection", "MONTHLY", "5000", "5000", "10000"}}),
            new LifeEvent("School fees term", "Fees and requirements once, then pocket money and transport", 31, new String[][]{
                    {"School fees", "School fees", "ONCE", "800000", "1000000", "1200000"},
                    {"School fees", "Uniform & shoes", "ONCE", "80000", "100000", "150000"},
                    {"School fees", "Books & requirements", "ONCE", "100000", "150000", "200000"},
                    {"School fees", "Pocket money", "WEEKLY", "10000", "20000", "30000"},
                    {"Transport", "Transport to school", "DAILY", "2000", "3000", "5000"}}),
            new LifeEvent("Boda boda loan", "Weekly repayment with daily fuel and upkeep, Monday to Saturday", 63, new String[][]{
                    {"Debt repayment", "Loan repayment", "WEEKLY", "100000", "100000", "100000"},
                    {"Transport", "Fuel", "DAILY", "15000", "20000", "25000"},
                    {"Transport", "Repairs & service", "MONTHLY", "30000", "50000", "100000"},
                    {"Transport", "Stage fee", "MONTHLY", "10000", "20000", "20000"}}),
            new LifeEvent("Wedding contribution", "Your pledge, the gift and attire once, and weekly meetings", 127, new String[][]{
                    {"Family support", "Pledge", "ONCE", "100000", "200000", "300000"},
                    {"Family support", "Gift", "ONCE", "50000", "100000", "150000"},
                    {"Personal care", "Attire", "ONCE", "100000", "150000", "250000"},
                    {"Transport", "Transport to meetings", "WEEKLY", "5000", "10000", "15000"}})));
}
