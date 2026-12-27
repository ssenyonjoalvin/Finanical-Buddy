package com.example.financebuddy.ui;

import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.*;
import com.example.financebuddy.ui.common.Dates;
import com.example.financebuddy.ui.common.Money;
import com.example.financebuddy.ui.common.Ui;
import org.json.*;
import java.time.*;
import java.text.DateFormat;
import java.util.*;

/** Reports about the daily checklist: what changed on a day, and what things really cost. The list itself is DayChecklist. */
public final class DailyTrackerScreen {
    private final AppCompatActivity activity;
    private final Ui ui;
    private final ScenarioViewModel model;
    public DailyTrackerScreen(AppCompatActivity activity, ScenarioViewModel model) {
        this.activity = activity; this.model = model; ui = new Ui(activity);
    }
    /** Every tick, untick and correction made on one day's checklist. */
    public void changes(String date) {
        LinearLayout body = column();
        for (DailyScenarioSession session : model.dailySessions) if (session.date.equals(date)) for (ExpenseAdjustmentHistory h : model.adjustments) if (h.sessionId == session.id) {
            text(body, DateFormat.getDateTimeInstance().format(new Date(h.createdAt)) + " · " + h.action.replace('_', ' ') + "\n" + h.reason);
            button(body, "View before and after", () -> {
                LinearLayout detail = column(); text(detail, "Before\n" + readable(h.beforeSnapshot, session.currency) + "\n\nAfter\n" + readable(h.afterSnapshot, session.currency)); show("Adjustment details", detail);
            });
        }
        if (body.getChildCount() == 0) text(body, "Nothing was ticked on this day.");
        show("Changes made this day", body);
    }
    private String readable(String snapshot, String currency) {
        if (snapshot.isEmpty()) return "No previous entry";
        try {
            JSONObject root = new JSONObject(snapshot);
            if (!root.has("item")) return root.optString("scenarioName") + " · " + root.optString("date") + " · " + root.optString("status");
            JSONObject i = root.getJSONObject("item"); String value = i.getString("name") + " · " + i.getString("category") + "\nPlanned " + money(i.getLong("plannedMinor"), currency) + "\n" + i.getString("notes");
            if (root.has("outcome")) { JSONObject r = root.getJSONObject("outcome"); value += "\n" + r.getString("status") + " · actual " + money(r.getLong("actualMinor"), currency) + "\n" + r.getString("customOutcome") + "\n" + r.getString("explanation"); }
            if (root.has("payment")) value += "\nLinked payment: " + root.getJSONObject("payment").getString("description") + " · " + root.getJSONObject("payment").getString("date");
            return value;
        } catch (Exception e) { return "This historical adjustment could not be displayed."; }
    }
    /** The least ever paid per item of this plan (by the item's stable key), from every day ticked so far. */
    public Map<String, Long> best(ScenarioPlan plan) { return spending(plan, null, null).best(); }

    /** One plan's checklist between two dates (null = no limit), next to what the plan expects now. */
    private SpendingSummary spending(ScenarioPlan plan, LocalDate from, LocalDate to) {
        List<SpendingSummary.Item> items = new ArrayList<>(); Map<Long, String> keys = new HashMap<>();
        for (ScenarioItem i : model.items) if (i.scenarioId == plan.id) {
            keys.put(i.id, i.itemKey);
            if (!i.removed) items.add(new SpendingSummary.Item(i.itemKey, i.name, i.category, i.realisticMinor));
        }
        Map<Long, DailyScenarioSession> sessions = new HashMap<>();
        for (DailyScenarioSession s : model.dailySessions)
            if (Objects.equals(s.scenarioId, plan.id) && s.currency.equals(plan.currency) && within(s.date, from, to)) sessions.put(s.id, s);
        Map<Long, ActualExpenseRecord> records = new HashMap<>();
        for (ActualExpenseRecord r : model.dailyRecords) records.put(r.dailyItemId, r);
        List<SpendingSummary.Entry> entries = new ArrayList<>();
        for (DailyScenarioItem i : model.dailyItems) {
            DailyScenarioSession s = sessions.get(i.sessionId); ActualExpenseRecord r = records.get(i.id);
            if (s == null || r == null) continue;
            String key = i.sourceItemId == null ? null : keys.get(i.sourceItemId);
            entries.add(new SpendingSummary.Entry(key == null ? "extra:" + i.name.trim().toLowerCase(Locale.ROOT) : key, i.name, i.category, s.date, r.status, i.plannedMinor, r.actualMinor));
        }
        return SpendingSummary.of(items, entries);
    }
    private static boolean within(String date, LocalDate from, LocalDate to) {
        return (from == null || date.compareTo(from.toString()) >= 0) && (to == null || date.compareTo(to.toString()) <= 0);
    }

    private static final String[] PERIODS = {"Week", "Month", "All time"};
    private int period = 1;
    /** "What I really spend": best, usual and worst from the ticks. One plan, or every plan in this currency (null). */
    public void summary(Long planId, String currency) {
        LinearLayout body = ui.column(20, 16);
        TextView title = ui.text(body, "What I really spend", 22, 4, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        LinearLayout results = new LinearLayout(activity); results.setOrientation(LinearLayout.VERTICAL);
        new com.example.financebuddy.ui.common.HomeWidgets(ui).segmented(body, PERIODS, period, i -> { period = i; fill(results, planId, currency); });
        body.addView(results);
        fill(results, planId, currency);
        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(activity); scroll.addView(body);
        com.google.android.material.bottomsheet.BottomSheetDialog sheet = new com.google.android.material.bottomsheet.BottomSheetDialog(activity);
        sheet.setContentView(scroll);
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.getBehavior().setSkipCollapsed(true);
        sheet.show();
    }
    private void fill(LinearLayout into, Long planId, String currency) {
        into.removeAllViews();
        FinanceMath.DateRange range = period == 0 ? Windows.isoWeek(LocalDate.now()) : period == 1 ? Windows.calendarMonth(LocalDate.now()) : null;
        LocalDate from = range == null ? null : range.start, to = range == null ? null : range.end;
        ui.text(into, (range == null ? "Every day you ticked" : Dates.day(from.toString()) + " – " + Dates.day(to.toString())) + " · " + currency, 13, 10, false, ui.muted());
        int shown = 0;
        for (ScenarioPlan p : model.plans) {
            if (planId == null ? ScenarioPlan.VARIANT.equals(p.kind) || !p.currency.equals(currency) : p.id != planId) continue;
            SpendingSummary s = spending(p, from, to);
            if (planId == null && s.isEmpty()) continue;   // the list of every plan names only those with records
            if (planId == null) androidx.core.view.ViewCompat.setAccessibilityHeading(ui.text(into, p.name, 18, 16, true, 0), true);
            table(into, s, currency); shown++;
        }
        if (shown == 0) ui.text(into, "No records yet. Tick what you pay on the checklist and it shows up here.", 15, 12, false, 0);
        else ui.text(into, "Best is the least you paid, usual is the average, worst is the most. Free and skipped days are not counted as a price.", 13, 14, false, ui.muted());
    }
    private void table(LinearLayout into, SpendingSummary s, String currency) {
        TableLayout table = ui.table(into);
        ui.row(table, "Item", "Planned", "Best", "Usual", "Worst");
        for (SpendingSummary.Line l : s.lines) {
            List<String> count = new ArrayList<>();
            if (l.paid > 0) count.add("paid " + times(l.paid));
            if (l.free > 0) count.add("free " + times(l.free));
            if (l.skipped > 0) count.add("skipped " + times(l.skipped));
            boolean paid = l.range != null;
            ui.row(table, l.name + "\n" + (count.isEmpty() ? "No records yet" : String.join(", ", count)), num(l.planned, currency),
                    paid ? num(l.range.best, currency) : "–", paid ? num(l.range.usual, currency) : "–", paid ? num(l.range.worst, currency) : "–");
        }
        if (s.cheapest == null) return;
        TableLayout totals = ui.keyValueTable(into);
        ui.row(totals, "Cheapest day · " + Dates.day(s.cheapest.date), num(s.cheapest.total, currency));
        ui.row(totals, "Most expensive day · " + Dates.day(s.dearest.date), num(s.dearest.total, currency));
        ui.row(totals, "Planned for what you ticked", num(s.planned, currency));
        ui.row(totals, "Really spent", num(s.paid, currency));
        long over = s.paid - s.planned;
        ui.row(totals, over > 0 ? "Over plan" : "Under plan", num(Math.abs(over), currency));
    }
    private static String times(int n) { return n == 1 ? "once" : n + " times"; }

    // Helpers forward to ui/common (step 4.1.1); the names stay so call sites are unchanged.
    private String money(long value, String currency) { return Money.format(value, currency); }
    private String num(long value, String currency) { return Money.bare(value, currency); }
    private LinearLayout column() { return ui.column(16, 8); }
    private void text(LinearLayout body, String value) { ui.text(body, value, 15, 8, false, 0); }
    private void button(LinearLayout body, String title, Runnable action) { ui.plainButton(body, title, action); }
    private AlertDialog show(String title, LinearLayout body) { return ui.showClosable(title, body); }
}
