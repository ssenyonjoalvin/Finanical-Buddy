package com.example.financebuddy.ui.planner;

import com.example.financebuddy.data.entity.ScenarioItem;
import com.example.financebuddy.domain.FinanceMath;
import java.util.*;

/** S2 quick create, plain Java: the rows typed in the New plan form → items. */
public final class QuickPlan {
    private QuickPlan() {}

    /** One inline row as typed. The amount is what the user expects to pay each time. */
    public static final class Row {
        public String category = "", name = "", amount = "", frequency = "DAILY";
        public Row() {}
        public Row(String category, String name, String amount, String frequency) {
            this.category = category; this.name = name; this.amount = amount; this.frequency = frequency;
        }
        public boolean blank() { return category.trim().isEmpty() && name.trim().isEmpty() && amount.trim().isEmpty(); }
    }

    /**
     * Rows → unsaved items, in order. Blank rows are dropped. The engine still keeps three cases, so all
     * three get the one amount (what things really cost comes from the checklist: SpendingSummary). A missing
     * category or name borrows the other one. Throws IllegalArgumentException naming the item (1-based) at fault.
     */
    public static List<ScenarioItem> items(List<Row> rows, String currency) {
        List<ScenarioItem> result = new ArrayList<>();
        int n = 0;
        for (Row r : rows) {
            n++;
            if (r.blank()) continue;
            String where = "Item " + n + ": ";
            ScenarioItem i = new ScenarioItem();
            i.category = r.category.trim(); i.name = r.name.trim();
            if (i.category.isEmpty()) i.category = i.name;
            if (i.name.isEmpty()) i.name = i.category;
            if (i.name.isEmpty()) throw new IllegalArgumentException(where + "enter a category or a name");
            if (r.amount.trim().isEmpty()) throw new IllegalArgumentException(where + "enter the amount");
            i.bestMinor = i.realisticMinor = i.worstMinor = amount(r.amount, currency, where);
            i.frequency = r.frequency;
            result.add(i);
        }
        return result;
    }

    private static long amount(String text, String currency, String where) {
        try {
            long value = FinanceMath.parseMoney(text.replace(",", ""), currency);
            if (value < 0) throw new IllegalArgumentException(where + "amounts must not be negative");
            return value;
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException(where + "check the amount \"" + text.trim() + "\"");
        }
    }

    /** "100000" → "100,000", for showing an amount while it is typed. Anything that isn't a plain number is left as it is. */
    public static String grouped(String text) {
        String plain = text.replace(",", "");
        if (!plain.matches("\\d*(\\.\\d*)?")) return text;
        int dot = plain.indexOf('.');
        String whole = dot < 0 ? plain : plain.substring(0, dot);
        return whole.replaceAll("(\\d)(?=(\\d{3})+$)", "$1,") + (dot < 0 ? "" : plain.substring(dot));
    }
}
