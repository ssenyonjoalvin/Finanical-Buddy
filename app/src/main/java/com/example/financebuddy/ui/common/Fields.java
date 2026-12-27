package com.example.financebuddy.ui.common;

import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;
import com.example.financebuddy.R;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/** The one input style every form uses: a soft filled box with its label inside at the top. */
public final class Fields {
    private Fields() {}
    /** The date picker's tag: MainActivity closes one left over from a rotation, whose field is gone. */
    public static final String DATE_PICKER = "date-picker";
    /** Longer labels don't fit inside the box, so they go above it and wrap. */
    private static final int LONG_LABEL = 40;

    private static TextInputLayout box(Ui ui) { return new TextInputLayout(ui.activity, null, com.google.android.material.R.attr.textInputFilledStyle); }

    private static <T extends EditText> T place(Ui ui, LinearLayout into, TextInputLayout box, T input, String label, String initial) {
        boolean above = label.length() > LONG_LABEL;
        box.setHintEnabled(!above);
        if (!above) box.setHint(label);
        input.setText(initial); input.setTextSize(16); input.setBackground(null);
        input.setMinimumHeight(ui.dp(60));
        input.setPadding(ui.dp(16), ui.dp(above ? 16 : 26), ui.dp(16), ui.dp(above ? 16 : 10));
        box.addView(input);
        LinearLayout group = new LinearLayout(ui.activity); group.setOrientation(LinearLayout.VERTICAL);
        if (above) {
            ui.text(group, label, 14, 4, false, ui.muted());
            A11y.label(input, label);   // no generated id: the form gives fixed ids, so typed text survives a rotation
        }
        group.addView(box, new LinearLayout.LayoutParams(-1, -2));
        into.addView(group, spaced(ui));
        return input;
    }
    private static LinearLayout.LayoutParams spaced(Ui ui) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, ui.dp(10), 0, 0); return p; }

    public static EditText text(Ui ui, LinearLayout into, String label, String initial, boolean number, boolean singleLine) {
        TextInputLayout box = box(ui);
        TextInputEditText input = place(ui, into, box, new TextInputEditText(box.getContext()), label, initial);
        input.setSingleLine(singleLine);
        if (number) input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return input;
    }

    /** A text field that offers {@code options} while typing (all of them when tapped empty). Any other text is still allowed. */
    public static EditText suggest(Ui ui, LinearLayout into, String label, String initial, List<String> options) {
        TextInputLayout box = box(ui);
        MaterialAutoCompleteTextView input = place(ui, into, box, new MaterialAutoCompleteTextView(box.getContext()), label, initial);
        input.setSingleLine();
        input.setAdapter(new ArrayAdapter<>(ui.activity, R.layout.fb_spinner_dropdown, options));
        input.setThreshold(1);
        Runnable offerAll = () -> { if (!options.isEmpty() && input.length() == 0 && input.isAttachedToWindow()) input.showDropDown(); };
        input.setOnClickListener(v -> offerAll.run());
        // The first tap only gives focus (no click). No window focus yet means the dialog is still opening: stay closed.
        input.setOnFocusChangeListener((v, focused) -> { if (focused && v.hasWindowFocus()) v.post(offerAll); });
        return input;
    }

    /** A date shown as "26 Dec 2026" and chosen on a calendar, never typed. Read it with {@link Dates#parse}. */
    public static EditText date(Ui ui, LinearLayout into, String label, String iso) {
        TextInputLayout box = box(ui);
        String shown = iso;
        try { shown = Dates.field(Dates.parse(iso)); } catch (RuntimeException keepAsStored) { }
        TextInputEditText input = place(ui, into, box, new TextInputEditText(box.getContext()), label, shown);
        input.setInputType(InputType.TYPE_NULL); input.setFocusable(false); input.setSingleLine();
        box.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
        box.setEndIconDrawable(R.drawable.ic_k_calendar);
        box.setEndIconContentDescription("Choose " + label.toLowerCase(java.util.Locale.ROOT));
        View.OnClickListener choose = v -> pick(ui, label, input);
        input.setOnClickListener(choose); box.setEndIconOnClickListener(choose);
        return input;
    }
    private static void pick(Ui ui, String title, EditText input) {
        androidx.fragment.app.FragmentManager manager = ((FragmentActivity) ui.activity).getSupportFragmentManager();
        if (manager.isStateSaved() || manager.findFragmentByTag(DATE_PICKER) != null) return;
        LocalDate now;
        try { now = Dates.parse(input.getText().toString()); } catch (RuntimeException empty) { now = LocalDate.now(); }
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker().setTitleText(title)
                .setSelection(now.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()).build();   // the picker works in UTC days
        picker.addOnPositiveButtonClickListener(ms -> input.setText(Dates.field(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())));
        picker.show(manager, DATE_PICKER);
    }

    /** A drop-down that looks like the text fields: small label, chosen value, arrow. */
    public static Spinner choice(Ui ui, LinearLayout into, String label, ArrayAdapter<String> adapter, int selected) {
        Spinner spinner = new Spinner(ui.activity); spinner.setAdapter(adapter); spinner.setSelection(Math.max(0, selected));
        return choice(ui, into, label, spinner);
    }
    /** The same look around a ready-made spinner. */
    public static <T extends Spinner> T choice(Ui ui, LinearLayout into, String label, T spinner) {
        boolean above = label.length() > LONG_LABEL;
        LinearLayout group = new LinearLayout(ui.activity); group.setOrientation(LinearLayout.VERTICAL);
        if (above) ui.text(group, label, 14, 4, false, ui.muted());
        FrameLayout box = new FrameLayout(ui.activity);
        style(ui, spinner, R.color.fb_field);
        spinner.setMinimumHeight(ui.dp(60)); spinner.setPadding(ui.dp(16), ui.dp(above ? 16 : 28), ui.dp(44), ui.dp(above ? 16 : 10));
        spinner.setContentDescription(label);
        box.addView(spinner, new FrameLayout.LayoutParams(-1, -2));
        if (!above) {
            TextView caption = new TextView(ui.activity); caption.setText(label); caption.setTextSize(12); caption.setTextColor(ui.muted()); caption.setSingleLine();
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(-2, -2); at.setMargins(ui.dp(16), ui.dp(9), ui.dp(44), 0);
            box.addView(caption, at);
        }
        ImageView arrow = new ImageView(ui.activity); arrow.setImageResource(R.drawable.ic_k_chevron); arrow.setRotation(90);
        arrow.setImageTintList(android.content.res.ColorStateList.valueOf(ui.muted())); arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams right = new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.END | Gravity.CENTER_VERTICAL); right.setMarginEnd(ui.dp(14));
        box.addView(arrow, right);
        group.addView(box, new LinearLayout.LayoutParams(-1, -2));
        into.addView(group, spaced(ui));
        return spinner;
    }
    /** Rounded box and rounded menu for a spinner, in place of the platform's flat ones. */
    static void style(Ui ui, Spinner spinner, int fill) {
        spinner.setBackground(rounded(ui, fill));
        GradientDrawable menu = rounded(ui, R.color.fb_surface); menu.setStroke(ui.dp(1), ContextCompat.getColor(ui.activity, R.color.fb_divider));
        spinner.setPopupBackgroundDrawable(menu);
    }
    private static GradientDrawable rounded(Ui ui, int color) {
        GradientDrawable d = new GradientDrawable(); d.setCornerRadius(ui.dp(Ui.FIELD)); d.setColor(ContextCompat.getColor(ui.activity, color)); return d;
    }
}
