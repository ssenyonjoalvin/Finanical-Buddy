package com.example.financebuddy.ui.planner;

import android.app.DatePickerDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.ui.main.CategorySpinner;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.FinanceMath;
import com.example.financebuddy.domain.ScenarioEngine;
import com.example.financebuddy.domain.Windows;
import com.example.financebuddy.ui.ScenarioViewModel;
import com.example.financebuddy.ui.common.Money;
import com.example.financebuddy.ui.common.Ui;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import java.time.LocalDate;
import java.util.*;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * S2: a new scenario on one screen — schedule, inline item rows and a live total.
 * Everything typed lives in {@link Draft}: the app redraws screens when data changes, so views are rebuilt
 * from the draft only when the screen itself is new (first open, rotation), never while typing.
 */
public final class NewScenarioScreen {
    private static final String[] FREQUENCIES = {"DAILY", "WEEKLY", "MONTHLY", "ONCE"};
    private static final String[] DAY_LETTERS = {"M", "T", "W", "T", "F", "S", "S"};
    private static final String[] DAY_NAMES = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};

    /** What the user has typed so far. Saved across rotation as JSON. */
    public static final class Draft {
        public String name = "", currency, monthlyDays = "", income = "", start = LocalDate.now().toString();
        public int weekdays = 31;   // Mon–Fri
        public final List<QuickPlan.Row> rows = new ArrayList<>();
        /** Lower-cased names of last-30-days suggestions already added, so they are not offered twice. */
        public final Set<String> accepted = new HashSet<>();
        Draft(String currency) { this.currency = currency; rows.add(new QuickPlan.Row()); }
        public String toJson() {
            try {
                JSONObject o = new JSONObject().put("name", name).put("currency", currency).put("monthlyDays", monthlyDays)
                        .put("income", income).put("start", start).put("weekdays", weekdays);
                JSONArray r = new JSONArray();
                for (QuickPlan.Row row : rows) r.put(new JSONArray().put(row.category).put(row.name).put(row.amount).put(row.frequency));
                o.put("rows", r).put("accepted", new JSONArray(accepted));
                return o.toString();
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }
        public static Draft fromJson(String json, String currency) {
            Draft d = new Draft(currency);
            try {
                JSONObject o = new JSONObject(json);
                d.name = o.getString("name"); d.currency = o.getString("currency"); d.monthlyDays = o.getString("monthlyDays");
                d.income = o.getString("income"); d.start = o.getString("start"); d.weekdays = o.getInt("weekdays");
                d.rows.clear();
                JSONArray r = o.getJSONArray("rows");
                for (int n = 0; n < r.length(); n++) {
                    JSONArray a = r.getJSONArray(n);
                    d.rows.add(new QuickPlan.Row(a.getString(0), a.getString(1), a.getString(2), a.getString(3)));
                }
                JSONArray acc = o.getJSONArray("accepted");
                for (int n = 0; n < acc.length(); n++) d.accepted.add(acc.getString(n));
            } catch (JSONException e) { return new Draft(currency); }
            return d;
        }
    }

    private final AppCompatActivity activity;
    private final Ui ui;
    private final ScenarioViewModel model;
    private final Supplier<List<LedgerTransaction>> expenses;
    private final Supplier<List<String>> currencies;
    private final LongConsumer saved;
    public Draft draft;
    private LinearLayout content, rowsBox, suggestionsBox;
    private TextView total, error;
    private int source;   // 0 blank, 1 copy a plan, 2 last 30 days (which picker is open)

    public NewScenarioScreen(AppCompatActivity activity, ScenarioViewModel model, Supplier<List<LedgerTransaction>> expenses,
                             Supplier<List<String>> currencies, String currency, LongConsumer saved) {
        this.activity = activity; this.model = model; this.expenses = expenses; this.currencies = currencies; this.saved = saved;
        ui = new Ui(activity); draft = new Draft(currency);
    }

    /** A fresh, empty draft (from "+ New"). */
    public void reset(String currency) { draft = new Draft(currency); source = 0; content = null; }

    /** Draws the form into the screen's column, only when the column is new. */
    public void show(LinearLayout into) {
        if (into == content) return;
        content = into;
        into.removeAllViews();
        LinearLayout head = new LinearLayout(activity); head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = ui.text(head, "New scenario", 26, 8, true, 0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        ViewCompat.setAccessibilityHeading(title, true);
        // Save sits at the top: the keyboard covers the bottom of the screen while typing.
        com.google.android.material.button.MaterialButton save = new com.google.android.material.button.MaterialButton(activity);
        save.setText("Save"); save.setAllCaps(false); save.setMinHeight(ui.dp(48)); save.setOnClickListener(v -> save());
        head.addView(save);
        into.addView(head);

        EditText name = field(into, "Name, e.g. Work day", draft.name, false, s -> draft.name = s);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        List<String> codes = currencies.get();
        if (!codes.contains(draft.currency)) codes.add(draft.currency);
        label(into, "Currency");
        Spinner currency = ui.spinner(into, codes, draft.currency);
        currency.setContentDescription("Currency");
        currency.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int i, long id) { if (!codes.get(i).equals(draft.currency)) { draft.currency = codes.get(i); update(); } }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });

        label(into, "Days this plan applies");
        ChipGroup days = new ChipGroup(activity); into.addView(days);
        for (int d = 0; d < 7; d++) {
            final int bit = 1 << d;
            Chip chip = new Chip(activity, null, com.google.android.material.R.attr.chipStyle);
            chip.setText(DAY_LETTERS[d]); chip.setCheckable(true); chip.setSaveEnabled(false);
            chip.setContentDescription(DAY_NAMES[d]);
            chip.setChecked((draft.weekdays & bit) != 0);
            chip.setOnCheckedChangeListener((b, on) -> { draft.weekdays = on ? draft.weekdays | bit : draft.weekdays & ~bit; update(); });
            days.addView(chip);
        }
        field(into, "Days per month (empty = all chosen days)", draft.monthlyDays, true, s -> draft.monthlyDays = s);
        Button start = ui.plainButton(into, "Starts " + shown(draft.start), () -> { });
        start.setOnClickListener(v -> {
            LocalDate d = parseOr(draft.start, LocalDate.now());
            new DatePickerDialog(activity, (picker, y, m, day) -> { draft.start = LocalDate.of(y, m + 1, day).toString(); start.setText("Starts " + shown(draft.start)); update(); },
                    d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
        });
        field(into, "Expected monthly income (optional)", draft.income, true, s -> draft.income = s).setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        label(into, "Start from");
        LinearLayout from = new LinearLayout(activity); from.setOrientation(LinearLayout.VERTICAL); into.addView(from);
        LinearLayout fromButtons = new LinearLayout(activity); from.addView(fromButtons);
        List<ScenarioPlan> copyable = new ArrayList<>();
        for (ScenarioPlan p : model.plans) if (!p.archived && !ScenarioPlan.VARIANT.equals(p.kind) && !model.items(p.id).isEmpty()) copyable.add(p);
        if (!copyable.isEmpty()) ui.outlinedButton(fromButtons, "Copy a plan", () -> copyPlan(copyable));
        View last = ui.outlinedButton(fromButtons, "My last 30 days", () -> { source = 2; suggestions(); });
        if (fromButtons.getChildCount() > 1) ((LinearLayout.LayoutParams) last.getLayoutParams()).setMarginStart(ui.dp(8));
        ui.outlinedButton(from, "Life-event preset (rent, school term, boda loan…)", this::preset);
        suggestionsBox = new LinearLayout(activity); suggestionsBox.setOrientation(LinearLayout.VERTICAL); from.addView(suggestionsBox);
        if (source == 2) suggestions();

        TextView items = ui.text(into, "Items", 20, 10, true, 0);
        ViewCompat.setAccessibilityHeading(items, true);
        ui.text(into, "What you expect to pay each time. Your checklist shows later what it really costs.", 13, 2, false, ui.muted());
        rowsBox = new LinearLayout(activity); rowsBox.setOrientation(LinearLayout.VERTICAL); into.addView(rowsBox);
        for (QuickPlan.Row r : draft.rows) row(r);
        com.google.android.material.button.MaterialButton more = ui.outlinedButton(into, "+ Add row", () -> { QuickPlan.Row r = new QuickPlan.Row(); draft.rows.add(r); row(r).requestFocus(); });
        LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(-1, -2); below.setMargins(0, ui.dp(12), 0, ui.dp(12)); more.setLayoutParams(below);

        TextView live = ui.text(into, "Live total", 20, 10, true, 0);
        ViewCompat.setAccessibilityHeading(live, true);
        total = ui.text(into, "", 16, 4, false, 0);
        total.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        error = ui.text(into, "", 14, 4, false, 0xffbb3535);
        ui.plainButton(into, "Save scenario", this::save);
        ui.text(into, "Estimates only: nothing here is recorded as spending.", 13, 4, false, ui.muted());
        update();
    }

    private void label(LinearLayout into, String text) { ui.text(into, text, 14, 8, false, ui.muted()); }

    private EditText field(LinearLayout into, String hint, String value, boolean number, java.util.function.Consumer<String> onChange) {
        EditText e = new EditText(activity); e.setMinimumHeight(ui.dp(48));
        e.setHint(hint); e.setText(value); e.setSaveEnabled(false); e.setMinimumHeight(ui.dp(48));
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.addTextChangedListener(watch(s -> { onChange.accept(s); update(); }));
        into.addView(e, new LinearLayout.LayoutParams(-1, -2)); ui.gap(e);
        return e;
    }

    /** One inline row: category + name, amount, how often, remove. Returns its first field. */
    private View row(QuickPlan.Row r) {
        LinearLayout box = ui.card(rowsBox);
        LinearLayout line1 = new LinearLayout(activity); box.addView(line1);
        CategorySpinner category = ui.spinner(line1, CategorySpinner.named((com.example.financebuddy.MainActivity) activity, "Category", r.category));
        category.setContentDescription("Category"); category.setSaveEnabled(false);   // the draft keeps it
        category.onChange(() -> { r.category = category.name(); update(); });
        EditText name = small(line1, "Name (optional)", r.name, false, s -> r.name = s, 1);
        LinearLayout line2 = new LinearLayout(activity); box.addView(line2); ui.gap(line2);
        small(line2, "Amount", r.amount, true, s -> r.amount = s, 1).setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout line3 = new LinearLayout(activity); line3.setGravity(Gravity.CENTER_VERTICAL); box.addView(line3); ui.gap(line3);
        List<String> labels = new ArrayList<>();
        for (String f : FREQUENCIES) labels.add(PlannerText.frequency(f, 1));
        Spinner how = ui.spinner(line3, labels, PlannerText.frequency(r.frequency, 1));
        how.setContentDescription("How often");
        how.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int i, long id) { if (!FREQUENCIES[i].equals(r.frequency)) { r.frequency = FREQUENCIES[i]; update(); } }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        com.google.android.material.button.MaterialButton remove = ui.outlinedButton(line3, "Remove", () -> {
            draft.rows.remove(r); rowsBox.removeView((View) box.getParent()); update();
        });
        remove.setContentDescription("Remove this row"); ui.gap(remove);
        return name;
    }

    private EditText small(LinearLayout line, String hint, String value, boolean number, java.util.function.Consumer<String> onChange, float weight) {
        EditText e = new EditText(activity); e.setMinimumHeight(ui.dp(48));
        e.setHint(hint); e.setText(value); e.setSaveEnabled(false); e.setMinimumHeight(ui.dp(48)); e.setTextSize(16);
        e.setInputType(number ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        com.example.financebuddy.ui.common.A11y.label(e, hint);
        e.addTextChangedListener(watch(s -> { onChange.accept(s); update(); }));
        line.addView(e, new LinearLayout.LayoutParams(0, -2, weight));
        if (line.getChildCount() > 1) ui.gap(e);
        return e;
    }

    private static TextWatcher watch(java.util.function.Consumer<String> after) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { after.accept(e.toString()); }
        };
    }

    /** 4.5: a life-event preset fills the rows; every amount stays editable and nothing is saved yet. */
    private void preset() {
        String[] names = new String[Presets.LIFE_EVENTS.size()];
        for (int n = 0; n < names.length; n++) names[n] = Presets.LIFE_EVENTS.get(n).name + " · " + Presets.LIFE_EVENTS.get(n).description;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle("Start from a preset").setItems(names, (d, which) -> {
            Presets.LifeEvent e = Presets.LIFE_EVENTS.get(which);
            draft.rows.removeIf(QuickPlan.Row::blank);
            draft.rows.addAll(e.rows(draft.currency));
            if (draft.name.trim().isEmpty()) draft.name = e.name;
            draft.weekdays = e.weekdays;
            LinearLayout column = content; content = null; show(column);   // redraw from the draft
            if (!"UGX".equals(draft.currency)) android.widget.Toast.makeText(activity, "Preset amounts are in UGX, so enter your own " + draft.currency + " amounts.", android.widget.Toast.LENGTH_LONG).show();
        }).show();
    }

    private void copyPlan(List<ScenarioPlan> plans) {
        String[] names = new String[plans.size()];
        for (int n = 0; n < names.length; n++) names[n] = plans.get(n).name + " (" + plans.get(n).currency + ")";
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity).setTitle("Copy items from").setItems(names, (d, which) -> {
            ScenarioPlan p = plans.get(which);
            draft.rows.removeIf(QuickPlan.Row::blank);
            draft.rows.addAll(QuickPlan.copy(model.items(p.id), p.currency));
            if (!p.currency.equals(draft.currency)) draft.currency = p.currency;
            if (draft.name.trim().isEmpty()) draft.name = p.name + " copy";
            draft.weekdays = p.weekdays; if (p.monthlyDays > 0) draft.monthlyDays = String.valueOf(p.monthlyDays);
            LinearLayout column = content; content = null; show(column);   // redraw from the draft
        }).show();
    }

    /** "My last 30 days": one suggestion per kind of expense; nothing is added until the user taps Add. */
    private void suggestions() {
        suggestionsBox.removeAllViews();
        List<QuickPlan.Suggestion> all = QuickPlan.fromHistory(expenses.get(), draft.currency, LocalDate.now(), 12);
        List<QuickPlan.Suggestion> open = new ArrayList<>();
        for (QuickPlan.Suggestion s : all) if (!draft.accepted.contains(s.name.toLowerCase(Locale.ROOT))) open.add(s);
        if (all.isEmpty()) { ui.text(suggestionsBox, "No " + draft.currency + " expenses recorded in the last 30 days.", 14, 6, false, ui.muted()); return; }
        if (open.isEmpty()) { ui.text(suggestionsBox, "All suggestions added.", 14, 6, false, ui.muted()); return; }
        ui.text(suggestionsBox, "From your " + draft.currency + " expenses since " + shown(LocalDate.now().minusDays(29).toString()) + ". Add the ones that belong in this plan:", 14, 6, false, 0);
        for (QuickPlan.Suggestion s : open) {
            LinearLayout line = new LinearLayout(activity); line.setGravity(Gravity.CENTER_VERTICAL); suggestionsBox.addView(line);
            TextView t = ui.text(line, s.name + " · " + s.category + "\n" + s.count + "× · usually " + Money.bare(s.realistic, draft.currency)
                    + " (" + Money.bare(s.best, draft.currency) + "–" + Money.bare(s.worst, draft.currency) + ") · " + PlannerText.frequency(s.frequency, 1), 14, 4, false, 0);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            ui.outlinedButton(line, "Add", () -> {
                draft.accepted.add(s.name.toLowerCase(Locale.ROOT));
                draft.rows.removeIf(QuickPlan.Row::blank);
                QuickPlan.Row r = s.row(draft.currency); draft.rows.add(r);
                rowsBox.removeAllViews(); for (QuickPlan.Row each : draft.rows) row(each);
                suggestions(); update();
            }).setContentDescription("Add " + s.name);
        }
    }

    private ScenarioPlan plan() {
        ScenarioPlan p = new ScenarioPlan();
        p.name = draft.name.trim(); p.currency = draft.currency; p.weekdays = draft.weekdays;
        p.startDate = parseOr(draft.start, LocalDate.now()).toString();
        String cap = draft.monthlyDays.trim();
        p.monthlyDays = cap.isEmpty() ? 0 : Integer.parseInt(cap);
        return p;
    }

    private ScenarioIncome income() {
        if (draft.income.trim().isEmpty()) return null;
        long amount = FinanceMath.parseMoney(draft.income.replace(",", ""), draft.currency);
        if (amount <= 0) return null;
        ScenarioIncome i = new ScenarioIncome();
        i.name = "Expected income"; i.frequency = ScenarioIncome.MONTHLY; i.byMonthDay = 1;
        i.minMinor = i.typicalMinor = i.maxMinor = amount;
        return i;
    }

    /** Recomputes the live total; any problem with the rows shows under it instead. */
    private void update() {
        if (total == null) return;
        try {
            ScenarioPlan p = plan();
            List<ScenarioItem> items = QuickPlan.items(draft.rows, draft.currency);
            if (items.isEmpty()) { total.setText("Add an item to see totals."); error.setText(""); return; }
            if (p.weekdays == 0) throw new IllegalArgumentException("Choose at least one day");
            LocalDate at = LocalDate.parse(p.startDate).isAfter(LocalDate.now()) ? LocalDate.parse(p.startDate) : LocalDate.now();
            long day = 0;
            for (ScenarioItem i : items) if ("DAILY".equals(i.frequency)) day = Math.addExact(day, i.realisticMinor);
            ScenarioEngine.Projection week = ScenarioRepository.project(p, items, Windows.isoWeek(at));
            ScenarioEngine.Projection month = ScenarioRepository.project(p, items, Windows.calendarMonth(at));
            total.setText("A planned day " + Money.format(day, p.currency) + " · week " + Money.bare(week.totals[1], p.currency)
                    + " · month " + Money.bare(month.totals[1], p.currency) + " (" + month.applicableDays + " days)");
            ScenarioIncome in = income();
            if (in != null) total.append("\nLeft from " + Money.bare(in.typicalMinor, p.currency) + " income: " + Money.bare(Math.subtractExact(in.typicalMinor, month.totals[1]), p.currency));
            error.setText("");
        } catch (RuntimeException e) {
            total.setText("—");
            error.setText(e instanceof NumberFormatException ? "Days per month must be a whole number" : String.valueOf(e.getMessage()));
        }
    }

    private void save() {
        ScenarioPlan p; List<ScenarioItem> items; ScenarioIncome in;
        try {
            p = plan();
            if (p.name.isEmpty()) throw new IllegalArgumentException("Give the scenario a name");
            items = QuickPlan.items(draft.rows, draft.currency);
            in = income();
            ScenarioRepository.validatePlan(p);
        } catch (NumberFormatException e) { ui.info("Check the form", "Days per month must be a whole number"); return; }
        catch (RuntimeException e) { ui.info("Check the form", String.valueOf(e.getMessage())); return; }
        long[] id = new long[1];
        model.write(() -> id[0] = model.repository.create(p, items, in), () -> { draft = new Draft(p.currency); content = null; saved.accept(id[0]); });
    }

    private static String shown(String iso) { return com.example.financebuddy.ui.common.Dates.day(iso); }
    private static LocalDate parseOr(String s, LocalDate fallback) { try { return LocalDate.parse(s); } catch (RuntimeException e) { return fallback; } }
}
