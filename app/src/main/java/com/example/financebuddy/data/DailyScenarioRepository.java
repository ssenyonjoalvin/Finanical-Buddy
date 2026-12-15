package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.*;
import org.json.*;
import java.lang.reflect.*;
import java.time.LocalDate;
import java.util.*;

/** Snapshot, outcome, ledger mutation and audit entry commit together or not at all. */
public final class DailyScenarioRepository {
    private final FinanceDatabase db;
    public final DailyScenarioDao dao;
    DailyScenarioRepository(FinanceDatabase db) { this.db = db; dao = db.dailyScenarioDao(); }

    /**
     * Starts (or reopens) the checklist for one date. Only items that actually occur on that date are copied:
     * a monthly rent item is not planned on an ordinary Tuesday, and a Saturday in a Mon–Fri plan is refused
     * with an explanation instead of producing a full working-day list.
     */
    public long start(long scenarioId, String date, String type, long expectedRevision) {
        LocalDate day = LocalDate.parse(date);
        final long[] result = new long[1];
        db.runInTransaction(() -> {
            DailyScenarioSession existing = dao.existing(scenarioId, date);
            if (existing != null) { result[0] = existing.id; return; }
            ScenarioPlan plan = db.scenarioDao().plan(scenarioId);
            if (plan == null || plan.archived) throw new IllegalArgumentException("Choose an active scenario");
            long revisionId = db.scenarioDao().latestRevision(scenarioId);
            if (revisionId != expectedRevision) throw new IllegalArgumentException("Scenario changed; review it before starting the day");
            List<ScenarioItem> all = db.scenarioDao().activeItems(scenarioId);
            if (all.isEmpty()) throw new IllegalArgumentException("Add scenario expenses first");
            ScenarioCalculations.Schedule schedule = ScenarioRepository.schedule(plan);
            List<ScenarioItem> sources = new ArrayList<>();
            for (ScenarioItem source : all)
                if (ScenarioEngine.occursOn(schedule, source.frequency, source.customInterval, day)) sources.add(source);
            if (sources.isEmpty()) throw new IllegalArgumentException(notPlannedMessage(plan, schedule, day));
            ScenarioRevision revision = db.scenarioDao().revision(revisionId);
            DailyScenarioSession session = new DailyScenarioSession();
            session.scenarioId = scenarioId; session.date = date; session.estimateType = type;
            session.scenarioName = plan.name; session.currency = plan.currency; session.sourceRevision = revisionId;
            session.sourceSnapshot = revision.snapshot; session.id = dao.insertSession(session);
            int position = 0;
            for (ScenarioItem source : sources) {
                DailyScenarioItem item = new DailyScenarioItem(); item.sessionId = session.id; item.sourceItemId = source.id;
                item.name = source.name; item.category = source.category; item.notes = source.notes; item.sourceFrequency = source.frequency;
                item.plannedMinor = ScenarioRepository.estimate(source, type); item.originalPlannedMinor = item.plannedMinor;
                item.position = position++; item.id = dao.insertItem(item);
                ActualExpenseRecord record = new ActualExpenseRecord(); record.dailyItemId = item.id; dao.insertRecord(record);
            }
            audit(session.id, null, "START", "", json(session), "Started from scenario snapshot");
            result[0] = session.id;
        });
        return result[0];
    }
    static String notPlannedMessage(ScenarioPlan plan, ScenarioCalculations.Schedule schedule, LocalDate day) {
        String when = day.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()) + " " + day;
        if (day.isBefore(schedule.start)) return plan.name + " starts on " + plan.startDate + ", so nothing is planned for " + when + ".";
        if (!ScenarioEngine.occursOn(schedule, "DAILY", 1, day))
            return when + " is not a planned day in " + plan.name + ". Choose a planned day, or edit the scenario's days.";
        return "None of " + plan.name + "'s expenses fall on " + when + ": its weekly, monthly or one-off items are planned for other days.";
    }
    public void addUnplanned(long sessionId, String name, String category, String notes) {
        requireText(name, "Expense name"); requireText(category, "Category");
        db.runInTransaction(() -> {
            DailyScenarioSession session = session(sessionId);
            if (session.status.equals("CLOSED")) requireText(notes, "Reason for adding an expense to a closed day");
            DailyScenarioItem item = new DailyScenarioItem(); item.sessionId = sessionId;
            item.name = name.trim(); item.category = category.trim(); item.notes = notes.trim(); item.unplanned = true;
            item.position = dao.items(sessionId).size(); item.id = dao.insertItem(item);
            ActualExpenseRecord record = new ActualExpenseRecord(); record.dailyItemId = item.id; record.id = dao.insertRecord(record);
            audit(sessionId, item.id, "ADD_UNPLANNED", "", itemSnapshot(item), notes);
        });
    }
    public void editItem(long itemId, int expectedVersion, String name, String category, long planned, String notes, String reason) {
        requireText(name, "Expense name"); requireText(category, "Category"); requireText(reason, "Reason for changing the daily plan");
        if (planned < 0) throw new IllegalArgumentException("Planned amount must not be negative");
        db.runInTransaction(() -> {
            DailyScenarioItem item = item(itemId);
            if (item.version != expectedVersion) throw new IllegalArgumentException("Daily item changed; reopen its editor");
            if (item.unplanned && planned != 0) throw new IllegalArgumentException("Unplanned expenses keep a zero original plan");
            String before = itemSnapshot(item);
            item.name = name.trim(); item.category = category.trim(); item.plannedMinor = planned; item.notes = notes.trim(); item.version++;
            ActualExpenseRecord record = dao.record(itemId);
            if (Arrays.asList("PAID_AS_PLANNED", "PAID_LESS", "PAID_MORE").contains(record.status)) {
                record.status = record.actualMinor == planned ? "PAID_AS_PLANNED" : record.actualMinor < planned ? "PAID_LESS" : "PAID_MORE";
                record.version++; dao.updateRecord(record);
            }
            dao.updateItem(item);
            audit(item.sessionId, item.id, "EDIT_DAILY_PLAN", before, itemSnapshot(item), reason);
        });
    }
    public void outcome(long itemId, int expectedItemVersion, int expectedRecordVersion, String status,
                        long actual, String custom, String explanation, boolean alternativeTransport,
                        Long existingTransactionId, boolean confirmDistinctPayment) {
        db.runInTransaction(() -> {
            DailyScenarioItem item = item(itemId); DailyScenarioSession session = session(item.sessionId);
            ActualExpenseRecord record = dao.record(itemId);
            if (item.version != expectedItemVersion || record.version != expectedRecordVersion)
                throw new IllegalArgumentException("Outcome changed; reopen the checklist item before confirming");
            DailyReconciliation.validate(item.plannedMinor, actual, status, custom, explanation);
            if (record.version > 0 || session.status.equals("CLOSED")) requireText(explanation, "Reason for correcting this outcome");
            if (alternativeTransport && !status.equals("FREE_OR_AVOIDED") && !status.equals("PAID_LESS")) throw new IllegalArgumentException("Transport savings require Free or avoided, or Paid less");
            if (actual > 0 && LocalDate.parse(session.date).isAfter(LocalDate.now())) throw new IllegalArgumentException("Payments can only be confirmed for today or a past date");
            String before = itemSnapshot(item);
            LedgerTransaction old = record.transactionId == null ? null : db.dao().getTransaction(record.transactionId);
            Long targetId = null; boolean owns = false;
            if (actual > 0) {
                if (existingTransactionId != null) {
                    LedgerTransaction target = db.dao().getTransaction(existingTransactionId);
                    boolean same = Objects.equals(record.transactionId, existingTransactionId);
                    validateLink(session, item, record, target);
                    if (target.amountMinor != actual) {
                        if (!same) throw new IllegalArgumentException("Actual amount must match the existing payment you select");
                        if (target.budgetId != null) {
                            Budget budget = db.dao().getBudget(target.budgetId);
                            if (budget == null || !budget.status.equals("ACTIVE")) throw new IllegalArgumentException("Restore the linked budget before changing its payment");
                        }
                        target.amountMinor = actual; LedgerWriter.updateExpense(db, target, "Daily checklist outcome");
                    }
                    targetId = target.id; owns = same && record.ownsTransaction;
                } else if (old != null && record.ownsTransaction) {
                    old.amountMinor = actual; old.notes = explanation; LedgerWriter.updateExpense(db, old, "Daily checklist outcome");
                    targetId = old.id; owns = true;
                } else {
                    boolean possibleDuplicate = old != null;
                    for (LedgerTransaction t : db.dao().getTransactions()) if (t.date.equals(session.date) && t.currency.equals(session.currency) && t.amountMinor == actual && t.status.equals("POSTED")) possibleDuplicate = true;
                    if (possibleDuplicate && !confirmDistinctPayment)
                        throw new IllegalArgumentException("An existing payment may match. Link it, or confirm that this is a separate additional payment");
                    LedgerTransaction target = new LedgerTransaction(); target.date = session.date; target.currency = session.currency;
                    target.description = item.name; target.amountMinor = actual; target.notes = explanation;
                    target.clientReference = "daily:" + item.id + ":" + UUID.randomUUID();
                    if (session.scenarioId != null) BudgetLinks.tag(db, target, session.scenarioId, item.category);
                    targetId = LedgerWriter.insertExpense(db, target); owns = true;
                }
            } else if (existingTransactionId != null) throw new IllegalArgumentException("Zero or pending outcomes cannot link a monetary transaction");
            Long previousId = record.transactionId; boolean deletePrevious = record.ownsTransaction && previousId != null && !Objects.equals(previousId, targetId);
            record.transactionId = targetId; record.ownsTransaction = owns; record.status = status; record.actualMinor = actual;
            record.explanation = explanation.trim(); record.customOutcome = custom.trim(); record.alternativeTransport = alternativeTransport; record.version++;
            dao.updateRecord(record);
            if (deletePrevious && old != null && "POSTED".equals(old.status)) { // void, not delete: the payment stays in history
                LedgerTransaction voidedBefore = db.dao().getTransaction(old.id);
                old.status = "VOID"; old.voidedAt = System.currentTimeMillis(); old.voidReason = "Daily checklist outcome changed"; old.updatedAt = old.voidedAt;
                db.dao().updateTransaction(old);
                LedgerWriter.audit(db, LedgerWriter.EXPENSES, old.id, "VOID", voidedBefore, old, old.voidReason);
            }
            audit(item.sessionId, item.id, "OUTCOME", before, itemSnapshot(item), explanation);
        });
    }
    public void setClosed(long id, int expectedVersion, boolean closed, String reason) {
        db.runInTransaction(() -> {
            DailyScenarioSession session = session(id);
            if (session.version != expectedVersion) throw new IllegalArgumentException("Session changed; reopen its summary");
            requireText(reason, "Reason for closing or reopening the day");
            String before = json(session); session.status = closed ? "CLOSED" : "OPEN"; session.version++; dao.updateSession(session);
            audit(id, null, closed ? "CLOSE" : "REOPEN", before, json(session), reason);
        });
    }
    private void validateLink(DailyScenarioSession s, DailyScenarioItem i, ActualExpenseRecord r, LedgerTransaction t) {
        if (t == null || !t.status.equals("POSTED") || !t.currency.equals(s.currency) || !t.date.equals(s.date))
            throw new IllegalArgumentException("Choose a posted expense on this date in the same currency");
        ActualExpenseRecord link = dao.linked(t.id);
        if (link != null && link.dailyItemId != i.id) throw new IllegalArgumentException("This payment already belongs to another daily item");
        ScenarioActual legacy = db.scenarioDao().actualForTransaction(t.id);
        if (legacy != null && !Objects.equals(i.sourceItemId, legacy.itemId)) throw new IllegalArgumentException("This payment belongs to a different scenario item");
    }
    private DailyScenarioSession session(long id) { DailyScenarioSession value = dao.session(id); if (value == null) throw new IllegalArgumentException("Daily session no longer exists"); return value; }
    private DailyScenarioItem item(long id) { DailyScenarioItem value = dao.item(id); if (value == null) throw new IllegalArgumentException("Daily item no longer exists"); return value; }
    private static void requireText(String value, String label) { if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(label + " is required"); }
    public static String json(Object value) {
        try {
            JSONObject result = new JSONObject();
            for (Field field : value.getClass().getFields()) if (!Modifier.isStatic(field.getModifiers())) { Object v = field.get(value); result.put(field.getName(), v == null ? JSONObject.NULL : v); }
            return result.toString();
        } catch (Exception e) { throw new IllegalArgumentException("Unable to preserve audit history", e); }
    }
    private String itemSnapshot(DailyScenarioItem item) {
        try {
            JSONObject result = new JSONObject(); result.put("item", new JSONObject(json(item)));
            ActualExpenseRecord record = dao.record(item.id);
            if (record != null) {
                result.put("outcome", new JSONObject(json(record)));
                if (record.transactionId != null) {
                    LedgerTransaction transaction = db.dao().getTransaction(record.transactionId);
                    if (transaction != null) result.put("payment", new JSONObject(json(transaction)));
                }
            }
            return result.toString();
        } catch (Exception e) { throw new IllegalArgumentException("Unable to preserve audit history", e); }
    }
    private void audit(long sessionId, Long itemId, String action, String before, String after, String reason) {
        ExpenseAdjustmentHistory h = new ExpenseAdjustmentHistory(); h.sessionId = sessionId; h.dailyItemId = itemId;
        h.action = action; h.beforeSnapshot = before; h.afterSnapshot = after; h.reason = reason.trim(); dao.insertHistory(h);
    }
}
