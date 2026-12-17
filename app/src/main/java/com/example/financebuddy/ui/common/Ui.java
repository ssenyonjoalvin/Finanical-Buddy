package com.example.financebuddy.ui.common;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

/** Building blocks for the code-built screens: text, buttons, cards, tables and dialogs. One instance per screen. */
public final class Ui {
    public final Activity activity;
    public Ui(Activity activity) { this.activity = activity; }

    public int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    /** The theme's secondary text colour. */
    public int muted() {
        android.content.res.TypedArray values = activity.obtainStyledAttributes(new int[]{android.R.attr.textColorSecondary});
        int color = values.getColor(0, Color.GRAY); values.recycle(); return color;
    }

    /** A vertical container with the given padding (dp). */
    public LinearLayout column(int horizontal, int vertical) {
        LinearLayout view = new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(horizontal), dp(vertical), dp(horizontal), dp(vertical)); return view;
    }
    /** Text with vertical padding {@code padDp}; {@code color} 0 keeps the theme colour. */
    public TextView text(LinearLayout parent, String value, int sizeSp, int padDp, boolean bold, int color) {
        TextView view = new TextView(activity); view.setText(value); view.setTextSize(sizeSp); view.setPadding(0, dp(padDp), 0, dp(padDp));
        if (bold) view.setTypeface(null, Typeface.BOLD);
        if (bold && sizeSp >= 20) androidx.core.view.ViewCompat.setAccessibilityHeading(view, true);   // TalkBack can jump between sections
        if (color != 0) view.setTextColor(color);
        parent.addView(view); return view;
    }
    /** The main app's outlined button: at least 48 dp tall. */
    public MaterialButton outlinedButton(LinearLayout parent, String label, Runnable action) {
        // UI refresh: a soft tonal pill (green on light green), no outline
        MaterialButton b = new MaterialButton(activity);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(activity, com.example.financebuddy.R.color.fb_tint)));
        b.setTextColor(androidx.core.content.ContextCompat.getColor(activity, com.example.financebuddy.R.color.fb_on_tint));
        b.setCornerRadius(dp(24)); b.setElevation(0); b.setStateListAnimator(null);
        b.setText(label); b.setAllCaps(false); b.setMinHeight(dp(48)); b.setOnClickListener(v -> action.run()); parent.addView(b); return b;
    }
    /** The planner's plain button; an error thrown by the action is shown as "Review input". */
    public Button plainButton(LinearLayout parent, String label, Runnable action) {
        Button view = new Button(activity); view.setText(label); view.setAllCaps(false); view.setMinHeight(dp(48)); parent.addView(view);
        view.setOnClickListener(v -> { try { action.run(); } catch (RuntimeException error) { reviewInput(error); } });
        return view;
    }
    /** A rounded, flat card; returns its inner column. */
    public LinearLayout card(LinearLayout parent) {
        MaterialCardView card = new MaterialCardView(activity); card.setRadius(dp(24)); card.setCardElevation(0); card.setStrokeWidth(0);
        card.setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(activity, com.example.financebuddy.R.color.fb_surface));   // UI refresh: soft white on the grey-green ground
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.setMargins(0, dp(12), 0, 0);
        parent.addView(card, params);
        LinearLayout box = new LinearLayout(activity); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(18), dp(14), dp(18), dp(14));
        card.addView(box); return box;
    }
    public ArrayAdapter<String> adapter(List<String> labels) {
        ArrayAdapter<String> a = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); return a;
    }
    public Spinner spinner(LinearLayout parent, List<String> labels, String selected) {
        Spinner s = new Spinner(activity); s.setMinimumHeight(dp(48)); s.setAdapter(adapter(labels));
        s.setSelection(Math.max(0, labels.indexOf(selected)));
        parent.addView(s, parent.getOrientation() == LinearLayout.HORIZONTAL ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2));
        return s;
    }

    /** A table that fits the screen width: the label column wraps, numbers never break. */
    public TableLayout table(LinearLayout parent) {
        TableLayout table = new TableLayout(activity);
        table.setColumnShrinkable(0, true); table.setStretchAllColumns(true);
        parent.addView(table, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return table;
    }
    /** A label / value table with no header row: each row is read as "label, value". */
    public TableLayout keyValueTable(LinearLayout parent) { TableLayout t = table(parent); t.setTag(new String[0]); return t; }
    /**
     * The first row of a table is its header (unless made with keyValueTable). Each later row is read by TalkBack as one item with the header
     * names ("Category Food, Amount 4,000") instead of cell by cell with no context.
     */
    public void row(TableLayout table, String... cells) {
        TableRow row = new TableRow(activity);
        for (String value : cells) { TextView cell = new TextView(activity); cell.setText(value); cell.setTextSize(13); cell.setPadding(dp(4), dp(8), dp(8), dp(8)); row.addView(cell); }
        if (table.getTag() == null) {
            table.setTag(cells.clone());
            for (int i = 0; i < row.getChildCount(); i++) ((TextView) row.getChildAt(i)).setTypeface(null, Typeface.BOLD);
            row.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);   // repeated in every row
        } else {
            row.setFocusable(true);
            row.setContentDescription(A11y.row((String[]) table.getTag(), cells));
            for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        table.addView(row);
    }

    /** A scrollable dialog with a Close button. */
    public AlertDialog showClosable(String title, LinearLayout body) {
        ScrollView scroll = new ScrollView(activity); scroll.addView(body);
        return new MaterialAlertDialogBuilder(activity).setTitle(title).setView(scroll).setPositiveButton("Close", null).show();
    }
    public void info(String title, String message) { new MaterialAlertDialogBuilder(activity).setTitle(title).setMessage(message).setPositiveButton("OK", null).show(); }
    public void confirm(String title, String message, String positive, Runnable action) {
        new MaterialAlertDialogBuilder(activity).setTitle(title).setMessage(message).setNegativeButton("Cancel", null).setPositiveButton(positive, (d, w) -> action.run()).show();
    }
    public void reviewInput(RuntimeException error) { info("Review input", error.getMessage() == null ? "Check the entered values" : error.getMessage()); }
}
