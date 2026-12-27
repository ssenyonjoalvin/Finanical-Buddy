package com.example.financebuddy.ui.common;

import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import com.example.financebuddy.R;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import java.util.Locale;

/**
 * UI refresh kit (Phase 5): icons, icon rows, pill filters, the one big green button, the ⋯ sheet, the step bar
 * and gentle motion. Built on {@link Ui}; every piece keeps 48 dp targets and TalkBack labels.
 */
public final class Kit {
    private final Ui ui;
    public Kit(Ui ui) { this.ui = ui; }

    private int c(int res) { return ContextCompat.getColor(ui.activity, res); }
    private int dp(int v) { return ui.dp(v); }

    // ---- Icons ------------------------------------------------------------------------------------------------

    /** An icon, its colour and its tile colour. */
    public static final class Icon {
        public final int drawable, color;
        public Icon(int drawable, int color) { this.drawable = drawable; this.color = color; }
    }

    /** Picks an icon from a category, description or source name ("Boda" → transport, "Salary" → income). */
    public Icon forName(String name, boolean moneyIn) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        int[] series = {c(R.color.fb_series_1), c(R.color.fb_series_2), c(R.color.fb_series_3), c(R.color.fb_series_4), c(R.color.fb_series_5), c(R.color.fb_series_6)};
        if (moneyIn || has(n, "salary", "income", "wage", "received", "pay ", "deposit", "allowance")) return new Icon(R.drawable.ic_k_income, series[0]);
        if (has(n, "food", "lunch", "grocer", "restaurant", "meal", "supper", "breakfast", "dinner", "market")) return new Icon(R.drawable.ic_k_food, series[3]);
        if (has(n, "transport", "boda", "taxi", "fuel", "matatu", "bus", "uber", "bolt", "travel")) return new Icon(R.drawable.ic_k_transport, series[1]);
        if (has(n, "rent", "house", "home")) return new Icon(R.drawable.ic_k_home, series[2]);
        if (has(n, "airtime", "data", "phone", "internet", "bundle")) return new Icon(R.drawable.ic_k_phone, series[4]);
        if (has(n, "school", "fees", "tuition", "education", "term")) return new Icon(R.drawable.ic_k_school, series[1]);
        if (has(n, "health", "medic", "pharmacy", "hospital", "clinic")) return new Icon(R.drawable.ic_k_health, series[3]);
        if (has(n, "shop", "cloth", "payment to")) return new Icon(R.drawable.ic_k_shopping, series[3]);
        if (has(n, "saving", "emergency", "goal")) return new Icon(R.drawable.ic_k_savings, series[0]);
        if (has(n, "bill", "utilit", "electric", "water", "umeme", "yaka")) return new Icon(R.drawable.ic_k_bills, series[2]);
        if (has(n, "loan", "debt", "repay")) return new Icon(R.drawable.ic_k_debt, series[4]);
        if (has(n, "tv", "netflix", "dstv", "entertain", "movie")) return new Icon(R.drawable.ic_k_tv, series[4]);
        if (has(n, "fee", "charge")) return new Icon(R.drawable.ic_k_bills, series[5]);
        return new Icon(R.drawable.ic_k_tag, series[5]);
    }
    private static boolean has(String n, String... words) { for (String w : words) if (n.contains(w)) return true; return false; }

    /** A round tile with the icon in its colour on a light wash of it. Decorative: the row around it is read. */
    public ImageView tile(Icon icon, int sizeDp) {
        ImageView v = new ImageView(ui.activity);
        v.setImageResource(icon.drawable);
        v.setImageTintList(ColorStateList.valueOf(icon.color));
        int pad = Math.round(sizeDp * 0.26f);
        v.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        GradientDrawable bg = new GradientDrawable(); bg.setShape(GradientDrawable.OVAL);
        bg.setColor((icon.color & 0x00FFFFFF) | 0x24000000);
        v.setBackground(bg);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** Icon tile · title over subtitle · amount (coloured) on the right. Clickable when onClick isn't null. */
    public LinearLayout row(LinearLayout parent, Icon icon, String title, String subtitle, String amount, int amountColor, Runnable onClick) {
        LinearLayout row = new LinearLayout(ui.activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(9), 0, dp(9)); row.setMinimumHeight(dp(60));
        row.addView(tile(icon, 42), new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout middle = new LinearLayout(ui.activity); middle.setOrientation(LinearLayout.VERTICAL); middle.setPadding(dp(12), 0, dp(8), 0);
        TextView t = new TextView(ui.activity); t.setText(title); t.setTextSize(16); t.setTypeface(null, Typeface.BOLD); t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        middle.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) { TextView s = new TextView(ui.activity); s.setText(subtitle); s.setTextSize(12); s.setTextColor(ui.muted()); s.setSingleLine(); s.setEllipsize(android.text.TextUtils.TruncateAt.END); middle.addView(s); }
        row.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
        if (amount != null) { TextView a = new TextView(ui.activity); a.setText(amount); a.setTextSize(16); a.setTypeface(null, Typeface.BOLD); if (amountColor != 0) a.setTextColor(amountColor); row.addView(a); }
        row.setContentDescription(title + (subtitle == null || subtitle.isEmpty() ? "" : ", " + subtitle) + (amount == null ? "" : ", " + amount));
        if (onClick != null) {
            row.setClickable(true); row.setFocusable(true);
            android.util.TypedValue ripple = new android.util.TypedValue();
            ui.activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
            row.setForeground(ContextCompat.getDrawable(ui.activity, ripple.resourceId));
            row.setOnClickListener(v -> onClick.run());
            A11y.onTap(row, "open details");
        }
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    /** A small grey day label inside a list ("Today", "15 Dec"). */
    public TextView dayLabel(LinearLayout parent, String text) {
        TextView v = new TextView(ui.activity); v.setText(text); v.setTextSize(14); v.setTypeface(null, Typeface.BOLD); v.setTextColor(ui.muted());
        v.setPadding(0, dp(12), 0, dp(2));
        ViewCompat.setAccessibilityHeading(v, true);
        parent.addView(v); return v;
    }

    // ---- Buttons, pills, sheets -----------------------------------------------------------------------------

    /** The screen's one main action: a full-width, 56 dp, filled green pill. */
    public MaterialButton primary(LinearLayout parent, String label, Runnable action) {
        MaterialButton b = new MaterialButton(ui.activity);
        b.setText(label); b.setAllCaps(false); b.setTextSize(16); b.setTypeface(null, Typeface.BOLD);
        b.setBackgroundTintList(ColorStateList.valueOf(c(R.color.fb_card_end))); b.setTextColor(c(R.color.fb_on_card));
        b.setCornerRadius(dp(Ui.PILL)); b.setMinHeight(dp(56));
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(16), 0, 0);
        parent.addView(b, p); return b;
    }

    /**
     * Pill filters in a row that scrolls sideways when it doesn't fit. {@code onSelect} gets the chosen index; the caller redraws.
     * Each pill is announced with its state.
     */
    public HorizontalScrollView pills(LinearLayout parent, String[] options, int selected, java.util.function.IntConsumer onSelect) {
        HorizontalScrollView scroll = new HorizontalScrollView(ui.activity); scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(ui.activity); row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < options.length; i++) {
            int index = i;
            TextView o = new TextView(ui.activity); o.setText(options[i]); o.setTextSize(14); o.setGravity(Gravity.CENTER);
            o.setMinHeight(dp(48)); o.setPadding(dp(18), 0, dp(18), 0);
            GradientDrawable bg = new GradientDrawable(); bg.setCornerRadius(dp(Ui.PILL));
            bg.setColor(i == selected ? c(R.color.fb_card_end) : c(R.color.fb_surface));
            o.setBackground(bg);
            o.setTextColor(i == selected ? c(R.color.fb_on_card) : c(R.color.fb_text));
            if (i == selected) o.setTypeface(null, Typeface.BOLD);
            o.setSelected(i == selected);
            o.setContentDescription(options[i] + (i == selected ? ", selected" : ""));
            o.setOnClickListener(v -> { if (index != selected) onSelect.accept(index); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.setMargins(0, 0, dp(8), 0);
            row.addView(o, p);
        }
        scroll.addView(row);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(12), 0, 0);
        parent.addView(scroll, p);
        return scroll;
    }

    /** The ⋯ menu: a sheet sliding up with one 56 dp row per action. */
    public void sheet(String title, String[] labels, Runnable[] actions) {
        BottomSheetDialog dialog = new BottomSheetDialog(ui.activity);
        LinearLayout body = ui.column(20, 12);
        TextView t = new TextView(ui.activity); t.setText(title); t.setTextSize(20); t.setTypeface(null, Typeface.BOLD); t.setPadding(0, dp(4), 0, dp(8));
        ViewCompat.setAccessibilityHeading(t, true);
        body.addView(t);
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            TextView item = new TextView(ui.activity); item.setText(labels[i]); item.setTextSize(16); item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMinHeight(dp(56));
            android.util.TypedValue ripple = new android.util.TypedValue();
            ui.activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
            item.setBackgroundResource(ripple.resourceId);
            item.setOnClickListener(v -> { dialog.dismiss(); actions[index].run(); });
            body.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(ui.activity); scroll.addView(body);   // long lists (currencies) scroll
        dialog.setContentView(scroll);
        dialog.show();
    }

    /** Steps joined by a line: done ones ticked, the current one ringed. TalkBack reads "Step 2 of 3, Columns". */
    public LinearLayout stepBar(LinearLayout parent, String[] steps, int current) {
        LinearLayout row = new LinearLayout(ui.activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        int green = c(R.color.fb_card_end);
        for (int i = 0; i < steps.length; i++) {
            TextView dot = new TextView(ui.activity); dot.setGravity(Gravity.CENTER); dot.setTextSize(12); dot.setTypeface(null, Typeface.BOLD);
            GradientDrawable bg = new GradientDrawable(); bg.setShape(GradientDrawable.OVAL);
            if (i < current) { bg.setColor(green); dot.setText("✓"); dot.setTextColor(c(R.color.fb_on_card)); }
            else if (i == current) { bg.setColor(c(R.color.fb_surface)); bg.setStroke(dp(2), green); dot.setText(String.valueOf(i + 1)); dot.setTextColor(green); }
            else { bg.setColor(c(R.color.fb_surface)); bg.setStroke(dp(2), ui.muted()); dot.setText(String.valueOf(i + 1)); dot.setTextColor(ui.muted()); }
            dot.setBackground(bg);
            row.addView(dot, new LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView label = new TextView(ui.activity); label.setText(steps[i]); label.setTextSize(12); label.setPadding(dp(6), 0, dp(6), 0);
            label.setTextColor(i == current ? c(R.color.fb_text) : ui.muted()); if (i == current) label.setTypeface(null, Typeface.BOLD);
            row.addView(label);
            if (i < steps.length - 1) { View line = new View(ui.activity); line.setBackgroundColor(i < current ? green : (ui.muted() & 0x00FFFFFF) | 0x55000000); row.addView(line, new LinearLayout.LayoutParams(0, dp(2), 1)); }
        }
        row.setFocusable(true);
        row.setContentDescription("Step " + (current + 1) + " of " + steps.length + ", " + steps[current]);
        for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, dp(8), 0, dp(4));
        parent.addView(row, p);
        return row;
    }

    // ---- Motion -------------------------------------------------------------------------------------------------

    /** Off when the phone's animations are off, and under tests (the test runner sets financebuddy.reduceMotion). */
    public boolean motion() {
        if (Boolean.getBoolean("financebuddy.reduceMotion")) return false;
        float scale = android.provider.Settings.Global.getFloat(ui.activity.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        return scale > 0f;
    }

    /** Fades a view in while it rises a little; {@code order} staggers a list. The final state is set either way. */
    public void rise(View v, int order) {
        if (!motion()) return;
        v.setAlpha(0f); v.setTranslationY(dp(10));
        v.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(order, 8) * 35L).setDuration(240).start();
    }

    /** Counts a money figure up to its value; the text ends exactly as {@code format} gives it. */
    public void countUp(TextView v, long value, java.util.function.LongFunction<String> format) {
        v.setText(format.apply(value));
        if (!motion() || value == 0) return;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f); a.setDuration(650);
        a.setInterpolator(new android.view.animation.DecelerateInterpolator());
        a.addUpdateListener(x -> v.setText(format.apply(Math.round(value * (double) (float) x.getAnimatedValue()))));
        a.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator an) { v.setText(format.apply(value)); } });
        a.start();
    }
}
