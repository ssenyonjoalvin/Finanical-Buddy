package com.example.financebuddy.ui.common;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.example.financebuddy.R;

/** The 4.2 home building blocks: the green balance card, quick-action buttons, list rows and segmented switches. */
public final class HomeWidgets {
    private final Ui ui;
    public HomeWidgets(Ui ui) { this.ui = ui; }

    public int color(int res) { return ContextCompat.getColor(ui.activity, res); }
    /** Six distinct, theme-aware colours for chart shares. */
    public int[] series() {
        return new int[]{color(R.color.fb_series_1), color(R.color.fb_series_2), color(R.color.fb_series_3),
                color(R.color.fb_series_4), color(R.color.fb_series_5), color(R.color.fb_series_6)};
    }

    /** The deep-green gradient card; returns its inner column. Text inside should use onCard()/onCardMuted(). */
    public LinearLayout gradientCard(LinearLayout parent) {
        LinearLayout box = new LinearLayout(ui.activity); box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{color(R.color.fb_card_start), color(R.color.fb_card_end)});
        bg.setCornerRadius(ui.dp(Ui.CARD));
        box.setBackground(bg); box.setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(18));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, ui.dp(12), 0, 0);
        parent.addView(box, p); return box;
    }
    public int onCard() { return color(R.color.fb_on_card); }
    public int onCardMuted() { return color(R.color.fb_on_card_muted); }

    /** A round tinted badge with a short glyph or initial. */
    public TextView badge(String glyph, int sizeDp) {
        TextView v = new TextView(ui.activity); v.setText(glyph); v.setGravity(Gravity.CENTER);
        v.setTextColor(color(R.color.fb_on_tint)); v.setTextSize(sizeDp * 0.42f); v.setTypeface(null, Typeface.BOLD);
        GradientDrawable bg = new GradientDrawable(); bg.setShape(GradientDrawable.OVAL); bg.setColor(color(R.color.fb_tint)); v.setBackground(bg);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** A row of equally wide quick actions. */
    public LinearLayout actionRow(LinearLayout parent) {
        LinearLayout row = new LinearLayout(ui.activity); row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, ui.dp(14), 0, 0);
        parent.addView(row, p); return row;
    }
    /** Badge over a label; the whole tile is one 48 dp+ touch target announced as the label. */
    public View quickAction(LinearLayout row, int icon, String label, Runnable action) {
        LinearLayout tile = new LinearLayout(ui.activity); tile.setOrientation(LinearLayout.VERTICAL); tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(0, ui.dp(6), 0, ui.dp(6)); tile.setMinimumHeight(ui.dp(48));
        android.widget.ImageView badge = new android.widget.ImageView(ui.activity); badge.setImageResource(icon);
        badge.setImageTintList(android.content.res.ColorStateList.valueOf(color(R.color.fb_on_tint))); badge.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14));
        GradientDrawable bg = new GradientDrawable(); bg.setShape(GradientDrawable.OVAL); bg.setColor(color(R.color.fb_tint)); badge.setBackground(bg);
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(badge, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        TextView text = new TextView(ui.activity); text.setText(label); text.setTextSize(12); text.setGravity(Gravity.CENTER); text.setPadding(0, ui.dp(6), 0, 0);
        tile.addView(text);
        tile.setClickable(true); tile.setFocusable(true); tile.setContentDescription(label);
        android.util.TypedValue ripple = new android.util.TypedValue();
        ui.activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        tile.setForeground(ContextCompat.getDrawable(ui.activity, ripple.resourceId));
        tile.setOnClickListener(v -> action.run());
        row.addView(tile, new LinearLayout.LayoutParams(0, -2, 1));
        return tile;
    }

    /** Badge · title over subtitle · amount over detail. Clickable when onClick is not null. */
    public View listRow(LinearLayout parent, String glyph, String title, String subtitle, String amount, int amountColor, String detail, Runnable onClick) {
        LinearLayout row = new LinearLayout(ui.activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(8), 0, ui.dp(8)); row.setMinimumHeight(ui.dp(56));
        row.addView(badge(glyph, 40), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        LinearLayout middle = column(); middle.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        TextView t = line(middle, title, 15, true, 0); t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        line(middle, subtitle, 12, false, ui.muted()).setSingleLine();
        row.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout right = column(); right.setGravity(Gravity.END);
        line(right, amount, 15, true, amountColor).setGravity(Gravity.END);
        if (detail != null && !detail.isEmpty()) line(right, detail, 12, false, ui.muted()).setGravity(Gravity.END);
        row.addView(right, new LinearLayout.LayoutParams(-2, -2));
        row.setContentDescription(title + ", " + subtitle + ", " + amount + (detail == null || detail.isEmpty() ? "" : ", " + detail));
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

    /** A section title with an optional "See all" link on the right. */
    public void sectionHeader(LinearLayout parent, String title, String link, Runnable onLink) {
        LinearLayout row = new LinearLayout(ui.activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(16), 0, 0); row.setMinimumHeight(ui.dp(48));
        TextView t = new TextView(ui.activity); t.setText(title); t.setTextSize(20); t.setTypeface(null, Typeface.BOLD);
        androidx.core.view.ViewCompat.setAccessibilityHeading(t, true);   // API 28+ only without the compat call
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (link != null) {
            TextView l = new TextView(ui.activity); l.setText(link + " ›"); l.setTextSize(14); l.setTextColor(color(R.color.fb_on_tint));
            l.setMinHeight(ui.dp(48)); l.setMinWidth(ui.dp(56)); l.setGravity(Gravity.CENTER_VERTICAL | Gravity.END); l.setPadding(ui.dp(12), 0, 0, 0);
            l.setOnClickListener(v -> onLink.run()); l.setContentDescription(link + ": " + title);
            row.addView(l);
        }
        parent.addView(row);
    }

    /**
     * A pill-shaped switch (Week | Month | Year, Budgets | Planner). {@code onSelect} gets the chosen index;
     * the caller redraws what depends on it. The highlight moves here, so a page that only redraws its figures stays right. Each option is a 48 dp target and is announced as selected or not.
     */
    public LinearLayout segmented(LinearLayout parent, String[] options, int selected, java.util.function.IntConsumer onSelect) {
        LinearLayout row = new LinearLayout(ui.activity); row.setOrientation(LinearLayout.HORIZONTAL); row.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(color(R.color.fb_track)); bg.setCornerRadius(ui.dp(Ui.PILL)); row.setBackground(bg);
        for (int i = 0; i < options.length; i++) {
            int index = i;
            TextView o = new TextView(ui.activity); o.setText(options[i]); o.setGravity(Gravity.CENTER); o.setTextSize(14); o.setMinHeight(ui.dp(48));
            o.setTag(o.getTextColors());   // to go back to when another option is chosen
            mark(o, options[i], i == selected);
            o.setOnClickListener(v -> {
                if (v.isSelected()) return;
                for (int n = 0; n < options.length; n++) mark((TextView) row.getChildAt(n), options[n], n == index);
                onSelect.accept(index);
            });
            row.addView(o, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, ui.dp(12), 0, 0);
        parent.addView(row, p);
        return row;
    }

    private void mark(TextView o, String name, boolean on) {
        GradientDrawable fill = null;
        if (on) { fill = new GradientDrawable(); fill.setColor(color(R.color.fb_card_end)); fill.setCornerRadius(ui.dp(Ui.PILL)); }
        o.setBackground(fill);
        if (on) o.setTextColor(onCard()); else o.setTextColor((android.content.res.ColorStateList) o.getTag());
        o.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
        o.setSelected(on);
        o.setContentDescription(name + (on ? ", selected" : ""));
    }

    private LinearLayout column() { LinearLayout c = new LinearLayout(ui.activity); c.setOrientation(LinearLayout.VERTICAL); return c; }
    private TextView line(LinearLayout parent, String value, int size, boolean bold, int color) {
        TextView v = new TextView(ui.activity); v.setText(value); v.setTextSize(size);
        if (bold) v.setTypeface(null, Typeface.BOLD);
        if (color != 0) v.setTextColor(color);
        parent.addView(v); return v;
    }
}
