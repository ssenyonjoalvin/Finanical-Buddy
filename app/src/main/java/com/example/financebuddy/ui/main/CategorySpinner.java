package com.example.financebuddy.ui.main;

import android.os.Bundle;
import android.os.Parcelable;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.Categories;
import com.example.financebuddy.data.entity.Category;
import com.example.financebuddy.ui.common.MaterialForm;
import java.util.*;
import java.util.function.Consumer;

/**
 * The category drop-down every form uses: a "none" line, the app-wide categories (most recently used first), then
 * "+ New category". It remembers its choice by category, not by position, because the order changes as expenses are recorded.
 */
public final class CategorySpinner extends Spinner {
    public static final String NEW = "+ New category";
    private final Shell app;
    private final List<Category> options;
    private final ArrayAdapter<String> labels;
    private Category chosen;
    private Runnable changed = () -> { };

    /** For records that link to a category. {@code none} is the first line, e.g. "Uncategorized". */
    public CategorySpinner(Shell app, String none, Long current) { this(app, none, app.data.category(current)); }

    /** For plans, which keep the category's name. A name that isn't in the list yet is offered as it is. */
    public static CategorySpinner named(MainActivity activity, String none, String name) {
        Shell app = activity.shell();
        Category current = null;
        if (!Categories.key(name).isEmpty()) {
            for (Category c : app.data.globalCategories) if (c.nameKey.equals(Categories.key(name))) current = c;
            if (current == null) { current = new Category(); current.name = name; current.nameKey = Categories.key(name); }
        }
        return new CategorySpinner(app, none, current);
    }

    private CategorySpinner(Shell app, String none, Category current) {
        super(app.host);
        this.app = app;
        options = ExpenseChecks.categoryChoices(app.data);
        List<String> names = new ArrayList<>(); names.add(none);
        for (Category c : options) names.add(c.name);
        names.add(NEW);
        labels = app.ui.adapter(names);
        setAdapter(labels);
        if (current != null) choose(current);
        setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int at, long id) {
                if (at == options.size() + 1) { setSelection(position(chosen)); create(app, CategorySpinner.this::choose); return; }
                Category now = at == 0 ? null : options.get(at - 1);
                if (now != chosen) { chosen = now; changed.run(); }
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
    }

    /** Runs after the choice changes. */
    public CategorySpinner onChange(Runnable action) { changed = action; return this; }

    public Category category() {
        int at = getSelectedItemPosition();
        return at == 0 ? null : at > 0 && at <= options.size() ? options.get(at - 1) : chosen;
    }
    public Long categoryId() { Category c = category(); return c == null ? null : (Long) c.id; }
    /** The chosen name, or empty. */
    public String name() { Category c = category(); return c == null ? "" : c.name; }
    public String requiredName() { if (category() == null) throw new IllegalArgumentException("Choose a category"); return name(); }

    private int position(Category c) {
        if (c != null) for (int i = 0; i < options.size(); i++) if (options.get(i).nameKey.equals(c.nameKey)) return i + 1;
        return 0;
    }
    /** Selects a category, adding it to the list first when it isn't there (new, archived, or only named in a plan). */
    private void choose(Category c) {
        if (position(c) == 0) { options.add(0, c); labels.insert(c.name, 1); }
        chosen = options.get(position(c) - 1);
        setSelection(position(c));
        changed.run();
    }

    @Override public Parcelable onSaveInstanceState() {
        Bundle b = new Bundle(); b.putParcelable("view", super.onSaveInstanceState());
        Category c = category();
        if (c != null) { b.putLong("id", c.id); b.putString("name", c.name); }
        return b;
    }
    @Override public void onRestoreInstanceState(Parcelable state) {
        Bundle b = (Bundle) state; b.setClassLoader(getClass().getClassLoader());
        super.onRestoreInstanceState(b.getParcelable("view"));
        String name = b.getString("name");
        if (name == null) { chosen = null; setSelection(0); changed.run(); return; }
        Category c = new Category(); c.id = b.getLong("id"); c.name = name; c.nameKey = Categories.key(name);
        choose(c);
    }

    /** Asks for a name, saves it to the app-wide list, then hands the category over on the main thread. */
    static void create(Shell app, Consumer<Category> then) {
        MaterialForm f = new MaterialForm(app.ui);
        EditText name = f.field("Category name", "", false);
        f.show("New category", () -> {
            String n = Categories.clean(name.getText().toString());
            if (n.isEmpty()) throw new IllegalArgumentException("Enter a category name");
            app.model.repository.execute(() -> {
                try { Category c = app.model.repository.addCategory(n); app.host.runOnUiThread(() -> then.accept(c)); }
                catch (RuntimeException e) { app.host.runOnUiThread(() -> app.common.toast(String.valueOf(e.getMessage()))); }
            });
        });
    }
}
