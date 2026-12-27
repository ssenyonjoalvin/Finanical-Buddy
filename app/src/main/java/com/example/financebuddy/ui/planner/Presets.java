package com.example.financebuddy.ui.planner;

import java.util.*;

/**
 * Phase 4.5 (R2.8): life-event presets. Everything here only fills a form;
 * the user edits it and nothing is saved until they choose to. Default amounts are typical Kampala
 * figures in UGX; other currencies get the rows without amounts.
 */
public final class Presets {
    private Presets() {}

    public static final class LifeEvent {
        public final String name, description;
        /** Mon = 1 … Sun = 64, as in the plan's weekday chips. */
        public final int weekdays;
        /** {category, name, frequency, amount} with whole UGX amounts. */
        final String[][] rows;
        LifeEvent(String name, String description, int weekdays, String[][] rows) { this.name = name; this.description = description; this.weekdays = weekdays; this.rows = rows; }

        /** Editable rows; amounts only when the plan is in UGX. */
        public List<QuickPlan.Row> rows(String currency) {
            boolean ugx = "UGX".equals(currency);
            List<QuickPlan.Row> out = new ArrayList<>();
            for (String[] r : rows) out.add(new QuickPlan.Row(r[0], r[1], ugx ? r[3] : "", r[2]));
            return out;
        }
    }

    public static final List<LifeEvent> LIFE_EVENTS = Collections.unmodifiableList(Arrays.asList(
            new LifeEvent("Rent & bills", "Monthly rent, power, water and rubbish collection", 127, new String[][]{
                    {"Rent & housing", "Rent", "MONTHLY", "350000"},
                    {"Utilities", "Power (Yaka)", "MONTHLY", "50000"},
                    {"Utilities", "Water", "MONTHLY", "20000"},
                    {"Utilities", "Rubbish collection", "MONTHLY", "5000"}}),
            new LifeEvent("School fees term", "Fees and requirements once, then pocket money and transport", 31, new String[][]{
                    {"School fees", "School fees", "ONCE", "1000000"},
                    {"School fees", "Uniform & shoes", "ONCE", "100000"},
                    {"School fees", "Books & requirements", "ONCE", "150000"},
                    {"School fees", "Pocket money", "WEEKLY", "20000"},
                    {"Transport", "Transport to school", "DAILY", "3000"}}),
            new LifeEvent("Boda boda loan", "Weekly repayment with daily fuel and upkeep, Monday to Saturday", 63, new String[][]{
                    {"Debt repayment", "Loan repayment", "WEEKLY", "100000"},
                    {"Transport", "Fuel", "DAILY", "20000"},
                    {"Transport", "Repairs & service", "MONTHLY", "50000"},
                    {"Transport", "Stage fee", "MONTHLY", "20000"}}),
            new LifeEvent("Wedding contribution", "Your pledge, the gift and attire once, and weekly meetings", 127, new String[][]{
                    {"Family support", "Pledge", "ONCE", "200000"},
                    {"Family support", "Gift", "ONCE", "100000"},
                    {"Personal care", "Attire", "ONCE", "150000"},
                    {"Transport", "Transport to meetings", "WEEKLY", "10000"}})));
}
