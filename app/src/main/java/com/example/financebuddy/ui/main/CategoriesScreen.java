package com.example.financebuddy.ui.main;

import android.widget.EditText;
import android.widget.LinearLayout;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.ui.common.A11y;
import java.util.*;

/** Settings › Categories: the one list every form offers. Add, rename and archive; nothing is ever deleted. */
public final class CategoriesScreen extends AppScreen {
    public CategoriesScreen(Shell app) { super(app); }

    public void categories() {
        app.goalsScreen.titleRow("Categories", "+ Category", "Add a category", () -> CategorySpinner.create(app, c -> toast(c.name + " is in your list")));
        text(app.content, "Used for expenses, bills, budgets and plans.", 14, false, muted());
        Map<Long, Integer> expenses = new HashMap<>(), limits = new HashMap<>();
        for (LedgerTransaction t : app.data.transactions) if (t.globalCategoryId != null) expenses.merge(t.globalCategoryId, 1, Integer::sum);
        for (BudgetCategory l : app.data.categories) if (l.globalCategoryId != null) limits.merge(l.globalCategoryId, 1, Integer::sum);
        List<Category> active = new ArrayList<>(), archived = new ArrayList<>();
        for (Category c : app.data.globalCategories) (Category.ACTIVE.equals(c.status) ? active : archived).add(c);
        if (active.isEmpty()) text(app.content, "No categories yet. Add your first one.", 14, false, muted());
        else {
            LinearLayout list = card();
            for (Category c : active) row(list, c, used(expenses.getOrDefault(c.id, 0), limits.getOrDefault(c.id, 0)), () -> menu(c), "rename or archive ");
        }
        if (archived.isEmpty()) return;
        section("Archived");
        text(app.content, "No longer offered. Past records keep them.", 14, false, muted());
        LinearLayout list = card();
        for (Category c : archived) row(list, c, used(expenses.getOrDefault(c.id, 0), limits.getOrDefault(c.id, 0)),
                () -> app.kit.sheet(c.name, new String[]{"Restore"}, new Runnable[]{() -> write(() -> app.model.repository.setCategoryArchived(c.id, false))}), "restore ");
    }

    private void row(LinearLayout list, Category c, String used, Runnable open, String does) {
        A11y.onTap(app.kit.row(list, app.kit.forName(c.name, false), c.name, used, null, 0, open), does + c.name);
    }
    private static String used(int expenses, int limits) {
        if (expenses == 0 && limits == 0) return "Not used yet";
        String e = expenses == 0 ? "" : expenses + (expenses == 1 ? " expense" : " expenses");
        String l = limits == 0 ? "" : "limit in " + limits + (limits == 1 ? " budget" : " budgets");
        return e + (e.isEmpty() || l.isEmpty() ? "" : " · ") + l;
    }

    private void menu(Category c) {
        app.kit.sheet(c.name, new String[]{"Rename", "Archive"}, new Runnable[]{() -> rename(c),
                () -> { app.model.repository.execute(() -> app.model.repository.setCategoryArchived(c.id, true)); toast(c.name + " archived. Past records keep it."); }});
    }
    private void rename(Category c) {
        Form f = new Form(); EditText name = f.field("Category name", c.name, false);
        f.note("Budgets, bills and plans follow the new name.");
        f.show("Rename category", () -> { String n = required(name); write(() -> app.model.repository.renameCategory(c.id, n)); });
    }
}
