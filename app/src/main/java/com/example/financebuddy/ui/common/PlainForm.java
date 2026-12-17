package com.example.financebuddy.ui.common;

import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** The planner's and daily checklist's form: captioned fields in a dialog; Save runs the action and closes only if it succeeds. */
public class PlainForm {
    protected final Ui ui;
    public final LinearLayout body;
    private final String saveLabel;
    public PlainForm(Ui ui, String saveLabel) { this.ui = ui; this.saveLabel = saveLabel; body = ui.column(16, 16); }

    public EditText field(String label, String initial, boolean numeric) {
        TextView caption = ui.text(body, label, 14, 8, false, 0);
        EditText input = new EditText(ui.activity); input.setMinimumHeight(ui.dp(48)); input.setId(View.generateViewId()); caption.setLabelFor(input.getId());
        input.setText(initial); input.setSingleLine(false);
        if (numeric) input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        body.addView(input); return input;
    }
    public Spinner choice(String label, String[] options, String selected) {
        ui.text(body, label, 14, 8, false, 0);
        Spinner spinner = new Spinner(ui.activity); spinner.setMinimumHeight(ui.dp(48));
        spinner.setAdapter(new ArrayAdapter<>(ui.activity, android.R.layout.simple_spinner_dropdown_item, options));
        for (int n = 0; n < options.length; n++) if (options[n].equals(selected)) spinner.setSelection(n);
        body.addView(spinner); return spinner;
    }
    public void show(String title, Runnable save) {
        ScrollView scroll = new ScrollView(ui.activity); scroll.addView(body);
        AlertDialog dialog = new MaterialAlertDialogBuilder(ui.activity).setTitle(title).setView(scroll).setNegativeButton("Cancel", null).setPositiveButton(saveLabel, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try { save.run(); dialog.dismiss(); } catch (RuntimeException error) { ui.reviewInput(error); }
        }));
        dialog.show();
    }
}
