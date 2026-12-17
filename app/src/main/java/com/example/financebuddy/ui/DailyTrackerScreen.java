package com.example.financebuddy.ui;

import android.text.*;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.*;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.ui.common.Money;
import com.example.financebuddy.ui.common.PlainForm;
import com.example.financebuddy.ui.common.Ui;
import org.json.*;
import java.time.*;
import java.math.BigDecimal;
import java.text.DateFormat;
import java.util.*;

/** Daily snapshots share MainActivity's existing app-lock boundary. */
public final class DailyTrackerScreen {
    private final AppCompatActivity activity;
    private final Ui ui;
    private final ScenarioViewModel model;
    private AlertDialog listDialog;
    private LinearLayout sessionBody, listBody;
    private long openId;
    public DailyTrackerScreen(AppCompatActivity activity, ScenarioViewModel model) {
        this.activity = activity; this.model = model; ui = new Ui(activity);
        model.openDailySession.observe(activity, id -> { if (id != null) { open(id); model.openDailySession.setValue(null); } });
    }
    public void start(ScenarioPlan plan) {
        Form f = new Form();
        EditText date = f.field("Date · YYYY-MM-DD", LocalDate.now().toString(), false);
        Spinner type = f.choice("Estimates to copy", new String[]{"BEST", "REALISTIC", "WORST"}, "REALISTIC");
        text(f.body, "Only the items planned for this date are copied, at their per-occurrence amount (a monthly item appears only on its day). A date outside the scenario\u2019s days is refused with an explanation. An existing session for this scenario and date will reopen instead of creating another.");
        long revision = 0; for (ScenarioRevision r : model.revisions) if (r.scenarioId == plan.id) { revision = r.id; break; }
        final long expected = revision;
        f.show("Start daily checklist · " + plan.name, () -> model.startDaily(plan.id, LocalDate.parse(value(date)).toString(), type.getSelectedItem().toString(), expected));
    }
    public void sessions() {
        if (listDialog != null) listDialog.dismiss();
        listBody = column(); fillList(); listDialog = show("Daily spending sessions", listBody);
    }
    private LinearLayout inline;
    /** Draws the sessions list into the Plan tab's Daily segment (redrawn by refresh() while it is showing). */
    public void list(LinearLayout into) {
        inline = into; LinearLayout saved = listBody; listBody = into; fillList(); listBody = saved;
    }
    private void fillList() {
        listBody.removeAllViews();
        if (listBody == inline) { TextView t = ui.text(listBody, "Daily spending", 26, 8, true, 0); androidx.core.view.ViewCompat.setAccessibilityHeading(t, true); }
        text(listBody, "Every change saves automatically. Open a day to continue or correct an earlier outcome.");
        if (model.dailySessions.isEmpty()) text(listBody, "Open a scenario and choose Start daily checklist.");
        for (DailyScenarioSession s : model.dailySessions) button(listBody, s.date + " · " + s.scenarioName + " · " + s.status + " · " + s.currency, () -> open(s.id));
        button(listBody, "Weekly / monthly reconciliation", this::reconcileForm);
    }
    public void refresh() {
        if (listDialog != null && listDialog.isShowing()) fillList();
        if (inline != null && inline.isAttachedToWindow()) list(inline);
        if (sessionBody != null && sessionBody.isAttachedToWindow()) fillSession();
    }
    /** S8: a day opens on its own screen (Back returns to where it was started). */
    private void open(long id) {
        if (listDialog != null) listDialog.dismiss();
        ((com.example.financebuddy.MainActivity) activity).openDaily(id);
    }
    /** The + button on the checklist screen. */
    public void addUnplanned() { DailyScenarioSession s = current(); if (s != null) add(s); }
    /** Draws day {@code id} into the screen's column (screen 15). */
    public void page(LinearLayout into, long id) { openId = id; sessionBody = into; fillSession(); }
    private DailyScenarioSession current() { for (DailyScenarioSession s : model.dailySessions) if (s.id == openId) return s; return null; }
    private List<DailyReconciliation.Entry> entries(DailyScenarioSession s) {
        List<DailyReconciliation.Entry> result = new ArrayList<>();
        for (DailyScenarioItem i : model.dailyItems(s.id)) {
            ActualExpenseRecord r = model.dailyRecord(i.id);
            DailyReconciliation.Entry e = new DailyReconciliation.Entry(); e.planned = i.plannedMinor; e.category = i.category; e.name = i.name;
            e.date = s.date; e.unplanned = i.unplanned;
            if (r != null) { e.status = r.status; e.actual = r.actualMinor; e.alternativeTransport = r.alternativeTransport; }
            result.add(e);
        }
        return result;
    }
    private void fillSession() {
        sessionBody.removeAllViews(); DailyScenarioSession s = current();
        if (s == null) { text(sessionBody, "Loading saved daily session…"); return; }
        TextView title = ui.text(sessionBody, s.scenarioName, 24, 8, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        boolean closed = s.status.equals("CLOSED");
        ui.text(sessionBody, s.date + " · " + s.estimateType.toLowerCase(java.util.Locale.ROOT) + " estimates · " + s.currency + (closed ? " · Closed" : ""), 14, 2, false, ui.muted());
        // The summary first, so the day's state is visible before the list.
        try {
            DailyReconciliation.Summary summary = DailyReconciliation.summarize(entries(s));
            LinearLayout box = ui.card(sessionBody);
            TextView line = ui.text(box, com.example.financebuddy.ui.planner.PlannerText.daySummary(Money.bare(summary.actual, s.currency), Money.bare(summary.planned, s.currency), summary.pendingCount), 17, 2, true, 0);
            line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            android.widget.ProgressBar bar = new android.widget.ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(Math.max(1, summary.count)); bar.setProgress(summary.resolved);
            bar.setContentDescription(summary.resolved + " of " + summary.count + " items done");
            box.addView(bar, new LinearLayout.LayoutParams(-1, dp(12)));
            if (summary.savings > 0 || summary.overspending > 0 || summary.unplanned > 0)
                ui.text(box, "Saved " + Money.bare(summary.savings, s.currency) + " · over " + Money.bare(summary.overspending, s.currency) + " · unplanned " + Money.bare(summary.unplanned, s.currency), 14, 2, false, 0);
            long original = 0; for (DailyScenarioItem i : model.dailyItems(s.id)) original = Math.addExact(original, i.originalPlannedMinor);
            final long originalTotal = original;
            ui.outlinedButton(box, "Details", () -> ui.info("Day summary", "Original snapshot: " + money(originalTotal, s.currency) + "\nCurrent planned total: " + money(summary.planned, s.currency)
                    + "\nConfirmed actual: " + money(summary.actual, s.currency) + "\nConfirmed savings: " + money(summary.savings, s.currency) + "\nOverspending: " + money(summary.overspending, s.currency)
                    + "\nUnplanned spending: " + money(summary.unplanned, s.currency) + "\nPending / remaining expected: " + money(summary.pending, s.currency) + " (" + summary.pendingCount + " items)"
                    + "\nConfirmed variance: " + money(summary.variance, s.currency) + "\nCompletion: " + summary.completion() + "%"
                    + "\n\nPending amounts are not savings. Skipped and cancelled costs are shown apart from genuine savings."));
        } catch (RuntimeException e) { text(sessionBody, "Summary unavailable: " + e.getMessage()); }
        for (DailyScenarioItem i : model.dailyItems(s.id)) itemCard(s, i, closed);
        LinearLayout actions = new LinearLayout(activity); actions.setOrientation(LinearLayout.VERTICAL); sessionBody.addView(actions);
        button(actions, "+ Add unplanned expense", () -> add(s));
        button(actions, closed ? "Reopen day" : "Close day", () -> close(s));
        button(actions, "Adjustment history", () -> history(s));
        ui.text(sessionBody, "Changes here affect this day only and save automatically. Tapping a chip records what you confirm; nothing is recorded from estimates on its own.", 13, 6, false, ui.muted());
    }
    /** One item: what was planned, its outcome, and one-tap chips for the common outcomes. */
    private void itemCard(DailyScenarioSession s, DailyScenarioItem i, boolean closed) {
        ActualExpenseRecord r = model.dailyRecord(i.id);
        LinearLayout card = ui.card(sessionBody);
        String status = r == null ? "PENDING" : r.status;
        ui.text(card, i.name + (i.unplanned ? " · Unplanned" : ""), 17, 2, true, 0);
        ui.text(card, i.category + " · planned " + Money.bare(i.plannedMinor, s.currency)
                + (status.equals("PENDING") ? " · pending" : " · " + label(status) + (DailyReconciliation.payment(status) ? " " + Money.bare(r.actualMinor, s.currency) : "")), 14, 2, false, status.equals("PENDING") ? ui.muted() : 0);
        if (r != null && !r.customOutcome.isEmpty()) ui.text(card, r.customOutcome, 13, 2, false, ui.muted());
        if (!i.notes.isEmpty()) ui.text(card, i.notes, 13, 2, false, ui.muted());
        if (r == null) return;
        com.google.android.material.chip.ChipGroup chips = new com.google.android.material.chip.ChipGroup(activity); card.addView(chips);
        if (status.equals("PENDING") && !closed) {
            if (i.unplanned || i.plannedMinor == 0) chip(chips, "Record amount", "Record what " + i.name + " cost", () -> outcomeForm(s, i, r, "PAID_MORE"));
            else {
                chip(chips, "✓ As planned", "Paid " + i.name + " as planned", () -> quick(s, i, r, "PAID_AS_PLANNED", i.plannedMinor));
                chip(chips, "Less", "Paid less for " + i.name, () -> outcomeForm(s, i, r, "PAID_LESS"));
                chip(chips, "More", "Paid more for " + i.name, () -> outcomeForm(s, i, r, "PAID_MORE"));
                chip(chips, "Free", i.name + " was free or avoided", () -> quick(s, i, r, "FREE_OR_AVOIDED", 0));
            }
            chip(chips, "Skip", "Skip " + i.name, () -> quick(s, i, r, "SKIPPED", 0));
        } else chip(chips, "Correct", "Correct the outcome of " + i.name, () -> outcomes(s, i, r));
        chip(chips, "⋯", "More choices for " + i.name, () -> new MaterialAlertDialogBuilder(activity).setTitle(i.name)
                .setItems(new String[]{"All outcomes (cancelled, other, pending…)", "Edit this day’s item"}, (d, w) -> { if (w == 0) outcomes(s, i, r); else edit(s, i); }).show());
    }
    private void chip(com.google.android.material.chip.ChipGroup group, String text, String description, Runnable action) {
        com.google.android.material.chip.Chip c = new com.google.android.material.chip.Chip(activity, null, com.google.android.material.R.attr.chipStyle);
        c.setText(text); c.setContentDescription(description); c.setSaveEnabled(false);
        c.setOnClickListener(v -> action.run());
        group.addView(c);
    }
    private static String label(String status) {
        switch (status) {
            case "PAID_AS_PLANNED": return "paid as planned";
            case "PAID_LESS": return "paid less";
            case "PAID_MORE": return "paid more";
            case "FREE_OR_AVOIDED": return "free or avoided";
            default: return status.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        }
    }
    /** Expenses already in Activity that day which this item's payment could be (linking avoids counting twice). */
    private List<LedgerTransaction> candidates(DailyScenarioSession s, DailyScenarioItem i) {
        List<LedgerTransaction> payments = new ArrayList<>();
        for (LedgerTransaction t : model.transactions) {
            if (!t.date.equals(s.date) || !t.currency.equals(s.currency) || !t.status.equals("POSTED")) continue;
            boolean elsewhere = false; for (ActualExpenseRecord other : model.dailyRecords) if (Objects.equals(other.transactionId, t.id) && other.dailyItemId != i.id) elsewhere = true;
            for (ScenarioActual legacy : model.actuals) if (legacy.transactionId == t.id && !Objects.equals(i.sourceItemId, legacy.itemId)) elsewhere = true;
            if (!elsewhere) payments.add(t);
        }
        return payments;
    }
    /**
     * One tap: saves at once when safe (see PlannerText.oneTap) and offers Undo; otherwise opens the full form
     * so a matching Activity expense can be linked instead of recorded twice.
     */
    private void quick(DailyScenarioSession s, DailyScenarioItem i, ActualExpenseRecord r, String status, long paid) {
        boolean payment = DailyReconciliation.payment(status);
        if (payment && LocalDate.parse(s.date).isAfter(LocalDate.now())) { ui.info("Not yet", "Payments can only be confirmed for today or a past date."); return; }
        if (!com.example.financebuddy.ui.planner.PlannerText.oneTap(payment, r.version, s.status.equals("CLOSED"), payment ? candidates(s, i).size() : 0)) { outcomeForm(s, i, r, status); return; }
        model.write(() -> model.dailyRepository.outcome(i.id, i.version, r.version, status, paid, "", "", false, null, false), () ->
                com.google.android.material.snackbar.Snackbar.make(activity.findViewById(android.R.id.content), i.name + ": " + label(status) + (paid > 0 ? " · " + money(paid, s.currency) : ""), 6000)
                        .setAnchorView(activity.findViewById(com.example.financebuddy.R.id.navigation))
                        .setAction("Undo", v -> {
                            DailyScenarioItem now = null; for (DailyScenarioItem x : model.dailyItems(s.id)) if (x.id == i.id) now = x;
                            ActualExpenseRecord latest = model.dailyRecord(i.id);
                            if (now == null || latest == null) return;
                            int itemVersion = now.version, recordVersion = latest.version;
                            model.write(() -> model.dailyRepository.outcome(i.id, itemVersion, recordVersion, "PENDING", 0, "", "Undone from the checklist", false, null, false), () -> { });
                        }).show());
    }
    private void add(DailyScenarioSession s) {
        Form f = new Form(); EditText name = f.field("Expense name", "", false), category = f.field("Your category", "", false), notes = f.field("Notes / reason (required for a closed day)", "", false);
        f.show("Add unplanned expense", () -> { String n = required(name), c = required(category), reason = value(notes); model.write(() -> model.dailyRepository.addUnplanned(s.id, n, c, reason)); });
    }
    private void edit(DailyScenarioSession s, DailyScenarioItem item) {
        Form f = new Form(); EditText name = f.field("Expense name", item.name, false), category = f.field("Category", item.category, false);
        EditText planned = f.field("Planned amount · " + s.currency, amount(item.plannedMinor, s.currency), true); planned.setEnabled(!item.unplanned);
        EditText notes = f.field("Notes", item.notes, false), reason = f.field("Reason for this daily adjustment", "", false);
        text(f.body, "Original snapshot amounts stay unchanged. Paid outcomes are reclassified against the revised daily amount; their actual payments stay unchanged.");
        f.show("Edit daily item", () -> {
            String n = required(name), c = required(category), memo = value(notes), why = required(reason); long p = parse(planned, s.currency);
            model.write(() -> model.dailyRepository.editItem(item.id, item.version, n, c, p, memo, why));
        });
    }
    private void outcomes(DailyScenarioSession s, DailyScenarioItem i, ActualExpenseRecord r) {
        String[] options = {"Paid as planned", "Paid less", "Paid more", "Free or avoided", "Skipped", "Cancelled", "Other", "Pending"};
        String[] statuses = {"PAID_AS_PLANNED", "PAID_LESS", "PAID_MORE", "FREE_OR_AVOIDED", "SKIPPED", "CANCELLED", "OTHER", "PENDING"};
        new MaterialAlertDialogBuilder(activity).setTitle(i.name).setItems(options, (dialog, which) -> outcomeForm(s, i, r, statuses[which])).show();
    }
    private void outcomeForm(DailyScenarioSession s, DailyScenarioItem i, ActualExpenseRecord r, String status) {
        Form f = new Form(); text(f.body, "Planned: " + money(i.plannedMinor, s.currency) + " · " + s.date);
        boolean monetary = DailyReconciliation.payment(status);
        String initial = status.equals("PAID_AS_PLANNED") ? amount(i.plannedMinor, s.currency) : !monetary ? "0" : r.actualMinor > 0 ? amount(r.actualMinor, s.currency) : "";
        EditText actual = f.field("Actual paid · " + s.currency, initial, true); actual.setEnabled(monetary && !status.equals("PAID_AS_PLANNED"));
        EditText custom = status.equals("OTHER") ? f.field("Custom outcome", r.customOutcome, false) : null;
        EditText explanation = f.field(r.version > 0 || s.status.equals("CLOSED") || status.equals("OTHER") ? "Explanation / correction reason (required)" : "Reason · optional", "", false);
        CheckBox alternative = new CheckBox(activity); alternative.setText("Lift or alternative transport arrangement");
        if (status.equals("FREE_OR_AVOIDED") || status.equals("PAID_LESS")) { alternative.setChecked(r.alternativeTransport); f.body.addView(alternative); }
        List<LedgerTransaction> payments = candidates(s, i); List<String> choices = new ArrayList<>(); choices.add(r.ownsTransaction && r.transactionId != null ? "Update this checklist’s existing payment" : "Create a new payment");
        int selected = 0;
        for (LedgerTransaction t : payments) { choices.add("Link existing: " + t.description + " · " + money(t.amountMinor, s.currency)); if (Objects.equals(r.transactionId, t.id)) selected = choices.size() - 1; }
        Spinner payment = null;
        CheckBox distinct = new CheckBox(activity); distinct.setText("If a matching payment exists, this is a separate additional payment");
        if (monetary) { payment = f.choice("Payment source · link an Activity expense to avoid duplication", choices.toArray(new String[0]), choices.get(selected)); f.body.addView(distinct); }
        text(f.body, "Corrections update the same linked payment. Zero-cost or pending outcomes remove a checklist-created payment; a manually linked payment is retained in Activity and detached. No new transaction is created for a link.");
        final Spinner source = payment;
        f.show(status.replace('_', ' '), () -> {
            long paid = parse(actual, s.currency); String memo = value(explanation), customStatus = custom == null ? "" : value(custom);
            DailyReconciliation.validate(i.plannedMinor, paid, status, customStatus, memo);
            if ((r.version > 0 || s.status.equals("CLOSED")) && memo.isEmpty()) throw new IllegalArgumentException("Explain this correction");
            Long transactionId = source == null || source.getSelectedItemPosition() == 0 || paid == 0 ? null : payments.get(source.getSelectedItemPosition() - 1).id;
            boolean isAlternative = alternative.isChecked(), separate = distinct.isChecked();
            confirm("Confirm daily outcome?", i.name + "\n" + status + " · actual " + money(paid, s.currency) + "\n" + s.date + (paid > 0 ? transactionId == null ? "\nCreate/update the checklist payment." : "\nUse the selected existing payment." : "\nNo monetary expense will remain linked to this item.")
                    + (r.transactionId != null && !r.ownsTransaction && transactionId == null ? "\nThe previously linked manual payment remains in Activity." : ""),
                    () -> model.write(() -> model.dailyRepository.outcome(i.id, i.version, r.version, status, paid, customStatus, memo, isAlternative, transactionId, separate)));
        });
    }
    private void close(DailyScenarioSession s) {
        Form f = new Form(); EditText reason = f.field("Reason", s.status.equals("CLOSED") ? "Reopening for review" : "Daily review completed", false);
        text(f.body, "Pending items stay unresolved and never count as savings. A closed session can still be corrected with an explanation.");
        f.show(s.status.equals("CLOSED") ? "Reopen day" : "Close day", () -> { String why = required(reason); model.write(() -> model.dailyRepository.setClosed(s.id, s.version, !s.status.equals("CLOSED"), why)); });
    }
    private void history(DailyScenarioSession session) {
        LinearLayout body = column();
        for (ExpenseAdjustmentHistory h : model.adjustments) if (h.sessionId == session.id) {
            text(body, DateFormat.getDateTimeInstance().format(new Date(h.createdAt)) + " · " + h.action.replace('_', ' ') + "\n" + h.reason);
            button(body, "View before and after", () -> {
                LinearLayout detail = column(); text(detail, "Before\n" + readable(h.beforeSnapshot, session.currency) + "\n\nAfter\n" + readable(h.afterSnapshot, session.currency)); show("Adjustment details", detail);
            });
        }
        show("Daily adjustment history", body);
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
    public void reconcileForm() {
        Form f = new Form(); LocalDate now = LocalDate.now();
        EditText from = f.field("From · YYYY-MM-DD", now.withDayOfMonth(1).toString(), false), to = f.field("Through · YYYY-MM-DD", YearMonth.from(now).atEndOfMonth().toString(), false);
        button(f.body, "Use this week", () -> { FinanceMath.DateRange week = FinanceMath.week(now); from.setText(week.start.toString()); to.setText(week.end.toString()); });
        EditText currency = f.field("Currency code", "UGX", false);
        List<ScenarioPlan> plans = new ArrayList<>(model.plans); List<String> planNames = new ArrayList<>(); planNames.add("All tracked scenarios"); for (ScenarioPlan p : plans) planNames.add(p.name);
        Spinner scenario = f.choice("Scenario", planNames.toArray(new String[0]), planNames.get(0));
        Set<String> categories = new TreeSet<>(); for (DailyScenarioItem item : model.dailyItems) categories.add(item.category);
        text(f.body, "Select your transport and food categories for the corresponding reports. Categories are never inferred from names.");
        Map<String, CheckBox> transport = new LinkedHashMap<>(), food = new LinkedHashMap<>();
        for (String category : categories) {
            CheckBox t = new CheckBox(activity); t.setText(category + " · transport"); f.body.addView(t); transport.put(category, t);
            CheckBox d = new CheckBox(activity); d.setText(category + " · food"); f.body.addView(d); food.put(category, d);
        }
        f.show("Weekly / monthly reconciliation", () -> {
            LocalDate start = LocalDate.parse(value(from)), end = LocalDate.parse(value(to)); if (start.isAfter(end)) throw new IllegalArgumentException("Check date order");
            String code = value(currency).toUpperCase(Locale.ROOT); FinanceMath.precision(code);
            Long plan = scenario.getSelectedItemPosition() == 0 ? null : plans.get(scenario.getSelectedItemPosition() - 1).id;
            Set<String> t = new HashSet<>(), d = new HashSet<>(); for (String c : categories) { if (transport.get(c).isChecked()) t.add(c); if (food.get(c).isChecked()) d.add(c); }
            report(start, end, code, plan, t, d);
        });
    }
    private void report(LocalDate from, LocalDate to, String currency, Long planId, Set<String> transport, Set<String> food) {
        List<DailyReconciliation.Entry> all = new ArrayList<>(); Set<String> days = new HashSet<>(), elapsedDays = new HashSet<>(); int open = 0, sessions = 0; long originalPlanned = 0;
        for (DailyScenarioSession s : model.dailySessions) if (s.currency.equals(currency) && (planId == null || Objects.equals(s.scenarioId, planId)) && s.date.compareTo(from.toString()) >= 0 && s.date.compareTo(to.toString()) <= 0) {
            days.add(s.date); if (!LocalDate.parse(s.date).isAfter(LocalDate.now())) elapsedDays.add(s.date); all.addAll(entries(s)); sessions++; if (s.status.equals("OPEN")) open++;
            for (DailyScenarioItem item : model.dailyItems(s.id)) originalPlanned = Math.addExact(originalPlanned, item.originalPlannedMinor);
        }
        LinearLayout body = column();
        if (days.isEmpty()) { text(body, "No daily sessions match this period, scenario and currency."); show("Reconciliation", body); return; }
        DailyReconciliation.Summary summary = DailyReconciliation.summarize(all);
        text(body, from + " to " + to + " · " + currency + "\n" + days.size() + " tracked dates · " + sessions + " sessions · " + open + " open sessions");
        text(body, "Original daily snapshot estimates: " + money(originalPlanned, currency) + "\nOriginal estimates minus confirmed actual: " + money(Math.subtractExact(originalPlanned, summary.actual), currency));
        text(body, "Revised planned costs: " + money(summary.planned, currency) + "\nConfirmed actual: " + money(summary.actual, currency) + "\nPlanned minus actual: " + money(Math.subtractExact(summary.planned, summary.actual), currency)
                + "\nConfirmed variance (resolved items only): " + money(summary.variance, currency) + "\nConfirmed savings: " + money(summary.savings, currency) + "\nOverspending: " + money(summary.overspending, currency)
                + "\nUnplanned spending: " + money(summary.unplanned, currency) + "\nUnresolved expected: " + money(summary.pending, currency) + "\nAverage actual per elapsed tracked date: " + (elapsedDays.isEmpty() ? "Not available" : money(DailyReconciliation.average(summary.actual, elapsedDays.size()), currency)));
        text(body, "This covers saved daily sessions, including open days. It is not an extrapolation to untracked dates. Unresolved spending is not savings. Link manually recorded Activity expenses to include them without duplicating them.");
        if (planId != null) for (ScenarioPlan plan : model.plans) if (plan.id == planId && plan.currency.equals(currency)) {
            try {
                long projection = 0; for (ScenarioItem item : model.items(plan.id)) projection = Math.addExact(projection, ScenarioRepository.projected(plan, item, "REALISTIC", from, to));
                text(body, "Current realistic template projection for the full selected period: " + money(projection, currency) + "\nProjection minus confirmed tracked actual: " + money(Math.subtractExact(projection, summary.actual), currency) + ". This forecast uses the current template’s schedule; it does not replace the historical daily snapshots.");
            } catch (RuntimeException e) { text(body, "The current template cannot project this date range: " + e.getMessage()); }
        }
        Map<String, Integer> skipped = new TreeMap<>(); Map<String, long[]> category = new TreeMap<>(); long transportSavings = 0, foodTotal = 0;
        Map<String, long[]> itemHistory = new LinkedHashMap<>();
        for (DailyReconciliation.Entry e : all) {
            if (e.status.equals("SKIPPED")) { String key = e.name + " · " + e.category; skipped.put(key, skipped.getOrDefault(key, 0) + 1); }
            if (e.status.equals("PENDING")) continue;
            if (transport.contains(e.category) && e.alternativeTransport) transportSavings = Math.addExact(transportSavings, Math.max(0, Math.subtractExact(e.planned, e.actual)));
            if (food.contains(e.category)) foodTotal = Math.addExact(foodTotal, e.actual);
            long[] c = category.computeIfAbsent(e.category, key -> new long[3]); c[0]++; if (e.actual > e.planned) c[1]++; c[2] = Math.addExact(c[2], Math.subtractExact(e.actual, e.planned));
            if (!e.unplanned && DailyReconciliation.payment(e.status) && e.actual > 0) { long[] h = itemHistory.computeIfAbsent(e.name + " · " + e.category, key -> new long[2]); h[0] = Math.addExact(h[0], e.actual); h[1]++; }
        }
        text(body, transport.isEmpty() ? "Select transport categories to report lift/alternative-arrangement savings." : "Transport savings from confirmed lifts/alternatives: " + money(transportSavings, currency));
        text(body, food.isEmpty() ? "Select food categories to report food spending." : "Average food spending per elapsed tracked date: " + (elapsedDays.isEmpty() ? "Not available" : money(DailyReconciliation.average(foodTotal, elapsedDays.size()), currency)));
        text(body, "Frequently skipped expenses");
        List<Map.Entry<String, Integer>> ordered = new ArrayList<>(skipped.entrySet()); ordered.sort((a,b) -> Integer.compare(b.getValue(), a.getValue()));
        if (ordered.isEmpty()) text(body, "No skipped expenses in this period."); for (Map.Entry<String, Integer> e : ordered) text(body, e.getKey() + ": " + e.getValue() + " times");
        text(body, "Category overspending");
        for (Map.Entry<String, long[]> e : category.entrySet()) { long[] c = e.getValue(); text(body, e.getKey() + ": " + c[1] + "/" + c[0] + " resolved items over plan · net actual minus plan " + money(c[2], currency) + (c[1] >= 2 ? " · repeated overspending" : "")); }
        text(body, "Suggestions from confirmed payments");
        for (Map.Entry<String, long[]> e : itemHistory.entrySet()) text(body, e.getKey() + ": " + e.getValue()[1] + " paid occurrences average " + money(DailyReconciliation.average(e.getValue()[0], Math.toIntExact(e.getValue()[1])), currency) + ". Review this against the realistic estimate in the scenario editor; no template is changed automatically.");
        text(body, "Free, skipped and cancelled outcomes are reported separately from payment averages. Use the scenario editor’s recorded-history review to explicitly approve an estimate change.");
        show("Reconciliation", body);
    }
    // Helpers forward to ui/common (step 4.1.1); the names stay so call sites are unchanged.
    private String money(long value, String currency) { return Money.format(value, currency); }
    private String amount(long value, String currency) { return Money.plain(value, currency); }
    private long parse(EditText input, String currency) { return Money.parse(input, currency); }
    private String value(EditText input) { return Money.value(input); }
    private String required(EditText input) { return Money.required(input, "Complete the required fields"); }
    private int dp(int value) { return ui.dp(value); }
    private LinearLayout column() { return ui.column(16, 8); }
    private void text(LinearLayout body, String value) { ui.text(body, value, 15, 8, false, 0); }
    private void button(LinearLayout body, String title, Runnable action) { ui.plainButton(body, title, action); }
    private AlertDialog show(String title, LinearLayout body) { return ui.showClosable(title, body); }
    private void confirm(String title, String message, Runnable action) { ui.confirm(title, message, "Confirm", action); }
    private void error(RuntimeException error) { ui.reviewInput(error); }
    private final class Form extends PlainForm { Form() { super(DailyTrackerScreen.this.ui, "Save / review"); } }
}
