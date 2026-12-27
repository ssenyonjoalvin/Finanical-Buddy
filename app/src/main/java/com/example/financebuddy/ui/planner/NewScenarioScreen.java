package com.example.financebuddy.ui.planner;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import com.example.financebuddy.R;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.ui.main.CategorySpinner;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.ScenarioEngine;
import com.example.financebuddy.domain.Windows;
import com.example.financebuddy.ui.ScenarioViewModel;
import com.example.financebuddy.ui.common.Dates;
import com.example.financebuddy.ui.common.Fields;
import com.example.financebuddy.ui.common.Money;
import com.example.financebuddy.ui.common.Ui;
import com.google.android.material.button.MaterialButton;
import java.time.LocalDate;
import java.util.*;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * S2: a new plan on one screen — name and days, a card per item and a live total.
 * Everything typed lives in {@link Draft}: the app redraws screens when data changes, so views are rebuilt
 * from the draft only when the screen itself is new (first open, rotation), never while typing.
 */
public final class NewScenarioScreen {
    private static final String[] FREQUENCIES = {"DAILY", "WEEKLY", "MONTHLY", "ONCE"};
    private static final String[] DAY_LETTERS = {"M", "T", "W", "T", "F", "S", "S"};
    private static final String[] DAY_NAMES = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};

    /** What the user has typed so far. Saved across rotation as JSON. */
    public static final class Draft {
        public String name = "", currency, monthlyDays = "", start = LocalDate.now().toString();
        public int weekdays = 31;   // Mon–Fri
        public final List<QuickPlan.Row> rows = new ArrayList<>();
        /** Whether "More options" (currency, days per month) is open. */
        public boolean more;
        Draft(String currency) { this.currency = currency; rows.add(new QuickPlan.Row()); }
        public String toJson() {
            try {
                JSONObject o = new JSONObject().put("name", name).put("currency", currency).put("monthlyDays", monthlyDays)
                        .put("start", start).put("weekdays", weekdays);
                JSONArray r = new JSONArray();
                for (QuickPlan.Row row : rows) r.put(new JSONArray().put(row.category).put(row.name).put(row.amount).put(row.frequency));
                o.put("rows", r).put("more", more);
                return o.toString();
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }
        public static Draft fromJson(String json, String currency) {
            Draft d = new Draft(currency);
            try {
                JSONObject o = new JSONObject(json);
                d.name = o.getString("name"); d.currency = o.getString("currency"); d.monthlyDays = o.getString("monthlyDays");
                d.start = o.getString("start"); d.weekdays = o.getInt("weekdays");
                d.rows.clear();
                JSONArray r = o.getJSONArray("rows");
                for (int n = 0; n < r.length(); n++) {
                    JSONArray a = r.getJSONArray(n);
                    d.rows.add(new QuickPlan.Row(a.getString(0), a.getString(1), a.getString(2), a.getString(3)));
                }
                d.more = o.optBoolean("more");
            } catch (JSONException e) { return new Draft(currency); }
            return d;
        }
    }

    private final AppCompatActivity activity;
    private final Ui ui;
    private final ScenarioViewModel model;
    private final Supplier<List<String>> currencies;
    private final LongConsumer saved;
    public Draft draft;
    private LinearLayout content, rowsBox, totals;
    private TextView message;
    private final TextView[] total = new TextView[3], totalLabel = new TextView[3];   // day, week, month

    public NewScenarioScreen(AppCompatActivity activity, ScenarioViewModel model, Supplier<List<String>> currencies, String currency, LongConsumer saved) {
        this.activity = activity; this.model = model; this.currencies = currencies; this.saved = saved;
        ui = new Ui(activity); draft = new Draft(currency);
    }

    /** A fresh, empty draft (from "+ New"). */
    public void reset(String currency) { draft = new Draft(currency); content = null; }

    /** Draws the form into the screen's column, only when the column is new. */
    public void show(LinearLayout into) {
        if (into == content) return;
        content = into;
        into.removeAllViews();
        header(into);

        LinearLayout about = ui.card(into);
        EditText name = Fields.text(ui, about, "Plan name", draft.name, false, true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        follow(name, s -> draft.name = s);
        days(about);
        follow(Fields.date(ui, about, "Starts on", draft.start), s -> { try { draft.start = Dates.parse(s).toString(); } catch (RuntimeException keepTheOldDate) { } });
        moreOptions(about);

        TextView items = ui.text(into, "Items", 20, 0, true, 0); items.setPadding(0, ui.dp(24), 0, 0);
        ui.text(into, "What you expect to pay. Daily means each day chosen above.", 14, 4, false, ui.muted());
        rowsBox = new LinearLayout(activity); rowsBox.setOrientation(LinearLayout.VERTICAL); into.addView(rowsBox);
        for (QuickPlan.Row r : draft.rows) row(r);
        renumber();
        MaterialButton add = ui.outlinedButton(into, "+ Add item", () -> { QuickPlan.Row r = new QuickPlan.Row(); draft.rows.add(r); View first = row(r); renumber(); first.requestFocus(); });
        LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(-1, -2); below.setMargins(0, ui.dp(12), 0, ui.dp(4)); add.setLayoutParams(below);

        totalCard(into);
        ui.text(into, "Estimates only: nothing here is recorded as spending.", 12, 8, false, ui.muted());
        update();
    }

    /** Title and the one Save button. It stays in view while the form scrolls: the keyboard covers the bottom of the screen. */
    private void header(LinearLayout into) {
        LinearLayout head = new LinearLayout(activity); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(0, ui.dp(8), 0, ui.dp(4));
        head.setBackgroundColor(color(R.color.fb_ground));
        TextView title = ui.text(head, "New plan", 24, 0, true, 0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        MaterialButton save = new MaterialButton(activity);
        save.setText("Save"); save.setAllCaps(false); save.setMinHeight(ui.dp(48)); save.setCornerRadius(ui.dp(24)); save.setOnClickListener(v -> save());
        head.addView(save);
        into.addView(head);
        if (into.getParent() instanceof ScrollView) {
            head.setOutlineProvider(null); head.setTranslationZ(ui.dp(4));   // drawn over the cards, without a shadow
            ((ScrollView) into.getParent()).setOnScrollChangeListener((v, x, y, oldX, oldY) -> head.setTranslationY(Math.max(0, y - head.getTop())));
        }
    }

    /** Seven equal circles on one line, filled when chosen. */
    private void days(LinearLayout into) {
        ui.text(into, "Days", 14, 0, false, ui.muted()).setPadding(0, ui.dp(16), 0, ui.dp(4));
        LinearLayout line = new LinearLayout(activity); into.addView(line, new LinearLayout.LayoutParams(-1, -2));
        for (int d = 0; d < 7; d++) {
            int bit = 1 << d;
            FrameLayout cell = new FrameLayout(activity); cell.setContentDescription(DAY_NAMES[d]);   // the touch area is the whole seventh
            TextView circle = new TextView(activity); circle.setText(DAY_LETTERS[d]); circle.setTextSize(14); circle.setGravity(Gravity.CENTER);
            circle.setTypeface(null, android.graphics.Typeface.BOLD); circle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(circle, new FrameLayout.LayoutParams(ui.dp(38), ui.dp(38), Gravity.CENTER));
            line.addView(cell, new LinearLayout.LayoutParams(0, ui.dp(48), 1));
            mark(cell, circle, (draft.weekdays & bit) != 0);
            cell.setOnClickListener(v -> { draft.weekdays ^= bit; mark(cell, circle, (draft.weekdays & bit) != 0); update(); });
        }
    }
    private void mark(View cell, TextView circle, boolean on) {
        android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable(); fill.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        fill.setColor(color(on ? R.color.fb_primary : R.color.fb_field)); circle.setBackground(fill);
        circle.setTextColor(on ? color(R.color.fb_on_primary) : ui.muted());
        cell.setSelected(on); ViewCompat.setStateDescription(cell, on ? "chosen" : "not chosen");
    }

    /** Currency and days per month: rarely changed, so they wait behind one line. */
    private void moreOptions(LinearLayout into) {
        TextView link = ui.text(into, "", 14, 0, false, color(R.color.fb_on_tint));
        link.setMinHeight(ui.dp(48)); link.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout box = new LinearLayout(activity); box.setOrientation(LinearLayout.VERTICAL); into.addView(box);
        List<String> codes = currencies.get();
        if (!codes.contains(draft.currency)) codes.add(draft.currency);
        Spinner currency = Fields.choice(ui, box, "Currency", ui.adapter(codes), codes.indexOf(draft.currency));
        currency.setSaveEnabled(false);
        chosen(currency, i -> draft.currency = codes.get(i));
        EditText month = Fields.text(ui, box, "Days per month (optional)", draft.monthlyDays, true, true);
        month.setInputType(InputType.TYPE_CLASS_NUMBER);
        follow(month, s -> draft.monthlyDays = s);
        ui.text(box, "Leave it empty to count every chosen day.", 12, 4, false, ui.muted());
        Runnable draw = () -> { box.setVisibility(draft.more ? View.VISIBLE : View.GONE); link.setText(draft.more ? "Fewer options" : "More options (currency, days per month)"); };
        link.setOnClickListener(v -> { draft.more = !draft.more; draw.run(); });
        draw.run();
    }

    /** One item's card: name, category, then amount and how often. Returns its first field. */
    private View row(QuickPlan.Row r) {
        LinearLayout box = ui.card(rowsBox);
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL); top.setMinimumHeight(ui.dp(40)); box.addView(top, new LinearLayout.LayoutParams(-1, -2));
        TextView number = ui.text(top, "", 14, 0, true, 0); number.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton remove = new ImageButton(activity); remove.setImageResource(R.drawable.ic_k_close); remove.setBackground(null);
        remove.setImageTintList(android.content.res.ColorStateList.valueOf(ui.muted()));
        LinearLayout.LayoutParams corner = new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)); corner.setMarginEnd(-ui.dp(14)); top.addView(remove, corner);
        remove.setOnClickListener(v -> { draft.rows.remove(r); rowsBox.removeView((View) box.getParent()); renumber(); update(); });
        box.setTag(new View[]{number, remove});

        EditText name = Fields.text(ui, box, "Name (optional)", r.name, false, true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        follow(name, s -> r.name = s);
        CategorySpinner category = Fields.choice(ui, box, "Category", CategorySpinner.named((com.example.financebuddy.MainActivity) activity, "Choose", r.category));
        category.setSaveEnabled(false);   // the draft keeps it
        category.onChange(() -> { r.category = category.name(); update(); });

        LinearLayout line = new LinearLayout(activity); box.addView(line, new LinearLayout.LayoutParams(-1, -2));
        EditText amount = Fields.text(ui, half(line, false), "Amount", QuickPlan.grouped(r.amount), true, true);
        amount.setKeyListener(DigitsKeyListener.getInstance("0123456789.,")); amount.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.addTextChangedListener(watch(s -> group(amount)));
        follow(amount, s -> r.amount = s);
        Spinner how = Fields.choice(ui, half(line, true), "How often", ui.adapter(Arrays.asList(FREQUENCIES)), Arrays.asList(FREQUENCIES).indexOf(r.frequency));
        how.setSaveEnabled(false);
        chosen(how, i -> r.frequency = FREQUENCIES[i]);
        return name;
    }
    private LinearLayout half(LinearLayout line, boolean second) {
        LinearLayout c = ui.column(0, 0); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        if (second) p.setMarginStart(ui.dp(Ui.GAP));
        line.addView(c, p); return c;
    }
    /** "Item 1", "Item 2"…, the numbers the messages use. A single item can't be removed. */
    private void renumber() {
        for (int n = 0; n < rowsBox.getChildCount(); n++) {
            View[] top = (View[]) ((android.view.ViewGroup) rowsBox.getChildAt(n)).getChildAt(0).getTag();
            ((TextView) top[0]).setText("Item " + (n + 1));
            top[1].setContentDescription("Remove item " + (n + 1));
            top[1].setVisibility(rowsBox.getChildCount() > 1 ? View.VISIBLE : View.INVISIBLE);
        }
    }

    /** What the plan costs per day, week and month, side by side. */
    private void totalCard(LinearLayout into) {
        LinearLayout card = ui.card(into);
        ui.text(card, "Planned total", 16, 0, true, 0);
        message = ui.text(card, "", 14, 6, false, ui.muted());
        totals = new LinearLayout(activity); card.addView(totals, new LinearLayout.LayoutParams(-1, -2));
        for (int n = 0; n < 3; n++) {
            LinearLayout cell = ui.column(0, 8); totals.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
            totalLabel[n] = ui.text(cell, "", 12, 0, false, ui.muted());
            total[n] = ui.text(cell, "", 16, 2, true, 0);
        }
        totals.setFocusable(true); totals.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    private int color(int id) { return ContextCompat.getColor(activity, id); }
    /** Keeps the draft in step with a field. Views never save their own text: the draft does. */
    private void follow(EditText field, java.util.function.Consumer<String> change) {
        field.setSaveEnabled(false);
        field.addTextChangedListener(watch(s -> { change.accept(s); update(); }));
    }
    private void chosen(Spinner spinner, java.util.function.IntConsumer change) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int i, long id) { change.accept(i); update(); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
    }
    /** 100000 → 100,000 while typing. The cursor keeps its place, counted from the right, and never sits just after a comma. */
    private static void group(EditText field) {
        String now = field.getText().toString(), grouped = QuickPlan.grouped(now);
        if (grouped.equals(now)) return;
        int right = now.substring(Math.max(0, field.getSelectionEnd())).replace(",", "").length(), at = grouped.length();
        while (right > 0 && at > 0) if (grouped.charAt(--at) != ',') right--;
        while (at > 0 && grouped.charAt(at - 1) == ',') at--;
        field.getText().replace(0, now.length(), grouped);
        field.setSelection(Math.min(at, field.length()));
    }

    private static TextWatcher watch(java.util.function.Consumer<String> after) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { after.accept(e.toString()); }
        };
    }

    private ScenarioPlan plan() {
        ScenarioPlan p = new ScenarioPlan();
        p.name = draft.name.trim(); p.currency = draft.currency; p.weekdays = draft.weekdays;
        p.startDate = parseOr(draft.start, LocalDate.now()).toString();
        String cap = draft.monthlyDays.trim();
        p.monthlyDays = cap.isEmpty() ? 0 : Integer.parseInt(cap);
        return p;
    }

    /** Recomputes the totals; until the items are complete, says what is still missing instead. */
    private void update() {
        if (totals == null) return;
        try {
            ScenarioPlan p = plan();
            List<ScenarioItem> items = QuickPlan.items(draft.rows, draft.currency);
            if (items.isEmpty()) { say("Add an item to see totals."); return; }
            if (p.weekdays == 0) { say("Choose at least one day."); return; }
            LocalDate at = LocalDate.parse(p.startDate).isAfter(LocalDate.now()) ? LocalDate.parse(p.startDate) : LocalDate.now();
            long day = 0;
            for (ScenarioItem i : items) if ("DAILY".equals(i.frequency)) day = Math.addExact(day, i.realisticMinor);
            ScenarioEngine.Projection week = ScenarioRepository.project(p, items, Windows.isoWeek(at));
            ScenarioEngine.Projection month = ScenarioRepository.project(p, items, Windows.calendarMonth(at));
            boolean later = at.isAfter(LocalDate.now());   // a plan that starts later shows its first week and month
            String[] labels = {"Each day", later ? "First week" : "This week", later ? "First month" : "This month"};
            long[] sums = {day, week.totals[1], month.totals[1]};
            StringBuilder spoken = new StringBuilder("Planned total in " + p.currency);
            for (int n = 0; n < 3; n++) {
                totalLabel[n].setText(labels[n]); total[n].setText(Money.bare(sums[n], p.currency));
                spoken.append(", ").append(labels[n]).append(" ").append(Money.bare(sums[n], p.currency));
            }
            totals.setContentDescription(spoken.toString()); totals.setVisibility(View.VISIBLE); message.setVisibility(View.GONE);
        } catch (RuntimeException e) {
            say(e instanceof NumberFormatException ? "Days per month must be a whole number" : String.valueOf(e.getMessage()));
        }
    }
    private void say(String text) { message.setText(text); message.setVisibility(View.VISIBLE); totals.setVisibility(View.GONE); }

    private void save() {
        ScenarioPlan p; List<ScenarioItem> items;
        try {
            p = plan();
            if (p.name.isEmpty()) throw new IllegalArgumentException("Give the plan a name");
            items = QuickPlan.items(draft.rows, draft.currency);
            ScenarioRepository.validatePlan(p);
        } catch (NumberFormatException e) { ui.info("Check the form", "Days per month must be a whole number"); return; }
        catch (RuntimeException e) { ui.info("Check the form", String.valueOf(e.getMessage())); return; }
        long[] id = new long[1];
        model.write(() -> id[0] = model.repository.create(p, items, (ScenarioIncome) null), () -> { draft = new Draft(p.currency); content = null; saved.accept(id[0]); });
    }

    private static LocalDate parseOr(String s, LocalDate fallback) { try { return LocalDate.parse(s); } catch (RuntimeException e) { return fallback; } }
}
