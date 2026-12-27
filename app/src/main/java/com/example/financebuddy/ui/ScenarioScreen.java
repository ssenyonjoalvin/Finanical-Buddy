package com.example.financebuddy.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.ui.common.Money;
import com.example.financebuddy.ui.common.PlainForm;
import com.example.financebuddy.ui.common.Ui;
import com.example.financebuddy.data.CashFlowInputs;
import com.example.financebuddy.data.BudgetLinks;
import com.example.financebuddy.data.WalletMath;
import com.example.financebuddy.ui.main.CategorySpinner;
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
    /** Plans have one amount per item, kept in the engine's middle case. What things really cost comes from the checklist. */
    private static final int PLANNED = 1;
    private static final String PLANNED_TYPE = ScenarioEngine.CASES[PLANNED];
    private final AppCompatActivity activity;
    private final Ui ui;
    private LinearLayout root;
    private final ScenarioViewModel model;
    private final String defaultCurrency;
    private final DailyTrackerScreen daily;
    /** S3, the scenario page: its column, which plan it shows and the Day/Week/Month/Year switch (0–3). */
    private LinearLayout pageRoot;
    private long pageId;
    public int pageWindow = 2;
    /** Projections are anchored on this date (today unless the user picks another), never on the plan start. */
    private LocalDate asOf = LocalDate.now();
    /** The planner's screen column (a new one each time its destination is shown). */
    public void setRoot(LinearLayout root) { this.root = root; }
    public ScenarioScreen(AppCompatActivity activity, LinearLayout root, ScenarioViewModel model, String currency) {
        this.activity = activity; this.root = root; this.model = model; defaultCurrency = currency; ui = new Ui(activity);
        daily = new DailyTrackerScreen(activity, model);
    }
    private boolean showArchived;
    /** S1: the scenario list. Each ★ Base shows its variants with how far they differ this month. */
    public void render() {
        root.removeAllViews();
        LinearLayout head = new LinearLayout(activity); head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = ui.text(head, "Plans", 26, 8, true, 0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        ui.outlinedButton(head, "+ New", this::createPlan);
        root.addView(head);
        text(root, "Plan before you spend. Every estimate is yours to enter.", 15);
        FinanceMath.DateRange month = Windows.calendarMonth(LocalDate.now());
        List<com.example.financebuddy.ui.planner.PlannerText.Group> groups = com.example.financebuddy.ui.planner.PlannerText.groups(model.plans, showArchived);
        if (groups.isEmpty()) text(root, model.plans.isEmpty() ? "Create a plan, then add your own expense items and estimates." : "All your plans are archived.", 16);
        for (com.example.financebuddy.ui.planner.PlannerText.Group g : groups) planCard(g, month);
        LinearLayout actions = new LinearLayout(activity); actions.setOrientation(LinearLayout.VERTICAL);
        root.addView(actions);
        int archived = 0; for (ScenarioPlan p : model.plans) if (p.archived) archived++;
        if (archived > 0) button(actions, showArchived ? "Hide archived" : "Show archived (" + archived + ")", () -> { showArchived = !showArchived; render(); });
    }

    private void planCard(com.example.financebuddy.ui.planner.PlannerText.Group g, FinanceMath.DateRange month) {
        ScenarioPlan p = g.plan;
        boolean variant = ScenarioPlan.VARIANT.equals(p.kind), base = ScenarioPlan.BASE.equals(p.kind);
        ScenarioPlan owner = variant ? planById(p.baseScenarioId) : null;
        LinearLayout box = ui.card(root);
        LinearLayout top = new LinearLayout(activity); top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView name = ui.text(top, (base ? "★ Base: " : "") + p.name + " (" + p.currency + ")" + (p.archived ? " · Archived" : ""), 18, 2, true, 0);
        name.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView total = ui.text(top, "", 16, 2, true, 0);
        total.setGravity(android.view.Gravity.END);
        box.addView(top);
        String schedule = variant ? "Based on " + (owner == null ? "a plan that was removed" : owner.name)
                : com.example.financebuddy.ui.planner.PlannerText.days(p.weekdays, p.monthlyDays, p.customDates) + " · from " + p.startDate;
        ui.text(box, schedule, 13, 2, false, ui.muted());
        long baseTotal = 0;
        try {
            ScenarioEngine.Projection pr = WhatIf.project(resolved(p).plan, month);
            baseTotal = pr.totals[1];
            total.setText(money(pr.totals[1], p.currency) + "\nPlanned / month");
            if (pr.hasIncome) ui.text(box, "Left after spending: " + money(pr.net(1), p.currency), 13, 2, false, ui.muted());
        } catch (RuntimeException e) { total.setText("—"); ui.text(box, "Review this plan’s schedule or amounts.", 13, 2, false, ui.muted()); }
        box.setOnClickListener(v -> { detail(p); });
        com.example.financebuddy.ui.common.A11y.onTap(box, "open this plan");
        box.setContentDescription(null);
        for (ScenarioPlan v : g.variants) {
            String delta;
            try {
                long d = Math.subtractExact(WhatIf.project(resolved(v).plan, month).totals[1], baseTotal);
                delta = com.example.financebuddy.ui.planner.PlannerText.signed(d, Money.bare(Math.abs(d), v.currency)) + (d > 0 ? " more" : d < 0 ? " less" : "");
            } catch (RuntimeException e) { delta = "needs review"; }
            TextView row = ui.text(box, "▸ " + v.name + (v.archived ? " · Archived" : "") + " (" + delta + ")", 14, 10, false, 0);
            row.setMinHeight(dp(48)); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setOnClickListener(x -> detail(v));
            com.example.financebuddy.ui.common.A11y.onTap(row, "open this plan");
            row.setContentDescription("Plan " + v.name + ", " + delta + " a month than " + p.name);
        }
    }
    /** "+ New" and the + button on Scenarios: S2, the new-scenario screen. */
    public void createPlan() { ((com.example.financebuddy.MainActivity) activity).newScenario(); }
    /** Routine › ⋯. */
    public void dailySummary() { daily.summary(null, defaultCurrency); }
    public void dailyChanges(String date) { daily.changes(date); }
    private long latestRevision(long id) {
        for (ScenarioRevision revision : model.revisions) if (revision.scenarioId == id) return revision.id;
        return 0;
    }
    public void refresh() {
        if (root != null) render();
    }
    /** Opens S3 for a plan: a screen of its own (Back returns to the list). */
    private void detail(ScenarioPlan p) { ((com.example.financebuddy.MainActivity) activity).openScenario(p.id); }
    /** Redraws the scenario page if it is showing. */
    private void redraw() { if (pageRoot != null && pageRoot.isAttachedToWindow()) page(pageRoot, pageId); }
    private boolean editable(ScenarioPlan p) { return !p.archived && !ScenarioPlan.VARIANT.equals(p.kind); }
    /**
     * S3: one scenario on its own screen. Best / realistic / worst for the chosen window (as of today), the
     * expense items (drag ≡ to reorder, swipe to remove with Undo, tap to open),
     * then the two next steps. Everything needed only now and then is behind ⋯ (progressive disclosure).
     */
    public void page(LinearLayout into, long id) {
        pageRoot = into; pageId = id;
        into.removeAllViews();
        ScenarioPlan p = planById(id);
        if (p == null) { text(into, "This plan was removed.", 16); return; }
        final ScenarioPlan plan = p;
        boolean editable = editable(p);
        LinearLayout top = new LinearLayout(activity); top.setGravity(android.view.Gravity.CENTER_VERTICAL); into.addView(top);
        TextView title = ui.text(top, p.name, 26, 8, true, 0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        ImageButton more = new ImageButton(activity); more.setImageResource(com.example.financebuddy.R.drawable.ic_k_more); more.setBackground(null);
        more.setImageTintList(android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(activity, com.example.financebuddy.R.color.fb_text)));
        more.setContentDescription("Plan options"); more.setOnClickListener(v -> planMenu(plan));
        top.addView(more, new LinearLayout.LayoutParams(dp(48), dp(48)));
        String kind = ScenarioPlan.BASE.equals(p.kind) ? "★ Base · " : ScenarioPlan.VARIANT.equals(p.kind) && planById(p.baseScenarioId) != null ? "Based on " + planById(p.baseScenarioId).name + " · " : "";
        ui.text(into, kind + com.example.financebuddy.ui.planner.PlannerText.days(p.weekdays, p.monthlyDays, p.customDates)
                + " · " + p.currency + " · from " + p.startDate + (p.archived ? " · Archived" : ""), 14, 2, false, ui.muted());
        new com.example.financebuddy.ui.common.HomeWidgets(ui).segmented(into, com.example.financebuddy.ui.planner.PlannerText.WINDOWS, pageWindow, i -> { pageWindow = i; redraw(); });
        LocalDate today = LocalDate.now();
        FinanceMath.DateRange window = com.example.financebuddy.ui.planner.PlannerText.window(pageWindow, asOf);
        try {
            ScenarioEngine.Projection pr = WhatIf.project(resolved(p).plan, window);
            String dates = window.start.equals(window.end) ? window.start.toString() : window.start + " – " + window.end;
            ui.text(into, com.example.financebuddy.ui.planner.PlannerText.windowTitle(pageWindow, asOf, today)
                    + (asOf.equals(today) ? " · " + dates : "") + " · " + pr.applicableDays + (pr.applicableDays == 1 ? " planned day" : " planned days"), 14, 10, false, 0);
            ui.text(into, money(pr.totals[PLANNED], p.currency), 26, 2, true, 0);
        } catch (RuntimeException error) { text(into, "Projection unavailable: " + error.getMessage(), 15); }
        if (!asOf.equals(today)) {
            ui.text(into, "Projected as of " + asOf + ", not today.", 13, 4, false, ui.muted());
            button(into, "Back to today", () -> { asOf = LocalDate.now(); redraw(); });
        }
        savingsIdeas(into, plan, editable);

        List<ScenarioItem> items = model.items(p.id);
        LinearLayout head = new LinearLayout(activity); head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView itemsTitle = ui.text(head, "Expense items (" + items.size() + ")", 20, 8, true, 0);
        itemsTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        androidx.core.view.ViewCompat.setAccessibilityHeading(itemsTitle, true);
        if (editable) ui.outlinedButton(head, "+ Add", () -> itemForm(plan, null));
        into.addView(head);
        if (ScenarioPlan.VARIANT.equals(p.kind)) ui.text(into, "This plan uses the items of the plan it is based on; change them there.", 13, 2, false, ui.muted());
        else if (items.isEmpty()) ui.text(into, "No items yet. Add what you expect to spend and how often.", 14, 4, false, 0);
        else {
            if (editable) ui.text(into, "Drag ≡ to reorder · swipe an item away to remove it", 13, 2, false, ui.muted());
            into.addView(com.example.financebuddy.ui.planner.PlanItemsList.create(activity, items, p.currency, editable, ui.muted(),
                    new com.example.financebuddy.ui.planner.PlanItemsList.Listener() {
                        @Override public void open(ScenarioItem item) { itemMenu(plan, item); }
                        @Override public void reorder(List<Long> ids) { model.write(() -> model.repository.reorder(plan.id, ids), () -> {}); }
                        @Override public void remove(ScenarioItem item) { removeItem(item); }
                    }));
        }
        androidx.core.view.ViewCompat.setAccessibilityHeading(ui.text(into, "Use this plan", 20, 8, true, 0), true);
        com.example.financebuddy.ui.common.Kit kit = new com.example.financebuddy.ui.common.Kit(ui);
        int green = androidx.core.content.ContextCompat.getColor(activity, com.example.financebuddy.R.color.fb_primary);
        LinearLayout uses = ui.card(into);
        com.example.financebuddy.ui.common.A11y.onTap(kit.row(uses, new com.example.financebuddy.ui.common.Kit.Icon(com.example.financebuddy.R.drawable.ic_k_chart, green),
                "Planned vs actual", "Did I spend what I planned?", "›", ui.muted(), () -> { actualMonth = YearMonth.now(); plannedVsActual(plan); }), "compare month by month");
        text(into, "Estimates only; actual expenses are recorded separately after you confirm them.", 13);
    }
    /** ⋯ on the plan page: what is needed only now and then. */
    private void planMenu(ScenarioPlan plan) {
        List<String> labels = new ArrayList<>(); List<Runnable> actions = new ArrayList<>();
        if (!ScenarioPlan.VARIANT.equals(plan.kind)) { labels.add("Edit plan & days"); actions.add(() -> planForm(plan)); }
        labels.add("Can I afford it?"); actions.add(() -> cashFlow(plan, plan.name, resolved(plan).plan));
        labels.add("Full breakdown"); actions.add(() -> { LinearLayout body = column(); breakdown(plan, body); show(plan.name, body); });
        labels.add("Project from another date"); actions.add(this::chooseDate);
        labels.add("Older versions"); actions.add(() -> history(plan));
        labels.add(plan.archived ? "Restore plan" : "Archive plan");
        actions.add(() -> confirm(plan.archived ? "Restore this plan?" : "Archive this plan?", "History and actual expenses will be preserved.", () -> {
            ScenarioPlan changed = copy(plan); changed.archived = !plan.archived;
            model.write(() -> model.repository.savePlan(changed));
        }));
        new com.example.financebuddy.ui.common.Kit(ui).sheet(plan.name, labels.toArray(new String[0]), actions.toArray(new Runnable[0]));
    }
    private void chooseDate() {
        Form form = new Form();
        EditText date = form.dateField("Project as of", asOf.toString());
        form.show("Projection date", () -> { asOf = com.example.financebuddy.ui.common.Dates.parse(value(date)); redraw(); });
    }
    /** Tapping an item: its amount and what can be done with it. */
    private void itemMenu(ScenarioPlan p, ScenarioItem item) {
        LinearLayout body = column();
        text(body, item.category + " · " + com.example.financebuddy.ui.planner.PlannerText.frequency(item.frequency, item.customInterval), 14);
        text(body, money(item.realisticMinor, p.currency) + " each time", 15);
        if (!item.notes.isEmpty()) text(body, item.notes, 14);
        androidx.appcompat.app.AlertDialog[] dialog = new androidx.appcompat.app.AlertDialog[1];
        if (editable(p)) {
            button(body, "Edit item", () -> { dialog[0].dismiss(); itemForm(p, item); });
            button(body, "Record actual expense", () -> { dialog[0].dismiss(); actualForm(p, item); });
            button(body, "Remove item", () -> { dialog[0].dismiss(); removeItem(item); });
        }
        dialog[0] = show(item.name, body);
    }
    /** Removes at once and offers Undo (the item keeps its history either way). */
    private void removeItem(ScenarioItem item) {
        model.write(() -> model.repository.remove(item.id), () ->
                com.google.android.material.snackbar.Snackbar.make(activity.findViewById(android.R.id.content), "Removed " + item.name, 6000)
                        .setAnchorView(activity.findViewById(com.example.financebuddy.R.id.navigation))   // above the tabs, not over them
                        .setAction("Undo", v -> model.write(() -> model.repository.restore(item.id), () -> {})).show());
    }
    /** ⋯ › Full breakdown: the plan's totals for every period and by category. */
    private void breakdown(ScenarioPlan p, LinearLayout body) {
        try {
            projections(body, p);
            categorySummary(body, p);
        } catch (RuntimeException error) { text(body, "Projection unavailable: " + error.getMessage(), 15); }
    }
    private void projections(LinearLayout body, ScenarioPlan p) {
        List<ScenarioItem> items = model.items(p.id);
        List<ScenarioIncome> incomes = model.incomes(p.id);
        text(body, "Projections · as of " + asOf, 20);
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
        row(table, "Window", "Days", "Planned");
        ScenarioEngine.Projection yearProjection = null;
        for (int n = 0; n < windows.size(); n++) {
            FinanceMath.DateRange w = windows.get(n);
            ScenarioEngine.Projection pr = ScenarioRepository.project(p, items, incomes, w);
            if (w == year) yearProjection = pr;
            row(table, labels.get(n) + "\n" + w.start + (w.start.equals(w.end) ? "" : " – " + w.end), String.valueOf(pr.applicableDays), money(pr.totals[PLANNED], p.currency));
        }
        row(table, "Average month\n(this year ÷ 12)", "", money(ScenarioEngine.perMonth(yearProjection.totals[PLANNED], 12), p.currency));
        text(body, "Daily items repeat on every selected day (the monthly day limit applies to daily items only). Weekly items repeat every 7 days from their first day. Monthly items occur on the first selected day of each month. Once occurs on the first selected day. Custom repeats every N selected days.", 13);
    }
    private void categorySummary(LinearLayout body, ScenarioPlan p) {
        FinanceMath.DateRange month = Windows.calendarMonth(asOf);
        text(body, "Category estimates · " + month.start + " – " + month.end, 19);
        TableLayout table = table(body); row(table, "Category", "Planned");
        Map<String, long[]> sums = ScenarioRepository.project(p, model.items(p.id), month).byCategory;
        for (Map.Entry<String, long[]> entry : sums.entrySet()) row(table, entry.getKey(), money(entry.getValue()[PLANNED], p.currency));
    }
    private void actualSummary(LinearLayout body, ScenarioPlan p) {
        text(body, "Every recorded expense", 20);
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
        long estimated = 0, actual = 0;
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
        }
        text(body, "Matched occurrences · all dates: estimated " + money(estimated, p.currency) + ", actual " + money(actual, p.currency) + ", " + variance(Math.subtractExact(estimated, actual), p.currency), 15);
        for (Map.Entry<String, long[]> entry : categories.entrySet()) {
            long[] c = entry.getValue();
            text(body, entry.getKey() + ": " + c[3] + " of " + c[2] + " recorded occurrences over estimate; " + variance(Math.subtractExact(c[0], c[1]), p.currency) + (c[3] >= 2 ? " · repeatedly exceeds estimates" : ""), 14);
        }
        text(body, "Daily outcomes are included; pending items are excluded. A payment linked to both an expense recorded earlier from the plan and a daily item is counted once. Below-plan variance includes skipped/cancelled items; use the daily summary for genuine savings. Correct daily-linked payments in their checklist.", 13);
    }
    private void planForm(ScenarioPlan old) {
        Form form = new Form();
        EditText name = form.field("Plan name", old == null ? "" : old.name, false);
        EditText currency = form.field("Currency code", old == null ? defaultCurrency : old.currency, false);
        if (old != null) currency.setEnabled(false);
        EditText start = form.dateField("Projection start date", old == null ? LocalDate.now().withDayOfMonth(1).toString() : old.startDate);
        text(form.body, "Applicable weekdays (ignored when custom dates are entered)", 14);
        CheckBox[] days = new CheckBox[7]; String[] names = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        for (int n = 0; n < 7; n++) { days[n] = new CheckBox(activity); days[n].setText(names[n]); days[n].setChecked(old == null || (old.weekdays & (1 << n)) != 0); form.body.addView(days[n]); }
        EditText cap = form.field("Applicable days per month · 0 = all; otherwise first N selected dates", old == null ? "0" : String.valueOf(old.monthlyDays), true);
        EditText dates = form.field("Optional custom dates · comma-separated YYYY-MM-DD", old == null ? "" : old.customDates, false);
        EditText buffer = form.field("Money to always keep aside (safety buffer) · optional", old == null || old.bufferMinor == 0 ? "" : amount(old.bufferMinor, old.currency), true);
        form.show(old == null ? "Create plan" : "Edit plan", () -> {
            ScenarioPlan p = old == null ? new ScenarioPlan() : copy(old);
            p.name = required(name); p.currency = value(currency).toUpperCase(Locale.ROOT); p.startDate = com.example.financebuddy.ui.common.Dates.parse(value(start)).toString();
            p.weekdays = 0; for (int n = 0; n < 7; n++) if (days[n].isChecked()) p.weekdays |= 1 << n;
            p.monthlyDays = Integer.parseInt(value(cap)); p.customDates = value(dates);
            p.bufferMinor = value(buffer).isEmpty() ? 0 : parse(buffer, p.currency);
            ScenarioRepository.validatePlan(p);
            model.write(() -> model.repository.savePlan(p));
        });
    }
    private void itemForm(ScenarioPlan p, ScenarioItem old) {
        Form form = new Form();
        EditText name = form.field("Expense name or description", old == null ? "" : old.name, false);
        CategorySpinner category = form.add("Category", CategorySpinner.named((com.example.financebuddy.MainActivity) activity, "Choose a category", old == null ? "" : old.category));
        EditText each = form.field("Amount each time · " + p.currency, old == null ? "" : amount(old.realisticMinor, p.currency), true);
        Spinner frequency = form.choice("Frequency", new String[]{"ONCE", "DAILY", "WEEKLY", "MONTHLY", "CUSTOM"}, old == null ? "DAILY" : old.frequency);
        EditText interval = form.field("Custom: repeat every N applicable days (1–366)", old == null ? "1" : String.valueOf(old.customInterval), true);
        EditText notes = form.field("Notes · optional", old == null ? "" : old.notes, false);
        TextView preview = text(form.body, "Enter an amount to preview totals.", 16);
        Runnable update = () -> {
            try {
                ScenarioItem i = draft(old, p.id, name, category, notes, each, frequency, interval, p.currency);
                List<ScenarioItem> list = new ArrayList<>(model.items(p.id));
                list.removeIf(existing -> old != null && existing.id == old.id); list.add(i);
                ScenarioEngine.Projection day = ScenarioRepository.project(p, list, new FinanceMath.DateRange(asOf, asOf)),
                        week = ScenarioRepository.project(p, list, Windows.isoWeek(asOf)),
                        month = ScenarioRepository.project(p, list, Windows.calendarMonth(asOf));
                preview.setText("With this item the plan costs " + money(day.totals[PLANNED], p.currency) + " on " + asOf + ", " + money(week.totals[PLANNED], p.currency)
                        + " that week and " + money(month.totals[PLANNED], p.currency) + " that month.");
            } catch (RuntimeException e) { preview.setText("Enter an amount and a custom interval from 1–366 to preview totals."); }
        };
        for (EditText field : new EditText[]{each, interval}) field.addTextChangedListener(watcher(update));
        frequency.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { update.run(); }
            public void onNothingSelected(AdapterView<?> parent) { }
        });
        button(form.body, "Use my recorded average", () -> {
            String description = required(name);
            long sum = 0; int count = 0; String first = "9999", last = "";
            for (LedgerTransaction t : model.transactions) if (t.currency.equals(p.currency) && t.description.equalsIgnoreCase(description) && t.status.equals("POSTED")) {
                sum = Math.addExact(sum, t.amountMinor); count++; if (t.date.compareTo(first) < 0) first = t.date; if (t.date.compareTo(last) > 0) last = t.date;
            }
            if (count == 0) { info("No recorded history", "No posted expenses match this description and currency. Enter your own estimate."); return; }
            long average = BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 0, RoundingMode.HALF_UP).longValueExact();
            confirm("Use recorded average?", count + " matching expenses from " + first + " to " + last + ". Average per recorded expense: " + money(average, p.currency) + ". Review whether this matches one occurrence of this item.", () -> each.setText(amount(average, p.currency)));
        });
        update.run();
        form.show(old == null ? "Add expense item" : "Edit expense item", () -> {
            ScenarioItem i = draft(old, p.id, name, category, notes, each, frequency, interval, p.currency);
            ScenarioRepository.validateItem(i);
            model.write(() -> model.repository.saveItem(i));
        });
    }
    private ScenarioItem draft(ScenarioItem old, long id, EditText name, CategorySpinner category, EditText notes, EditText each, Spinner frequency, EditText interval, String currency) {
        ScenarioItem i = new ScenarioItem(); i.scenarioId = id;
        if (old != null) { i.id = old.id; i.position = old.position; }
        i.name = value(name); i.category = category.name(); i.notes = value(notes);
        i.bestMinor = i.realisticMinor = i.worstMinor = parse(each, currency);
        i.frequency = frequency.getSelectedItem().toString(); i.customInterval = Integer.parseInt(value(interval));
        return i;
    }
    private void actualForm(ScenarioPlan p, ScenarioItem i) {
        long revision = latestRevision(p.id);
        Form form = new Form();
        text(form.body, "Record one occurrence. Nothing is posted until you confirm the amount and date.", 14);
        EditText amount = form.field("Actual amount · " + p.currency, "", true);
        EditText date = form.dateField("Date", LocalDate.now().toString());
        EditText notes = form.field("Notes · optional", "", false);
        String reference = "scenario:" + UUID.randomUUID();
        form.show("Actual expense · " + i.name, () -> {
            long actual = parse(amount, p.currency); if (actual <= 0) throw new IllegalArgumentException("Actual expense must be positive");
            String when = com.example.financebuddy.ui.common.Dates.parse(value(date)).toString(), selected = PLANNED_TYPE, memo = value(notes);
            long estimate = ScenarioRepository.estimate(i, selected);
            confirm("Record actual expense?", i.name + " · " + i.category + "\n" + when + "\nActual " + money(actual, p.currency) + "\nPlanned " + money(estimate, p.currency) + "\nThis creates one expense in Activity.", () -> model.write(() -> model.repository.recordActual(i.id, selected, estimate, actual, when, memo, reference, revision)));
        });
    }
    // ---- S6: history, a screen of its own (screen 13) ------------------------------------------------
    private void history(ScenarioPlan p) { ((com.example.financebuddy.MainActivity) activity).openHistory(p.id); }
    /** Every saved version, newest first: its planned month, what changed, and restore as something new. */
    public void historyPage(LinearLayout into, long id) {
        into.removeAllViews();
        ScenarioPlan p = planById(id);
        if (p == null) { text(into, "This plan was removed.", 16); return; }
        TextView title = ui.text(into, "History · " + p.name, 24, 8, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        FinanceMath.DateRange month = Windows.calendarMonth(asOf);
        ui.text(into, "Every change is kept. Totals are each version's planned spending for " + month.start + " – " + month.end
                + ". Restoring creates something new; " + p.name + " itself is never overwritten.", 14, 4, false, ui.muted());
        List<ScenarioRevision> revisions = new ArrayList<>();
        for (ScenarioRevision r : model.revisions) if (r.scenarioId == p.id) revisions.add(r);
        revisions.sort((x, y) -> Long.compare(x.id, y.id));
        long[] totals = new long[revisions.size()]; int[] counts = new int[revisions.size()];
        ScenarioRepository.Version[] versions = new ScenarioRepository.Version[revisions.size()];
        for (int n = 0; n < revisions.size(); n++) {
            try {
                ScenarioRepository.Version v = ScenarioRepository.version(revisions.get(n).snapshot);
                versions[n] = v;
                if (ScenarioPlan.VARIANT.equals(v.plan.kind)) {
                    ScenarioPlan base = planById(v.plan.baseScenarioId);
                    WhatIf.Result r = WhatIf.apply(resolved(base).plan, v.deltas);
                    totals[n] = WhatIf.project(r.plan, month).totals[1]; counts[n] = v.deltas.size();
                } else { totals[n] = ScenarioRepository.project(v.plan, v.items, month).totals[1]; counts[n] = v.items.size(); }
            } catch (RuntimeException e) { versions[n] = null; }
        }
        boolean variant = ScenarioPlan.VARIANT.equals(p.kind);
        for (int n = revisions.size() - 1; n >= 0; n--) {
            ScenarioRevision r = revisions.get(n);
            ScenarioRepository.Version v = versions[n];
            LinearLayout card = ui.card(into);
            boolean latest = n == revisions.size() - 1;
            ui.text(card, "Version " + (n + 1) + (latest ? " · current" : ""), 17, 2, true, 0);
            ui.text(card, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(r.createdAt)), 13, 2, false, ui.muted());
            if (v == null) { ui.text(card, "This version cannot be read.", 14, 2, false, 0); continue; }
            ui.text(card, "Planned this month: " + money(totals[n], p.currency) + (variant ? " · " + counts[n] + (counts[n] == 1 ? " change" : " changes") : " · " + counts[n] + (counts[n] == 1 ? " item" : " items")), 14, 2, false, 0);
            if (n > 0 && versions[n - 1] != null)
                ui.text(card, com.example.financebuddy.ui.planner.PlannerText.versionChange(totals[n - 1], totals[n], counts[n - 1], counts[n], a -> num(a, p.currency))
                        .replace("item", variant ? "change" : "item"), 14, 2, false, 0);
            else if (n == 0) ui.text(card, "First saved version", 14, 2, false, 0);
            LinearLayout actions = new LinearLayout(activity); card.addView(actions);
            final int number = n + 1;
            ui.outlinedButton(actions, "View", () -> info("Version " + number, describe(v, p.currency)));
            if (!latest) {
                View restore = ui.outlinedButton(actions, "Restore as new plan", () -> {
                    Form form = new Form();
                    EditText name = form.field("Name for the restored copy", p.name + " (version " + number + ")", false);
                    form.show("Restore as a new plan", () -> {
                        String chosen = required(name); long[] created = new long[1];
                        model.write(() -> created[0] = model.repository.restoreAsNew(r.id, chosen),
                                () -> ((com.example.financebuddy.MainActivity) activity).openScenario(created[0]));
                    });
                });
                ((LinearLayout.LayoutParams) restore.getLayoutParams()).setMarginStart(dp(8));
            }
        }
    }
    /** A saved version in words, for "View". */
    private String describe(ScenarioRepository.Version v, String currency) {
        StringBuilder out = new StringBuilder();
        ScenarioPlan saved = v.plan;
        out.append(saved.name).append("\n").append(com.example.financebuddy.ui.planner.PlannerText.days(saved.weekdays, saved.monthlyDays, saved.customDates))
                .append(" · from ").append(saved.startDate).append(" · ").append(saved.currency).append("\n\n");
        for (ScenarioIncome line : v.incomes)
            out.append("Income: ").append(line.name).append(" · ").append(money(line.typicalMinor, currency)).append("\n");
        int n = 0;
        for (ScenarioItem i : v.items)
            out.append(++n).append(". ").append(i.name).append(" · ").append(i.category).append(" · ")
                    .append(com.example.financebuddy.ui.planner.PlannerText.frequency(i.frequency, i.customInterval)).append("\n   ")
                    .append(num(i.realisticMinor, currency)).append("\n");
        if (!v.deltas.isEmpty()) {
            ScenarioPlan base = planById(saved.baseScenarioId);
            WhatIf.Plan basePlan = base == null ? null : resolved(base).plan;
            for (WhatIf.Delta d : v.deltas) out.append("• ").append(basePlan == null ? d.type.name() : describe(d, basePlan, currency)).append("\n");
        }
        return out.toString();
    }
    private ScenarioPlan planById(Long id) { if (id != null) for (ScenarioPlan p : model.plans) if (p.id == id) return p; return null; }
    /** Resolves from the rows the screen already holds (no database access on the main thread). */
    private WhatIf.Result resolved(ScenarioPlan p) {
        if (ScenarioPlan.VARIANT.equals(p.kind)) {
            ScenarioPlan base = planById(p.baseScenarioId);
            if (base == null) throw new IllegalArgumentException("Base plan is missing");
            return WhatIf.apply(resolved(base).plan, model.deltas(p.id));
        }
        return WhatIf.apply(ScenarioRepository.planOf(p, model.items(p.id), model.incomes(p.id)), Collections.emptyList());
    }
    /** 4.5: cuts down to the least the user has really paid (from the checklist), for one month. */
    private void savingsIdeas(LinearLayout into, ScenarioPlan plan, boolean editable) {
        if (ScenarioPlan.VARIANT.equals(plan.kind)) return;
        try {
            WhatIf.Plan resolvedPlan = resolved(plan).plan;
            if (resolvedPlan.items.isEmpty()) return;
            LocalDate from = asOf.isBefore(resolvedPlan.start) ? resolvedPlan.start : asOf;
            java.time.YearMonth month = java.time.YearMonth.from(from);
            List<com.example.financebuddy.domain.SavingsOpportunities.Idea> ideas = com.example.financebuddy.domain.SavingsOpportunities.of(resolvedPlan, daily.best(plan),
                    new FinanceMath.DateRange(month.atDay(1), month.atEndOfMonth()), 3);
            LinearLayout box = ui.card(into);
            String monthName = month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()) + " " + month.getYear();
            TextView title = ui.text(box, "Savings ideas · " + monthName, 17, 2, true, 0);
            androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
            if (ideas.isEmpty()) { ui.text(box, "When your checklist shows you paid less than planned for something, the saving shows up here.", 14, 2, false, ui.muted()); return; }
            for (com.example.financebuddy.domain.SavingsOpportunities.Idea idea : ideas) {
                ui.text(box, com.example.financebuddy.ui.planner.PlannerText.savingsIdea(idea.name, num(idea.cut(), plan.currency), idea.times, num(idea.saving, plan.currency)), 15, 6, false, 0);
                ui.text(box, num(idea.from, plan.currency) + " → " + num(idea.to, plan.currency) + " each time (the least you have paid)", 13, 0, false, ui.muted());
            }
            if (ideas.size() > 1) ui.text(box, "Together: " + num(com.example.financebuddy.domain.SavingsOpportunities.total(ideas), plan.currency) + " in " + monthName, 15, 6, true, 0);
            ui.text(box, editable ? "Ideas only. To use one, tap that item below and change its amount." : "Ideas only.", 12, 4, false, ui.muted());
        } catch (RuntimeException e) { /* the projection above already shows why */ }
    }
    private String describe(WhatIf.Delta d, WhatIf.Plan base, String currency) {
        String item = d.target; for (WhatIf.Item i : base.items) if (i.key.equals(d.target)) item = i.name;
        for (ScenarioEngine.IncomeLine l : base.incomes) if (l.key.equals(d.target)) item = l.name;
        Map<String, String> v = d.values;
        switch (d.type) {
            case SET_ITEM_AMOUNT: return item + " → " + money(Long.parseLong(v.get("amount")), currency) + ("ALL".equals(v.get("case")) || PLANNED_TYPE.equals(v.get("case")) ? "" : " (" + v.get("case").toLowerCase(Locale.ROOT) + ")");
            case SCALE_ITEMS: { int bp = Integer.parseInt(v.get("bp")); String what = d.target.startsWith("category:") ? d.target.substring(9) : item.replace("item:", "");
                return what + (bp >= 10_000 ? " +" : " −") + BigDecimal.valueOf(Math.abs(bp - 10_000), 2).stripTrailingZeros().toPlainString() + "%"; }
            case ADD_ITEM: return "Add " + v.get("name") + " · " + money(Long.parseLong(v.get("realistic")), currency) + " " + v.get("frequency").toLowerCase(Locale.ROOT);
            case REMOVE_ITEM: return "Stop " + item;
            case SET_INCOME: return item + " → " + money(Long.parseLong(v.get("typical")), currency);
            case ADD_INCOME: return "Add income " + v.get("name") + " · " + money(Long.parseLong(v.get("typical")), currency);
            case ADD_LOAN: return "Loan " + v.get("label") + " · " + money(Long.parseLong(v.get("principal")), currency) + " over " + v.get("count");
            case ONE_OFF: return "Buy " + v.get("label") + " on " + v.get("date") + " · " + money(Long.parseLong(v.get("amount")) + Long.parseLong(v.get("fee")), currency);
            default: return d.target.isEmpty() ? "Change working days" : "Change how often " + item + " happens";
        }
    }
    // ---- Cash flow and "Can I afford it?" (stage 3.5, spec §8) -------------------------------------------
    private FinanceViewModel.State finance() { return ((com.example.financebuddy.MainActivity) activity).financeData(); }
    private long liquid(String currency) {
        FinanceViewModel.State s = finance();
        return CashFlowInputs.free(s.accounts, WalletMath.balances(s.accounts, s.income, s.transactions, s.payments, s.transfers), WalletMath.reserved(s.reservations), currency);
    }
    private List<CashFlow.Event> debtsDue(String currency, LocalDate from) {
        FinanceViewModel.State s = finance();
        return CashFlowInputs.debtInstallments(s.debts, s.installments, s.payments, currency, from);
    }
    private List<CashFlow.Event> goalsDue(String currency, LocalDate from, LocalDate to) { return CashFlowInputs.goalContributions(finance().goals, currency, from, to); }
    private boolean flowYear;
    private androidx.appcompat.app.AlertDialog flowDialog;
    /** The plan's balance day by day, starting from today's liquid wallets. Reads only. */
    private void cashFlow(ScenarioPlan owner, String title, WhatIf.Plan plan) {
        if (flowDialog != null) flowDialog.dismiss();
        String c = owner.currency; LocalDate today = LocalDate.now();
        FinanceMath.DateRange window = new FinanceMath.DateRange(today, flowYear ? today.plusMonths(12).minusDays(1) : today.plusDays(CashFlow.HORIZON_DAYS - 1));
        List<CashFlow.Event> obligations = new ArrayList<>(debtsDue(c, today)); obligations.addAll(goalsDue(c, today, window.end));
        long opening = liquid(c);
        LinearLayout body = column();
        CashFlow.Timeline t;
        try { t = CashFlow.timeline(plan, PLANNED, opening, window, obligations); }
        catch (RuntimeException error) { info("Cash flow", error.getMessage()); return; }
        text(body, "Starts from " + money(opening, c) + " in your " + c + " cash, mobile money and current accounts today (wallets marked \"not for spending\" are left out).", 14);
        List<String> unscheduled = CashFlowInputs.debtsWithoutSchedule(finance().debts, finance().installments, c);
        if (!unscheduled.isEmpty()) text(body, "Not included: " + String.join(", ", unscheduled) + " (no repayment schedule). Add loan terms to include them.", 13);
        text(body, (flowYear ? "Next 12 months" : "Next 90 days") + " · amounts in " + c + " · includes today's planned spending, debt installments and goal contributions", 14);
        LinearLayout controls = new LinearLayout(activity); body.addView(controls);
        button(controls, flowYear ? "90 days" : "12 months", () -> { flowYear = !flowYear; cashFlow(owner, title, plan); });
        CashFlow.Day low = t.lowest();
        text(body, "Lowest balance: " + money(low.balance, c) + " on " + low.date, 18);
        CashFlow.Day below = t.firstBelow(owner.bufferMinor);
        if (owner.bufferMinor > 0 || below != null)
            text(body, below == null ? "Stays above the " + money(owner.bufferMinor, c) + " you keep aside."
                    : "Goes below " + (owner.bufferMinor == 0 ? "zero" : "the " + money(owner.bufferMinor, c) + " you keep aside") + " on " + below.date + ".", 15);
        TableLayout table = table(body);
        row(table, "Month", "In", "Out", "End · lowest");
        for (CashFlow.Month m : t.months())
            row(table, m.month.toString(), num(m.in, c), num(m.out, c), num(m.closing, c) + "\nlow " + num(m.lowest, c) + "\non " + m.lowestDate.getDayOfMonth() + " " + m.lowestDate.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()));
        button(body, "Can I afford…?", () -> affordForm(owner, plan));
        button(body, "Close", () -> flowDialog.dismiss());
        flowDialog = show("Cash flow · " + title, body);
    }
    private void affordForm(ScenarioPlan owner, WhatIf.Plan plan) {
        String c = owner.currency; FinanceViewModel.State s = finance();
        List<Account> wallets = new ArrayList<>();
        for (Account a : s.accounts) if (a.liquid && "ACTIVE".equals(a.status) && a.currency.equals(c)) wallets.add(a);
        String[] walletNames = new String[wallets.size() + 1]; walletNames[0] = "Not decided";
        for (int n = 0; n < wallets.size(); n++) walletNames[n + 1] = wallets.get(n).name;
        Form f = new Form();
        EditText price = f.field("Price · " + c, "", true);
        EditText date = f.dateField("When", LocalDate.now().toString());
        Spinner wallet = f.choice("Pay from", walletNames, walletNames[0]);
        EditText fee = f.field("Fee · leave empty to use your mobile money fee bands", "", true);
        EditText target = f.field("If not yet: target date to save by · optional", "", false);
        f.show("Can I afford it?", () -> {
            long p = parse(price, c); LocalDate when = com.example.financebuddy.ui.common.Dates.parse(value(date));
            if (when.isBefore(LocalDate.now())) throw new IllegalArgumentException("Choose today or a later date");
            String feeNote = "";
            long feeAmount;
            Account from = wallet.getSelectedItemPosition() == 0 ? null : wallets.get(wallet.getSelectedItemPosition() - 1);
            if (!value(fee).isEmpty()) feeAmount = parse(fee, c);
            else if (from != null && Account.MOBILE_MONEY.equals(from.type)) {
                Optional<Long> suggested = WalletMath.suggestFee(s.feeBands, from.provider, MobileMoneyFeeBand.PAY, c, p, when);
                feeAmount = suggested.orElse(0L);
                if (!suggested.isPresent()) feeNote = "No fee band of yours covers this payment, so the fee is counted as 0.";
            } else feeAmount = 0;
            LocalDate today = LocalDate.now();
            long liquid = liquid(c);
            List<CashFlow.Event> debts = debtsDue(c, today);
            List<CashFlow.Event> goals = goalsDue(c, today, today.plusDays(CashFlow.SEARCH_DAYS + CashFlow.HORIZON_DAYS));
            CashFlow.Check check = CashFlow.afford(plan, PLANNED, liquid, when, p, feeAmount, owner.bufferMinor, debts, goals);
            String saving = "";
            if (check.verdict == CashFlow.Verdict.NOT_YET && !value(target).isEmpty()) {
                List<CashFlow.Event> all = new ArrayList<>(debts); all.addAll(goals);
                LocalDate by = com.example.financebuddy.ui.common.Dates.parse(value(target));
                saving = "To buy on " + by + ", set aside about " + money(CashFlow.savingPerMonth(plan, PLANNED, liquid, today, by, Math.addExact(p, feeAmount), owner.bufferMinor, all), c) + " a month more than this plan leaves.";
            }
            verdict(check, c, feeNote, saving);
        });
    }
    private void verdict(CashFlow.Check k, String c, String feeNote, String saving) {
        LinearLayout body = column();
        String title;
        switch (k.verdict) {
            case YES: title = "Yes"; text(body, "You can pay " + money(k.price, c) + " on " + k.date + " and stay above what you keep aside for the next 90 days.", 16); break;
            case YES_BUT: title = "Yes, but…"; text(body, "You have room now, but afterwards your balance falls " + money(k.dipDepth, c) + " below what you keep aside, around " + k.dipDate + ".", 16); break;
            default: title = "Not yet";
                text(body, "You are " + money(k.shortfall, c) + " short.", 16);
                text(body, k.earliest == null ? "On this plan the purchase does not fit within the next year." : "Earliest date it fits and stays safe for 90 days: " + k.earliest + ".", 16);
        }
        text(body, "How this was worked out (until " + (k.nextIncome == null ? "90 days from now, as no income is certain" : "your next certain income on " + k.nextIncome) + "):", 14);
        TableLayout table = ui.keyValueTable(body);
        row(table, "Money in liquid wallets now", money(k.liquid, c));
        row(table, "− Planned spending and debt installments", money(k.obligations, c));
        row(table, "− Goal contributions", money(k.goals, c));
        row(table, "− Money you keep aside", money(k.buffer, c));
        row(table, "− Fee", money(k.fee, c));
        row(table, "= Free to spend", money(k.headroom, c));
        row(table, "Price", money(k.price, c));
        if (!feeNote.isEmpty()) text(body, feeNote, 13);
        if (!saving.isEmpty()) text(body, saving, 14);
        text(body, "Nothing has been recorded. This is a check only.", 13);
        show(title, body);
    }
    // ---- Planned vs actual (stage 3.6, spec §9.4) ------------------------------------------------------
    private YearMonth actualMonth = YearMonth.now();
    private androidx.appcompat.app.AlertDialog actualDialog;
    private void plannedVsActual(ScenarioPlan plan) {
        if (actualDialog != null) actualDialog.dismiss();
        String c = plan.currency; LocalDate today = LocalDate.now();
        LocalDate end = actualMonth.atEndOfMonth().isAfter(today) ? today : actualMonth.atEndOfMonth();
        LinearLayout body = column();
        LinearLayout controls = new LinearLayout(activity); body.addView(controls);
        button(controls, "◀ Earlier", () -> { actualMonth = actualMonth.minusMonths(1); plannedVsActual(plan); });
        if (actualMonth.isBefore(YearMonth.now())) button(controls, "Later ▶", () -> { actualMonth = actualMonth.plusMonths(1); plannedVsActual(plan); });
        if (end.isBefore(actualMonth.atDay(1))) { text(body, "This month has not started yet.", 15); actualDialog = show("Planned vs actual · " + actualMonth, body); return; }
        ForecastVsActual f;
        try {
            Map<Long, String> payments = BudgetLinks.paymentsOf(plan.id, model.items, model.actuals, model.dailySessions, model.dailyItems, model.dailyRecords);
            f = ForecastVsActual.of(resolved(plan).plan, 1, new FinanceMath.DateRange(actualMonth.atDay(1), end), BudgetLinks.actuals(payments, model.transactions, c));
        } catch (RuntimeException error) { info("Planned vs actual", error.getMessage()); return; }
        text(body, actualMonth + (end.equals(actualMonth.atEndOfMonth()) ? "" : " · up to today (" + end + ")") + " · the plan as it is now, against payments recorded from this plan and its daily checklist.", 13);
        if (f.lines.isEmpty()) text(body, "Nothing planned or recorded in these dates.", 15);
        else {
            String diff = f.difference() == 0 ? "exactly as planned" : (f.difference() > 0 ? "+" : "−") + money(Math.abs(f.difference()), c) + (f.difference() > 0 ? " more than planned" : " less than planned");
            text(body, "You planned " + money(f.planned, c) + ", you spent " + money(f.actual, c) + " (" + diff + ").", 18);
            ForecastVsActual.Line over = f.mostOver();
            if (over != null) text(body, over.category + " ran over on " + over.daysOver + " of " + over.plannedDays + " planned days.", 16);
            TableLayout table = table(body);
            row(table, "Category · " + c, "Planned", "Spent", "Difference", "Days over");
            for (ForecastVsActual.Line l : f.lines)
                row(table, l.category, num(l.planned, c), num(l.actual, c), twoLines(com.example.financebuddy.ui.planner.PlannerText.deltaWords(l.difference(), num(Math.abs(l.difference()), c))),
                        l.plannedDays == 0 ? "not planned" : l.daysOver + " of " + l.plannedDays);
        }
        text(body, "Only payments recorded through this plan count here. Expenses you add elsewhere are not matched to the plan.", 13);
        if (!ScenarioPlan.VARIANT.equals(plan.kind)) button(body, "What I really spend", () -> daily.summary(plan.id, plan.currency));
        actualSummary(body, plan);
        actualDialog = show("Planned vs actual · " + plan.name, body);
    }
    private ScenarioPlan copy(ScenarioPlan p) {
        ScenarioPlan copy = new ScenarioPlan(); copy.id = p.id; copy.name = p.name; copy.currency = p.currency;
        copy.startDate = p.startDate; copy.weekdays = p.weekdays; copy.monthlyDays = p.monthlyDays; copy.customDates = p.customDates;
        copy.hasIncome = p.hasIncome; copy.incomeMinor = p.incomeMinor; copy.archived = p.archived; return copy;
    }
    // Helpers forward to ui/common (step 4.1.1); the names stay so call sites are unchanged.
    private String money(long value, String currency) { return Money.format(value, currency); }
    private String amount(long value, String currency) { return Money.plain(value, currency); }
    private String num(long value, String currency) { return Money.bare(value, currency); }
    private long parse(EditText field, String currency) { return Money.parse(field, currency); }
    private String value(EditText field) { return Money.value(field); }
    private String required(EditText field) { return Money.required(field, "Enter a name or description"); }
    private LinearLayout column() { return ui.column(16, 16); }
    private LinearLayout box(LinearLayout parent) { LinearLayout view = column(); parent.addView(view); return view; }
    private int dp(int value) { return ui.dp(value); }
    private TextView text(LinearLayout parent, String value, int size) { return ui.text(parent, value, size, 8, false, 0); }
    private void button(LinearLayout parent, String label, Runnable action) { ui.plainButton(parent, label, action); }
    private TableLayout table(LinearLayout parent) { return ui.table(parent); }
    private void row(TableLayout table, String... cells) { ui.row(table, cells); }
    private androidx.appcompat.app.AlertDialog show(String title, LinearLayout body) { return ui.showClosable(title, body); }
    private void info(String title, String message) { ui.info(title, message); }
    private void confirm(String title, String message, Runnable action) { ui.confirm(title, message, "Confirm", action); }
    private static String twoLines(String delta) { return delta.replace(" higher", "\nhigher").replace(" lower", "\nlower"); }
    private String variance(long difference, String currency) { return difference >= 0 ? "below plan " + money(difference, currency) : "over plan " + money(Math.negateExact(difference), currency); }
    private TextWatcher watcher(Runnable update) { return new TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int c, int f) {} public void onTextChanged(CharSequence s, int a, int b, int c) { update.run(); } public void afterTextChanged(Editable e) {} }; }
    private final class Form extends PlainForm { Form() { super(ScenarioScreen.this.ui, "Review / save"); } }
}
