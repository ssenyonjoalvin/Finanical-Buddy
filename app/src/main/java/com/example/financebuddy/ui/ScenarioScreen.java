package com.example.financebuddy.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.*;
import org.json.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.text.DateFormat;
import java.util.*;

/** Embedded in MainActivity so the existing app lock also protects scenario data. */
public final class ScenarioScreen {
    private static final String[] TYPES = {"BEST", "REALISTIC", "WORST"};
    private final AppCompatActivity activity;
    private final LinearLayout root;
    private final ScenarioViewModel model;
    private final String defaultCurrency;
    private final DailyTrackerScreen daily;
    private LinearLayout detailBody;
    private androidx.appcompat.app.AlertDialog detailDialog;
    private long detailPlanId;
    /** Projections are anchored on this date (today unless the user picks another), never on the plan start. */
    private LocalDate asOf = LocalDate.now();
    public ScenarioScreen(AppCompatActivity activity, LinearLayout root, ScenarioViewModel model, String currency) {
        this.activity = activity; this.root = root; this.model = model; defaultCurrency = currency;
        daily = new DailyTrackerScreen(activity, model);
    }
    public void render() {
        root.removeAllViews();
        text(root, "Scenario Planner", 28);
        text(root, "Plan before you spend. Every estimate is yours to enter.", 15);
        button(root, "+ Create scenario", () -> planForm(null));
        button(root, "Daily spending sessions", daily::sessions);
        button(root, "Weekly / monthly reconciliation", daily::reconcileForm);
        button(root, "Compare scenarios side by side", this::compare);
        if (model.plans.isEmpty()) text(root, "Create a scenario, then add your own expense items and estimates.", 16);
        for (ScenarioPlan p : model.plans) {
            LinearLayout box = box(root);
            text(box, p.name + (p.archived ? " · Archived" : ""), 22);
            text(box, p.currency + " · from " + p.startDate, 14);
            try {
                FinanceMath.DateRange month = Windows.calendarMonth(LocalDate.now());
                text(box, "Realistic, this month: " + money(total(p, "REALISTIC", month.start, month.end), p.currency), 18);
            } catch (RuntimeException e) { text(box, "Review this scenario’s schedule or amounts.", 14); }
            button(box, "Open spending plan", () -> detail(p));
        }
    }
    public void createPlan() { planForm(null); }
    private long latestRevision(long id) {
        for (ScenarioRevision revision : model.revisions) if (revision.scenarioId == id) return revision.id;
        return 0;
    }
    public void refresh() {
        render();
        daily.refresh();
        if (detailDialog != null && detailDialog.isShowing()) {
            boolean found = false;
            for (ScenarioPlan p : model.plans) if (p.id == detailPlanId) {
                found = true; detailBody.removeAllViews(); fillDetail(p, detailBody); detailDialog.setTitle(p.name); break;
            }
            if (!found) detailDialog.dismiss();
        }
    }
    private void detail(ScenarioPlan source) {
        // Dialogs are rebuilt from current Room state on each open.
        ScenarioPlan p = source;
        for (ScenarioPlan current : model.plans) if (current.id == source.id) p = current;
        LinearLayout body = column();
        detailPlanId = p.id; detailBody = body;
        if (detailDialog != null) detailDialog.dismiss();
        fillDetail(p, body);
        detailDialog = show(p.name, body);
    }
    private void fillDetail(ScenarioPlan p, LinearLayout body) {
        final ScenarioPlan plan = p;
        if (!p.archived) button(body, "Start daily checklist", () -> daily.start(plan));
        button(body, "Saved daily sessions", daily::sessions);
        text(body, "Estimates only; actual expenses are recorded separately after confirmation.", 14);
        try {
            projections(body, p);
            categorySummary(body, p);
            actualSummary(body, p);
        } catch (RuntimeException error) { text(body, "Projection unavailable: " + error.getMessage(), 15); }
        incomeSection(body, plan);
        button(body, "Edit scenario & schedule", () -> planForm(plan));
        if (!p.archived) button(body, "+ Add expense item", () -> itemForm(plan, null));
        button(body, "Refresh totals", () -> detail(plan));
        button(body, "Estimate history", () -> history(plan));
        if (!p.archived) button(body, "Convert to proposed budget", () -> budgetForm(plan));
        for (ScenarioItem item : model.items(p.id)) {
            LinearLayout row = box(body);
            text(row, (item.position + 1) + ". " + item.name, 19);
            text(row, item.category + " · " + item.frequency + (item.frequency.equals("CUSTOM") ? " / every " + item.customInterval + " applicable days" : ""), 14);
            text(row, "Best " + money(item.bestMinor, p.currency) + "\nRealistic " + money(item.realisticMinor, p.currency) + "\nWorst " + money(item.worstMinor, p.currency), 15);
            if (!item.notes.isEmpty()) text(row, item.notes, 14);
            if (!p.archived) {
                button(row, "Edit estimates", () -> itemForm(plan, item));
                button(row, "Record actual expense", () -> actualForm(plan, item));
                LinearLayout reorder = new LinearLayout(activity); reorder.setOrientation(LinearLayout.VERTICAL); row.addView(reorder);
                button(reorder, "Move up", () -> model.write(() -> model.repository.move(item.id, -1)));
                button(reorder, "Move down", () -> model.write(() -> model.repository.move(item.id, 1)));
                button(row, "Remove item", () -> confirm("Remove " + item.name + "?", "Estimate revisions and recorded actual expenses are retained.", () -> model.write(() -> model.repository.remove(item.id))));
            }
        }
        button(body, p.archived ? "Restore scenario" : "Archive scenario", () -> confirm(plan.archived ? "Restore scenario?" : "Archive scenario?", "History and actual expenses will be preserved.", () -> {
            ScenarioPlan changed = copy(plan); changed.archived = !plan.archived;
            model.write(() -> model.repository.savePlan(changed));
        }));
    }
    private void projections(LinearLayout body, ScenarioPlan p) {
        List<ScenarioItem> items = model.items(p.id);
        List<ScenarioIncome> incomes = model.incomes(p.id);
        text(body, "Projections · as of " + asOf, 20);
        button(body, asOf.equals(LocalDate.now()) ? "Project from another date" : "Back to today", () -> {
            if (!asOf.equals(LocalDate.now())) { asOf = LocalDate.now(); detail(p); return; }
            Form form = new Form();
            EditText date = form.field("Project as of · YYYY-MM-DD", asOf.toString(), false);
            form.show("Projection date", () -> { asOf = LocalDate.parse(value(date)); detail(p); });
        });
        if (asOf.isBefore(LocalDate.parse(p.startDate))) text(body, "This plan starts on " + p.startDate + "; earlier dates have no planned spending.", 13);
        FinanceMath.DateRange month = Windows.calendarMonth(asOf), year = Windows.calendarYear(asOf);
        List<String> labels = new ArrayList<>(Arrays.asList("Today", "This week (Mon–Sun)", "Next 7 days", "This month"));
        List<FinanceMath.DateRange> windows = new ArrayList<>(Arrays.asList(new FinanceMath.DateRange(asOf, asOf), Windows.isoWeek(asOf), Windows.next7Days(asOf), month));
        Optional<FinanceMath.DateRange> passed = Windows.monthPassed(asOf);
        if (passed.isPresent()) { labels.add("· month so far"); windows.add(passed.get()); }
        labels.add("· rest of month"); windows.add(Windows.monthRemaining(asOf));
        labels.add("This year"); windows.add(year);
        labels.add("Next 12 months"); windows.add(Windows.next12Months(asOf));
        TableLayout table = table(body);
        row(table, "Window", "Days", "Best", "Realistic", "Worst");
        ScenarioEngine.Projection monthProjection = null, yearProjection = null;
        for (int n = 0; n < windows.size(); n++) {
            FinanceMath.DateRange w = windows.get(n);
            ScenarioEngine.Projection pr = ScenarioRepository.project(p, items, incomes, w);
            if (w == month) monthProjection = pr;
            if (w == year) yearProjection = pr;
            row(table, labels.get(n) + "\n" + w.start + (w.start.equals(w.end) ? "" : " – " + w.end), String.valueOf(pr.applicableDays),
                    money(pr.totals[0], p.currency), money(pr.totals[1], p.currency), money(pr.totals[2], p.currency));
        }
        row(table, "Average month\n(this year ÷ 12)", "", money(ScenarioEngine.perMonth(yearProjection.totals[0], 12), p.currency),
                money(ScenarioEngine.perMonth(yearProjection.totals[1], 12), p.currency), money(ScenarioEngine.perMonth(yearProjection.totals[2], 12), p.currency));
        if (monthProjection.hasIncome) {
            ScenarioEngine.Projection m = monthProjection, y = yearProjection;
            row(table, "Income this month\n(highest · usual · lowest)", "", money(m.income[0], p.currency), money(m.income[1], p.currency), money(m.income[2], p.currency));
            row(table, "Income left this month", "", money(m.net(0), p.currency), money(m.net(1), p.currency), money(m.net(2), p.currency));
            row(table, "Income left this year", "", money(y.net(0), p.currency), money(y.net(1), p.currency), money(y.net(2), p.currency));
            text(body, "Best pairs your highest income with best-case spending; worst pairs your lowest income with worst-case spending. "
                    + "Lowest income with realistic spending leaves " + money(m.stress(), p.currency) + " this month. These are plans, not received income.", 13);
        } else text(body, "Add income below to see what is left after spending.", 13);
        text(body, "Daily items repeat on every selected day (the monthly day limit applies to daily items only). Weekly items repeat every 7 days from their first day. Monthly items occur on the first selected day of each month. Once occurs on the first selected day. Custom repeats every N selected days.", 13);
    }
    private void categorySummary(LinearLayout body, ScenarioPlan p) {
        FinanceMath.DateRange month = Windows.calendarMonth(asOf);
        text(body, "Category estimates · " + month.start + " – " + month.end, 19);
        TableLayout table = table(body); row(table, "Category", "Best", "Realistic", "Worst");
        Map<String, long[]> sums = ScenarioRepository.project(p, model.items(p.id), month).byCategory;
        for (Map.Entry<String, long[]> entry : sums.entrySet()) row(table, entry.getKey(), money(entry.getValue()[0], p.currency), money(entry.getValue()[1], p.currency), money(entry.getValue()[2], p.currency));
    }
    private void actualSummary(LinearLayout body, ScenarioPlan p) {
        text(body, "Planned versus actual", 20);
        Map<Long, ScenarioItem> items = new HashMap<>();
        for (ScenarioItem i : model.items) if (i.scenarioId == p.id) items.put(i.id, i);
        Map<Long, LedgerTransaction> ledger = new HashMap<>();
        for (LedgerTransaction t : model.transactions) ledger.put(t.id, t);
        Map<Long, DailyScenarioSession> dailySessions = new HashMap<>();
        for (DailyScenarioSession s : model.dailySessions) if (Objects.equals(s.scenarioId, p.id) && s.currency.equals(p.currency)) dailySessions.put(s.id, s);
        Map<Long, DailyScenarioItem> dailyItems = new HashMap<>();
        for (DailyScenarioItem i : model.dailyItems) if (dailySessions.containsKey(i.sessionId)) dailyItems.put(i.id, i);
        Set<Long> dailyPayments = new HashSet<>();
        for (ActualExpenseRecord r : model.dailyRecords) if (dailyItems.containsKey(r.dailyItemId) && r.transactionId != null) dailyPayments.add(r.transactionId);
        FinanceMath.DateRange month = Windows.calendarMonth(asOf);
        LocalDate start = month.start, end = month.end;
        long monthActual = 0, estimated = 0, actual = 0;
        Map<String, long[]> categories = new LinkedHashMap<>();
        TableLayout table = table(body); row(table, "Date / item", "Recorded plan", "Actual", "Below / over plan");
        for (ScenarioActual a : model.actuals) {
            if (!items.containsKey(a.itemId) || dailyPayments.contains(a.transactionId)) continue;
            LedgerTransaction t = ledger.get(a.transactionId);
            if (t == null || !t.currency.equals(p.currency) || !t.status.equals("POSTED")) continue;
            actual = Math.addExact(actual, t.amountMinor); estimated = Math.addExact(estimated, a.estimatedMinor);
            long difference = Math.subtractExact(a.estimatedMinor, t.amountMinor);
            row(table, t.date + " / " + a.itemName + " (" + a.estimateType + ")", money(a.estimatedMinor, p.currency), money(t.amountMinor, p.currency), variance(difference, p.currency));
            long[] category = categories.computeIfAbsent(a.category, key -> new long[4]);
            category[0] = Math.addExact(category[0], a.estimatedMinor); category[1] = Math.addExact(category[1], t.amountMinor);
            category[2]++; if (t.amountMinor > a.estimatedMinor) category[3]++;
            LocalDate date = LocalDate.parse(t.date);
            if (!date.isBefore(start) && !date.isAfter(end)) monthActual = Math.addExact(monthActual, t.amountMinor);
        }
        for (ActualExpenseRecord r : model.dailyRecords) {
            DailyScenarioItem i = dailyItems.get(r.dailyItemId);
            if (i == null || r.status.equals("PENDING")) continue;
            DailyScenarioSession s = dailySessions.get(i.sessionId);
            actual = Math.addExact(actual, r.actualMinor); estimated = Math.addExact(estimated, i.plannedMinor);
            row(table, s.date + " / " + i.name + " (" + r.status + ")", money(i.plannedMinor, p.currency), money(r.actualMinor, p.currency), variance(Math.subtractExact(i.plannedMinor, r.actualMinor), p.currency));
            long[] category = categories.computeIfAbsent(i.category, key -> new long[4]);
            category[0] = Math.addExact(category[0], i.plannedMinor); category[1] = Math.addExact(category[1], r.actualMinor);
            category[2]++; if (r.actualMinor > i.plannedMinor) category[3]++;
            LocalDate date = LocalDate.parse(s.date);
            if (!date.isBefore(start) && !date.isAfter(end)) monthActual = Math.addExact(monthActual, r.actualMinor);
        }
        text(body, "Matched occurrences · all dates: estimated " + money(estimated, p.currency) + ", actual " + money(actual, p.currency) + ", " + variance(Math.subtractExact(estimated, actual), p.currency), 15);
        text(body, start + " – " + end + " · realistic plan " + money(total(p, "REALISTIC", start, end), p.currency) + " vs recorded " + money(monthActual, p.currency) + ". Unrecorded expenses are not assumed to be savings.", 15);
        for (Map.Entry<String, long[]> entry : categories.entrySet()) {
            long[] c = entry.getValue();
            text(body, entry.getKey() + ": " + c[3] + " of " + c[2] + " recorded occurrences over estimate; " + variance(Math.subtractExact(c[0], c[1]), p.currency) + (c[3] >= 2 ? " · repeatedly exceeds estimates" : ""), 14);
        }
        text(body, "Daily outcomes are included; pending items are excluded. A payment linked to both an earlier scenario actual and a daily item is counted once. Below-plan variance includes skipped/cancelled items; use the daily summary for genuine savings. Correct daily-linked payments in their checklist.", 13);
    }
    private void planForm(ScenarioPlan old) {
        Form form = new Form();
        EditText name = form.field("Scenario name", old == null ? "" : old.name, false);
        EditText currency = form.field("Currency code", old == null ? defaultCurrency : old.currency, false);
        if (old != null) currency.setEnabled(false);
        EditText start = form.field("Projection start date · YYYY-MM-DD", old == null ? LocalDate.now().withDayOfMonth(1).toString() : old.startDate, false);
        text(form.body, "Applicable weekdays (ignored when custom dates are entered)", 14);
        CheckBox[] days = new CheckBox[7]; String[] names = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        for (int n = 0; n < 7; n++) { days[n] = new CheckBox(activity); days[n].setText(names[n]); days[n].setChecked(old == null || (old.weekdays & (1 << n)) != 0); form.body.addView(days[n]); }
        EditText cap = form.field("Applicable days per month · 0 = all; otherwise first N selected dates", old == null ? "0" : String.valueOf(old.monthlyDays), true);
        EditText dates = form.field("Optional custom dates · comma-separated YYYY-MM-DD", old == null ? "" : old.customDates, false);
        form.show(old == null ? "Create scenario" : "Edit scenario", () -> {
            ScenarioPlan p = old == null ? new ScenarioPlan() : copy(old);
            p.name = required(name); p.currency = value(currency).toUpperCase(Locale.ROOT); p.startDate = LocalDate.parse(value(start)).toString();
            p.weekdays = 0; for (int n = 0; n < 7; n++) if (days[n].isChecked()) p.weekdays |= 1 << n;
            p.monthlyDays = Integer.parseInt(value(cap)); p.customDates = value(dates);
            ScenarioRepository.validatePlan(p);
            model.write(() -> model.repository.savePlan(p));
        });
    }
    private void itemForm(ScenarioPlan p, ScenarioItem old) {
        Form form = new Form();
        EditText name = form.field("Expense name or description", old == null ? "" : old.name, false);
        EditText category = form.field("Category · your own name", old == null ? "" : old.category, false);
        EditText best = form.field("Best-case amount · " + p.currency, old == null ? "" : amount(old.bestMinor, p.currency), true);
        EditText realistic = form.field("Realistic-case amount · " + p.currency, old == null ? "" : amount(old.realisticMinor, p.currency), true);
        EditText worst = form.field("Worst-case amount · " + p.currency, old == null ? "" : amount(old.worstMinor, p.currency), true);
        Spinner frequency = form.choice("Frequency", new String[]{"ONCE", "DAILY", "WEEKLY", "MONTHLY", "CUSTOM"}, old == null ? "DAILY" : old.frequency);
        EditText interval = form.field("Custom: repeat every N applicable days (1–366)", old == null ? "1" : String.valueOf(old.customInterval), true);
        EditText notes = form.field("Notes · optional", old == null ? "" : old.notes, false);
        TextView preview = text(form.body, "Enter all three estimates to preview totals.", 16);
        Runnable update = () -> {
            try {
                ScenarioItem i = draft(old, p.id, name, category, notes, best, realistic, worst, frequency, interval, p.currency);
                List<ScenarioItem> list = new ArrayList<>(model.items(p.id));
                list.removeIf(existing -> old != null && existing.id == old.id); list.add(i);
                ScenarioEngine.Projection day = ScenarioRepository.project(p, list, new FinanceMath.DateRange(asOf, asOf)),
                        week = ScenarioRepository.project(p, list, Windows.isoWeek(asOf)),
                        month = ScenarioRepository.project(p, list, Windows.calendarMonth(asOf));
                StringBuilder result = new StringBuilder("Scenario totals including this item (as of " + asOf + "; week Mon–Sun; whole month):\n");
                for (int t = 0; t < 3; t++)
                    result.append(TYPES[t]).append(": day ").append(money(day.totals[t], p.currency)).append(" / week ").append(money(week.totals[t], p.currency)).append(" / month ").append(money(month.totals[t], p.currency)).append('\n');
                preview.setText(result);
            } catch (RuntimeException e) { preview.setText("Enter valid amounts and a custom interval from 1–366 to preview totals."); }
        };
        for (EditText field : new EditText[]{best, realistic, worst, interval}) field.addTextChangedListener(watcher(update));
        frequency.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { update.run(); }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        button(form.body, "Review recorded history for realistic estimate", () -> {
            String description = required(name);
            long sum = 0; int count = 0; String first = "9999", last = "";
            for (LedgerTransaction t : model.transactions) if (t.currency.equals(p.currency) && t.description.equalsIgnoreCase(description) && t.status.equals("POSTED")) {
                sum = Math.addExact(sum, t.amountMinor); count++; if (t.date.compareTo(first) < 0) first = t.date; if (t.date.compareTo(last) > 0) last = t.date;
            }
            if (count == 0) { info("No recorded history", "No posted expenses match this description and currency. Enter your own estimate."); return; }
            long average = BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 0, RoundingMode.HALF_UP).longValueExact();
            confirm("Use recorded average?", count + " matching expenses from " + first + " to " + last + ". Average per recorded expense: " + money(average, p.currency) + ". Review whether this matches one occurrence of this item.", () -> realistic.setText(amount(average, p.currency)));
        });
        update.run();
        form.show(old == null ? "Add expense item" : "Edit expense item", () -> {
            ScenarioItem i = draft(old, p.id, name, category, notes, best, realistic, worst, frequency, interval, p.currency);
            ScenarioRepository.validateItem(i);
            model.write(() -> model.repository.saveItem(i));
        });
    }
    private ScenarioItem draft(ScenarioItem old, long id, EditText name, EditText category, EditText notes, EditText best, EditText realistic, EditText worst, Spinner frequency, EditText interval, String currency) {
        ScenarioItem i = new ScenarioItem(); i.scenarioId = id;
        if (old != null) { i.id = old.id; i.position = old.position; }
        i.name = value(name); i.category = value(category); i.notes = value(notes);
        i.bestMinor = parse(best, currency); i.realisticMinor = parse(realistic, currency); i.worstMinor = parse(worst, currency);
        i.frequency = frequency.getSelectedItem().toString(); i.customInterval = Integer.parseInt(value(interval));
        return i;
    }
    private void actualForm(ScenarioPlan p, ScenarioItem i) {
        long revision = latestRevision(p.id);
        Form form = new Form();
        text(form.body, "Record one occurrence. Nothing is posted until you confirm the amount and date.", 14);
        Spinner type = form.choice("Compare against", TYPES, "REALISTIC");
        EditText amount = form.field("Actual amount · " + p.currency, "", true);
        EditText date = form.field("Date · YYYY-MM-DD", LocalDate.now().toString(), false);
        EditText notes = form.field("Notes · optional", "", false);
        String reference = "scenario:" + UUID.randomUUID();
        form.show("Actual expense · " + i.name, () -> {
            long actual = parse(amount, p.currency); if (actual <= 0) throw new IllegalArgumentException("Actual expense must be positive");
            String when = LocalDate.parse(value(date)).toString(), selected = type.getSelectedItem().toString(), memo = value(notes);
            long estimate = ScenarioRepository.estimate(i, selected);
            confirm("Record actual expense?", i.name + " · " + i.category + "\n" + when + "\nActual " + money(actual, p.currency) + "\n" + selected + " estimate " + money(estimate, p.currency) + "\nThis creates one expense in Activity.", () -> model.write(() -> model.repository.recordActual(i.id, selected, estimate, actual, when, memo, reference, revision)));
        });
    }
    private void budgetForm(ScenarioPlan p) {
        long revision = latestRevision(p.id);
        Form form = new Form();
        Spinner type = form.choice("Estimate type", TYPES, "REALISTIC");
        LocalDate planStart = LocalDate.parse(p.startDate), monthStart = Windows.calendarMonth(asOf).start;
        LocalDate defaultStart = monthStart.isBefore(planStart) ? planStart : monthStart;
        EditText start = form.field("Budget start · YYYY-MM-DD", defaultStart.toString(), false);
        EditText end = form.field("Budget end · YYYY-MM-DD", YearMonth.from(defaultStart).atEndOfMonth().toString(), false);
        ScenarioEngine.Projection planned = ScenarioRepository.project(p, model.items(p.id), model.incomes(p.id), new FinanceMath.DateRange(defaultStart, YearMonth.from(defaultStart).atEndOfMonth()));
        EditText income = form.field("Planned income for this budget · " + p.currency, planned.hasIncome ? amount(planned.income[1], p.currency) : "", true);
        form.show("Propose budget", () -> {
            String selected = type.getSelectedItem().toString(); LocalDate from = LocalDate.parse(value(start)), to = LocalDate.parse(value(end));
            if (from.isBefore(LocalDate.parse(p.startDate)) || from.isAfter(to)) throw new IllegalArgumentException("Budget dates must be ordered and start on or after the scenario start");
            if (model.items(p.id).isEmpty()) throw new IllegalArgumentException("Add expense items first");
            long total = total(p, selected, from, to), inc = parse(income, p.currency);
            if (inc < total) throw new IllegalArgumentException("Planned income must cover " + money(total, p.currency) + " of category allocations");
            confirm("Create this budget?", p.name + " · " + selected + "\n" + from + " to " + to + "\nCategory allocations: " + money(total, p.currency) + "\nPlanned income: " + money(inc, p.currency) + "\nNo income or expense transactions will be created.", () -> model.write(() -> model.repository.createBudget(p.id, selected, from.toString(), to.toString(), inc, revision)));
        });
    }
    private void compare() {
        LinearLayout body = column();
        text(body, "Amounts remain in each scenario’s currency; no exchange rates are assumed. Each column shows the dates and applicable days used.", 14);
        HorizontalScrollView scroll = new HorizontalScrollView(activity); body.addView(scroll);
        TableLayout table = new TableLayout(activity); scroll.addView(table);
        List<ScenarioPlan> plans = new ArrayList<>(); for (ScenarioPlan p : model.plans) if (!p.archived) plans.add(p);
        if (plans.isEmpty()) { info("Compare scenarios", "Create a scenario first."); return; }
        FinanceMath.DateRange month = Windows.calendarMonth(asOf);
        String[] header = new String[plans.size() + 1]; header[0] = month.start + " – " + month.end;
        for (int n = 0; n < plans.size(); n++) header[n + 1] = plans.get(n).name + "\n" + plans.get(n).currency;
        row(table, header);
        try {
            ScenarioEngine.Projection[] projections = new ScenarioEngine.Projection[plans.size()];
            for (int n = 0; n < plans.size(); n++) projections[n] = ScenarioRepository.project(plans.get(n), model.items(plans.get(n).id), month);
            for (int t = 0; t < 3; t++) {
                String[] values = new String[plans.size() + 1]; values[0] = TYPES[t];
                for (int n = 0; n < plans.size(); n++) values[n + 1] = money(projections[n].totals[t], plans.get(n).currency);
                row(table, values);
            }
            String[] days = new String[plans.size() + 1]; days[0] = "Applicable days";
            for (int n = 0; n < plans.size(); n++) days[n + 1] = String.valueOf(projections[n].applicableDays);
            row(table, days);
        } catch (RuntimeException error) { text(body, "Unable to compare: " + error.getMessage(), 15); }
        show("Scenario comparison", body);
    }
    private void history(ScenarioPlan p) {
        LinearLayout body = column(); text(body, "Saved versions · newest first. Each version retains its original schedule, currency, items and estimates.", 14);
        FinanceMath.DateRange month = Windows.calendarMonth(asOf);
        text(body, "Totals for " + month.start + " – " + month.end + ", recalculated from each saved version.", 14);
        TableLayout table = table(body); row(table, "Saved version", "Best", "Realistic", "Worst");
        for (ScenarioRevision revision : model.revisions) if (revision.scenarioId == p.id) {
            try {
                JSONObject snapshot = new JSONObject(revision.snapshot), json = snapshot.getJSONObject("plan");
                ScenarioPlan saved = new ScenarioPlan(); saved.name = json.getString("name"); saved.currency = json.getString("currency"); saved.startDate = json.getString("startDate");
                saved.weekdays = json.getInt("weekdays"); saved.monthlyDays = json.getInt("monthlyDays"); saved.customDates = json.getString("customDates");
                String[] dayNames = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
                List<String> selectedDays = new ArrayList<>(); for (int d = 0; d < 7; d++) if ((saved.weekdays & (1 << d)) != 0) selectedDays.add(dayNames[d]);
                List<ScenarioItem> savedItems = new ArrayList<>(); StringBuilder descriptions = new StringBuilder(saved.name + "\nFrom " + saved.startDate + " · " + saved.currency + "\nWeekdays: " + String.join(", ", selectedDays) + "\nMonthly day limit: " + (saved.monthlyDays == 0 ? "all selected days" : saved.monthlyDays) + "\nCustom dates: " + saved.customDates + "\n");
                if (json.optBoolean("hasIncome")) descriptions.append("Expected income: ").append(money(json.getLong("incomeMinor"), saved.currency)).append('\n');
                JSONArray savedIncomes = snapshot.optJSONArray("incomes");
                if (savedIncomes != null) for (int n = 0; n < savedIncomes.length(); n++) {
                    JSONObject line = savedIncomes.getJSONObject(n);
                    descriptions.append("Income: ").append(line.getString("name")).append(" · ").append(line.getString("frequency")).append(" · ")
                            .append(money(line.getLong("minMinor"), saved.currency)).append(" – ").append(money(line.getLong("typicalMinor"), saved.currency))
                            .append(" – ").append(money(line.getLong("maxMinor"), saved.currency)).append('\n');
                }
                JSONArray items = snapshot.getJSONArray("items");
                for (int n = 0; n < items.length(); n++) {
                    JSONObject item = items.getJSONObject(n); ScenarioItem i = new ScenarioItem();
                    i.bestMinor = item.getLong("bestMinor"); i.realisticMinor = item.getLong("realisticMinor"); i.worstMinor = item.getLong("worstMinor");
                    i.frequency = item.getString("frequency"); i.customInterval = item.getInt("customInterval");
                    i.name = item.getString("name"); i.category = item.getString("category"); savedItems.add(i);
                    descriptions.append(n + 1).append(". ").append(item.getString("name")).append(" · ").append(item.getString("category")).append("\nBest ").append(money(i.bestMinor, saved.currency)).append(" / realistic ").append(money(i.realisticMinor, saved.currency)).append(" / worst ").append(money(i.worstMinor, saved.currency)).append("\n").append(i.frequency).append(" · custom interval ").append(i.customInterval).append("\n").append(item.getString("notes")).append("\n\n");
                }
                long[] totals = ScenarioRepository.project(saved, savedItems, month).totals;
                String title = "#" + revision.id + " · " + DateFormat.getDateTimeInstance().format(new Date(revision.createdAt));
                row(table, title, money(totals[0], saved.currency), money(totals[1], saved.currency), money(totals[2], saved.currency));
                button(body, "View version #" + revision.id, () -> info(title, descriptions.toString()));
            } catch (Exception error) { text(body, "Version #" + revision.id + " could not be displayed.", 14); }
        }
        show("Estimate history · " + p.name, body);
    }
    private static final String[] INCOME_FREQUENCIES = {ScenarioIncome.MONTHLY, ScenarioIncome.WEEKLY, ScenarioIncome.DAILY};
    private void incomeSection(LinearLayout body, ScenarioPlan p) {
        text(body, "Income", 20);
        List<ScenarioIncome> lines = model.incomes(p.id);
        if (lines.isEmpty()) text(body, "No income yet. Add what you expect to receive: lowest, usual and highest amounts.", 14);
        for (ScenarioIncome line : lines) {
            String when = ScenarioIncome.MONTHLY.equals(line.frequency) ? "monthly on day " + line.byMonthDay
                    : ScenarioIncome.WEEKLY.equals(line.frequency) ? "weekly" : "each planned day";
            text(body, line.name + " · " + when + "\nLowest " + money(line.minMinor, p.currency) + " · usual " + money(line.typicalMinor, p.currency)
                    + " · highest " + money(line.maxMinor, p.currency), 15);
            if (!p.archived) {
                LinearLayout row = new LinearLayout(activity); body.addView(row);
                button(row, "Edit income", () -> incomeForm(p, line));
                button(row, "Remove income", () -> confirm("Remove " + line.name + "?", "Only this plan changes. Your recorded income is not affected.",
                        () -> model.write(() -> model.repository.removeIncome(line.id))));
            }
        }
        if (p.archived) return;
        button(body, "+ Add income", () -> incomeForm(p, null));
        List<IncomeSource> sources = new ArrayList<>();
        for (IncomeSource source : model.incomeSources) if (source.currency.equals(p.currency) && "ACTIVE".equals(source.status)) sources.add(source);
        if (!sources.isEmpty()) button(body, "Copy from your income sources", () -> {
            String[] names = new String[sources.size()];
            for (int n = 0; n < names.length; n++) names[n] = sources.get(n).name;
            new MaterialAlertDialogBuilder(activity).setTitle("Copy which income?").setItems(names, (d, which) -> {
                try { incomeForm(p, model.repository.proposeFromSource(p.id, sources.get(which).id)); }
                catch (RuntimeException error) { info("Cannot copy", error.getMessage()); }
            }).show();
        });
    }
    /** {@code old} may be an unsaved proposal (id 0) copied from a real income source. */
    private void incomeForm(ScenarioPlan p, ScenarioIncome old) {
        Form form = new Form();
        EditText name = form.field("Income name, e.g. Salary or Boda earnings", old == null ? "" : old.name, false);
        Spinner frequency = form.choice("How often", INCOME_FREQUENCIES, old == null ? ScenarioIncome.MONTHLY : old.frequency);
        EditText day = form.field("Pay day for monthly income · 1–31 (31 = last day)", old == null ? "1" : String.valueOf(old.byMonthDay), true);
        EditText min = form.field("Lowest amount · worst case", old == null ? "" : amount(old.minMinor, p.currency), true);
        EditText typical = form.field("Usual amount · realistic case", old == null ? "" : amount(old.typicalMinor, p.currency), true);
        EditText max = form.field("Highest amount · best case", old == null ? "" : amount(old.maxMinor, p.currency), true);
        text(form.body, "Weekly income repeats every 7 days from the plan start. Daily income is paid on each planned day. This changes only the plan, never your recorded income.", 13);
        form.show(old == null || old.id == 0 ? "Add income" : "Edit income", () -> {
            ScenarioIncome line = new ScenarioIncome();
            if (old != null) { line.id = old.id; line.incomeKey = old.incomeKey; line.incomeSourceId = old.incomeSourceId; line.position = old.position; line.createdAt = old.createdAt; }
            line.scenarioId = p.id; line.name = required(name); line.frequency = frequency.getSelectedItem().toString();
            line.byMonthDay = Integer.parseInt(value(day).isEmpty() ? "1" : value(day));
            line.typicalMinor = parse(typical, p.currency);
            line.minMinor = value(min).isEmpty() ? line.typicalMinor : parse(min, p.currency);
            line.maxMinor = value(max).isEmpty() ? line.typicalMinor : parse(max, p.currency);
            ScenarioRepository.validateIncome(line);
            model.write(() -> model.repository.saveIncome(line));
        });
    }
    private long total(ScenarioPlan p, String type, LocalDate from, LocalDate to) {
        return ScenarioRepository.project(p, model.items(p.id), new FinanceMath.DateRange(from, to)).total(type);
    }
    private ScenarioPlan copy(ScenarioPlan p) {
        ScenarioPlan copy = new ScenarioPlan(); copy.id = p.id; copy.name = p.name; copy.currency = p.currency;
        copy.startDate = p.startDate; copy.weekdays = p.weekdays; copy.monthlyDays = p.monthlyDays; copy.customDates = p.customDates;
        copy.hasIncome = p.hasIncome; copy.incomeMinor = p.incomeMinor; copy.archived = p.archived; return copy;
    }
    private String money(long value, String currency) { return FinanceMath.formatMoney(value, currency); }
    private String amount(long value, String currency) { return BigDecimal.valueOf(value, FinanceMath.precision(currency)).toPlainString(); }
    private String variance(long difference, String currency) { return difference >= 0 ? "below plan " + money(difference, currency) : "over plan " + money(Math.negateExact(difference), currency); }
    private long parse(EditText field, String currency) { long value = FinanceMath.parseMoney(value(field), currency); if (value < 0) throw new IllegalArgumentException("Amounts must not be negative"); return value; }
    private String value(EditText field) { return field.getText().toString().trim(); }
    private String required(EditText field) { String text = value(field); if (text.isEmpty()) throw new IllegalArgumentException("Enter a name or description"); return text; }
    private LinearLayout column() { LinearLayout view = new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL); int p = dp(16); view.setPadding(p, p, p, p); return view; }
    private LinearLayout box(LinearLayout parent) { LinearLayout view = column(); parent.addView(view); return view; }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    private TextView text(LinearLayout parent, String value, int size) { TextView view = new TextView(activity); view.setText(value); view.setTextSize(size); view.setPadding(0, dp(8), 0, dp(8)); parent.addView(view); return view; }
    private void button(LinearLayout parent, String label, Runnable action) {
        Button view = new Button(activity); view.setText(label); view.setAllCaps(false); parent.addView(view);
        view.setOnClickListener(v -> { try { action.run(); } catch (RuntimeException error) { info("Review input", error.getMessage() == null ? "Check the entered values" : error.getMessage()); } });
    }
    private TableLayout table(LinearLayout parent) { HorizontalScrollView scroll = new HorizontalScrollView(activity); parent.addView(scroll); TableLayout table = new TableLayout(activity); scroll.addView(table); return table; }
    private void row(TableLayout table, String... cells) { TableRow row = new TableRow(activity); for (String value : cells) { TextView cell = new TextView(activity); cell.setText(value); cell.setTextSize(14); cell.setMaxWidth(dp(220)); cell.setPadding(dp(12), dp(12), dp(12), dp(12)); row.addView(cell); } table.addView(row); }
    private androidx.appcompat.app.AlertDialog show(String title, LinearLayout body) { ScrollView scroll = new ScrollView(activity); scroll.addView(body); return new MaterialAlertDialogBuilder(activity).setTitle(title).setView(scroll).setPositiveButton("Close", null).show(); }
    private void info(String title, String message) { new MaterialAlertDialogBuilder(activity).setTitle(title).setMessage(message).setPositiveButton("OK", null).show(); }
    private void confirm(String title, String message, Runnable action) { new MaterialAlertDialogBuilder(activity).setTitle(title).setMessage(message).setNegativeButton("Cancel", null).setPositiveButton("Confirm", (d, w) -> action.run()).show(); }
    private TextWatcher watcher(Runnable update) { return new TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int c, int f) {} public void onTextChanged(CharSequence s, int a, int b, int c) { update.run(); } public void afterTextChanged(Editable e) {} }; }
    private final class Form {
        final LinearLayout body = column();
        EditText field(String label, String initial, boolean numeric) { TextView caption = text(body, label, 14); EditText input = new EditText(activity); input.setId(View.generateViewId()); caption.setLabelFor(input.getId()); input.setText(initial); input.setSingleLine(false); if (numeric) input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL); body.addView(input); return input; }
        Spinner choice(String label, String[] options, String selected) { text(body, label, 14); Spinner spinner = new Spinner(activity); spinner.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, options)); for (int n = 0; n < options.length; n++) if (options[n].equals(selected)) spinner.setSelection(n); body.addView(spinner); return spinner; }
        void show(String title, Runnable save) {
            ScrollView scroll = new ScrollView(activity); scroll.addView(body);
            androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(activity).setTitle(title).setView(scroll).setNegativeButton("Cancel", null).setPositiveButton("Review / save", null).create();
            dialog.setOnShowListener(ignored -> dialog.getButton(-1).setOnClickListener(view -> {
                try { save.run(); dialog.dismiss(); } catch (RuntimeException error) { info("Review input", error.getMessage() == null ? "Check the entered values" : error.getMessage()); }
            }));
            dialog.show();
        }
    }
}
