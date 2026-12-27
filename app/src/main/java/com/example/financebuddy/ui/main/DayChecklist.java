package com.example.financebuddy.ui.main;

import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.example.financebuddy.R;
import com.example.financebuddy.data.*;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.DailyReconciliation;
import com.example.financebuddy.ui.ScenarioViewModel;
import com.example.financebuddy.ui.common.*;
import com.example.financebuddy.ui.planner.PlannerText;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.time.LocalDate;
import java.util.*;

/**
 * The day's spending as a list to tick, on Home (today) and in the Routine tab (any day). The plan is chosen by the days set
 * on it ({@link DayPlan}); nothing is created or recorded until a line is ticked. Ticking records a normal expense, so
 * wallets, budgets and reports need no totals of their own.
 */
public final class DayChecklist extends AppScreen {
    public DayChecklist(Shell app) { super(app); }

    /** What the user chose when several plans fit one day; forgotten when the app closes. */
    private final Map<LocalDate, Long> chosen = new HashMap<>();
    /** The day the Routine tab shows. */
    private LocalDate shown;
    /** Midnight has passed: Routine goes back to today. */
    public void newDay() { shown = null; }

    private static final class Row {
        DailyScenarioRepository.Line line;
        String name, category, status = "PENDING";
        long planned, paid;
        ActualExpenseRecord record;
        boolean ticked() { return DailyReconciliation.payment(status) || status.equals("FREE_OR_AVOIDED"); }
        boolean recorded() { return record != null && record.transactionId != null; }
        boolean skipped() { return status.equals("SKIPPED") || status.equals("CANCELLED"); }
    }

    // ---- Home and Routine -----------------------------------------------------------------------------------

    /** Home: today's list. On a day without a plan one line says when the next one is; with no plans at all, how to start. */
    void home() {
        ScenarioViewModel m = app.scenarioModel; LocalDate today = LocalDate.now();
        if (!m.ready()) return;   // drawn again when the plans arrive
        List<ScenarioPlan> plans = DayPlan.forDay(m.plans, m.items, m.dailySessions, app.currency, today);
        if (!plans.isEmpty()) { list(plans, today, "Today"); return; }
        LocalDate next = DayPlan.next(m.plans, m.items, app.currency, today);
        LinearLayout box = card();
        if (next == null) app.kit.row(box, new Kit.Icon(R.drawable.ic_k_check, app.GREEN), "Set up a daily checklist", "Tick off what you spend each day", null, 0, activity::newScenario);
        else app.kit.row(box, new Kit.Icon(R.drawable.ic_k_check, app.GREEN), "Nothing planned today",
                "Next: " + DayPlan.forDay(m.plans, m.items, m.dailySessions, app.currency, next).get(0).name + " · " + when(next), null, 0, () -> { shown = next; activity.selectTab(R.id.nav_routine); });
    }

    /** The Routine tab: a day (‹ ›), its list, then the plans and the days each is for. */
    public void routine() {
        ScenarioViewModel m = app.scenarioModel;
        if (shown == null) shown = LocalDate.now();
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL); app.content.addView(top);
        TextView title = text(top, "Routine", 24, true, 0); title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        ImageButton more = icon(top, R.drawable.ic_k_more, "Routine options");
        more.setOnClickListener(v -> app.kit.sheet("Routine", new String[]{"What I really spend", "Changes made this day"},
                new Runnable[]{() -> app.scenarioScreen.dailySummary(), () -> app.scenarioScreen.dailyChanges(shown.toString())}));

        LinearLayout nav = new LinearLayout(activity); nav.setGravity(Gravity.CENTER_VERTICAL); app.content.addView(nav);
        icon(nav, R.drawable.ic_k_back, "Previous day").setOnClickListener(v -> { shown = shown.minusDays(1); activity.render(); });
        TextView day = text(nav, when(shown), 16, true, 0); day.setGravity(Gravity.CENTER); day.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        day.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        icon(nav, R.drawable.ic_k_chevron, "Next day").setOnClickListener(v -> { shown = shown.plusDays(1); activity.render(); });

        List<ScenarioPlan> plans = DayPlan.forDay(m.plans, m.items, m.dailySessions, app.currency, shown);
        if (plans.isEmpty()) text(card(), "No plan covers this day.", 14, false, muted());
        else list(plans, shown, null);

        List<ScenarioPlan> all = new ArrayList<>();
        for (ScenarioPlan p : m.plans) if (DayPlan.usable(p, app.currency)) all.add(p);
        app.homeWidgets.sectionHeader(app.content, "Your plans", "New", activity::newScenario);
        LinearLayout box = card();
        if (all.isEmpty()) text(box, "Make one plan for working days and another for weekends. Each day opens the right one.", 14, false, muted());
        for (ScenarioPlan p : all) {
            boolean later = LocalDate.parse(p.startDate).isAfter(LocalDate.now());
            app.kit.row(box, app.kit.forName(p.name, false), p.name, PlannerText.days(p.customDates.trim().isEmpty() ? p.weekdays : 0, p.monthlyDays, p.customDates)
                    + (later ? " · from " + Dates.day(p.startDate) : ""), null, 0, () -> activity.openScenario(p.id));
        }
    }

    /** "Today", or "Mon 4 Jan". */
    static String when(LocalDate day) {
        LocalDate today = LocalDate.now();
        if (day.equals(today)) return "Today";
        return day.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()) + " " + Dates.day(day.toString());
    }

    // ---- The list -------------------------------------------------------------------------------------------

    private void list(List<ScenarioPlan> plans, LocalDate day, String prefix) {
        ScenarioPlan plan = plans.get(0);
        for (ScenarioPlan p : plans) if (Objects.equals(chosen.get(day), p.id)) plan = p;
        app.homeWidgets.sectionHeader(app.content, prefix == null ? plan.name : prefix + " · " + plan.name, plans.size() > 1 ? "Change plan" : null, () -> choosePlan(plans, day));
        LinearLayout box = card();
        long planned = 0, paid = 0; boolean budgeted = false;
        for (Row r : rows(plan, day)) {
            if (!r.skipped()) planned = add(planned, r.planned);
            paid = add(paid, r.paid);
            budgeted |= line(box, plan, day, r);
        }
        TextView total = text(box, Money.bare(paid, plan.currency) + " spent of " + money(planned, plan.currency), 14, true, 0);
        total.setPadding(0, dp(12), 0, dp(4)); total.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if (budgeted || !ExpenseChecks.budgetsFor(app.data, plan.currency, day.toString()).isEmpty()) return;
        long id = plan.id;
        TextView make = text(box, "Make a budget from this plan ›", 14, true, app.homeWidgets.color(R.color.fb_on_tint));
        make.setMinHeight(dp(48)); make.setGravity(Gravity.CENTER_VERTICAL); make.setOnClickListener(v -> activity.openProposal(id));
    }
    private void choosePlan(List<ScenarioPlan> plans, LocalDate day) {
        String[] names = new String[plans.size()]; Runnable[] picks = new Runnable[plans.size()];
        for (int n = 0; n < names.length; n++) { ScenarioPlan p = plans.get(n); names[n] = p.name; picks[n] = () -> { chosen.put(day, p.id); activity.render(); }; }
        app.kit.sheet("Which plan?", names, picks);
    }

    /** The day's own copy once something was ticked, else the plan's items for that day. */
    private List<Row> rows(ScenarioPlan plan, LocalDate day) {
        ScenarioViewModel m = app.scenarioModel; List<Row> result = new ArrayList<>(); String date = day.toString();
        for (DailyScenarioSession s : m.dailySessions) if (Objects.equals(s.scenarioId, plan.id) && s.date.equals(date))
            for (DailyScenarioItem i : m.dailyItems(s.id)) {
                Row r = new Row(); r.name = i.name; r.category = i.category; r.planned = i.plannedMinor; r.record = m.dailyRecord(i.id);
                r.line = new DailyScenarioRepository.Line(plan.id, date, i.sourceItemId, i.id);
                if (r.record != null) { r.status = r.record.status; r.paid = r.record.actualMinor; }
                result.add(r);
            }
        if (result.isEmpty()) for (ScenarioItem i : DayPlan.itemsOn(plan, m.items, day)) {
            Row r = new Row(); r.name = i.name; r.category = i.category; r.planned = i.realisticMinor;
            r.line = new DailyScenarioRepository.Line(plan.id, date, i.id, null);
            result.add(r);
        }
        for (Row r : result) if (r.name.trim().isEmpty()) r.name = r.category;
        return result;
    }

    /** ☐ name over "category · left in the budget", amount. Returns whether the line counts in a budget. */
    private boolean line(LinearLayout box, ScenarioPlan plan, LocalDate day, Row r) {
        String left = left(plan, day, r);
        String under = (r.name.equalsIgnoreCase(r.category) ? "" : r.category) + (left == null ? "" : (r.name.equalsIgnoreCase(r.category) ? "" : " · ") + left);
        if (r.skipped()) under = "Skipped";
        else if (r.ticked() && r.paid != r.planned && r.planned > 0) under += (under.isEmpty() ? "" : " · ") + "planned " + Money.bare(r.planned, plan.currency);
        String amount = r.status.equals("FREE_OR_AVOIDED") ? "Free" : money(r.ticked() ? r.paid : r.planned, plan.currency);

        LinearLayout row = new LinearLayout(activity); row.setGravity(Gravity.CENTER_VERTICAL); row.setMinimumHeight(dp(60));
        box.setClipToPadding(false);   // the row starts in the card's padding: the box lines up with the text and keeps its whole 48 dp to tap
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.setMarginStart(-dp(13)); box.addView(row, rl);
        com.google.android.material.checkbox.MaterialCheckBox tick = new com.google.android.material.checkbox.MaterialCheckBox(activity);
        tick.setSaveEnabled(false); tick.setChecked(r.ticked()); tick.setMinWidth(dp(48)); tick.setMinHeight(dp(48));
        tick.setContentDescription(r.name + ", " + amount);
        tick.setOnClickListener(v -> { tick.setChecked(r.ticked()); if (r.ticked()) untick(r, false); else if (r.planned == 0) edit(plan, day, r); else tick(plan, day, r, r.planned, null); });   // redrawn once it is saved
        row.addView(tick, new LinearLayout.LayoutParams(dp(48), -2));

        LinearLayout open = new LinearLayout(activity); open.setGravity(Gravity.CENTER_VERTICAL); open.setMinimumHeight(dp(60)); row.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout words = new LinearLayout(activity); words.setOrientation(LinearLayout.VERTICAL); words.setPadding(dp(4), 0, dp(8), 0); open.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        one(words, r.name, 16, true, r.skipped() ? muted() : 0);
        if (!under.isEmpty()) one(words, under, 12, false, muted());
        one(open, amount, 16, true, r.ticked() ? app.GREEN : r.skipped() ? muted() : 0);
        open.setContentDescription(r.name + (under.isEmpty() ? "" : ", " + under) + ", " + amount);
        open.setOnClickListener(v -> edit(plan, day, r)); A11y.onTap(open, "change the amount or skip it");
        return left != null;
    }
    private void one(LinearLayout into, String value, int size, boolean bold, int color) {
        TextView t = new TextView(activity); t.setText(value); t.setTextSize(size); t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        if (color != 0) t.setTextColor(color);
        into.addView(t);
    }
    private ImageButton icon(LinearLayout into, int drawable, String label) {
        ImageButton b = new ImageButton(activity); b.setImageResource(drawable); b.setBackground(null); b.setContentDescription(label);
        b.setImageTintList(android.content.res.ColorStateList.valueOf(app.homeWidgets.color(R.color.fb_text)));
        into.addView(b, new LinearLayout.LayoutParams(dp(48), dp(48))); return b;
    }

    // ---- Which budget ---------------------------------------------------------------------------------------

    /** The budget limit this line counts against, or will when ticked: the plan's own budget first, then any that fits. */
    private Categories.Match match(ScenarioPlan plan, LocalDate day, Row r) {
        Long category = null;
        for (Category c : app.data.globalCategories) if (c.nameKey.equals(Categories.key(r.category))) category = c.id;
        return Categories.match(app.data.budgets, app.data.categories, category, plan.currency, day.toString());
    }
    private String left(ScenarioPlan plan, LocalDate day, Row r) {
        Long lineId = null;
        if (r.recorded()) {
            for (LedgerTransaction t : app.data.transactions) if (t.id == r.record.transactionId) lineId = t.categoryId;
        } else {
            long[] own = BudgetLinks.pick(app.data.budgets, app.data.categories, plan.id, plan.currency, day.toString(), r.category);
            if (own != null) lineId = own[1] == 0 ? null : own[1];
            else { Categories.Match m = match(plan, day, r); if (m.line != null) lineId = m.line.id; }
        }
        if (lineId == null) return null;
        for (BudgetCategory c : app.data.categories) if (c.id == lineId)
            for (Budget b : app.data.budgets) if (b.id == c.budgetId) {
                Budget period = ExpenseChecks.forDay(app.data, b, day.toString());
                long rest = subtract(ExpenseChecks.periodLimit(app.data, c, period), ExpenseChecks.categorySpent(app.data, c, period));
                return rest < 0 ? Money.bare(-rest, plan.currency) + " over budget" : Money.bare(rest, plan.currency) + " left";
            }
        return null;
    }

    // ---- Ticking --------------------------------------------------------------------------------------------

    private void untick(Row r, boolean skipped) { app.scenarioModel.write(() -> app.scenarioModel.dailyRepository.untick(r.line, skipped), () -> { }); }

    /** Asks only what cannot be known: is a same-amount expense that day this one, and which of several budgets. */
    private void tick(ScenarioPlan plan, LocalDate day, Row r, long paid, Long wallet) {
        if (day.isAfter(LocalDate.now())) { toast("You can tick this on " + when(day) + "."); return; }
        DailyScenarioRepository.Choice choice = new DailyScenarioRepository.Choice(); choice.accountId = wallet;
        if (wallet == null) { Account usual = ExpenseChecks.defaultWallet(app.data, plan.currency); if (usual != null) choice.accountId = usual.id; }   // as the quick expense does
        LedgerTransaction same = r.recorded() || paid == 0 ? null : sameAmount(plan, day, paid);
        if (same == null) { budget(plan, day, r, paid, choice); return; }
        new MaterialAlertDialogBuilder(activity).setTitle("Already recorded?")
                .setMessage("“" + same.description + "” for " + money(paid, plan.currency) + " is already in your expenses for this day. Is it the same money as " + r.name + "?")
                .setPositiveButton("Yes, the same", (d, w) -> { choice.existingTransactionId = same.id; save(r, paid, choice); })
                .setNegativeButton("No, separate", (d, w) -> { choice.separate = true; budget(plan, day, r, paid, choice); }).show();
    }
    private void budget(ScenarioPlan plan, LocalDate day, Row r, long paid, DailyScenarioRepository.Choice choice) {
        boolean own = BudgetLinks.pick(app.data.budgets, app.data.categories, plan.id, plan.currency, day.toString(), r.category) != null;
        Categories.Match m = own || paid == 0 || r.recorded() ? null : match(plan, day, r);
        if (m == null || !m.mustAsk()) { save(r, paid, choice); return; }
        List<String> names = new ArrayList<>(); List<Runnable> picks = new ArrayList<>();
        for (Budget b : m.choices) { names.add(b.name); picks.add(() -> { choice.budgetId = b.id; save(r, paid, choice); }); }
        names.add("No budget"); picks.add(() -> { choice.budgetId = DailyScenarioRepository.Choice.NO_BUDGET; save(r, paid, choice); });
        app.kit.sheet("Count " + r.name + " in", names.toArray(new String[0]), picks.toArray(new Runnable[0]));
    }
    private void save(Row r, long paid, DailyScenarioRepository.Choice choice) {
        app.scenarioModel.write(() -> app.scenarioModel.dailyRepository.tick(r.line, paid, choice), () -> { });
    }
    /** An expense of this amount that day which is not already another line's payment. */
    private LedgerTransaction sameAmount(ScenarioPlan plan, LocalDate day, long paid) {
        Set<Long> taken = new HashSet<>();
        for (ActualExpenseRecord x : app.scenarioModel.dailyRecords) if (x.transactionId != null) taken.add(x.transactionId);
        for (ScenarioActual x : app.scenarioModel.actuals) taken.add(x.transactionId);
        for (LedgerTransaction t : app.data.transactions)
            if (t.date.equals(day.toString()) && t.currency.equals(plan.currency) && t.amountMinor == paid && !taken.contains(t.id)) return t;
        return null;
    }

    /** Tapping a line: what it really cost, from which wallet, or that it was skipped. */
    private void edit(ScenarioPlan plan, LocalDate day, Row r) {
        PlainForm f = new PlainForm(app.ui, "Save");
        long start = r.ticked() ? r.paid : r.planned;
        EditText cost = f.field("What it cost · " + plan.currency, start == 0 && !r.ticked() ? "" : Money.plain(start, plan.currency), true);
        List<Account> wallets = ExpenseChecks.wallets(app.data, plan.currency); Spinner wallet = null;
        if (wallets.size() > 1) {
            String[] names = new String[wallets.size()]; int at = 0; Account usual = ExpenseChecks.defaultWallet(app.data, plan.currency);
            Long current = r.record != null && r.record.accountId != null ? r.record.accountId : usual == null ? null : (Long) usual.id;
            for (int n = 0; n < names.length; n++) { names[n] = wallets.get(n).name; if (current != null && wallets.get(n).id == current) at = n; }
            wallet = f.choice("Wallet", names, names[at]); wallet.setSelection(at);
        }
        final Spinner source = wallet;
        f.show(r.name, r.skipped() ? "Don't skip" : "Skip this day", () -> untick(r, !r.skipped()), () -> {
            if (Money.value(cost).isEmpty()) throw new IllegalArgumentException("Enter what it cost, or 0 if it was free");
            long paid = Money.parse(cost, plan.currency);
            tick(plan, day, r, paid, source == null ? null : wallets.get(source.getSelectedItemPosition()).id);
        });
    }
}
