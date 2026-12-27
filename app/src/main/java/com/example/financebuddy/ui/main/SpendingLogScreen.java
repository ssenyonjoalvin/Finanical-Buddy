package com.example.financebuddy.ui.main;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import com.example.financebuddy.R;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.*;
import com.example.financebuddy.domain.FinanceMath.DateRange;
import com.example.financebuddy.ui.ScenarioViewModel;
import com.example.financebuddy.ui.common.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Screen 21: what was spent, one card per day, week or month. Tapping goes one level in (month, its weeks, a week's days,
 * a day's expenses) and Back comes out again. Every recorded expense counts; nothing here is stored.
 */
public final class SpendingLogScreen extends AppScreen {
    public SpendingLogScreen(Shell app) { super(app); }

    private static final String[] TABS = {"Daily", "Weekly", "Monthly"};
    /** What is on screen. {@code at}: any day of the period shown, or null for the current one, so it follows the calendar. */
    private static final class Place {
        final SpendingLog.Size size; final LocalDate at; final boolean oneWeek;
        Place(SpendingLog.Size size, LocalDate at, boolean oneWeek) { this.size = size; this.at = at; this.oneWeek = oneWeek; }
        LocalDate day() { return at == null ? LocalDate.now() : at; }
    }
    private Place place = new Place(SpendingLog.Size.DAY, null, false);
    private final Deque<Place> trail = new ArrayDeque<>();
    private final OnBackPressedCallback back = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() { place = trail.pop(); setEnabled(!trail.isEmpty()); activity.render(); }
    };
    /** Back undoes a tap on a card first; with nothing to undo it leaves the screen as usual. */
    void handleBack(androidx.lifecycle.LifecycleOwner owner) { activity.getOnBackPressedDispatcher().addCallback(owner, back); }

    /** Opened from Home or Money: starts at this month's days. */
    public void open() { place = new Place(SpendingLog.Size.DAY, null, false); clearTrail(); activity.open(R.id.nav_spending); }
    private void clearTrail() { trail.clear(); back.setEnabled(false); }
    private void into(Place next) { trail.push(place); back.setEnabled(true); place = next; activity.render(); }

    /** For rotation: the period on screen (the steps back are not kept). */
    public String save() { return place.size + "|" + (place.at == null ? "" : place.at) + "|" + place.oneWeek; }
    public void restore(String saved) {
        String[] s = saved.split("\\|"); place = new Place(SpendingLog.Size.valueOf(s[0]), s[1].isEmpty() ? null : LocalDate.parse(s[1]), Boolean.parseBoolean(s[2]));
    }

    /** The card on Home and Money that leads here. */
    void link() {
        LocalDate today = LocalDate.now();
        long week = SpendingLog.total(SpendingLog.of(expenses(), SpendingLog.Size.WEEK, Windows.isoWeek(today), today));
        A11y.onTap(app.kit.row(card(), new Kit.Icon(R.drawable.ic_k_chart, app.GREEN), "Spent this week", "See daily, weekly and monthly", money(week, app.currency), 0, this::open), "open the spending log");
    }

    private List<SpendingLog.Expense> expenses() {
        List<SpendingLog.Expense> result = new ArrayList<>();
        for (LedgerTransaction t : app.data.transactions)
            if (t.currency.equals(app.currency)) result.add(new SpendingLog.Expense(LocalDate.parse(t.date), app.data.categoryName(t), t.amountMinor));
        return result;
    }

    /** The calendar period in the heading: a year of months, one week of days, or a month of days or weeks. */
    private static DateRange period(Place p) {
        return p.size == SpendingLog.Size.MONTH ? Windows.calendarYear(p.day()) : p.oneWeek ? Windows.isoWeek(p.day()) : Windows.calendarMonth(p.day());
    }
    private static String title(Place p) {
        if (p.size == SpendingLog.Size.MONTH) return String.valueOf(p.day().getYear());
        if (p.oneWeek) { DateRange w = Windows.isoWeek(p.day()); return Dates.range(w.start, w.end); }
        return p.day().format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()));
    }
    private void move(int by) {
        LocalDate day = place.size == SpendingLog.Size.MONTH ? place.day().withDayOfYear(1).plusYears(by)
                : place.oneWeek ? place.day().plusWeeks(by) : place.day().withDayOfMonth(1).plusMonths(by);
        Place now = new Place(place.size, null, place.oneWeek), next = new Place(place.size, day, place.oneWeek);
        place = title(now).equals(title(next)) ? now : next;
        activity.render();
    }

    public void log() {
        text(app.content, "Spending log", 24, true, 0).setPadding(0, 0, 0, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(app.content.getChildAt(app.content.getChildCount() - 1), true);
        app.homeWidgets.segmented(app.content, TABS, place.size.ordinal(), i -> { clearTrail(); place = new Place(SpendingLog.Size.values()[i], null, false); activity.render(); });

        LocalDate today = LocalDate.now(); List<SpendingLog.Expense> expenses = expenses(); DateRange range = period(place);
        LocalDate first = today; for (LedgerTransaction t : app.data.transactions) if (t.currency.equals(app.currency) && t.date.compareTo(first.toString()) < 0) first = LocalDate.parse(t.date);
        LinearLayout nav = new LinearLayout(activity); nav.setGravity(Gravity.CENTER_VERTICAL); nav.setPadding(0, dp(8), 0, 0); app.content.addView(nav);
        String unit = place.size == SpendingLog.Size.MONTH ? "year" : place.oneWeek ? "week" : "month";
        arrow(nav, R.drawable.ic_k_back, "Previous " + unit, range.start.isAfter(first), () -> move(-1));
        TextView name = text(nav, title(place), 16, true, 0); name.setGravity(Gravity.CENTER); name.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        arrow(nav, R.drawable.ic_k_chevron, "Next " + unit, range.end.isBefore(today), () -> move(1));

        List<SpendingLog.Group> groups = SpendingLog.of(expenses, place.size, new DateRange(place.size.start(range.start), range.end), today);   // every week touching the month, whole
        TextView total = text(app.content, money(SpendingLog.total(SpendingLog.of(expenses, SpendingLog.Size.DAY, range, today)), app.currency), 28, true, 0); total.setGravity(Gravity.CENTER);
        total.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView under = text(app.content, place.size == SpendingLog.Size.WEEK ? "spent in the month · weeks can start or end outside it" : "spent", 13, false, muted()); under.setGravity(Gravity.CENTER);
        if (groups.isEmpty()) { text(card(), "Nothing recorded here yet. Expenses you add or tick show up by day, week and month.", 14, false, muted()); return; }
        Map<String, Long> overPlan = place.size == SpendingLog.Size.DAY ? overPlan() : Collections.emptyMap();
        for (SpendingLog.Group g : groups) group(g, overPlan.get(g.start.toString()));
    }

    private void group(SpendingLog.Group g, Long over) {
        LocalDate today = LocalDate.now();
        String title = place.size == SpendingLog.Size.DAY ? g.start.equals(today) ? "Today" : g.start.equals(today.minusDays(1)) ? "Yesterday" : DayChecklist.when(g.start)
                : place.size == SpendingLog.Size.WEEK ? g.end.isBefore(today) ? Dates.range(g.start, g.end) : "This week"
                : g.start.format(DateTimeFormatter.ofPattern("LLLL", Locale.getDefault()));
        boolean nothing = g.categories.isEmpty();
        LinearLayout box = card();
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL); box.addView(top);
        TextView day = one(title, nothing ? 14 : 16, !nothing); if (nothing) day.setTextColor(muted()); top.addView(day, new LinearLayout.LayoutParams(0, -2, 1));
        TextView total = one(nothing ? "Nothing spent" : Money.bare(g.total, app.currency), nothing ? 14 : 22, !nothing); if (nothing) total.setTextColor(muted()); top.addView(total);
        StringBuilder spoken = new StringBuilder(title).append(", ").append(nothing ? "nothing spent" : money(g.total, app.currency));

        if (!nothing) {
            LinearLayout line = new LinearLayout(activity); line.setGravity(Gravity.CENTER_VERTICAL); line.setPadding(0, dp(10), 0, 0); box.addView(line);
            int shown = 0;
            for (Map.Entry<String, Long> c : g.categories.entrySet()) {
                spoken.append(", ").append(c.getKey()).append(' ').append(money(c.getValue(), app.currency));
                if (shown++ >= 2) continue;
                LinearLayout half = new LinearLayout(activity); half.setGravity(Gravity.CENTER_VERTICAL); line.addView(half, new LinearLayout.LayoutParams(0, -2, 1));
                half.addView(app.kit.tile(app.kit.forName(c.getKey(), false), 32), new LinearLayout.LayoutParams(dp(32), dp(32)));
                LinearLayout words = new LinearLayout(activity); words.setOrientation(LinearLayout.VERTICAL); words.setPadding(dp(8), 0, dp(8), 0); half.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
                TextView what = one(c.getKey(), 12, false); what.setTextColor(muted()); words.addView(what); words.addView(one(Money.bare(c.getValue(), app.currency), 14, true));
            }
            if (g.categories.size() > 2) { TextView more = one("+" + (g.categories.size() - 2) + " more", 12, false); more.setTextColor(muted()); line.addView(more); }
        }
        if (over != null) {
            String words = over == 0 ? "On plan" : Money.bare(Math.abs(over), app.currency) + (over > 0 ? " over plan" : " under plan"); int color = over > 0 ? app.RED : app.GREEN;
            TextView badge = one(words, 12, true); badge.setTextColor(color); badge.setPadding(dp(10), dp(4), dp(10), dp(4));
            GradientDrawable bg = new GradientDrawable(); bg.setColor((color & 0x00FFFFFF) | 0x1F000000); bg.setCornerRadius(dp(Ui.PILL)); badge.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = dp(10); box.addView(badge, lp);
            spoken.append(", checklist ").append(words);
        }
        View whole = (View) box.getParent();
        whole.setContentDescription(spoken.toString()); whole.setFocusable(true);
        box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (nothing) return;
        whole.setClickable(true); whole.setOnClickListener(v -> openGroup(g));
        A11y.onTap(whole, place.size == SpendingLog.Size.DAY ? "see each expense" : place.size == SpendingLog.Size.WEEK ? "see its days" : "see its weeks");
    }
    private void openGroup(SpendingLog.Group g) {
        if (place.size == SpendingLog.Size.MONTH) into(new Place(SpendingLog.Size.WEEK, g.start, false));
        else if (place.size == SpendingLog.Size.WEEK) into(new Place(SpendingLog.Size.DAY, g.start, true));
        else expensesOf(g.start);
    }

    /** One day's expenses; a tap edits or voids one, as in History. */
    private void expensesOf(LocalDate day) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet = new com.google.android.material.bottomsheet.BottomSheetDialog(activity);
        LinearLayout body = app.ui.column(20, 16);
        TextView title = text(body, DayChecklist.when(day), 20, true, 0); androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        for (LedgerTransaction t : app.data.transactions) if (t.currency.equals(app.currency) && t.date.equals(day.toString())) {
            String category = app.data.categoryName(t), name = t.description.isEmpty() ? category : t.description;
            A11y.onTap(app.kit.row(body, app.kit.forName(category + " " + name, false), name, category + " · " + t.paymentMethod, money(t.amountMinor, t.currency), 0,
                    () -> { sheet.dismiss(); app.activityScreen.expenseOptions(t); }), "edit or void this expense");
        }
        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(activity); scroll.addView(body);
        sheet.setContentView(scroll); sheet.show();
    }

    /** Per day with ticks: how much more (or less) the ticked lines cost than planned. */
    private Map<String, Long> overPlan() {
        ScenarioViewModel m = app.scenarioModel;
        Map<Long, String> days = new HashMap<>(); Map<Long, ActualExpenseRecord> records = new HashMap<>();
        for (DailyScenarioSession s : m.dailySessions) if (s.currency.equals(app.currency)) days.put(s.id, s.date);
        for (ActualExpenseRecord r : m.dailyRecords) records.put(r.dailyItemId, r);
        Map<String, List<SpendingSummary.Entry>> ticks = new HashMap<>();
        for (DailyScenarioItem i : m.dailyItems) {
            String day = days.get(i.sessionId); ActualExpenseRecord r = records.get(i.id);
            if (day == null || r == null || !(DailyReconciliation.payment(r.status) || r.status.equals("FREE_OR_AVOIDED"))) continue;
            ticks.computeIfAbsent(day, k -> new ArrayList<>()).add(new SpendingSummary.Entry(String.valueOf(i.id), i.name, i.category, day, r.status, i.plannedMinor, r.actualMinor));
        }
        Map<String, Long> result = new HashMap<>();
        for (Map.Entry<String, List<SpendingSummary.Entry>> e : ticks.entrySet()) {
            SpendingSummary s = SpendingSummary.of(Collections.emptyList(), e.getValue()); result.put(e.getKey(), subtract(s.paid, s.planned));
        }
        return result;
    }

    private TextView one(String value, int size, boolean bold) {
        TextView t = new TextView(activity); t.setText(value); t.setTextSize(size); t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }
    private void arrow(LinearLayout into, int drawable, String label, boolean on, Runnable action) {
        ImageButton b = new ImageButton(activity); b.setImageResource(drawable); b.setBackground(null); b.setContentDescription(label);
        b.setImageTintList(android.content.res.ColorStateList.valueOf(app.homeWidgets.color(R.color.fb_text)));
        b.setEnabled(on); b.setAlpha(on ? 1f : 0.3f); b.setOnClickListener(v -> action.run());
        into.addView(b, new LinearLayout.LayoutParams(dp(48), dp(48)));
    }
}
