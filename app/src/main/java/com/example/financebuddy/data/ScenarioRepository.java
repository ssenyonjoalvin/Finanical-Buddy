package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.ScenarioCalculations;
import com.example.financebuddy.domain.ScenarioEngine;
import com.example.financebuddy.domain.FinanceMath;
import com.example.financebuddy.domain.WhatIf;
import org.json.*;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.util.*;

/** All multi-record mutations are atomic and run on FinanceRepository's serial executor. */
public final class ScenarioRepository {
    private final FinanceDatabase db;
    public final ScenarioDao dao;
    ScenarioRepository(FinanceDatabase db) { this.db = db; dao = db.scenarioDao(); }

    public static ScenarioCalculations.Schedule schedule(ScenarioPlan p) {
        ScenarioCalculations.Schedule s = new ScenarioCalculations.Schedule();
        s.start = LocalDate.parse(p.startDate); s.weekdays = p.weekdays; s.monthlyDays = p.monthlyDays;
        if (!p.customDates.trim().isEmpty()) for (String date : p.customDates.split(",")) s.dates.add(LocalDate.parse(date.trim()));
        ScenarioCalculations.validate(s);
        return s;
    }
    public static void validatePlan(ScenarioPlan p) {
        if (p.name.trim().isEmpty()) throw new IllegalArgumentException("Scenario name is required");
        FinanceMath.precision(p.currency);
        if (p.incomeMinor < 0) throw new IllegalArgumentException("Income must not be negative");
        if (p.bufferMinor < 0) throw new IllegalArgumentException("Money to keep aside must not be negative");
        schedule(p);
    }
    /** Plan income line: a name, a known frequency and 0 ≤ min ≤ typical ≤ max. */
    public static void validateIncome(ScenarioIncome i) {
        if (i.name.trim().isEmpty()) throw new IllegalArgumentException("Income name is required");
        if (!Arrays.asList(ScenarioIncome.MONTHLY, ScenarioIncome.WEEKLY, ScenarioIncome.DAILY).contains(i.frequency) || i.byMonthDay < 1 || i.byMonthDay > 31)
            throw new IllegalArgumentException("Check the income frequency and pay day (1–31)");
        if (i.minMinor < 0 || i.minMinor > i.typicalMinor || i.typicalMinor > i.maxMinor)
            throw new IllegalArgumentException("Use 0 ≤ lowest ≤ usual ≤ highest income");
    }
    public static void validateItem(ScenarioItem i) {
        if (i.name.trim().isEmpty() || i.category.trim().isEmpty()) throw new IllegalArgumentException("Expense name and category are required");
        if (i.bestMinor < 0 || i.realisticMinor < 0 || i.worstMinor < 0)
            throw new IllegalArgumentException("Estimates must not be negative");
        if (!Arrays.asList("ONCE", "DAILY", "WEEKLY", "MONTHLY", "CUSTOM").contains(i.frequency) || i.customInterval < 1 || i.customInterval > 366)
            throw new IllegalArgumentException("Check frequency and custom interval (1–366)");
    }
    public static long estimate(ScenarioItem i, String type) {
        switch (type) {
            case "BEST": return i.bestMinor;
            case "REALISTIC": return i.realisticMinor;
            case "WORST": return i.worstMinor;
            default: throw new IllegalArgumentException("Choose an estimation type");
        }
    }
    public static List<ScenarioEngine.Item> engineItems(List<ScenarioItem> items) {
        List<ScenarioEngine.Item> result = new ArrayList<>();
        for (ScenarioItem i : items) result.add(new ScenarioEngine.Item(i.name, i.category, i.frequency, i.customInterval, i.bestMinor, i.realisticMinor, i.worstMinor));
        return result;
    }
    /** The single way scenario totals are computed: same engine for screens, comparison, versions and budgets. */
    public static ScenarioEngine.Projection project(ScenarioPlan p, List<ScenarioItem> items, FinanceMath.DateRange window) {
        return ScenarioEngine.project(p.currency, schedule(p), engineItems(items), window);
    }
    public static List<ScenarioEngine.IncomeLine> engineIncomes(List<ScenarioIncome> lines) {
        List<ScenarioEngine.IncomeLine> result = new ArrayList<>();
        for (ScenarioIncome l : lines) result.add(new ScenarioEngine.IncomeLine(l.incomeKey, l.name, l.frequency, l.byMonthDay, l.minMinor, l.typicalMinor, l.maxMinor));
        return result;
    }
    /** Spending and income of a plan over one window; net results pair the cases (spec §4). */
    public static ScenarioEngine.Projection project(ScenarioPlan p, List<ScenarioItem> items, List<ScenarioIncome> incomes, FinanceMath.DateRange window) {
        return ScenarioEngine.project(p.currency, schedule(p), engineItems(items), engineIncomes(incomes), window);
    }
    public static long projected(ScenarioPlan p, ScenarioItem i, String type, LocalDate from, LocalDate to) {
        return ScenarioCalculations.project(estimate(i, type), ScenarioCalculations.occurrences(schedule(p), i.frequency, i.customInterval, from, to).size());
    }
    public long savePlan(ScenarioPlan p) {
        validatePlan(p);
        final long[] id = new long[1];
        db.runInTransaction(() -> {
            if (p.id != 0) {
                ScenarioPlan old = requiredPlan(p.id);
                if (!old.currency.equals(p.currency)) throw new IllegalArgumentException("Create a new scenario to change currency and preserve history");
            }
            p.updatedAt = System.currentTimeMillis();
            p.hasIncome = false; p.incomeMinor = 0;   // before v6 only; income now lives in ScenarioIncome lines
            if (p.id == 0) p.id = dao.insertPlan(p); else dao.updatePlan(p);
            snapshot(p.id); id[0] = p.id;
        });
        return id[0];
    }
    /**
     * S2 quick create: the plan, its items and an optional income line in one transaction, so a half-saved
     * scenario can never appear. One revision records the whole starting point. Returns the new plan's id.
     */
    public long create(ScenarioPlan p, List<ScenarioItem> items, ScenarioIncome income) {
        return create(p, items, income == null ? Collections.<ScenarioIncome>emptyList() : Collections.singletonList(income));
    }
    public long create(ScenarioPlan p, List<ScenarioItem> items, List<ScenarioIncome> incomes) {
        if (p.id != 0) throw new IllegalArgumentException("Use savePlan to change an existing scenario");
        validatePlan(p);
        for (ScenarioItem i : items) validateItem(i);
        for (ScenarioIncome income : incomes) { income.name = income.name.trim(); validateIncome(income); }
        final long[] id = new long[1];
        db.runInTransaction(() -> {
            p.updatedAt = System.currentTimeMillis();
            p.hasIncome = false; p.incomeMinor = 0;
            p.id = dao.insertPlan(p);
            for (int n = 0; n < items.size(); n++) {
                ScenarioItem i = items.get(n);
                i.id = 0; i.scenarioId = p.id; i.position = n; i.removed = false;
                Categories.named(db, i.category);   // joins the app-wide list
                i.id = dao.insertItem(i);
            }
            for (int n = 0; n < incomes.size(); n++) {
                ScenarioIncome income = incomes.get(n);
                income.id = 0; income.scenarioId = p.id; income.position = n; income.id = dao.insertIncome(income);
            }
            snapshot(p.id); id[0] = p.id;
        });
        return id[0];
    }
    public void saveItem(ScenarioItem i) {
        validateItem(i);
        db.runInTransaction(() -> {
            editableItemsOf(i.scenarioId);
            Categories.named(db, i.category);
            if (i.id == 0) {
                List<ScenarioItem> existing = dao.activeItems(i.scenarioId);
                i.position = existing.size();
                i.id = dao.insertItem(i);
            } else {
                ScenarioItem old = dao.item(i.id);
                if (old == null || old.scenarioId != i.scenarioId || old.removed) throw new IllegalArgumentException("Expense item no longer exists");
                dao.updateItem(i);
            }
            snapshot(i.scenarioId);
        });
    }
    /** Adds or edits an income line of a plan (stage 3.1). */
    public long saveIncome(ScenarioIncome line) {
        line.name = line.name.trim();
        validateIncome(line);
        final long[] id = new long[1];
        db.runInTransaction(() -> {
            editableItemsOf(line.scenarioId);
            if (line.incomeSourceId != null) {
                IncomeSource source = db.dao().getIncomeSource(line.incomeSourceId);
                if (source == null || !source.currency.equals(requiredPlan(line.scenarioId).currency)) throw new IllegalArgumentException("Income source does not match the plan currency");
            }
            line.updatedAt = System.currentTimeMillis();
            if (line.id == 0) { line.position = dao.incomes(line.scenarioId).size(); id[0] = dao.insertIncome(line); }
            else {
                ScenarioIncome old = dao.income(line.id);
                if (old == null || old.scenarioId != line.scenarioId) throw new IllegalArgumentException("Income line no longer exists");
                line.incomeKey = old.incomeKey; line.createdAt = old.createdAt;   // what-if changes refer to the key
                dao.updateIncome(line); id[0] = line.id;
            }
            snapshot(line.scenarioId);
        });
        return id[0];
    }
    public void removeIncome(long incomeId) {
        db.runInTransaction(() -> {
            ScenarioIncome line = dao.income(incomeId);
            if (line == null) throw new IllegalArgumentException("Income line no longer exists");
            editablePlan(line.scenarioId);
            dao.deleteIncome(line);
            List<ScenarioIncome> rest = dao.incomes(line.scenarioId);
            for (int n = 0; n < rest.size(); n++) { rest.get(n).position = n; dao.updateIncome(rest.get(n)); }
            snapshot(line.scenarioId);
        });
    }
    /**
     * Proposes a plan income line from a real income source: its expected min/typical/max when set, otherwise the
     * lowest, average (half-up) and highest of its last three posted amounts. Returns an unsaved line for the form.
     */
    public ScenarioIncome proposeFromSource(long planId, long sourceId) {
        ScenarioPlan p = requiredPlan(planId);
        IncomeSource source = db.dao().getIncomeSource(sourceId);
        if (source == null || !source.currency.equals(p.currency)) throw new IllegalArgumentException("Choose an income source in " + p.currency);
        ScenarioIncome line = new ScenarioIncome(); line.scenarioId = planId; line.name = source.name; line.incomeSourceId = source.id;
        if (source.expectedTypicalMinor > 0) {
            line.minMinor = source.expectedMinMinor; line.typicalMinor = source.expectedTypicalMinor;
            line.maxMinor = Math.max(source.expectedMaxMinor, source.expectedTypicalMinor);
            return line;
        }
        List<Long> recent = new ArrayList<>();
        List<Income> posted = new ArrayList<>(db.dao().getIncome());
        posted.sort((a, b) -> b.date.compareTo(a.date));
        for (Income i : posted) if (i.incomeSourceId != null && i.incomeSourceId == sourceId && recent.size() < 3) recent.add(i.amountMinor);
        if (recent.isEmpty()) throw new IllegalArgumentException("Record income from " + source.name + " first, or enter the amounts yourself");
        long sum = 0; for (long v : recent) sum = Math.addExact(sum, v);
        line.minMinor = Collections.min(recent); line.maxMinor = Collections.max(recent);
        line.typicalMinor = java.math.BigDecimal.valueOf(sum).divide(java.math.BigDecimal.valueOf(recent.size()), 0, java.math.RoundingMode.HALF_UP).longValueExact();
        return line;
    }
    public void remove(long itemId) {
        db.runInTransaction(() -> {
            ScenarioItem i = dao.item(itemId);
            if (i == null) throw new IllegalArgumentException("Expense item no longer exists");
            editablePlan(i.scenarioId); i.removed = true; dao.updateItem(i);
            List<ScenarioItem> remaining = dao.activeItems(i.scenarioId);
            for (int n = 0; n < remaining.size(); n++) { remaining.get(n).position = n; dao.updateItem(remaining.get(n)); }
            snapshot(i.scenarioId);
        });
    }
    public void move(long itemId, int direction) {
        if (direction != -1 && direction != 1) throw new IllegalArgumentException("Move one position up or down");
        db.runInTransaction(() -> {
            ScenarioItem item = dao.item(itemId);
            if (item == null) throw new IllegalArgumentException("Expense item no longer exists");
            editablePlan(item.scenarioId);
            List<ScenarioItem> items = dao.activeItems(item.scenarioId);
            int index = -1;
            for (int n = 0; n < items.size(); n++) if (items.get(n).id == itemId) index = n;
            int target = index + direction;
            if (index < 0 || target < 0 || target >= items.size()) return;
            Collections.swap(items, index, target);
            for (int n = 0; n < items.size(); n++) { items.get(n).position = n; dao.updateItem(items.get(n)); }
            snapshot(item.scenarioId);
        });
    }
    /**
     * Saves a new order after a drag: ids must be exactly the plan's active items, each once.
     * One revision is recorded for the whole drag, not one per step.
     */
    public void reorder(long scenarioId, List<Long> ids) {
        db.runInTransaction(() -> {
            editableItemsOf(scenarioId);
            List<ScenarioItem> items = dao.activeItems(scenarioId);
            Map<Long, ScenarioItem> byId = new HashMap<>();
            for (ScenarioItem i : items) byId.put(i.id, i);
            if (ids.size() != items.size() || !byId.keySet().equals(new HashSet<>(ids))) throw new IllegalArgumentException("The item list changed; try again");
            boolean changed = false;
            for (int n = 0; n < ids.size(); n++) {
                ScenarioItem i = byId.get(ids.get(n));
                if (i.position != n) { i.position = n; dao.updateItem(i); changed = true; }
            }
            if (changed) snapshot(scenarioId);
        });
    }
    /** Undo for remove(): the item comes back where it was (its position is kept while removed). */
    public void restore(long itemId) {
        db.runInTransaction(() -> {
            ScenarioItem i = dao.item(itemId);
            if (i == null) throw new IllegalArgumentException("Expense item no longer exists");
            editableItemsOf(i.scenarioId);
            if (!i.removed) return;
            List<ScenarioItem> items = dao.activeItems(i.scenarioId);
            i.removed = false;
            items.add(Math.max(0, Math.min(i.position, items.size())), i);
            for (int n = 0; n < items.size(); n++) { items.get(n).position = n; dao.updateItem(items.get(n)); }
            snapshot(i.scenarioId);
        });
    }
    /** Call only after the user confirms this exact actual amount, date and estimate. */
    public void recordActual(long itemId, String type, long expected, long amount, String date, String notes, String reference, long expectedRevision) {
        if (amount <= 0) throw new IllegalArgumentException("Actual expense must be positive");
        LocalDate.parse(date);
        db.runInTransaction(() -> {
            // A repeated confirmation with the same token cannot create a duplicate expense.
            if (db.dao().getTransactionByReference(reference) != null) return;
            ScenarioItem i = dao.item(itemId);
            if (i == null || i.removed) throw new IllegalArgumentException("Expense item no longer exists");
            ScenarioPlan p = editablePlan(i.scenarioId);
            if (dao.latestRevision(p.id) != expectedRevision) throw new IllegalArgumentException("Scenario changed; reopen the actual expense form before confirming");
            if (estimate(i, type) != expected) throw new IllegalArgumentException("Estimate changed; reopen the actual expense form");
            LedgerTransaction t = new LedgerTransaction();
            t.amountMinor = amount; t.currency = p.currency; t.date = date; t.description = i.name;
            t.notes = notes; t.clientReference = reference;
            BudgetLinks.tag(db, t, p.id, i.category);   // counts towards the budget made from this plan (D21)
            long transactionId = LedgerWriter.insertExpense(db, t);
            ScenarioActual a = new ScenarioActual();
            a.itemId = i.id; a.transactionId = transactionId; a.estimatedMinor = expected;
            a.estimateType = type; a.category = i.category; a.itemName = i.name;
            dao.insertActual(a);
        });
    }
    /** Conversion creates a budget and category allocations; never income or expense transactions. */
    public void createBudget(long planId, String type, String from, String to, long income, long expectedRevision) {
        createBudget(planId, type, from, to, income, 0, 0, expectedRevision);
    }
    /** S7's projection of a plan (a what-if is resolved first) over the budget dates. */
    public static ScenarioEngine.Projection proposal(WhatIf.Plan plan, LocalDate start, LocalDate end) {
        return WhatIf.project(plan, new FinanceMath.DateRange(start, end));
    }
    /**
     * S7: the same BudgetProposal the preview showed — case-insensitive category merge, zero rows dropped,
     * optional savings and debt reserves — saved as a budget linked to {plan, revision, case}.
     */
    public long createBudget(long planId, String type, String from, String to, long income, long savingsReserve, long debtReserve, long expectedRevision) {
        final long[] id = new long[1];
        db.runInTransaction(() -> {
            ScenarioPlan p = editablePlan(planId);
            if (dao.latestRevision(p.id) != expectedRevision) throw new IllegalArgumentException("Scenario changed; review the proposed budget again");
            LocalDate start = LocalDate.parse(from), end = LocalDate.parse(to);
            WhatIf.Plan plan = resolve(planId).plan;
            if (start.isBefore(plan.start) || start.isAfter(end)) throw new IllegalArgumentException("Check budget dates");
            if (plan.items.isEmpty()) throw new IllegalArgumentException("Add expense items first");
            ScenarioEngine.Projection projection = proposal(plan, start, end);
            com.example.financebuddy.domain.BudgetProposal proposal = com.example.financebuddy.domain.BudgetProposal.of(
                    ScenarioEngine.toProposedBudget(projection, type), income, savingsReserve, debtReserve);
            if (!proposal.fits()) throw new IllegalArgumentException("Planned income must cover allocations and reserves (" + FinanceMath.formatMoney(Math.addExact(proposal.spending, proposal.reserves), p.currency) + ")");
            if (proposal.lines.isEmpty()) throw new IllegalArgumentException("Nothing to allocate in these dates");
            Budget budget = new Budget(); budget.name = p.name + " · " + type;
            budget.sourceScenarioId = p.id; budget.sourceRevisionId = expectedRevision; budget.sourceCase = type;   // for forecast vs actual
            budget.description = "Scenario spending plan; estimates only. No transactions created.";
            budget.currency = p.currency; budget.startDate = from; budget.endDate = to;
            budget.period = "CUSTOM"; budget.incomeMinor = income;
            long budgetId = db.dao().insertBudget(budget);
            for (com.example.financebuddy.domain.BudgetProposal.Line line : proposal.lines) {
                BudgetCategory category = new BudgetCategory(); category.budgetId = budgetId;
                Category named = Categories.named(db, line.category); category.name = named.name; category.globalCategoryId = named.id;
                category.limitMinor = line.amount; db.dao().insertCategory(category);
            }
            BudgetLinks.tagEarlierPayments(db, p.id);   // payments already made in these dates count too
            id[0] = budgetId;
        });
        return id[0];
    }
    // ---- What-if (stage 3.3): resolve, save as variant, apply to base -------------------------------

    /** The plan as the what-if engine sees it. A variant is its base (as it is now) with its saved changes applied. */
    public WhatIf.Result resolve(long planId) {
        ScenarioPlan p = requiredPlan(planId);
        if (ScenarioPlan.VARIANT.equals(p.kind)) return WhatIf.apply(resolve(p.baseScenarioId).plan, deltas(planId));
        return WhatIf.apply(planOf(p, dao.activeItems(planId), dao.incomes(planId)), Collections.emptyList());
    }
    /** A base or standalone plan as an immutable what-if value (from rows the caller already has). */
    public static WhatIf.Plan planOf(ScenarioPlan p, List<ScenarioItem> activeItems, List<ScenarioIncome> incomes) {
        List<WhatIf.Item> items = new ArrayList<>();
        for (ScenarioItem i : activeItems)
            if (!i.removed) items.add(new WhatIf.Item(i.itemKey, i.name, i.category, i.frequency, i.customInterval, i.bestMinor, i.realisticMinor, i.worstMinor));
        ScenarioCalculations.Schedule schedule = schedule(p);
        return new WhatIf.Plan(p.currency, schedule.start, schedule.weekdays, schedule.monthlyDays, schedule.dates, items,
                engineIncomes(incomes), Collections.emptyList(), Collections.emptyList());
    }

    public List<WhatIf.Delta> deltas(long variantId) {
        List<WhatIf.Delta> result = new ArrayList<>();
        for (ScenarioDelta row : dao.deltas(variantId)) result.add(toDelta(row));
        return result;
    }
    public static WhatIf.Delta toDelta(ScenarioDelta row) {
        try {
            JSONObject json = new JSONObject(row.payloadJson);
            Map<String, String> values = new LinkedHashMap<>();
            for (Iterator<String> keys = json.keys(); keys.hasNext(); ) { String k = keys.next(); values.put(k, json.getString(k)); }
            return new WhatIf.Delta(WhatIf.Type.valueOf(row.type), row.targetKey, values);
        } catch (JSONException | IllegalArgumentException e) { throw new IllegalArgumentException("A saved what-if change could not be read", e); }
    }

    /**
     * Saves a what-if as a new variant plan: it stores only the changes and always resolves against the base as it
     * is now. The base becomes a BASE plan and is otherwise not touched. Returns the variant's id.
     */
    public long saveAsVariant(long baseId, String name, List<WhatIf.Delta> changes, long expectedRevision) {
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Name the what-if");
        if (changes.isEmpty()) throw new IllegalArgumentException("Add at least one change");
        final long[] id = new long[1];
        db.runInTransaction(() -> {
            ScenarioPlan base = editablePlan(baseId);
            if (ScenarioPlan.VARIANT.equals(base.kind)) throw new IllegalArgumentException("Start what-ifs from the base plan");
            if (dao.latestRevision(baseId) != expectedRevision) throw new IllegalArgumentException("The plan changed; review the what-if again");
            WhatIf.apply(resolve(baseId).plan, changes);   // every change must be valid before anything is written
            if (!ScenarioPlan.BASE.equals(base.kind)) { base.kind = ScenarioPlan.BASE; dao.updatePlan(base); }
            ScenarioPlan variant = new ScenarioPlan();
            variant.name = name.trim(); variant.currency = base.currency; variant.startDate = base.startDate; variant.weekdays = base.weekdays;
            variant.monthlyDays = base.monthlyDays; variant.customDates = base.customDates; variant.bufferMinor = base.bufferMinor;
            variant.kind = ScenarioPlan.VARIANT; variant.baseScenarioId = baseId;
            variant.id = dao.insertPlan(variant);
            for (int n = 0; n < changes.size(); n++) {
                WhatIf.Delta change = changes.get(n);
                ScenarioDelta row = new ScenarioDelta(); row.scenarioId = variant.id; row.position = n; row.type = change.type.name();
                row.targetKey = change.target; row.payloadJson = new JSONObject(change.values).toString();
                dao.insertDelta(row);
            }
            snapshot(variant.id);
            id[0] = variant.id;
        });
        return id[0];
    }

    /**
     * Writes a what-if into the base plan as exactly one new version: changed amounts and schedules, new and removed
     * items, income changes and plan days. The previous version stays in the history. Loans and one-off purchases
     * are not plan items: save those as a variant.
     */
    public void applyToBase(long baseId, List<WhatIf.Delta> changes, long expectedRevision) {
        for (WhatIf.Delta change : changes)
            if (change.type == WhatIf.Type.ADD_LOAN || change.type == WhatIf.Type.ONE_OFF)
                throw new IllegalArgumentException("Loans and one-off purchases are not plan items. Save this what-if as a variant instead.");
        db.runInTransaction(() -> {
            ScenarioPlan base = editablePlan(baseId);
            if (ScenarioPlan.VARIANT.equals(base.kind)) throw new IllegalArgumentException("Apply changes to the base plan");
            if (dao.latestRevision(baseId) != expectedRevision) throw new IllegalArgumentException("The plan changed; review the what-if again");
            WhatIf.Plan result = WhatIf.apply(resolve(baseId).plan, changes).plan;
            Map<String, ScenarioItem> existing = new LinkedHashMap<>();
            for (ScenarioItem i : dao.activeItems(baseId)) existing.put(i.itemKey, i);
            int position = 0;
            for (WhatIf.Item item : result.items) {
                ScenarioItem row = existing.remove(item.key);
                if (row == null) { row = new ScenarioItem(); row.scenarioId = baseId; row.itemKey = item.key; }
                row.name = item.name; row.category = item.category; row.frequency = item.frequency; row.customInterval = item.interval;
                row.bestMinor = item.best; row.realisticMinor = item.realistic; row.worstMinor = item.worst; row.position = position++;
                validateItem(row);
                if (row.id == 0) row.id = dao.insertItem(row); else dao.updateItem(row);
            }
            for (ScenarioItem gone : existing.values()) { gone.removed = true; dao.updateItem(gone); }
            Map<String, ScenarioIncome> incomes = new LinkedHashMap<>();
            for (ScenarioIncome line : dao.incomes(baseId)) incomes.put(line.incomeKey, line);
            position = 0;
            for (ScenarioEngine.IncomeLine line : result.incomes) {
                ScenarioIncome row = incomes.remove(line.key);
                if (row == null) { row = new ScenarioIncome(); row.scenarioId = baseId; row.incomeKey = line.key; }
                row.name = line.name; row.frequency = line.frequency; row.byMonthDay = line.byMonthDay;
                row.minMinor = line.amount(2); row.typicalMinor = line.amount(1); row.maxMinor = line.amount(0); row.position = position++;
                row.updatedAt = System.currentTimeMillis();
                validateIncome(row);
                if (row.id == 0) row.id = dao.insertIncome(row); else dao.updateIncome(row);
            }
            for (ScenarioIncome gone : incomes.values()) dao.deleteIncome(gone);
            base.weekdays = result.weekdays; base.monthlyDays = result.monthlyDays;
            validatePlan(base);
            dao.updatePlan(base);
            snapshot(baseId);   // the one new version
        });
    }

    private ScenarioPlan requiredPlan(long id) {
        ScenarioPlan p = dao.plan(id);
        if (p == null) throw new IllegalArgumentException("Scenario no longer exists");
        return p;
    }
    private ScenarioPlan editablePlan(long id) {
        ScenarioPlan p = requiredPlan(id);
        if (p.archived) throw new IllegalArgumentException("Restore this scenario before making changes");
        return p;
    }
    /** Items and income belong to base and standalone plans; a variant holds only its what-if changes. */
    private ScenarioPlan editableItemsOf(long id) {
        ScenarioPlan p = editablePlan(id);
        if (ScenarioPlan.VARIANT.equals(p.kind)) throw new IllegalArgumentException("This is a what-if: change it through its changes, or edit the base plan");
        return p;
    }
    private void snapshot(long id) {
        try {
            ScenarioPlan p = requiredPlan(id); p.updatedAt = System.currentTimeMillis(); dao.updatePlan(p);
            JSONObject root = new JSONObject(); root.put("plan", encode(p));
            JSONArray items = new JSONArray();
            for (ScenarioItem item : dao.activeItems(id)) items.put(encode(item));
            root.put("items", items);
            JSONArray incomes = new JSONArray();
            for (ScenarioIncome line : dao.incomes(id)) incomes.put(encode(line));
            root.put("incomes", incomes);
            JSONArray deltas = new JSONArray();
            for (ScenarioDelta delta : dao.deltas(id)) deltas.put(encode(delta));
            root.put("deltas", deltas);
            ScenarioRevision revision = new ScenarioRevision(); revision.scenarioId = id; revision.snapshot = root.toString();
            dao.insertRevision(revision);
        } catch (Exception error) { throw new IllegalArgumentException("Unable to preserve estimate history", error); }
    }
    /** A saved revision read back: the plan as it was, its items, income lines and (for a what-if) its changes. */
    public static final class Version {
        public final ScenarioPlan plan;
        public final List<ScenarioItem> items = new ArrayList<>();
        public final List<ScenarioIncome> incomes = new ArrayList<>();
        public final List<WhatIf.Delta> deltas = new ArrayList<>();
        Version(ScenarioPlan plan) { this.plan = plan; }
    }
    /** Reads a revision snapshot (written by snapshot()). Fields missing from older snapshots keep their defaults. */
    public static Version version(String snapshot) {
        try {
            JSONObject root = new JSONObject(snapshot);
            Version v = new Version(decode(root.getJSONObject("plan"), new ScenarioPlan()));
            JSONArray items = root.optJSONArray("items");
            if (items != null) for (int n = 0; n < items.length(); n++) v.items.add(decode(items.getJSONObject(n), new ScenarioItem()));
            JSONArray incomes = root.optJSONArray("incomes");
            if (incomes != null) for (int n = 0; n < incomes.length(); n++) v.incomes.add(decode(incomes.getJSONObject(n), new ScenarioIncome()));
            JSONArray deltas = root.optJSONArray("deltas");
            if (deltas != null) for (int n = 0; n < deltas.length(); n++) v.deltas.add(toDelta(decode(deltas.getJSONObject(n), new ScenarioDelta())));
            return v;
        } catch (Exception error) { throw new IllegalArgumentException("This saved version cannot be read", error); }
    }
    private static <T> T decode(JSONObject json, T into) throws Exception {
        for (Field field : into.getClass().getFields()) {
            if (Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers()) || !json.has(field.getName()) || json.isNull(field.getName())) continue;
            Class<?> t = field.getType();
            String name = field.getName();
            if (t == long.class || t == Long.class) field.set(into, json.getLong(name));
            else if (t == int.class || t == Integer.class) field.set(into, json.getInt(name));
            else if (t == boolean.class || t == Boolean.class) field.set(into, json.getBoolean(name));
            else if (t == String.class) field.set(into, json.getString(name));
        }
        return into;
    }
    /**
     * Brings back an old version without touching the plan: a base or standalone version becomes a new plan
     * (its own items and income); a what-if version becomes a new what-if of the same base. Returns the new id.
     */
    public long restoreAsNew(long revisionId, String name) {
        ScenarioRevision revision = dao.revision(revisionId);
        if (revision == null) throw new IllegalArgumentException("Saved version no longer exists");
        Version v = version(revision.snapshot);
        if (ScenarioPlan.VARIANT.equals(v.plan.kind)) {
            if (v.plan.baseScenarioId == null || dao.plan(v.plan.baseScenarioId) == null) throw new IllegalArgumentException("The base plan of this what-if no longer exists");
            long base = v.plan.baseScenarioId;
            return saveAsVariant(base, name, v.deltas, dao.latestRevision(base));
        }
        ScenarioPlan p = v.plan;
        p.id = 0; p.name = name; p.kind = ScenarioPlan.STANDALONE; p.baseScenarioId = null; p.archived = false;
        for (ScenarioItem i : v.items) i.itemKey = java.util.UUID.randomUUID().toString();
        for (ScenarioIncome i : v.incomes) i.incomeKey = java.util.UUID.randomUUID().toString();
        return create(p, v.items, v.incomes);
    }
    private JSONObject encode(Object value) throws Exception {
        JSONObject json = new JSONObject();
        for (Field field : value.getClass().getFields()) if (!Modifier.isStatic(field.getModifiers())) json.put(field.getName(), field.get(value));
        return json;
    }
}
