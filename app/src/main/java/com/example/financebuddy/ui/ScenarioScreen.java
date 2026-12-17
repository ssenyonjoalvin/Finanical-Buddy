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
    /** S1: the scenario list. Each ★ Base shows its variants with how far they differ (realistic, this month). */
    public void render() {
        root.removeAllViews();
        LinearLayout head = new LinearLayout(activity); head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = ui.text(head, "Scenarios", 26, 8, true, 0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        ui.outlinedButton(head, "+ New", this::createPlan);
        root.addView(head);
        text(root, "Plan before you spend. Every estimate is yours to enter.", 15);
        FinanceMath.DateRange month = Windows.calendarMonth(LocalDate.now());
        List<com.example.financebuddy.ui.planner.PlannerText.Group> groups = com.example.financebuddy.ui.planner.PlannerText.groups(model.plans, showArchived);
        if (groups.isEmpty()) text(root, model.plans.isEmpty() ? "Create a scenario, then add your own expense items and estimates." : "All your scenarios are archived.", 16);
        for (com.example.financebuddy.ui.planner.PlannerText.Group g : groups) planCard(g, month);
        LinearLayout actions = new LinearLayout(activity); actions.setOrientation(LinearLayout.VERTICAL);
        root.addView(actions);
        int open = 0, archived = 0; for (ScenarioPlan p : model.plans) if (p.archived) archived++; else open++;
        if (open >= 2) button(actions, "Compare scenarios side by side", this::compare);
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
        String schedule = variant ? "What-if of " + (owner == null ? "a plan that was removed" : owner.name)
                : com.example.financebuddy.ui.planner.PlannerText.days(p.weekdays, p.monthlyDays, p.customDates) + " · from " + p.startDate;
        ui.text(box, schedule, 13, 2, false, ui.muted());
        long baseTotal = 0;
        try {
            ScenarioEngine.Projection pr = WhatIf.project(resolved(p).plan, month);
            baseTotal = pr.totals[1];
            total.setText(money(pr.totals[1], p.currency) + "\nRealistic / month");
            if (pr.hasIncome) ui.text(box, "Left after spending: " + money(pr.net(1), p.currency), 13, 2, false, ui.muted());
        } catch (RuntimeException e) { total.setText("—"); ui.text(box, "Review this scenario’s schedule or amounts.", 13, 2, false, ui.muted()); }
        box.setOnClickListener(v -> { if (variant && owner != null) whatIf(owner, p); else detail(p); });
        com.example.financebuddy.ui.common.A11y.onTap(box, variant ? "open this what-if" : "open this plan");
        box.setContentDescription(null);
        for (ScenarioPlan v : g.variants) {
            String delta;
            try {
                long d = Math.subtractExact(WhatIf.project(resolved(v).plan, month).totals[1], baseTotal);
                delta = com.example.financebuddy.ui.planner.PlannerText.signed(d, Money.bare(Math.abs(d), v.currency)) + (d > 0 ? " more" : d < 0 ? " less" : "");
            } catch (RuntimeException e) { delta = "needs review"; }
            TextView row = ui.text(box, "▸ " + v.name + (v.archived ? " · Archived" : "") + " (" + delta + ")", 14, 10, false, 0);
            row.setMinHeight(dp(48)); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setOnClickListener(x -> whatIf(p, v));
            com.example.financebuddy.ui.common.A11y.onTap(row, "open this what-if");
            row.setContentDescription("What-if " + v.name + ", " + delta + " a month than " + p.name);
        }
    }
    /** "+ New" and the + button on Scenarios: S2, the new-scenario screen. */
    public void createPlan() { ((com.example.financebuddy.MainActivity) activity).newScenario(); }
    /** The Plan tab's Daily segment: the saved daily sessions, drawn into the tab. */
    public void dailyList(LinearLayout into) { daily.list(into); }
    /** S8: one day's checklist on its own screen (screen 15). */
    public void dailyPage(LinearLayout into, long sessionId) { daily.page(into, sessionId); }
    public void dailyAdd() { daily.addUnplanned(); }
    private long latestRevision(long id) {
        for (ScenarioRevision revision : model.revisions) if (revision.scenarioId == id) return revision.id;
        return 0;
    }
    public void refresh() {
        if (root != null) render();
        daily.refresh();
    }
    /** Opens S3 for a plan: a screen of its own (Back returns to the list). */
    private void detail(ScenarioPlan p) { ((com.example.financebuddy.MainActivity) activity).openScenario(p.id); }
    /** Redraws the scenario page if it is showing. */
    private void redraw() { if (pageRoot != null && pageRoot.isAttachedToWindow()) page(pageRoot, pageId); }
    private boolean editable(ScenarioPlan p) { return !p.archived && !ScenarioPlan.VARIANT.equals(p.kind); }
    /** The + button on the scenario page. */
    public void addItem() {
        ScenarioPlan p = planById(pageId);
        if (p != null && editable(p)) itemForm(p, null);
    }

    /**
     * S3: one scenario on its own screen. Best / realistic / worst for the chosen window (as of today), the
     * expense items (drag ≡ to reorder, swipe to remove with Undo, tap to open), income, then the tools.
     */
    public void page(LinearLayout into, long id) {
        pageRoot = into; pageId = id;
        into.removeAllViews();
        ScenarioPlan p = planById(id);
        if (p == null) { text(into, "This scenario was removed.", 16); return; }
        final ScenarioPlan plan = p;
        boolean editable = editable(p);
        TextView title = ui.text(into, p.name, 26, 8, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        String kind = ScenarioPlan.BASE.equals(p.kind) ? "★ Base · " : ScenarioPlan.VARIANT.equals(p.kind) ? "What-if · " : "";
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
            LinearLayout cards = new LinearLayout(activity);
            into.addView(cards);
            String[] names = {"Best", "Realistic", "Worst"};
            for (int c = 0; c < 3; c++) {
                LinearLayout box = new LinearLayout(activity); box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(12), dp(10), dp(12), dp(10));
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setCornerRadius(dp(16)); bg.setColor(androidx.core.content.ContextCompat.getColor(activity, com.example.financebuddy.R.color.fb_track));
                box.setBackground(bg);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
                if (c > 0) lp.setMarginStart(dp(8));
                cards.addView(box, lp);
                ui.text(box, names[c], 13, 0, false, ui.muted());
                ui.text(box, num(pr.totals[c], p.currency), c == 1 ? 18 : 16, 2, c == 1, 0);
                if (pr.hasIncome) ui.text(box, "Left " + num(pr.net(c), p.currency), 12, 0, false, ui.muted());
                box.setContentDescription(names[c] + " case: spend " + money(pr.totals[c], p.currency) + (pr.hasIncome ? ", left after spending " + money(pr.net(c), p.currency) : ""));
            }
            if (!pr.hasIncome) ui.text(into, "Add income below to see what is left after spending.", 13, 6, false, ui.muted());
        } catch (RuntimeException error) { text(into, "Projection unavailable: " + error.getMessage(), 15); }
        if (!asOf.equals(today)) ui.text(into, "Projected as of " + asOf + ", not today.", 13, 4, false, ui.muted());
        button(into, asOf.equals(today) ? "Project from another date" : "Back to today", () -> {
            if (!asOf.equals(LocalDate.now())) { asOf = LocalDate.now(); redraw(); return; }
            Form form = new Form();
            EditText date = form.field("Project as of · YYYY-MM-DD", asOf.toString(), false);
            form.show("Projection date", () -> { asOf = LocalDate.parse(value(date)); redraw(); });
        });
        LinearLayout actions = new LinearLayout(activity); into.addView(actions);
        if (editable) ui.outlinedButton(actions, "What if…?", () -> whatIf(plan, null));
        else if (ScenarioPlan.VARIANT.equals(p.kind) && planById(p.baseScenarioId) != null && !p.archived) ui.outlinedButton(actions, "Open what-if", () -> whatIf(planById(plan.baseScenarioId), plan));
        if (!p.archived) ui.outlinedButton(actions, "Daily checklist", () -> daily.start(plan));
        for (int n = 1; n < actions.getChildCount(); n++) ((LinearLayout.LayoutParams) actions.getChildAt(n).getLayoutParams()).setMarginStart(dp(8));
        savingsIdeas(into, plan, editable);

        List<ScenarioItem> items = model.items(p.id);
        LinearLayout head = new LinearLayout(activity); head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView itemsTitle = ui.text(head, "Expense items (" + items.size() + ")", 20, 8, true, 0);
        itemsTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        androidx.core.view.ViewCompat.setAccessibilityHeading(itemsTitle, true);
        if (editable) ui.outlinedButton(head, "+ Add", () -> itemForm(plan, null));
        into.addView(head);
        if (ScenarioPlan.VARIANT.equals(p.kind)) ui.text(into, "A what-if changes its base plan’s items; open it to see or change them.", 13, 2, false, ui.muted());
        else if (items.isEmpty()) ui.text(into, "No items yet. Add what you expect to spend: best, realistic and worst amounts.", 14, 4, false, 0);
        else {
            if (editable) ui.text(into, "Drag ≡ to reorder · swipe an item away to remove it", 13, 2, false, ui.muted());
            into.addView(com.example.financebuddy.ui.planner.PlanItemsList.create(activity, items, p.currency, editable, ui.muted(),
                    new com.example.financebuddy.ui.planner.PlanItemsList.Listener() {
                        @Override public void open(ScenarioItem item) { itemMenu(plan, item); }
                        @Override public void reorder(List<Long> ids) { model.write(() -> model.repository.reorder(plan.id, ids), () -> {}); }
                        @Override public void remove(ScenarioItem item) { removeItem(item); }
                    }));
        }
        if (!ScenarioPlan.VARIANT.equals(p.kind)) incomeSection(into, plan);
        text(into, "More", 20);
        button(into, "All windows, categories & planned vs actual", () -> { LinearLayout body = column(); fillDetail(plan, body); show(plan.name, body); });
        button(into, "Cash flow · Can I afford it?", () -> cashFlow(plan, plan.name, resolved(plan).plan));
        button(into, "Planned vs actual by month", () -> { actualMonth = YearMonth.now(); plannedVsActual(plan); });
        button(into, "Estimate history", () -> history(plan));
        if (!p.archived) button(into, "Propose a budget from this plan", () -> budgetForm(plan));
        if (!ScenarioPlan.VARIANT.equals(p.kind)) button(into, "Edit scenario & schedule", () -> planForm(plan));
        button(into, p.archived ? "Restore scenario" : "Archive scenario", () -> confirm(plan.archived ? "Restore scenario?" : "Archive scenario?", "History and actual expenses will be preserved.", () -> {
            ScenarioPlan changed = copy(plan); changed.archived = !plan.archived;
            model.write(() -> model.repository.savePlan(changed));
        }));
        text(into, "Estimates only; actual expenses are recorded separately after you confirm them.", 13);
    }
    /** Tapping an item: its estimates and what can be done with it. */
    private void itemMenu(ScenarioPlan p, ScenarioItem item) {
        LinearLayout body = column();
        text(body, item.category + " · " + com.example.financebuddy.ui.planner.PlannerText.frequency(item.frequency, item.customInterval), 14);
        text(body, "Best " + money(item.bestMinor, p.currency) + "\nRealistic " + money(item.realisticMinor, p.currency) + "\nWorst " + money(item.worstMinor, p.currency), 15);
        if (!item.notes.isEmpty()) text(body, item.notes, 14);
        androidx.appcompat.app.AlertDialog[] dialog = new androidx.appcompat.app.AlertDialog[1];
        if (editable(p)) {
            button(body, "Edit estimates", () -> { dialog[0].dismiss(); itemForm(p, item); });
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
    /** The older full report, now behind "All windows, categories & planned vs actual" on the page. */
    private void fillDetail(ScenarioPlan p, LinearLayout body) {
        try {
            projections(body, p);
            categorySummary(body, p);
            actualSummary(body, p);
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
        EditText buffer = form.field("Money to always keep aside (safety buffer) · optional", old == null || old.bufferMinor == 0 ? "" : amount(old.bufferMinor, old.currency), true);
        form.show(old == null ? "Create scenario" : "Edit scenario", () -> {
            ScenarioPlan p = old == null ? new ScenarioPlan() : copy(old);
            p.name = required(name); p.currency = value(currency).toUpperCase(Locale.ROOT); p.startDate = LocalDate.parse(value(start)).toString();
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
    // ---- S7: propose a budget, a screen of its own (screen 14) ---------------------------------------
    private void budgetForm(ScenarioPlan p) {
        proposalId = -1;   // a fresh proposal next time the screen is drawn
        ((com.example.financebuddy.MainActivity) activity).openProposal(p.id);
    }
    private long proposalId = -1;
    private int proposalCase = 1;
    private LocalDate proposalFrom, proposalTo;
    private String proposalIncome = "", proposalSavings = "", proposalDebt = "";
    private LinearLayout proposalRoot, proposalPreview;
    /** Typed values live in fields above, so data redraws never wipe them; only the preview is recomputed. */
    public void proposePage(LinearLayout into, long id) {
        if (into == proposalRoot && id == proposalId) { drawProposal(); return; }
        ScenarioPlan p = planById(id);
        into.removeAllViews();
        if (p == null) { text(into, "This scenario was removed.", 16); return; }
        WhatIf.Plan plan;
        try { plan = resolved(p).plan; } catch (RuntimeException e) { text(into, "This plan cannot be projected: " + e.getMessage(), 15); return; }
        if (id != proposalId) {
            LocalDate monthStart = Windows.calendarMonth(asOf).start;
            proposalFrom = monthStart.isBefore(plan.start) ? plan.start : monthStart;
            proposalTo = YearMonth.from(proposalFrom).atEndOfMonth();
            ScenarioEngine.Projection pr = ScenarioRepository.proposal(plan, proposalFrom, proposalTo);
            proposalIncome = pr.hasIncome ? amount(pr.income[1], p.currency) : "";
            proposalSavings = ""; proposalDebt = ""; proposalCase = 1;
        }
        proposalRoot = into; proposalId = id;
        TextView title = ui.text(into, "Propose budget from “" + p.name + "”", 24, 8, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        ui.text(into, "Nothing is created until you tap Create budget, and no income or expense is ever recorded from estimates.", 14, 2, false, ui.muted());
        new com.example.financebuddy.ui.common.HomeWidgets(ui).segmented(into, new String[]{"Best", "Realistic", "Worst"}, proposalCase, i -> { proposalCase = i; drawProposal(); });
        LinearLayout dates = new LinearLayout(activity); into.addView(dates);
        Button from = ui.plainButton(dates, "From " + proposalFrom, () -> { });
        Button to = ui.plainButton(dates, "To " + proposalTo, () -> { });
        from.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); to.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        from.setOnClickListener(v -> pickDate(proposalFrom, d -> { proposalFrom = d; from.setText("From " + d); if (proposalTo.isBefore(d)) { proposalTo = YearMonth.from(d).atEndOfMonth(); to.setText("To " + proposalTo); } drawProposal(); }));
        to.setOnClickListener(v -> pickDate(proposalTo, d -> { proposalTo = d; to.setText("To " + d); drawProposal(); }));
        proposalField(into, "Planned income for these dates · " + p.currency, proposalIncome, v -> proposalIncome = v);
        proposalField(into, "Savings reserve (optional)", proposalSavings, v -> proposalSavings = v);
        proposalField(into, "Debt reserve (optional)", proposalDebt, v -> proposalDebt = v);
        proposalPreview = new LinearLayout(activity); proposalPreview.setOrientation(LinearLayout.VERTICAL); into.addView(proposalPreview);
        proposalPreview.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        drawProposal();
    }
    private void pickDate(LocalDate current, java.util.function.Consumer<LocalDate> onPick) {
        new android.app.DatePickerDialog(activity, (v, y, m, d) -> onPick.accept(LocalDate.of(y, m + 1, d)), current.getYear(), current.getMonthValue() - 1, current.getDayOfMonth()).show();
    }
    private void proposalField(LinearLayout into, String hint, String value, java.util.function.Consumer<String> onChange) {
        TextView caption = ui.text(into, hint, 13, 4, false, ui.muted());
        EditText e = new EditText(activity); e.setId(View.generateViewId()); caption.setLabelFor(e.getId()); e.setText(value); com.example.financebuddy.ui.common.A11y.label(e, hint); e.setSaveEnabled(false); e.setMinimumHeight(dp(48));
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.addTextChangedListener(watcher(() -> { onChange.accept(value(e)); drawProposal(); }));
        into.addView(e, new LinearLayout.LayoutParams(-1, -2));
    }
    private long optionalAmount(String text, String currency, String what) {
        String t = text.trim().replace(",", "");
        if (t.isEmpty()) return 0;
        try { long v = FinanceMath.parseMoney(t, currency); if (v < 0) throw new NumberFormatException(); return v; }
        catch (RuntimeException e) { throw new IllegalArgumentException("Check the " + what); }
    }
    private void drawProposal() {
        if (proposalPreview == null) return;
        proposalPreview.removeAllViews();
        ScenarioPlan p = planById(proposalId);
        if (p == null) return;
        String cur = p.currency, type = TYPES[proposalCase];
        com.example.financebuddy.domain.BudgetProposal proposal; ScenarioEngine.Projection pr; long income, savings, debt;
        try {
            if (proposalFrom.isAfter(proposalTo)) throw new IllegalArgumentException("The end date is before the start date");
            WhatIf.Plan plan = resolved(p).plan;
            if (proposalFrom.isBefore(plan.start)) throw new IllegalArgumentException("Start on or after the plan's start, " + plan.start);
            income = optionalAmount(proposalIncome, cur, "planned income"); savings = optionalAmount(proposalSavings, cur, "savings reserve"); debt = optionalAmount(proposalDebt, cur, "debt reserve");
            pr = ScenarioRepository.proposal(plan, proposalFrom, proposalTo);
            proposal = com.example.financebuddy.domain.BudgetProposal.of(ScenarioEngine.toProposedBudget(pr, type), income, savings, debt);
        } catch (RuntimeException e) { ui.text(proposalPreview, e.getMessage(), 15, 8, false, 0xffbb3535); return; }
        ui.text(proposalPreview, pr.applicableDays + (pr.applicableDays == 1 ? " planned day" : " planned days") + " · " + type.toLowerCase(Locale.ROOT) + " case", 14, 8, false, 0);
        TableLayout table = table(proposalPreview);
        row(table, "Category", "Amount", "% income");
        for (com.example.financebuddy.domain.BudgetProposal.Line l : proposal.lines) row(table, l.category, num(l.amount, cur), l.percent);
        row(table, proposal.fits() ? "Unallocated" : "Short by", num(Math.abs(proposal.unallocated), cur), "");
        for (String w : proposal.warnings) ui.text(proposalPreview, "⚠ " + w, 14, 4, false, 0);
        if (proposal.lines.isEmpty()) { ui.text(proposalPreview, "Nothing is planned in these dates.", 15, 6, false, 0); return; }
        if (!proposal.fits()) { ui.text(proposalPreview, "Planned income must cover the allocations and reserves (" + money(Math.addExact(proposal.spending, proposal.reserves), cur) + ").", 15, 6, false, 0xffbb3535); return; }
        long revision = latestRevision(p.id);
        LocalDate from = proposalFrom, to = proposalTo;
        MaterialButtonHolder.create(ui, proposalPreview, "Create budget", () -> model.write(
                () -> model.repository.createBudget(p.id, type, from.toString(), to.toString(), income, savings, debt, revision),
                () -> { proposalId = -1; ((com.example.financebuddy.MainActivity) activity).budgetCreated(p.name); }));
    }
    /** A filled button (Material's default style), for the one action that saves. */
    private static final class MaterialButtonHolder {
        static void create(Ui ui, LinearLayout parent, String label, Runnable action) {
            com.google.android.material.button.MaterialButton b = new com.google.android.material.button.MaterialButton(ui.activity);
            b.setText(label); b.setAllCaps(false); b.setMinHeight(ui.dp(48)); b.setOnClickListener(v -> action.run());
            parent.addView(b, new LinearLayout.LayoutParams(-1, -2));
        }
    }
    // ---- Comparison (stage 3.4, spec §6) ----------------------------------------------------------------
    private static final String[] COMPARE_WINDOWS = {"This week", "This month", "This year", "Next 12 months"};
    // ---- S5: compare, a screen of its own (screen 12) -----------------------------------------------
    private List<Long> compareIds = new ArrayList<>();
    private String compareCurrency;
    private int compareWindow = 1, compareCase = 1;
    private long compareReferenceId;
    private LinearLayout compareRoot;
    private static final String[] COMPARE_TABS = {"Week", "Month", "Year", "12 months"};
    private void compare() { ((com.example.financebuddy.MainActivity) activity).openCompare(); }
    private void redrawCompare() { if (compareRoot != null && compareRoot.isAttachedToWindow()) comparePage(compareRoot); }
    /** Two to four plans in one currency, over the same dates, with differences measured against one of them. */
    public void comparePage(LinearLayout into) {
        compareRoot = into; into.removeAllViews();
        TextView title = ui.text(into, "Compare plans", 26, 8, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        List<ScenarioPlan> open = new ArrayList<>(); for (ScenarioPlan p : model.plans) if (!p.archived) open.add(p);
        Map<String, Integer> perCurrency = new TreeMap<>(); for (ScenarioPlan p : open) perCurrency.merge(p.currency, 1, Integer::sum);
        if (open.size() < 2) { text(into, "Create at least two plans or save a what-if to compare them.", 15); return; }
        if (compareCurrency == null || !perCurrency.containsKey(compareCurrency)) {
            compareCurrency = perCurrency.keySet().iterator().next();
            for (Map.Entry<String, Integer> e : perCurrency.entrySet()) if (e.getValue() >= 2) { compareCurrency = e.getKey(); break; }
        }
        if (perCurrency.size() > 1) {
            List<String> codes = new ArrayList<>(perCurrency.keySet());
            if (codes.size() > 4) codes = codes.subList(0, 4);
            final List<String> shown = codes;
            new com.example.financebuddy.ui.common.HomeWidgets(ui).segmented(into, shown.toArray(new String[0]), Math.max(0, shown.indexOf(compareCurrency)), i -> {
                compareCurrency = shown.get(i); compareIds.clear(); redrawCompare();
            });
            ui.text(into, "Plans in other currencies are hidden: amounts are never converted or combined.", 13, 4, false, ui.muted());
        }
        List<ScenarioPlan> candidates = new ArrayList<>(); for (ScenarioPlan p : open) if (p.currency.equals(compareCurrency)) candidates.add(p);
        if (candidates.size() < 2) { text(into, "Only one " + compareCurrency + " plan. Create another or save a what-if.", 15); return; }
        Set<Long> ids = new HashSet<>(); for (ScenarioPlan p : candidates) ids.add(p.id);
        compareIds.removeIf(id -> !ids.contains(id));
        if (compareIds.size() < 2) {
            compareIds.clear();
            for (ScenarioPlan p : candidates) if (!ScenarioPlan.VARIANT.equals(p.kind) && compareIds.size() < 1) compareIds.add(p.id);
            for (ScenarioPlan p : candidates) if (compareIds.size() < Math.min(3, candidates.size()) && !compareIds.contains(p.id)) compareIds.add(p.id);
        }
        ui.text(into, "Plans (choose 2–4)", 14, 8, false, ui.muted());
        com.google.android.material.chip.ChipGroup chips = new com.google.android.material.chip.ChipGroup(activity); into.addView(chips);
        for (ScenarioPlan p : candidates) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(activity, null, com.google.android.material.R.attr.chipStyle);
            ScenarioPlan base = planById(p.baseScenarioId);
            chip.setText((ScenarioPlan.BASE.equals(p.kind) ? "★ " : "") + p.name + (ScenarioPlan.VARIANT.equals(p.kind) && base != null ? " (what-if)" : ""));
            chip.setCheckable(true); chip.setChecked(compareIds.contains(p.id)); chip.setSaveEnabled(false);
            chip.setOnClickListener(v -> {
                boolean on = compareIds.contains(p.id);
                if (on && compareIds.size() <= 2) { ui.info("Compare plans", "Keep at least two plans."); }
                else if (!on && compareIds.size() >= 4) { ui.info("Compare plans", "Compare up to four plans at a time."); }
                else if (on) compareIds.remove(p.id); else compareIds.add(p.id);
                redrawCompare();
            });
            chips.addView(chip);
        }
        com.example.financebuddy.ui.common.HomeWidgets w = new com.example.financebuddy.ui.common.HomeWidgets(ui);
        w.segmented(into, COMPARE_TABS, compareWindow, i -> { compareWindow = i; redrawCompare(); });
        w.segmented(into, new String[]{"Best", "Realistic", "Worst"}, compareCase, i -> { compareCase = i; redrawCompare(); });
        List<String> names = new ArrayList<>(); List<WhatIf.Plan> plans = new ArrayList<>(); List<Long> shownIds = new ArrayList<>();
        for (Long id : compareIds) {
            ScenarioPlan p = planById(id); if (p == null) continue;
            try { plans.add(resolved(p).plan); names.add(p.name); shownIds.add(id); } catch (RuntimeException e) { text(into, p.name + " cannot be projected: " + e.getMessage(), 14); }
        }
        if (plans.size() < 2) return;
        int reference = Math.max(0, shownIds.indexOf(compareReferenceId));
        if (!shownIds.contains(compareReferenceId)) {
            for (int n = 0; n < shownIds.size(); n++) { ScenarioPlan p = planById(shownIds.get(n)); if (p != null && !ScenarioPlan.VARIANT.equals(p.kind)) { reference = n; break; } }
            compareReferenceId = shownIds.get(reference);
        }
        LinearLayout refRow = new LinearLayout(activity); refRow.setGravity(android.view.Gravity.CENTER_VERTICAL); into.addView(refRow);
        ui.text(refRow, "Differences against", 14, 4, false, ui.muted());
        Spinner ref = ui.spinner(refRow, names, names.get(reference));
        ref.setContentDescription("Differences against");
        ref.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int i, long id) { if (shownIds.get(i) != compareReferenceId) { compareReferenceId = shownIds.get(i); redrawCompare(); } }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        FinanceMath.DateRange window = compareWindow == 0 ? Windows.isoWeek(asOf) : compareWindow == 1 ? Windows.calendarMonth(asOf)
                : compareWindow == 2 ? Windows.calendarYear(asOf) : Windows.next12Months(asOf);
        PlanComparison c;
        try { c = PlanComparison.of(names, plans, window, compareCase, reference, new PlanComparison.Cash(liquid(compareCurrency), LocalDate.now(), debtsDue(compareCurrency, LocalDate.now()))); }
        catch (RuntimeException error) { text(into, "Cannot compare: " + error.getMessage(), 15); return; }
        ui.text(into, window.start + " – " + window.end + " · " + TYPES[compareCase].toLowerCase(Locale.ROOT) + " case · amounts in " + c.currency, 14, 8, false, 0);
        TableLayout table = table(into);
        String[] header = new String[names.size() + 1]; header[0] = "";
        for (int n = 0; n < names.size(); n++) header[n + 1] = names.get(n) + (n == reference ? " ◆" : "");
        row(table, header);
        for (PlanComparison.Row r : c.rows) {
            String[] cells = new String[names.size() + 1]; cells[0] = r.label;
            boolean lowRow = r.label.equals("Lowest balance") && !c.lowestDates.isEmpty();
            for (int n = 0; n < names.size(); n++)
                cells[n + 1] = lowRow ? num(r.values[n], c.currency) + "\non " + c.lowestDates.get(n)
                        : r.kind == PlanComparison.Kind.COUNT ? String.valueOf(r.values[n])
                        : r.kind == PlanComparison.Kind.DELTA ? (n == reference ? "—" : twoLines(PlanComparison.deltaWords(r.values[n], num(Math.abs(r.values[n]), c.currency))))
                        : num(r.values[n], c.currency);
            row(table, cells);
        }
        text(into, "◆ is the plan every difference is measured against. Every column uses the same dates. Lowest balance starts from today's cash, mobile money and current-account balances, including scheduled debt installments.", 13);
        button(into, "Export comparison (CSV)", () -> ((com.example.financebuddy.MainActivity) activity).exportCsv("FinanceBuddy-comparison-" + c.currency + "-" + window.start + ".csv", c.toCsv()));
    }

    // ---- S6: history, a screen of its own (screen 13) ------------------------------------------------
    private void history(ScenarioPlan p) { ((com.example.financebuddy.MainActivity) activity).openHistory(p.id); }
    /** Every saved version, newest first: its realistic month, what changed, and restore as something new. */
    public void historyPage(LinearLayout into, long id) {
        into.removeAllViews();
        ScenarioPlan p = planById(id);
        if (p == null) { text(into, "This scenario was removed.", 16); return; }
        TextView title = ui.text(into, "History · " + p.name, 24, 8, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        FinanceMath.DateRange month = Windows.calendarMonth(asOf);
        ui.text(into, "Every change is kept. Totals are each version's realistic spending for " + month.start + " – " + month.end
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
            ui.text(card, "Realistic this month: " + money(totals[n], p.currency) + (variant ? " · " + counts[n] + (counts[n] == 1 ? " change" : " changes") : " · " + counts[n] + (counts[n] == 1 ? " item" : " items")), 14, 2, false, 0);
            if (n > 0 && versions[n - 1] != null)
                ui.text(card, com.example.financebuddy.ui.planner.PlannerText.versionChange(totals[n - 1], totals[n], counts[n - 1], counts[n], a -> num(a, p.currency))
                        .replace("item", variant ? "change" : "item"), 14, 2, false, 0);
            else if (n == 0) ui.text(card, "First saved version", 14, 2, false, 0);
            LinearLayout actions = new LinearLayout(activity); card.addView(actions);
            final int number = n + 1;
            ui.outlinedButton(actions, "View", () -> info("Version " + number, describe(v, p.currency)));
            if (!latest) {
                View restore = ui.outlinedButton(actions, variant ? "Restore as new what-if" : "Restore as new plan", () -> {
                    Form form = new Form();
                    EditText name = form.field("Name for the restored copy", p.name + " (version " + number + ")", false);
                    form.show(variant ? "Restore as a new what-if" : "Restore as a new plan", () -> {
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
            out.append("Income: ").append(line.name).append(" · usual ").append(money(line.typicalMinor, currency)).append("\n");
        int n = 0;
        for (ScenarioItem i : v.items)
            out.append(++n).append(". ").append(i.name).append(" · ").append(i.category).append(" · ")
                    .append(com.example.financebuddy.ui.planner.PlannerText.frequency(i.frequency, i.customInterval)).append("\n   ")
                    .append(num(i.bestMinor, currency)).append(" / ").append(num(i.realisticMinor, currency)).append(" / ").append(num(i.worstMinor, currency)).append("\n");
        if (!v.deltas.isEmpty()) {
            ScenarioPlan base = planById(saved.baseScenarioId);
            WhatIf.Plan basePlan = base == null ? null : resolved(base).plan;
            for (WhatIf.Delta d : v.deltas) out.append("• ").append(basePlan == null ? d.type.name() : describe(d, basePlan, currency)).append("\n");
        }
        return out.toString();
    }
    // ---- What-if sheet (stage 3.3, interim UI until the Phase 4 redesign) ------------------------------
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
    private int sessionWindow;   // 0 this month, 1 this year, 2 next 12 months
    // ---- S4: the what-if bottom sheet ---------------------------------------------------------------
    private com.example.financebuddy.ui.planner.WhatIfDraft draft;
    private com.google.android.material.bottomsheet.BottomSheetDialog sheet;
    private LinearLayout changesBox, impactBox;
    private ScenarioPlan sheetBase, sheetVariant;
    private WhatIf.Plan sheetPlan;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private int impactVersion;
    private final Runnable impactNow = this::computeImpact;

    /**
     * Opens the what-if sheet over the page. New what-ifs get live editors (each item's realistic amount, stop an
     * item, days per month); a saved variant shows its changes. Nothing is written until Save or Apply.
     */
    /** 4.5: cuts the user's own best case already allows, for one month; "Try it" opens the what-if sheet filled in. */
    private void savingsIdeas(LinearLayout into, ScenarioPlan plan, boolean editable) {
        if (ScenarioPlan.VARIANT.equals(plan.kind)) return;
        try {
            WhatIf.Plan resolvedPlan = resolved(plan).plan;
            if (resolvedPlan.items.isEmpty()) return;
            LocalDate from = asOf.isBefore(resolvedPlan.start) ? resolvedPlan.start : asOf;
            java.time.YearMonth month = java.time.YearMonth.from(from);
            List<com.example.financebuddy.domain.SavingsOpportunities.Idea> ideas = com.example.financebuddy.domain.SavingsOpportunities.of(resolvedPlan,
                    new FinanceMath.DateRange(month.atDay(1), month.atEndOfMonth()), 3);
            LinearLayout box = ui.card(into);
            String monthName = month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()) + " " + month.getYear();
            TextView title = ui.text(box, "Savings ideas · " + monthName, 17, 2, true, 0);
            androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
            if (ideas.isEmpty()) { ui.text(box, "Give an item a lower best-case amount and the cut it allows shows up here.", 14, 2, false, ui.muted()); return; }
            for (com.example.financebuddy.domain.SavingsOpportunities.Idea idea : ideas) {
                ui.text(box, com.example.financebuddy.ui.planner.PlannerText.savingsIdea(idea.name, num(idea.cut(), plan.currency), idea.times, num(idea.saving, plan.currency)), 15, 6, false, 0);
                ui.text(box, num(idea.from, plan.currency) + " → " + num(idea.to, plan.currency) + " each time (your best case)", 13, 0, false, ui.muted());
                if (editable) ui.outlinedButton(box, "Try it", () -> whatIf(plan, null, idea.key, idea.to)).setContentDescription("Try " + idea.name + " at " + money(idea.to, plan.currency));
            }
            if (ideas.size() > 1) ui.text(box, "Together: " + num(com.example.financebuddy.domain.SavingsOpportunities.total(ideas), plan.currency) + " in " + monthName, 15, 6, true, 0);
            ui.text(box, "Ideas only: nothing changes until you save or apply it in the what-if sheet.", 12, 4, false, ui.muted());
        } catch (RuntimeException e) { /* the projection above already shows why */ }
    }
    private void whatIf(ScenarioPlan base, ScenarioPlan variant) { whatIf(base, variant, null, 0); }
    /** {@code prefillKey}: an item whose realistic amount starts at {@code prefillAmount} (from a savings idea). */
    private void whatIf(ScenarioPlan base, ScenarioPlan variant, String prefillKey, long prefillAmount) {
        if (sheet != null) sheet.dismiss();
        WhatIf.Plan basePlan;
        try { basePlan = resolved(base).plan; } catch (RuntimeException e) { info("What-if unavailable", e.getMessage()); return; }
        sheetBase = base; sheetVariant = variant; sheetPlan = basePlan; sessionWindow = 0;
        draft = new com.example.financebuddy.ui.planner.WhatIfDraft(basePlan);
        if (variant != null) draft.listed.addAll(model.deltas(variant.id));
        String cur = base.currency;
        LinearLayout body = column();
        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(activity);
        scroll.addView(body);
        TextView title = ui.text(body, variant == null ? "What if… · " + base.name : variant.name, 22, 4, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        text(body, variant == null ? "Changes are not saved to " + base.name + " until you choose." : "Saved what-if · based on " + base.name + " as it is now.", 14);
        if (variant == null) {
            if (!basePlan.items.isEmpty()) ui.text(body, "Realistic amount each time · tick Stop to drop an item", 14, 8, true, 0);
            for (WhatIf.Item item : basePlan.items) {
                LinearLayout row = new LinearLayout(activity); row.setGravity(android.view.Gravity.CENTER_VERTICAL); body.addView(row);
                TextView name = ui.text(row, item.name, 15, 2, false, 0);
                name.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
                EditText amount = new EditText(activity);
                amount.setHint(num(item.realistic, cur)); amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                com.example.financebuddy.ui.common.A11y.label(amount, item.name + " realistic amount, now " + money(item.realistic, cur)); amount.setMinimumHeight(dp(48)); amount.setSaveEnabled(false);
                row.addView(amount, new LinearLayout.LayoutParams(dp(120), -2));
                CheckBox stop = new CheckBox(activity); stop.setMinimumHeight(dp(48)); stop.setText("Stop"); stop.setContentDescription("Stop " + item.name); stop.setSaveEnabled(false);
                row.addView(stop);
                amount.addTextChangedListener(watcher(() -> {
                    try { String t = value(amount).replace(",", ""); draft.setRealistic(item.key, t.isEmpty() ? null : FinanceMath.parseMoney(t, cur)); amount.setError(null); }
                    catch (RuntimeException e) { draft.setRealistic(item.key, null); amount.setError("Check this amount"); }
                    scheduleImpact();
                }));
                stop.setOnCheckedChangeListener((v, on) -> { draft.setRemoved(item.key, on); amount.setEnabled(!on); scheduleImpact(); });
                if (item.key.equals(prefillKey)) amount.setText(com.example.financebuddy.ui.common.Money.plain(prefillAmount, cur));
            }
            LinearLayout days = new LinearLayout(activity); days.setGravity(android.view.Gravity.CENTER_VERTICAL); body.addView(days);
            TextView dl = ui.text(days, "Days per month", 15, 2, false, 0); dl.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            EditText cap = new EditText(activity); cap.setHint(basePlan.monthlyDays == 0 ? "all" : String.valueOf(basePlan.monthlyDays));
            cap.setInputType(InputType.TYPE_CLASS_NUMBER); cap.setMinimumHeight(dp(48)); cap.setSaveEnabled(false);
            com.example.financebuddy.ui.common.A11y.label(cap, "Days per month, now " + (basePlan.monthlyDays == 0 ? "all chosen days" : basePlan.monthlyDays));
            days.addView(cap, new LinearLayout.LayoutParams(dp(120), -2));
            cap.addTextChangedListener(watcher(() -> {
                try { draft.setMonthlyDays(value(cap).isEmpty() ? null : Integer.parseInt(value(cap))); cap.setError(null); }
                catch (RuntimeException e) { draft.setMonthlyDays(null); cap.setError("Whole days, 0 = all"); }
                scheduleImpact();
            }));
        }
        ui.text(body, variant == null ? "Other changes" : "Changes", 15, 8, true, 0);
        changesBox = new LinearLayout(activity); changesBox.setOrientation(LinearLayout.VERTICAL); body.addView(changesBox);
        drawChanges();
        if (variant == null) ui.outlinedButton(body, "+ Add a change (loan, one-off, income…)", () -> addChange(base, variant, current()));
        new com.example.financebuddy.ui.common.HomeWidgets(ui).segmented(body, new String[]{"Month", "Year", "12 months"}, sessionWindow, i -> {
            sessionWindow = i; computeImpact();
        });
        impactBox = new LinearLayout(activity); impactBox.setOrientation(LinearLayout.VERTICAL); body.addView(impactBox);
        impactBox.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout actions = new LinearLayout(activity); actions.setOrientation(LinearLayout.VERTICAL); body.addView(actions);
        if (variant == null) {
            button(actions, "Save as a what-if…", () -> {
                List<WhatIf.Delta> changes = draft.deltas();
                if (changes.isEmpty()) { info("No changes yet", "Change an amount or add a change first."); return; }
                Form form = new Form(); EditText name = form.field("Name, e.g. Rent 200k", "", false);
                form.show("Save what-if", () -> { String n = required(name); long revision = latestRevision(base.id);
                    model.write(() -> model.repository.saveAsVariant(base.id, n, changes, revision)); sheet.dismiss(); });
            });
            button(actions, "Apply to " + base.name + "…", () -> {
                List<WhatIf.Delta> changes = draft.deltas();
                if (changes.isEmpty()) { info("No changes yet", "Change an amount or add a change first."); return; }
                confirm("Change " + base.name + "?", "The changes become a new version of the plan. The current version stays in its history.",
                        () -> { long revision = latestRevision(base.id); model.write(() -> model.repository.applyToBase(base.id, changes, revision)); sheet.dismiss(); });
            });
            button(actions, "Cash flow with these changes", () -> cashFlow(base, "What if… · " + base.name, current()));
            button(actions, "Discard", () -> sheet.dismiss());
        } else {
            button(actions, "Cash flow · Can I afford it?", () -> cashFlow(base, variant.name, current()));
            button(actions, "Try further changes (unsaved)", () -> whatIf(base, null));
            button(actions, "Close", () -> sheet.dismiss());
        }
        sheet = new com.google.android.material.bottomsheet.BottomSheetDialog(activity);
        sheet.setContentView(scroll);
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.getBehavior().setSkipCollapsed(true);
        sheet.setOnDismissListener(d -> { main.removeCallbacks(impactNow); impactVersion++; });
        sheet.show();
        computeImpact();
    }
    /** The plan with every change so far (for pickers and cash flow); the base plan if a change no longer fits. */
    private WhatIf.Plan current() {
        try { return WhatIf.apply(sheetPlan, draft.deltas()).plan; } catch (RuntimeException e) { return sheetPlan; }
    }
    private void drawChanges() {
        changesBox.removeAllViews();
        if (draft.listed.isEmpty()) { ui.text(changesBox, "None yet.", 14, 2, false, ui.muted()); return; }
        for (int n = 0; n < draft.listed.size(); n++) {
            WhatIf.Delta change = draft.listed.get(n);
            LinearLayout row = new LinearLayout(activity); row.setGravity(android.view.Gravity.CENTER_VERTICAL); changesBox.addView(row);
            TextView t = ui.text(row, (n + 1) + ". " + describe(change, sheetPlan, sheetBase.currency), 14, 2, false, 0);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            if (sheetVariant == null) ui.outlinedButton(row, "✕", () -> { draft.listed.remove(change); drawChanges(); scheduleImpact(); })
                    .setContentDescription("Remove change " + (n + 1));
        }
    }
    /** Waits until typing pauses (150 ms) so the engine runs once per pause, not per key. */
    private void scheduleImpact() { main.removeCallbacks(impactNow); main.postDelayed(impactNow, 150); }
    /** Projects base and what-if off the main thread (a year of daily items can take a moment); only the newest result is drawn. */
    private void computeImpact() {
        main.removeCallbacks(impactNow);
        int version = ++impactVersion;
        List<WhatIf.Delta> changes = draft.deltas();
        WhatIf.Plan base = sheetPlan;
        FinanceMath.DateRange window = sessionWindow == 0 ? Windows.calendarMonth(asOf) : sessionWindow == 1 ? Windows.calendarYear(asOf) : Windows.next12Months(asOf);
        worker.execute(() -> {
            Object outcome;
            try {
                WhatIf.Result result = WhatIf.apply(base, changes);
                outcome = new Object[]{ScenarioEngine.compare(WhatIf.project(base, window), WhatIf.project(result.plan, window)), result.notApplied.size()};
            } catch (RuntimeException e) { outcome = e; }
            Object done = outcome;
            main.post(() -> { if (version == impactVersion && sheet != null && sheet.isShowing()) drawImpact(done, window); });
        });
    }
    private void drawImpact(Object outcome, FinanceMath.DateRange window) {
        impactBox.removeAllViews();
        String cur = sheetBase.currency;
        if (outcome instanceof RuntimeException) { ui.text(impactBox, "Check this change: " + ((RuntimeException) outcome).getMessage(), 14, 6, false, 0xffbb3535); return; }
        ScenarioEngine.Comparison c = (ScenarioEngine.Comparison) ((Object[]) outcome)[0];
        int skipped = (Integer) ((Object[]) outcome)[1];
        ui.text(impactBox, "Impact · realistic · " + window.start + " – " + window.end, 15, 8, true, 0);
        line("Spending", c.base.totals[1], c.other.totals[1], c.delta[1], true, cur);
        if (c.base.hasIncome || c.other.hasIncome) {
            line("Income left", c.base.net(1), c.other.net(1), c.netDelta[1], false, cur);
            line("Left · worst case", c.base.net(2), c.other.net(2), c.netDelta[2], false, cur);
        }
        StringBuilder byCategory = new StringBuilder();
        for (Map.Entry<String, long[]> e : c.categoryDelta.entrySet()) {
            long d = e.getValue()[1];
            if (d != 0) byCategory.append(byCategory.length() == 0 ? "By category: " : " · ").append(e.getKey()).append(" ").append(d > 0 ? "+" : "−").append(num(Math.abs(d), cur));
        }
        if (byCategory.length() > 0) ui.text(impactBox, byCategory.toString(), 14, 4, false, 0);
        if (skipped > 0) ui.text(impactBox, skipped + (skipped == 1 ? " change no longer applies" : " changes no longer apply") + " (its item was removed from the plan).", 13, 4, false, ui.muted());
    }
    /** "Spending 330,000 → 286,000 · −44,000 ▼ lower (better)": arrow and words, never colour alone. */
    private void line(String label, long before, long after, long delta, boolean spending, String cur) {
        String change = delta == 0 ? "no change" : (delta > 0 ? "+" : "−") + num(Math.abs(delta), cur) + (delta > 0 ? " ▲ higher" : " ▼ lower") + ((delta > 0) == spending ? " (worse)" : " (better)");
        ui.text(impactBox, label + "  " + num(before, cur) + " → " + num(after, cur) + "\n" + change, 15, 4, false, 0);
    }
    /** "+84,000 ▲" style; for spending up is worse, for income and money left up is better. */
    private String signed(long delta, String currency, boolean spending) {
        if (delta == 0) return "no change";
        String arrow = delta > 0 ? " ▲" : " ▼";
        return (delta > 0 ? "+" : "−") + num(Math.abs(delta), currency) + arrow + ((delta > 0) == spending ? "\nworse" : "\nbetter");
    }
    private String describe(WhatIf.Delta d, WhatIf.Plan base, String currency) {
        String item = d.target; for (WhatIf.Item i : base.items) if (i.key.equals(d.target)) item = i.name;
        for (ScenarioEngine.IncomeLine l : base.incomes) if (l.key.equals(d.target)) item = l.name;
        Map<String, String> v = d.values;
        switch (d.type) {
            case SET_ITEM_AMOUNT: return item + " → " + money(Long.parseLong(v.get("amount")), currency) + ("ALL".equals(v.get("case")) ? "" : " (" + v.get("case").toLowerCase(Locale.ROOT) + ")");
            case SCALE_ITEMS: { int bp = Integer.parseInt(v.get("bp")); String what = d.target.startsWith("category:") ? d.target.substring(9) : item.replace("item:", "");
                return what + (bp >= 10_000 ? " +" : " −") + BigDecimal.valueOf(Math.abs(bp - 10_000), 2).stripTrailingZeros().toPlainString() + "%"; }
            case ADD_ITEM: return "Add " + v.get("name") + " · " + money(Long.parseLong(v.get("realistic")), currency) + " " + v.get("frequency").toLowerCase(Locale.ROOT);
            case REMOVE_ITEM: return "Stop " + item;
            case SET_INCOME: return item + " → usual " + money(Long.parseLong(v.get("typical")), currency);
            case ADD_INCOME: return "Add income " + v.get("name") + " · usual " + money(Long.parseLong(v.get("typical")), currency);
            case ADD_LOAN: return "Loan " + v.get("label") + " · " + money(Long.parseLong(v.get("principal")), currency) + " over " + v.get("count");
            case ONE_OFF: return "Buy " + v.get("label") + " on " + v.get("date") + " · " + money(Long.parseLong(v.get("amount")) + Long.parseLong(v.get("fee")), currency);
            default: return d.target.isEmpty() ? "Change working days" : "Change how often " + item + " happens";
        }
    }
    private static final String[] CHANGE_TYPES = {"Change an expense amount", "Raise or cut a category by %", "Add an expense (e.g. rent)", "Stop an expense",
            "Change an income", "Add an income", "Take a loan", "One-off purchase", "Change working days"};
    private void addChange(ScenarioPlan base, ScenarioPlan variant, WhatIf.Plan current) {
        String c = base.currency;
        String[] items = new String[current.items.size()]; for (int n = 0; n < items.length; n++) items[n] = current.items.get(n).name;
        String[] incomes = new String[current.incomes.size()]; for (int n = 0; n < incomes.length; n++) incomes[n] = current.incomes.get(n).name;
        Runnable done = () -> { drawChanges(); computeImpact(); };
        new MaterialAlertDialogBuilder(activity).setTitle("Add a change").setItems(CHANGE_TYPES, (d, which) -> {
            Form f = new Form();
            switch (which) {
                case 0: case 3: {
                    if (items.length == 0) { info("No expenses", "Add expense items to the plan first."); return; }
                    Spinner item = f.choice("Expense", items, items[0]);
                    if (which == 3) { f.show("Stop an expense", () -> { draft.listed.add(WhatIf.Delta.removeItem(current.items.get(item.getSelectedItemPosition()).key)); done.run(); }); return; }
                    Spinner which2 = f.choice("Which estimate", new String[]{"ALL", "BEST", "REALISTIC", "WORST"}, "ALL");
                    EditText amount = f.field("New amount each time", "", true);
                    f.show("Change an expense", () -> { draft.listed.add(WhatIf.Delta.setItemAmount(current.items.get(item.getSelectedItemPosition()).key, which2.getSelectedItem().toString(), parse(amount, c))); done.run(); });
                    return;
                }
                case 1: {
                    Set<String> categories = new LinkedHashSet<>(); for (WhatIf.Item i : current.items) categories.add(i.category);
                    if (categories.isEmpty()) { info("No categories", "Add expense items to the plan first."); return; }
                    String[] names = categories.toArray(new String[0]);
                    Spinner category = f.choice("Category", names, names[0]);
                    EditText percent = f.field("Change in %, e.g. -20 to cut by a fifth, 10 to raise", "-20", false);
                    f.show("Raise or cut a category", () -> { int bp = 10_000 + new BigDecimal(value(percent)).movePointRight(2).intValueExact();
                        if (bp < 0) throw new IllegalArgumentException("A cut cannot be more than 100%");
                        draft.listed.add(WhatIf.Delta.scaleCategory(category.getSelectedItem().toString(), bp)); done.run(); });
                    return;
                }
                case 2: {
                    EditText name = f.field("Name", "Rent", false), category = f.field("Category", "Housing", false);
                    Spinner frequency = f.choice("How often", new String[]{"MONTHLY", "DAILY", "WEEKLY", "ONCE"}, "MONTHLY");
                    EditText amount = f.field("Usual amount each time", "", true), best = f.field("Lowest (optional)", "", true), worst = f.field("Highest (optional)", "", true);
                    f.show("Add an expense", () -> { long r = parse(amount, c), b = value(best).isEmpty() ? r : parse(best, c), w = value(worst).isEmpty() ? r : parse(worst, c);
                        draft.listed.add(WhatIf.Delta.addItem(UUID.randomUUID().toString(), required(name), required(category), frequency.getSelectedItem().toString(), b, r, w)); done.run(); });
                    return;
                }
                case 4: {
                    if (incomes.length == 0) { info("No income", "Add income to the plan first, or choose Add an income."); return; }
                    Spinner line = f.choice("Income", incomes, incomes[0]);
                    EditText min = f.field("Lowest", "", true), typical = f.field("Usual", "", true), max = f.field("Highest", "", true);
                    f.show("Change an income", () -> { long t = parse(typical, c);
                        draft.listed.add(WhatIf.Delta.setIncome(current.incomes.get(line.getSelectedItemPosition()).key, value(min).isEmpty() ? t : parse(min, c), t, value(max).isEmpty() ? t : parse(max, c))); done.run(); });
                    return;
                }
                case 5: {
                    EditText name = f.field("Name", "Side business", false);
                    Spinner frequency = f.choice("How often", INCOME_FREQUENCIES, ScenarioIncome.MONTHLY);
                    EditText day = f.field("Pay day for monthly income · 1–31", "1", true);
                    EditText min = f.field("Lowest (can be 0)", "", true), typical = f.field("Usual", "", true), max = f.field("Highest", "", true);
                    f.show("Add an income", () -> { long t = parse(typical, c);
                        draft.listed.add(WhatIf.Delta.addIncome(UUID.randomUUID().toString(), required(name), frequency.getSelectedItem().toString(), Integer.parseInt(value(day)),
                                value(min).isEmpty() ? t : parse(min, c), t, value(max).isEmpty() ? t : parse(max, c))); done.run(); });
                    return;
                }
                case 6: {
                    EditText label = f.field("Lender", "SACCO", false);
                    Spinner type = f.choice("Loan type", new String[]{"REDUCING", "FLAT", "FIXED_FEE"}, "FLAT");
                    EditText amount = f.field("Amount borrowed", "", true), rate = f.field("Rate % (a year for REDUCING; per installment for FLAT)", "3", false);
                    EditText count = f.field("Number of monthly installments", "6", true), first = f.field("First installment due · YYYY-MM-DD", asOf.plusMonths(1).toString(), false);
                    EditText fee = f.field("Fee (fixed-fee loans)", "", true);
                    f.show("Take a loan", () -> { String m = type.getSelectedItem().toString();
                        draft.listed.add(WhatIf.Delta.addLoan(required(label), m, parse(amount, c), value(rate).isEmpty() || "FIXED_FEE".equals(m) ? 0 : new BigDecimal(value(rate)).movePointRight(2).intValueExact(),
                                "FIXED_FEE".equals(m) ? 1 : Integer.parseInt(value(count)), "MONTHLY", LocalDate.parse(value(first)), value(fee).isEmpty() ? 0 : parse(fee, c), 0, true)); done.run(); });
                    return;
                }
                case 7: {
                    EditText label = f.field("What", "", false), date = f.field("Date · YYYY-MM-DD", asOf.toString(), false);
                    EditText amount = f.field("Price", "", true), fee = f.field("Fee, e.g. mobile money (optional)", "", true);
                    f.show("One-off purchase", () -> { draft.listed.add(WhatIf.Delta.oneOff(required(label), LocalDate.parse(value(date)), parse(amount, c), value(fee).isEmpty() ? 0 : parse(fee, c))); done.run(); });
                    return;
                }
                default: {
                    String[] names = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
                    CheckBox[] days = new CheckBox[7];
                    for (int n = 0; n < 7; n++) { days[n] = new CheckBox(activity); days[n].setText(names[n]); days[n].setChecked((current.weekdays & (1 << n)) != 0); f.body.addView(days[n]); }
                    f.show("Change working days", () -> { int mask = 0; for (int n = 0; n < 7; n++) if (days[n].isChecked()) mask |= 1 << n;
                        draft.listed.add(WhatIf.Delta.changePlanDays(mask, current.monthlyDays)); done.run(); });
                }
            }
        }).show();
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
    private int flowCase = 2; private boolean flowYear;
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
        try { t = CashFlow.timeline(plan, flowCase, opening, window, obligations); }
        catch (RuntimeException error) { info("Cash flow", error.getMessage()); return; }
        text(body, "Starts from " + money(opening, c) + " in your " + c + " cash, mobile money and current accounts today (wallets marked \"not for spending\" are left out).", 14);
        List<String> unscheduled = CashFlowInputs.debtsWithoutSchedule(finance().debts, finance().installments, c);
        if (!unscheduled.isEmpty()) text(body, "Not included: " + String.join(", ", unscheduled) + " (no repayment schedule). Add loan terms to include them.", 13);
        text(body, (flowYear ? "Next 12 months" : "Next 90 days") + " · " + TYPES[flowCase].toLowerCase(Locale.ROOT) + " case · amounts in " + c + " · includes today's planned spending, debt installments and goal contributions", 14);
        LinearLayout controls = new LinearLayout(activity); body.addView(controls);
        button(controls, flowYear ? "90 days" : "12 months", () -> { flowYear = !flowYear; cashFlow(owner, title, plan); });
        button(controls, "Case", () -> new MaterialAlertDialogBuilder(activity).setItems(TYPES, (d, w) -> { flowCase = w; cashFlow(owner, title, plan); }).show());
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
        EditText date = f.field("When · YYYY-MM-DD", LocalDate.now().toString(), false);
        Spinner wallet = f.choice("Pay from", walletNames, walletNames[0]);
        EditText fee = f.field("Fee · leave empty to use your mobile money fee bands", "", true);
        Spinner which = f.choice("Plan for", TYPES, "WORST");
        EditText target = f.field("If not yet: target date to save by · optional", "", false);
        f.show("Can I afford it?", () -> {
            long p = parse(price, c); LocalDate when = LocalDate.parse(value(date));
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
            int caseIndex = which.getSelectedItemPosition();
            LocalDate today = LocalDate.now();
            long liquid = liquid(c);
            List<CashFlow.Event> debts = debtsDue(c, today);
            List<CashFlow.Event> goals = goalsDue(c, today, today.plusDays(CashFlow.SEARCH_DAYS + CashFlow.HORIZON_DAYS));
            CashFlow.Check check = CashFlow.afford(plan, caseIndex, liquid, when, p, feeAmount, owner.bufferMinor, debts, goals);
            String saving = "";
            if (check.verdict == CashFlow.Verdict.NOT_YET && !value(target).isEmpty()) {
                List<CashFlow.Event> all = new ArrayList<>(debts); all.addAll(goals);
                LocalDate by = LocalDate.parse(value(target));
                saving = "To buy on " + by + ", set aside about " + money(CashFlow.savingPerMonth(plan, caseIndex, liquid, today, by, Math.addExact(p, feeAmount), owner.bufferMinor, all), c) + " a month more than this plan leaves.";
            }
            verdict(check, c, feeNote, saving, TYPES[caseIndex]);
        });
    }
    private void verdict(CashFlow.Check k, String c, String feeNote, String saving, String caseName) {
        LinearLayout body = column();
        String title;
        switch (k.verdict) {
            case YES: title = "Yes"; text(body, "You can pay " + money(k.price, c) + " on " + k.date + " and stay above what you keep aside for the next 90 days.", 16); break;
            case YES_BUT: title = "Yes, but…"; text(body, "You have room now, but afterwards your balance falls " + money(k.dipDepth, c) + " below what you keep aside, around " + k.dipDate + ".", 16); break;
            default: title = "Not yet";
                text(body, "You are " + money(k.shortfall, c) + " short.", 16);
                text(body, k.earliest == null ? "On this plan the purchase does not fit within the next year." : "Earliest date it fits and stays safe for 90 days: " + k.earliest + ".", 16);
        }
        text(body, "How this was worked out (" + caseName.toLowerCase(Locale.ROOT) + " case, until " + (k.nextIncome == null ? "90 days from now, as no income is certain" : "your next certain income on " + k.nextIncome) + "):", 14);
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
        text(body, actualMonth + (end.equals(actualMonth.atEndOfMonth()) ? "" : " · up to today (" + end + ")") + " · realistic estimates of the plan as it is now, against payments recorded from this plan and its daily checklist.", 13);
        if (f.lines.isEmpty()) text(body, "Nothing planned or recorded in these dates.", 15);
        else {
            String diff = f.difference() == 0 ? "exactly as planned" : (f.difference() > 0 ? "+" : "−") + money(Math.abs(f.difference()), c) + (f.difference() > 0 ? " more than planned" : " less than planned");
            text(body, "You planned " + money(f.planned, c) + ", you spent " + money(f.actual, c) + " (" + diff + ").", 18);
            ForecastVsActual.Line over = f.mostOver();
            if (over != null) text(body, over.category + " ran over on " + over.daysOver + " of " + over.plannedDays + " planned days.", 16);
            TableLayout table = table(body);
            row(table, "Category · " + c, "Planned", "Spent", "Difference", "Days over");
            for (ForecastVsActual.Line l : f.lines)
                row(table, l.category, num(l.planned, c), num(l.actual, c), twoLines(PlanComparison.deltaWords(l.difference(), num(Math.abs(l.difference()), c))),
                        l.plannedDays == 0 ? "not planned" : l.daysOver + " of " + l.plannedDays);
        }
        text(body, "Only payments recorded through this plan count here. Expenses you add elsewhere are not matched to the plan.", 13);
        actualDialog = show("Planned vs actual · " + plan.name, body);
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
