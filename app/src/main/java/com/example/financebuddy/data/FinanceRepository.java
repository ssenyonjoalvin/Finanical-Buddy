package com.example.financebuddy.data;

import android.content.Context;
import androidx.room.Room;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.AmortisationEngine;
import com.example.financebuddy.domain.BudgetPeriods;
import java.util.*;
import com.example.financebuddy.domain.RecurrenceEngine;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;
import java.util.Currency;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local-only persistence boundary. Call mutations through execute; LiveData delivers on main. */
public final class FinanceRepository {
    private static volatile FinanceRepository instance;
    public final FinanceDao dao;
    private final FinanceDatabase database;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public FinanceRepository(Context context) {
        database = Room.databaseBuilder(context.getApplicationContext(), FinanceDatabase.class,
                "financebuddy.db").addMigrations(FinanceDatabase.MIGRATION_1_2, FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5, SchemaV6.MIGRATION_5_6, SchemaV7.MIGRATION_6_7, SchemaV8.MIGRATION_7_8, SchemaV9.MIGRATION_8_9, SchemaV10.MIGRATION_9_10).addCallback(SchemaV10.SEED).build();
        dao = database.dao();
    }

    FinanceRepository(FinanceDatabase database) {
        this.database = database;
        this.dao = database.dao();
    }

    public static FinanceRepository getInstance(Context context) {
        if (instance == null) synchronized (FinanceRepository.class) {
            if (instance == null) instance = new FinanceRepository(context);
        }
        return instance;
    }

    /**
     * Test seam: replaces the app-wide repository with an empty in-memory database, so UI tests
     * (and the workers they trigger) never read or change the user's real records.
     * Call before launching any Activity. It also clears MainActivity's own preferences (the chosen
     * currency and period), so a test never starts from what a previous run or a manual session left behind.
     */
    @androidx.annotation.VisibleForTesting
    public static FinanceRepository useInMemoryDatabaseForTesting(Context context) {
        context.getApplicationContext().getSharedPreferences("MainActivity", Context.MODE_PRIVATE).edit().clear().commit();
        synchronized (FinanceRepository.class) {
            instance = new FinanceRepository(Room.inMemoryDatabaseBuilder(context.getApplicationContext(),
                    FinanceDatabase.class).addCallback(SchemaV10.SEED).build());
            return instance;
        }
    }

    public void execute(Runnable action) { executor.execute(action); }
    /**
     * Runs {@code work} on the same single-thread executor as UI writes and waits for its result (R1.12).
     * Background workers use this so a worker run never interleaves with a restore or an edit. Never call from the executor itself.
     */
    public <T> T runSerially(java.util.concurrent.Callable<T> work) {
        try { return executor.submit(work).get(); }
        catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            throw new IllegalStateException(cause);
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("Interrupted", e); }
    }

    /**
     * Saves the user-editable fields of a goal. The balance always comes from the database row read inside
     * this transaction, never from the edit form, so a contribution recorded while the form was open is kept.
     * Status is re-derived because the target may have changed.
     */
    public void updateGoalDetails(SavingsGoal edited) {
        database.runInTransaction(() -> {
            SavingsGoal goal = dao.getGoal(edited.id);
            if (goal == null) throw new IllegalArgumentException("This goal no longer exists");
            if (!goal.currency.equals(edited.currency)) throw new IllegalArgumentException("Create a new goal to change currency");
            goal.name = edited.name;
            goal.targetMinor = edited.targetMinor;
            goal.targetDate = edited.targetDate;
            goal.monthlyContributionMinor = edited.monthlyContributionMinor;
            goal.description = edited.description == null ? "" : edited.description.trim();
            goal.notes = edited.notes == null ? "" : edited.notes.trim();
            requireGoalStatus(edited.status);
            goal.status = edited.status;   // v9: kept as the user set it
            goal.fundAccountId = requireGoalWallet(edited.fundAccountId, goal.currency);
            goal.updatedAt = System.currentTimeMillis();
            dao.updateGoal(goal);
        });
    }

    public static final String GOAL_NOT_STARTED = "NOT_STARTED", GOAL_ACTIVE = "ACTIVE", GOAL_PAUSED = "PAUSED", GOAL_COMPLETED = "COMPLETED";
    static void requireGoalStatus(String status) {
        if (!java.util.Arrays.asList(GOAL_NOT_STARTED, GOAL_ACTIVE, GOAL_PAUSED, GOAL_COMPLETED).contains(status))
            throw new IllegalArgumentException("Unknown goal status");
    }

    // ---- Wish list: ideas only. No balance changes until buyWish records a real expense. ----
    /** Adds an item at the end of the user's order, or changes what the user typed for one. Status and links are never taken from the form. */
    public long saveWish(WishlistItem edited) {
        if (edited.name == null || edited.name.trim().isEmpty()) throw new IllegalArgumentException("Enter a name");
        if (edited.estimatedMinor < 0) throw new IllegalArgumentException("The cost must not be negative");
        validateCurrency(edited.currency);
        return database.runInTransaction(() -> {
            WishlistItem w = edited.id == 0 ? new WishlistItem() : requireWish(edited.id);
            if (w.goalId != null && !w.currency.equals(edited.currency)) throw new IllegalArgumentException("It has a goal in " + w.currency + ", so the currency can't change");
            w.name = edited.name.trim(); w.description = edited.description == null ? "" : edited.description.trim();
            w.estimatedMinor = edited.estimatedMinor; w.currency = edited.currency; w.updatedAt = System.currentTimeMillis();
            if (w.id != 0) { dao.updateWishlistItem(w); return w.id; }
            int last = -1; for (WishlistItem x : dao.getWishlist()) last = Math.max(last, x.position);
            w.position = last + 1; w.addedDate = LocalDate.now().toString();
            return dao.insertWishlistItem(w);
        });
    }
    /** The order of the items still wanted, most wanted first. */
    public void reorderWishes(List<Long> ids) {
        database.runInTransaction(() -> {
            java.util.Set<Long> open = new java.util.HashSet<>();
            for (WishlistItem w : dao.getWishlist()) if (WishlistItem.WANTED.equals(w.status) || WishlistItem.SAVING.equals(w.status)) open.add(w.id);
            if (ids == null || ids.size() != open.size() || !open.equals(new java.util.HashSet<>(ids))) throw new IllegalArgumentException("The wish list changed; try again");
            for (int i = 0; i < ids.size(); i++) { WishlistItem w = requireWish(ids.get(i)); w.position = i; w.updatedAt = System.currentTimeMillis(); dao.updateWishlistItem(w); }
        });
    }
    /** Takes an item off the list. Its goal or expense, if any, stays. */
    public void dropWish(long id) {
        database.runInTransaction(() -> { WishlistItem w = requireWish(id); w.status = WishlistItem.DROPPED; w.updatedAt = System.currentTimeMillis(); dao.updateWishlistItem(w); });
    }
    /** "Start saving": the goal and the link to it are saved together, so there is never one without the other. */
    public long startSavingFor(long id, SavingsGoal goal) {
        return database.runInTransaction(() -> {
            WishlistItem w = requireOpenWish(id);
            if (w.goalId != null) throw new IllegalArgumentException("You are already saving for this");
            w.goalId = createGoal(goal); w.status = WishlistItem.SAVING; w.updatedAt = System.currentTimeMillis();
            w.currency = goal.currency; dao.updateWishlistItem(w);
            return w.goalId;
        });
    }
    /** "Bought it": the expense and the bought mark are saved together. If the expense is refused, the item stays wanted. */
    public long buyWish(long id, LedgerTransaction expense) {
        return database.runInTransaction(() -> {
            WishlistItem w = requireOpenWish(id);
            w.transactionId = saveTransaction(expense);
            w.status = WishlistItem.PURCHASED; w.purchasedDate = expense.date; w.updatedAt = System.currentTimeMillis();
            dao.updateWishlistItem(w);
            return w.transactionId;
        });
    }
    private WishlistItem requireWish(long id) {
        WishlistItem w = dao.getWishlistItem(id);
        if (w == null) throw new IllegalArgumentException("This item no longer exists");
        return w;
    }
    private WishlistItem requireOpenWish(long id) {
        WishlistItem w = requireWish(id);
        if (WishlistItem.PURCHASED.equals(w.status)) throw new IllegalArgumentException("You already bought this");
        if (WishlistItem.DROPPED.equals(w.status)) throw new IllegalArgumentException("This item was removed");
        return w;
    }
    /** The purchase was voided, so the item wasn't bought after all: back on the list. */
    private void unbuyWish(long expenseId) {
        for (WishlistItem w : dao.getWishlist()) {
            if (w.transactionId == null || w.transactionId != expenseId) continue;
            w.transactionId = null; w.purchasedDate = ""; w.updatedAt = System.currentTimeMillis();
            if (WishlistItem.PURCHASED.equals(w.status)) w.status = w.goalId == null ? WishlistItem.WANTED : WishlistItem.SAVING;
            dao.updateWishlistItem(w);
        }
    }

    /** v9: the user sets a goal's status (not started, active, paused, completed); nothing changes it behind their back. */
    public void setGoalStatus(long goalId, String status) {
        requireGoalStatus(status);
        database.runInTransaction(() -> {
            SavingsGoal goal = dao.getGoal(goalId);
            if (goal == null) throw new IllegalArgumentException("This goal no longer exists");
            SavingsGoal before = copyGoal(goal);
            goal.status = status;
            goal.updatedAt = System.currentTimeMillis();
            dao.updateGoal(goal);
            LedgerWriter.audit(database, "savings_goals", goalId, "STATUS", before, goal, "");
        });
    }
    /** P1.3: the user's order of goals; the first is the top priority. Every goal must be listed once. */
    public void reorderGoals(List<Long> ids) {
        database.runInTransaction(() -> {
            List<SavingsGoal> all = dao.getGoals();
            if (ids == null || ids.size() != all.size() || new java.util.HashSet<>(ids).size() != ids.size())
                throw new IllegalArgumentException("The goal list changed; try again");
            for (int i = 0; i < ids.size(); i++) {
                SavingsGoal g = dao.getGoal(ids.get(i));
                if (g == null) throw new IllegalArgumentException("The goal list changed; try again");
                if (g.position == i && g.priority == i + 1) continue;
                g.position = i;
                g.priority = i + 1;   // kept in step for the planners that still read it
                g.updatedAt = System.currentTimeMillis();
                dao.updateGoal(g);
            }
            LedgerWriter.audit(database, "savings_goals", 0, "REORDER", null, null, ids.toString());
        });
    }
    /** P1.3: a goal's default wallet for savings: null (ask each time) or an active wallet in the goal's currency. */
    private Long requireGoalWallet(Long accountId, String currency) {
        if (accountId == null) return null;
        Account a = dao.getAccount(accountId);
        if (a == null || !"ACTIVE".equals(a.status) || !a.currency.equals(currency)) throw new IllegalArgumentException("Choose an active wallet in " + currency);
        return accountId;
    }
    private static SavingsGoal copyGoal(SavingsGoal g) { SavingsGoal c = new SavingsGoal(); c.id = g.id; c.name = g.name; c.status = g.status; c.currentMinor = g.currentMinor; return c; }

    /**
     * v9 full settlement: the user confirms a debt is fully paid. Allowed only when nothing is outstanding; the debt
     * then moves to the completed list with the date it was confirmed.
     */
    public void confirmDebtPaid(long debtId) {
        database.runInTransaction(() -> {
            Debt debt = dao.getDebt(debtId);
            if (debt == null) throw new IllegalArgumentException("This debt no longer exists");
            if (debt.outstandingMinor != 0) throw new IllegalArgumentException("This debt still has a balance; record the rest of the repayment first");
            if ("COMPLETED".equals(debt.status)) return;
            debt.status = "COMPLETED";
            debt.completedAt = System.currentTimeMillis();
            debt.updatedAt = debt.completedAt;
            dao.updateDebt(debt);
            LedgerWriter.audit(database, "debts", debtId, "COMPLETE", null, null, "Confirmed fully paid");
        });
    }

    /** P1.2: one decision on the Allocate screen. PAY_DEBT moves money out of the wallet; RESERVE earmarks it there. */
    public static final class Allocation {
        public static final String PAY_DEBT = "PAY_DEBT", RESERVE = "RESERVE";
        public final String kind, purpose, label;
        public final long accountId, amountMinor;
        public final Long goalId, debtId;
        /** Goals: the savings wallet the money is moved into; the paying wallet itself when it only gets reserved there. */
        public final long intoId;
        public Allocation(String kind, String purpose, long accountId, long amountMinor, Long goalId, Long debtId, String label) {
            this.kind = kind; this.purpose = purpose; this.accountId = accountId; this.amountMinor = amountMinor;
            this.goalId = goalId; this.debtId = debtId; this.label = label == null ? "" : label.trim(); this.intoId = accountId;
        }
        private Allocation(long fromId, long intoId, long amountMinor, long goalId) {
            kind = RESERVE; purpose = Reservation.GOAL; accountId = fromId; this.intoId = intoId; this.amountMinor = amountMinor; this.goalId = goalId; debtId = null; label = "";
        }
        public static Allocation forGoal(long fromId, long intoId, long amount, long goalId) { return new Allocation(fromId, intoId, amount, goalId); }
        public static Allocation payDebt(long accountId, long amount, long debtId) { return new Allocation(PAY_DEBT, Reservation.DEBT, accountId, amount, null, debtId, ""); }
        public static Allocation forGoal(long accountId, long amount, long goalId) { return new Allocation(RESERVE, Reservation.GOAL, accountId, amount, goalId, null, ""); }
        public static Allocation reserve(String purpose, long accountId, long amount, Long debtId, String label) { return new Allocation(RESERVE, purpose, accountId, amount, null, debtId, label); }
    }

    /**
     * P1.2: the user's decisions for new (or already free) money, saved together or not at all. Each wallet must have
     * enough free money (balance less what is already reserved) for everything taken from or reserved in it.
     * Nothing is decided for the user: only the given decisions are written.
     * @param incomeId the income that prompted the decisions (reservations are linked to it), or null
     */
    public void allocate(Long incomeId, String date, List<Allocation> parts) {
        validateDate(date);
        if (parts == null || parts.isEmpty()) throw new IllegalArgumentException("Choose at least one thing to do with the money");
        database.runInTransaction(() -> {
            Income income = incomeId == null ? null : dao.getIncome(incomeId);
            if (incomeId != null && income == null) throw new IllegalArgumentException("That income no longer exists");
            Map<Long, Long> balances = WalletMath.balances(dao.getAccounts(), dao.getIncome(), dao.getTransactions(), dao.getDebtPayments(), dao.getTransfers());
            Map<Long, Long> reserved = WalletMath.reserved(dao.getReservations());
            Map<Long, Long> needed = new java.util.LinkedHashMap<>();
            for (Allocation a : parts) {
                if (a.amountMinor <= 0) throw new IllegalArgumentException("Amounts must be positive");
                Account wallet = dao.getAccount(a.accountId);
                if (wallet == null || !"ACTIVE".equals(wallet.status)) throw new IllegalArgumentException("Choose an active wallet");
                if (income != null && !income.currency.equals(wallet.currency)) throw new IllegalArgumentException("Wallets must be in " + income.currency);
                if (Allocation.PAY_DEBT.equals(a.kind) || Reservation.DEBT.equals(a.purpose)) {
                    Debt debt = a.debtId == null ? null : dao.getDebt(a.debtId);
                    if (debt == null || !debt.currency.equals(wallet.currency)) throw new IllegalArgumentException("Choose a debt in " + wallet.currency);
                }
                if (Reservation.GOAL.equals(a.purpose)) {
                    SavingsGoal goal = a.goalId == null ? null : dao.getGoal(a.goalId);
                    if (goal == null || !goal.currency.equals(wallet.currency)) throw new IllegalArgumentException("Choose a goal in " + wallet.currency);
                    Account into = dao.getAccount(a.intoId);
                    if (into == null || !"ACTIVE".equals(into.status) || !into.currency.equals(wallet.currency)) throw new IllegalArgumentException("Choose an active savings wallet in " + wallet.currency);
                }
                if ((Reservation.BILL.equals(a.purpose) || Reservation.OTHER.equals(a.purpose)) && a.label.isEmpty())
                    throw new IllegalArgumentException("Name what the money is for");
            }
            // Extra beyond a goal's target runs on to the next goals; what no goal needs is not reserved at all.
            List<com.example.financebuddy.domain.GoalWaterfall.Request> forGoals = new ArrayList<>();
            for (Allocation a : parts) {
                if (Reservation.GOAL.equals(a.purpose)) forGoals.add(new com.example.financebuddy.domain.GoalWaterfall.Request(a.goalId, a.accountId, a.intoId, a.amountMinor));
                else needed.put(a.accountId, Math.addExact(needed.getOrDefault(a.accountId, 0L), a.amountMinor));
            }
            com.example.financebuddy.domain.GoalWaterfall.Split split = com.example.financebuddy.domain.GoalWaterfall.split(forGoals, waterfallGoals(dao.getGoals()));
            for (com.example.financebuddy.domain.GoalWaterfall.Part p : split.parts) needed.put(p.from, Math.addExact(needed.getOrDefault(p.from, 0L), p.amount));
            if (needed.isEmpty()) throw new IllegalArgumentException(ALL_GOALS_FULL);
            for (Map.Entry<Long, Long> e : needed.entrySet()) {
                long free = WalletMath.free(balances.getOrDefault(e.getKey(), 0L), reserved.getOrDefault(e.getKey(), 0L));
                if (e.getValue() > free) {
                    Account w = dao.getAccount(e.getKey());
                    throw new IllegalArgumentException("Only " + com.example.financebuddy.domain.FinanceMath.formatMoney(free, w.currency) + " is free in " + w.name);
                }
            }
            Map<String, List<com.example.financebuddy.domain.GoalWaterfall.Part>> moves = new java.util.LinkedHashMap<>();   // one transfer per pair of wallets
            for (com.example.financebuddy.domain.GoalWaterfall.Part p : split.parts) moves.computeIfAbsent(p.from + ">" + p.wallet, k -> new ArrayList<>()).add(p);
            for (List<com.example.financebuddy.domain.GoalWaterfall.Part> move : moves.values())
                saveParts(move, 0, date, income == null ? "" : "From " + income.source, java.util.UUID.randomUUID().toString(), incomeId);
            for (Allocation a : parts) {
                String ref = java.util.UUID.randomUUID().toString();
                if (Allocation.PAY_DEBT.equals(a.kind)) {
                    recordDebtPayment(a.debtId, a.amountMinor, date, income == null ? "" : "From " + income.source, ref, a.accountId);
                } else if (!Reservation.GOAL.equals(a.purpose)) {
                    Account wallet = dao.getAccount(a.accountId);
                    Reservation r = new Reservation();
                    r.clientReference = ref;
                    r.accountId = a.accountId;
                    r.currency = wallet.currency;
                    r.amountMinor = a.amountMinor;
                    r.date = date;
                    r.purpose = a.purpose;
                    r.debtId = a.debtId;
                    r.label = a.label.isEmpty() && a.debtId != null ? dao.getDebt(a.debtId).creditor : a.label;
                    r.incomeId = incomeId;
                    dao.insertReservation(r);
                }
            }
        });
    }

    /** P1.2: gives back money set aside for a bill, a debt or another purpose (voided, kept as history). Goal money is released from its goal. */
    public void releaseReservation(long reservationId, String reason) {
        database.runInTransaction(() -> {
            Reservation r = dao.getReservation(reservationId);
            if (r == null || !Reservation.ACTIVE.equals(r.status)) throw new IllegalArgumentException("That reservation is no longer active");
            if (Reservation.GOAL.equals(r.purpose)) throw new IllegalArgumentException("Withdraw goal money from the goal itself");
            r.status = Reservation.VOID;
            r.voidReason = reason == null || reason.trim().isEmpty() ? "Released" : reason.trim();
            r.updatedAt = System.currentTimeMillis();
            dao.updateReservation(r);
        });
    }

    /** Same rule for debts: outstandingMinor and status are owned by the repayment history, not the form. */
    public void updateDebtDetails(Debt edited) {
        database.runInTransaction(() -> {
            Debt debt = dao.getDebt(edited.id);
            if (debt == null) throw new IllegalArgumentException("This debt no longer exists");
            if (!debt.currency.equals(edited.currency) || debt.originalMinor != edited.originalMinor)
                throw new IllegalArgumentException("Original debt and currency cannot change after registration");
            debt.creditor = edited.creditor;
            debt.interestRateBasisPoints = edited.interestRateBasisPoints;
            debt.minimumPaymentMinor = edited.minimumPaymentMinor;
            debt.deadline = edited.deadline;
            debt.priority = edited.priority;
            debt.frequency = edited.frequency;
            debt.description = edited.description == null ? "" : edited.description.trim();
            if (edited.borrowedDate != null && !edited.borrowedDate.isEmpty()) validateDate(edited.borrowedDate);
            debt.borrowedDate = edited.borrowedDate == null ? "" : edited.borrowedDate;
            debt.updatedAt = System.currentTimeMillis();
            dao.updateDebt(debt);
        });
    }

    /** Number of goals and debts whose cached balance no longer matches their history (0 when consistent). */
    public int countBalanceMismatches() {
        return dao.goalsWithBalanceMismatch().size() + dao.debtsWithBalanceMismatch().size();
    }

    /**
     * Deletes a category only if no expense or schedule uses it. Deleting a used category would set their
     * categoryId to NULL (ON DELETE SET NULL) and silently change past reports, so it is refused.
     */
    public void deleteUnusedCategory(long categoryId) {
        database.runInTransaction(() -> {
            BudgetCategory category = dao.getCategory(categoryId);
            if (category == null) return;
            int used = dao.countCategoryUsage(categoryId);
            if (used > 0) throw new IllegalArgumentException("\u201c" + category.name + "\u201d is used by " + used
                    + " expense or schedule record(s), so deleting it would change your history. Set its limit to zero instead.");
            dao.deleteCategory(category);
        });
    }
    public ScenarioRepository scenarios() { return new ScenarioRepository(database); }
    public DailyScenarioRepository dailyScenarios() { return new DailyScenarioRepository(database); }

    /** Status of a schedule that stopped because it can no longer post (e.g. its budget ended). */
    public static final String NEEDS_ATTENTION = "NEEDS_ATTENTION";
    /** Status of a schedule with old missed entries that the user must review before they are recorded. */
    public static final String CATCH_UP = "CATCH_UP";
    /** Entries due longer ago than this are never posted silently (long absence, or an old backup restored). */
    public static final int CATCH_UP_DAYS = 31;

    /**
     * Materialize each due occurrence and advance its schedule in the same transaction.
     * Dates come from the schedule's anchor (see RecurrenceEngine), so month-end schedules never drift.
     * A schedule that cannot post is marked NEEDS_ATTENTION (never silently disabled); one with entries due
     * more than CATCH_UP_DAYS ago is marked CATCH_UP and waits for the user. A failure in one schedule does
     * not stop the others.
     *
     * @return names of schedules that newly need the user's attention, for a notification
     */
    public java.util.List<String> processRecurring(LocalDate today) {
        java.util.List<String> attention = new java.util.ArrayList<>();
        for (RecurringTransaction item : dao.getRecurringTransactions()) {
            if (!item.enabled || !"ACTIVE".equals(item.status)) continue;
            if (processSchedule(item.id, today, false) != Outcome.POSTED) attention.add(item.name);
        }
        return attention;
    }

    /** User approved recording every missed entry of a CATCH_UP schedule (after seeing the count and total). */
    public void postMissedEntries(long scheduleId, LocalDate today) {
        RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
        if (schedule == null || !CATCH_UP.equals(schedule.status)) return;
        Outcome outcome;
        int passes = 0;
        do outcome = processSchedule(scheduleId, today, true);
        while (outcome == Outcome.MORE_DUE && ++passes < 100);   // 366 per transaction keeps each pass short
        if (outcome == Outcome.NEEDS_ATTENTION || outcome == Outcome.FAILED)
            throw new IllegalArgumentException("Some entries could not be recorded. Edit the schedule and try again.");
    }

    /** User chose not to record missed entries: jump to the first occurrence from today, posting nothing. */
    public void skipMissedEntries(long scheduleId, LocalDate today) {
        database.runInTransaction(() -> {
            RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
            if (schedule == null || !CATCH_UP.equals(schedule.status)) return;
            LocalDate anchor = RecurrenceEngine.anchorOrDefault(schedule.anchorDate, LocalDate.parse(schedule.nextDate));
            schedule.anchorDate = anchor.toString();
            schedule.nextDate = RecurrenceEngine.nextOnOrAfter(anchor, schedule.frequency, today).toString();
            schedule.status = "ACTIVE";
            schedule.updatedAt = System.currentTimeMillis();
            dao.updateRecurringTransaction(schedule);
        });
    }

    private enum Outcome { POSTED, MORE_DUE, CATCH_UP, NEEDS_ATTENTION, FAILED }

    private Outcome processSchedule(long scheduleId, LocalDate today, boolean approvedCatchUp) {
        Outcome[] outcome = {Outcome.POSTED};
        try {
            database.runInTransaction(() -> {
                RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
                if (schedule == null || !schedule.enabled) return;
                LocalDate due = LocalDate.parse(schedule.nextDate);
                LocalDate anchor = RecurrenceEngine.anchorOrDefault(schedule.anchorDate, due);
                schedule.anchorDate = anchor.toString();
                if (!approvedCatchUp && due.isBefore(today.minusDays(CATCH_UP_DAYS))) {
                    schedule.status = CATCH_UP;
                    outcome[0] = Outcome.CATCH_UP;
                }
                int processed = 0;
                while (outcome[0] == Outcome.POSTED && !due.isAfter(today)) {
                    if (processed++ == 366) { outcome[0] = Outcome.MORE_DUE; break; }
                    Budget budget = schedule.budgetId == null ? null : dao.getBudget(schedule.budgetId);
                    if (budget != null && (!"ACTIVE".equals(budget.status)
                            || !BudgetPeriodPlans.covers(budget, due.toString())
                            || !budget.currency.equals(schedule.currency))) {
                        schedule.enabled = false;
                        schedule.status = NEEDS_ATTENTION;
                        outcome[0] = Outcome.NEEDS_ATTENTION;
                        break;
                    }
                    String reference = "recurring:" + schedule.id + ":" + due;
                    if ("INCOME".equals(schedule.type)) {
                        Income income = new Income();
                        income.clientReference = reference;
                        income.budgetId = schedule.budgetId;
                        income.amountMinor = schedule.amountMinor;
                        income.currency = schedule.currency;
                        income.source = schedule.name;
                        income.date = due.toString();
                        income.frequency = schedule.frequency;
                        income.accountId = schedule.accountId;
                        if (dao.getIncomeByReference(reference) == null) saveIncome(income);
                    } else if ("EXPENSE".equals(schedule.type)) {
                        LedgerTransaction expense = new LedgerTransaction();
                        expense.clientReference = reference;
                        expense.budgetId = schedule.budgetId;
                        expense.categoryId = schedule.categoryId; expense.globalCategoryId = schedule.globalCategoryId;
                        expense.amountMinor = schedule.amountMinor;
                        expense.currency = schedule.currency;
                        expense.description = schedule.name;
                        expense.date = due.toString();
                        expense.recurring = true;
                        expense.accountId = schedule.accountId;
                        if (dao.getTransactionByReference(reference) == null) saveTransaction(expense);
                    } else throw new IllegalArgumentException("Unknown recurring entry type");
                    due = RecurrenceEngine.nextAfter(anchor, schedule.frequency, due);
                }
                if (approvedCatchUp && outcome[0] == Outcome.POSTED) schedule.status = "ACTIVE";
                schedule.nextDate = due.toString();
                schedule.updatedAt = System.currentTimeMillis();
                dao.updateRecurringTransaction(schedule);
            });
        } catch (RuntimeException error) {
            // The failed schedule's transaction rolled back; flag it and carry on with the rest.
            markNeedsAttention(scheduleId);
            return Outcome.FAILED;
        }
        // MORE_DUE only arises for approved catch-up; automatic runs stay within CATCH_UP_DAYS (< 366 entries).
        return outcome[0];
    }

    private void markNeedsAttention(long scheduleId) {
        database.runInTransaction(() -> {
            RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
            if (schedule == null) return;
            schedule.enabled = false;
            schedule.status = NEEDS_ATTENTION;
            schedule.updatedAt = System.currentTimeMillis();
            dao.updateRecurringTransaction(schedule);
        });
    }


    public String exportBackup() { return FinanceBackup.exportData(database); }

    /** Caller must obtain explicit user confirmation before replacing all local records. */
    public void restoreBackup(String json) { FinanceBackup.restoreData(database, json); }

    public long saveIncome(Income income) {
        validateDate(income.date);
        validateCurrency(income.currency);
        if (income.amountMinor <= 0) throw new IllegalArgumentException("Income must be positive");
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            validateBudgetRecord(income.budgetId, income.currency, income.date);
            income.updatedAt = System.currentTimeMillis();
            if (income.id == 0) id[0] = LedgerWriter.insertIncome(database, income);
            else {
                LedgerWriter.updateIncome(database, income, "Edited");
                id[0] = income.id;
            }
        });
        return id[0];
    }

    /** Persist all parts of a single received income as one indivisible allocation. */
    public void saveIncomeAllocations(java.util.List<Income> allocations) {
        if (allocations == null || allocations.isEmpty())
            throw new IllegalArgumentException("Allocate income to at least one budget");
        Income first = allocations.get(0);
        if (first == null) throw new IllegalArgumentException("Income allocation is missing");
        java.util.Set<Long> budgets = new java.util.HashSet<>();
        long total = 0;
        for (Income part : allocations) {
            if (part == null || part.id != 0) throw new IllegalArgumentException("Only new income can be allocated");
            if (!java.util.Objects.equals(first.currency, part.currency)
                    || !java.util.Objects.equals(first.date, part.date)
                    || !java.util.Objects.equals(first.source, part.source)
                    || !java.util.Objects.equals(first.frequency, part.frequency))
                throw new IllegalArgumentException("Allocations must share income source, date, frequency and currency");
            if (!budgets.add(part.budgetId)) throw new IllegalArgumentException("Each budget can receive only one allocation");
            if (part.amountMinor <= 0) throw new IllegalArgumentException("Income allocations must be positive");
            total = Math.addExact(total, part.amountMinor);
        }
        database.runInTransaction(() -> {
            for (Income part : allocations) saveIncome(part);
        });
    }

    public long saveTransaction(LedgerTransaction expense) {
        validateDate(expense.date);
        validateCurrency(expense.currency);
        if (expense.amountMinor <= 0) throw new IllegalArgumentException("Expense must be positive");
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            if (expense.id != 0 && database.dailyScenarioDao().linked(expense.id) != null)
                throw new IllegalArgumentException("Correct this expense in its daily checklist so the outcome and audit history stay consistent");
            validateBudgetRecord(expense.budgetId, expense.currency, expense.date);
            if (expense.categoryId != null) {
                BudgetCategory category = dao.getCategory(expense.categoryId);
                if (category == null || expense.budgetId == null || category.budgetId != expense.budgetId)
                    throw new IllegalArgumentException("Choose a category from this budget");
            }
            if (expense.id == 0) id[0] = LedgerWriter.insertExpense(database, expense);
            else {
                if (dao.getTransaction(expense.id) == null) throw new IllegalArgumentException("Expense no longer exists");
                if (dao.getTransferByFee(expense.id) != null) throw new IllegalArgumentException("This is a transfer fee. Void the transfer instead");
                ScenarioActual linked = database.scenarioDao().actualForTransaction(expense.id);
                if (linked != null) {
                    ScenarioItem item = database.scenarioDao().item(linked.itemId);
                    ScenarioPlan plan = database.scenarioDao().plan(item.scenarioId);
                    if (!plan.currency.equals(expense.currency)) throw new IllegalArgumentException("An expense recorded from a plan must keep its original currency");
                }
                LedgerWriter.updateExpense(database, expense, "Edited");
                id[0] = expense.id;
            }
        });
        return id[0];
    }
    /** One statement line the user chose to import, with the budget and category they picked (both optional). */
    public static final class ImportRow {
        public final com.example.financebuddy.domain.StatementImport.Line line;
        /** categoryId is the budget's limit line; globalCategoryId the app-wide category, with or without a budget. */
        public final Long budgetId, categoryId, globalCategoryId;
        public ImportRow(com.example.financebuddy.domain.StatementImport.Line line, Long budgetId, Long categoryId) { this(line, budgetId, categoryId, null); }
        public ImportRow(com.example.financebuddy.domain.StatementImport.Line line, Long budgetId, Long categoryId, Long globalCategoryId) {
            this.line = line; this.budgetId = budgetId; this.categoryId = categoryId; this.globalCategoryId = globalCategoryId;
        }
    }

    /**
     * Phase 5: saves chosen statement lines into a wallet as expenses (money out) and income (money in), in one
     * transaction: if any line is refused (a closed period, a category from another budget…) nothing is saved.
     * Lines whose key is already stored are skipped, so importing the same file twice adds nothing.
     * Every record goes through the normal save checks and audit. Returns how many were saved.
     */
    public int importStatement(long walletId, java.util.List<ImportRow> rows) {
        if (rows == null || rows.isEmpty()) throw new IllegalArgumentException("Choose at least one line to import");
        final int[] saved = new int[1];
        database.runInTransaction(() -> {
            Account wallet = dao.getAccount(walletId);
            if (wallet == null) throw new IllegalArgumentException("Choose the wallet the statement is for");
            if (!"ACTIVE".equals(wallet.status)) throw new IllegalArgumentException("That wallet is archived");
            java.util.Set<String> used = new java.util.HashSet<>(dao.importKeys());
            for (ImportRow row : rows) {
                com.example.financebuddy.domain.StatementImport.Line l = row.line;
                String key = com.example.financebuddy.domain.StatementImport.storedKey(walletId, l.key);
                if (!used.add(key)) continue;
                String note = "Imported from statement" + (l.reference.isEmpty() ? "" : " · ref " + l.reference);
                if (l.moneyIn) {
                    if (row.categoryId != null || row.globalCategoryId != null) throw new IllegalArgumentException("Money in has no spending category");
                    Income in = new Income();
                    in.amountMinor = l.amount; in.currency = wallet.currency; in.date = l.date.toString();
                    in.source = l.description.isEmpty() ? "Imported income" : l.description;
                    in.notes = note; in.budgetId = row.budgetId; in.accountId = walletId; in.importKey = key;
                    saveIncome(in);
                } else {
                    LedgerTransaction out = new LedgerTransaction();
                    out.amountMinor = l.amount; out.currency = wallet.currency; out.date = l.date.toString();
                    out.description = l.description.isEmpty() ? "Imported expense" : l.description;
                    out.notes = note; out.budgetId = row.budgetId; out.categoryId = row.categoryId; out.globalCategoryId = row.globalCategoryId;
                    out.accountId = walletId; out.importKey = key;
                    saveTransaction(out);
                }
                saved[0]++;
            }
        });
        return saved[0];
    }

    /**
     * Void instead of delete: the expense stays in history with its reason and leaves every total. Expenses
     * owned by a daily checklist or a transfer are corrected there, so their links stay consistent.
     */
    public void voidTransaction(long id, String reason) {
        String why = requireReason(reason);
        database.runInTransaction(() -> {
            LedgerTransaction expense = dao.getTransaction(id);
            if (expense == null) throw new IllegalArgumentException("Expense no longer exists");
            if ("VOID".equals(expense.status)) return;
            if (database.dailyScenarioDao().linked(id) != null)
                throw new IllegalArgumentException("Correct or reset this expense in its daily checklist instead");
            if (dao.getTransferByFee(id) != null) throw new IllegalArgumentException("This is a transfer fee. Void the transfer instead");
            LedgerTransaction before = dao.getTransaction(id);
            markVoid(expense, why);
            dao.updateTransaction(expense);
            LedgerWriter.audit(database, LedgerWriter.EXPENSES, id, "VOID", before, expense, why);
            unbuyWish(id);
        });
    }

    public void voidIncome(long id, String reason) {
        String why = requireReason(reason);
        database.runInTransaction(() -> {
            Income income = dao.getIncome(id);
            if (income == null) throw new IllegalArgumentException("Income no longer exists");
            if ("VOID".equals(income.status)) return;
            Income before = dao.getIncome(id);
            income.status = "VOID"; income.voidedAt = System.currentTimeMillis(); income.voidReason = why; income.updatedAt = income.voidedAt;
            dao.updateIncome(income);
            LedgerWriter.audit(database, LedgerWriter.INCOME, id, "VOID", before, income, why);
        });
    }

    private static void markVoid(LedgerTransaction t, String reason) {
        t.status = "VOID"; t.voidedAt = System.currentTimeMillis(); t.voidReason = reason; t.updatedAt = t.voidedAt;
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.trim().isEmpty()) throw new IllegalArgumentException("Give a reason, for example \"entered twice\"");
        return reason.trim();
    }

    // ---- Wallets, transfers, fee bands, income sources (v5) ------------------------------------------

    public long saveAccount(Account account) {
        if (account.name == null || account.name.trim().isEmpty()) throw new IllegalArgumentException("Wallet name is required");
        validateCurrency(account.currency);
        validateDate(account.openingDate);
        if (!java.util.Arrays.asList(Account.CASH, Account.MOBILE_MONEY, Account.BANK, Account.SACCO, Account.OTHER, Account.SAVINGS).contains(account.type))
            throw new IllegalArgumentException("Choose a wallet type");
        account.name = account.name.trim();
        account.provider = account.provider == null ? "" : account.provider.trim();
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            Account sameName = dao.getAccountByName(account.name, account.currency);
            if (sameName != null && sameName.id != account.id) throw new IllegalArgumentException("You already have a " + account.currency + " wallet called " + account.name);
            account.updatedAt = System.currentTimeMillis();
            if (account.id == 0) { id[0] = dao.insertAccount(account); return; }
            Account before = dao.getAccount(account.id);
            if (before == null) throw new IllegalArgumentException("Wallet no longer exists");
            if (!before.currency.equals(account.currency)) throw new IllegalArgumentException("A wallet's currency cannot change");
            account.status = before.status; account.clientReference = before.clientReference; account.createdAt = before.createdAt;
            dao.updateAccount(account);
            LedgerWriter.audit(database, LedgerWriter.ACCOUNTS, account.id, "UPDATE", before, account, "Edited");
            id[0] = account.id;
        });
        return id[0];
    }

    /** A wallet with history is archived (kept, takes no new entries); an unused one is deleted. */
    public void archiveOrDeleteAccount(long accountId) {
        database.runInTransaction(() -> {
            Account account = dao.getAccount(accountId);
            if (account == null) return;
            if (dao.countAccountUsage(accountId) == 0) { dao.deleteAccount(account); return; }
            Account before = dao.getAccount(accountId);
            account.status = "ARCHIVED"; account.updatedAt = System.currentTimeMillis();
            dao.updateAccount(account);
            LedgerWriter.audit(database, LedgerWriter.ACCOUNTS, accountId, "ARCHIVE", before, account, "Archived by user");
        });
    }

    public void restoreAccount(long accountId) {
        database.runInTransaction(() -> {
            Account account = dao.getAccount(accountId);
            if (account == null || "ACTIVE".equals(account.status)) return;
            Account before = dao.getAccount(accountId);
            account.status = "ACTIVE"; account.updatedAt = System.currentTimeMillis();
            dao.updateAccount(account);
            LedgerWriter.audit(database, LedgerWriter.ACCOUNTS, accountId, "RESTORE", before, account, "Restored by user");
        });
    }

    /**
     * Moves money between two of the user's wallets. The transfer is neither income nor expense; a fee is a
     * separate expense from the sending wallet. Transfer and fee commit together or not at all, and the same
     * reference can never record twice.
     */
    public long recordTransfer(long fromAccountId, long toAccountId, long amountMinor, long feeMinor, String date, String notes, String clientReference) {
        validateDate(date);
        if (fromAccountId == toAccountId) throw new IllegalArgumentException("Choose two different wallets");
        if (amountMinor <= 0) throw new IllegalArgumentException("Transfer amount must be positive");
        if (feeMinor < 0) throw new IllegalArgumentException("Fee must not be negative");
        if (clientReference == null || clientReference.trim().isEmpty()) throw new IllegalArgumentException("Financial event reference is required");
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            Transfer existing = dao.getTransferByReference(clientReference);
            if (existing != null) { id[0] = existing.id; return; }
            Account from = dao.getAccount(fromAccountId), to = dao.getAccount(toAccountId);
            if (from == null || to == null) throw new IllegalArgumentException("Wallet no longer exists");
            if (!"ACTIVE".equals(from.status) || !"ACTIVE".equals(to.status)) throw new IllegalArgumentException("Restore archived wallets before moving money");
            if (!from.currency.equals(to.currency)) throw new IllegalArgumentException("Both wallets must use the same currency");
            Transfer transfer = new Transfer();
            transfer.clientReference = clientReference; transfer.fromAccountId = fromAccountId; transfer.toAccountId = toAccountId;
            transfer.amountMinor = amountMinor; transfer.feeMinor = feeMinor; transfer.currency = from.currency; transfer.date = date;
            transfer.notes = notes == null ? "" : notes.trim();
            if (feeMinor > 0) {
                LedgerTransaction fee = new LedgerTransaction();
                fee.clientReference = "transfer-fee:" + clientReference; fee.accountId = fromAccountId; fee.amountMinor = feeMinor;
                fee.currency = from.currency; fee.date = date; fee.description = "Transfer fee · " + from.name + " → " + to.name;
                transfer.feeTransactionId = LedgerWriter.insertExpense(database, fee);
            }
            id[0] = dao.insertTransfer(transfer);
        });
        return id[0];
    }

    /** Voids the transfer and its fee together; one made by saving or withdrawing also undoes that on its goals. */
    public void voidTransfer(long transferId, String reason) {
        String why = requireReason(reason);
        database.runInTransaction(() -> {
            Transfer transfer = dao.getTransfer(transferId);
            if (transfer == null) throw new IllegalArgumentException("Transfer no longer exists");
            if ("VOID".equals(transfer.status)) return;
            Transfer before = dao.getTransfer(transferId);
            transfer.status = "VOID"; transfer.voidedAt = System.currentTimeMillis(); transfer.voidReason = why; transfer.updatedAt = transfer.voidedAt;
            dao.updateTransfer(transfer);
            LedgerWriter.audit(database, LedgerWriter.TRANSFERS, transferId, "VOID", before, transfer, why);
            if (transfer.clientReference.startsWith(SAVING))   // the goals must not claim money that never arrived
                for (SavingsContribution c : dao.getContributionsByReference(transfer.clientReference.substring(SAVING.length())))
                    recordSavingsContribution(c.goalId, Math.negateExact(c.amountMinor), c.date, "Undone: " + why, "undo:" + c.clientReference, c.accountId);
            if (transfer.feeTransactionId != null) {
                LedgerTransaction fee = dao.getTransaction(transfer.feeTransactionId), feeBefore = dao.getTransaction(transfer.feeTransactionId);
                if (fee != null && "POSTED".equals(fee.status)) {
                    markVoid(fee, why);
                    dao.updateTransaction(fee);
                    LedgerWriter.audit(database, LedgerWriter.EXPENSES, fee.id, "VOID", feeBefore, fee, why);
                }
            }
        });
    }

    public long saveFeeBand(MobileMoneyFeeBand band) {
        if (band.provider == null || band.provider.trim().isEmpty()) throw new IllegalArgumentException("Provider is required");
        validateCurrency(band.currency);
        validateDate(band.effectiveFrom);
        if (band.minAmountMinor < 0 || band.maxAmountMinor < band.minAmountMinor) throw new IllegalArgumentException("Check the band's from and to amounts");
        if (band.feeMinor < 0) throw new IllegalArgumentException("Fee must not be negative");
        band.provider = band.provider.trim();
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            for (MobileMoneyFeeBand other : dao.getFeeBands())
                if (other.provider.equalsIgnoreCase(band.provider) && other.operation.equals(band.operation) && other.currency.equals(band.currency)
                        && other.effectiveFrom.equals(band.effectiveFrom) && other.minAmountMinor <= band.maxAmountMinor && band.minAmountMinor <= other.maxAmountMinor)
                    throw new IllegalArgumentException("This band overlaps an existing " + other.provider + " band");
            id[0] = dao.insertFeeBand(band);
        });
        return id[0];
    }

    public void deleteFeeBand(MobileMoneyFeeBand band) { dao.deleteFeeBand(band); }

    /** Expected range for an income source; 0 means "not set". Minimum ≤ typical ≤ maximum when set. */
    public void saveIncomeSourceExpectations(long sourceId, String kind, long min, long typical, long max) {
        if (min < 0 || typical < 0 || max < 0) throw new IllegalArgumentException("Amounts must not be negative");
        if ((typical > 0 && min > typical) || (max > 0 && typical > max) || (max > 0 && min > max))
            throw new IllegalArgumentException("Use minimum ≤ typical ≤ maximum");
        database.runInTransaction(() -> {
            IncomeSource source = dao.getIncomeSource(sourceId);
            if (source == null) throw new IllegalArgumentException("Income source no longer exists");
            source.kind = kind; source.expectedMinMinor = min; source.expectedTypicalMinor = typical; source.expectedMaxMinor = max;
            source.updatedAt = System.currentTimeMillis();
            dao.updateIncomeSource(source);
        });
    }

    /**
     * Sets a debt's loan terms and stores the installment schedule generated from them (stage 3.2). The schedule
     * covers the original amount; earlier repayments keep their recorded split. Returns the schedule.
     */
    public AmortisationEngine.Schedule saveDebtTerms(DebtTerms terms) {
        final AmortisationEngine.Schedule[] result = new AmortisationEngine.Schedule[1];
        database.runInTransaction(() -> {
            Debt debt = dao.getDebt(terms.debtId);
            if (debt == null) throw new IllegalArgumentException("Debt no longer exists");
            validateDate(terms.firstDueDate);
            if (DebtTerms.FIXED_FEE.equals(terms.method)) { terms.termCount = 1; terms.rateBasisPoints = 0; }
            else terms.financeFeeMinor = 0;
            result[0] = AmortisationEngine.schedule(new AmortisationEngine.Terms(terms.method, debt.originalMinor, terms.rateBasisPoints, terms.termCount,
                    terms.frequency, LocalDate.parse(terms.firstDueDate), terms.financeFeeMinor, terms.upfrontFeeMinor));
            DebtTerms existing = dao.getDebtTerms(terms.debtId);
            terms.updatedAt = System.currentTimeMillis();
            if (existing == null) { terms.id = 0; dao.insertDebtTerms(terms); }
            else { terms.id = existing.id; terms.createdAt = existing.createdAt; dao.updateDebtTerms(terms); }
            dao.deleteInstallments(terms.debtId);
            List<DebtInstallment> rows = new ArrayList<>();
            for (AmortisationEngine.Installment i : result[0].installments) {
                DebtInstallment row = new DebtInstallment(); row.debtId = terms.debtId; row.number = i.number; row.dueDate = i.due.toString();
                row.principalMinor = i.principal; row.interestMinor = i.interest; row.balanceAfterMinor = i.balanceAfter; rows.add(row);
            }
            dao.insertInstallments(rows);
            if (debt.minimumPaymentMinor == 0 && !rows.isEmpty()) {   // a sensible default for the debt card and strategies
                debt.minimumPaymentMinor = result[0].installments.get(0).total(); debt.frequency = terms.frequency; debt.updatedAt = terms.updatedAt;
                dao.updateDebt(debt);
            }
        });
        return result[0];
    }

    // ---- Plans and schedules: the only write path for the UI (no direct DAO calls) -----------------

    public long saveBudget(Budget budget) {
        if (budget.name == null || budget.name.trim().isEmpty()) throw new IllegalArgumentException("Budget name is required");
        validateCurrency(budget.currency);
        validateDate(budget.startDate); validateDate(budget.endDate);
        if (budget.endDate.compareTo(budget.startDate) < 0) throw new IllegalArgumentException("Budget end must not be before its start");
        // v7: a repeating budget's dates are its first period, so the end follows from the start and the kind
        if (budget.repeats) budget.endDate = BudgetPeriods.nth(budget.period, LocalDate.parse(budget.startDate), LocalDate.parse(budget.endDate), 0).end.toString();
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            budget.updatedAt = System.currentTimeMillis();
            if (budget.id == 0) id[0] = dao.insertBudget(budget);
            else {
                Budget before = dao.getBudget(budget.id);
                if (before == null) throw new IllegalArgumentException("Budget no longer exists");
                if (!before.currency.equals(budget.currency)) throw new IllegalArgumentException("A budget's currency cannot change");
                dao.updateBudget(budget); id[0] = budget.id;
            }
        });
        return id[0];
    }

    // ---- v10: the app-wide category list

    /** The category with this name: an existing one (brought back if archived), else a new one. */
    public Category addCategory(String name) {
        if (Categories.key(name).isEmpty()) throw new IllegalArgumentException("Enter a category name");
        final Category[] result = new Category[1];
        database.runInTransaction(() -> {
            Category c = Categories.named(database, name);
            if (!Category.ACTIVE.equals(c.status)) { c.status = Category.ACTIVE; c.updatedAt = System.currentTimeMillis(); dao.updateGlobalCategory(c); }
            result[0] = c;
        });
        return result[0];
    }

    /**
     * Renames a category wherever it is current: budget limits, plan items, what-if changes and open checklists, which match by name.
     * Expenses keep the name they were recorded with in their snapshot, and closed checklists keep theirs.
     */
    public void renameCategory(long id, String name) {
        String next = Categories.clean(name), key = Categories.key(name);
        if (key.isEmpty()) throw new IllegalArgumentException("Enter a category name");
        database.runInTransaction(() -> {
            Category c = dao.getGlobalCategory(id);
            if (c == null) throw new IllegalArgumentException("Category no longer exists");
            Category other = dao.getGlobalCategoryByKey(key);
            if (other != null && other.id != id) throw new IllegalArgumentException("There is already a category called \u201c" + other.name + "\u201d");
            String old = c.nameKey; long now = System.currentTimeMillis();
            c.name = next; c.nameKey = key; c.updatedAt = now; dao.updateGlobalCategory(c);
            dao.renameBudgetLines(id, next, now);
            for (ScenarioItem i : database.scenarioDao().items())
                if (Categories.key(i.category).equals(old)) { i.category = next; database.scenarioDao().updateItem(i); }
            for (ScenarioDelta d : database.scenarioDao().deltas()) if (renameIn(d, old, next)) database.scenarioDao().updateDelta(d);
            java.util.Set<Long> open = new java.util.HashSet<>();
            for (DailyScenarioSession s : database.dailyScenarioDao().sessions()) if (!"CLOSED".equals(s.status)) open.add(s.id);
            for (DailyScenarioItem i : database.dailyScenarioDao().items())
                if (open.contains(i.sessionId) && Categories.key(i.category).equals(old)) { i.category = next; database.dailyScenarioDao().updateItem(i); }
        });
    }
    /** A what-if change names categories in its target ("category:Food") and in the item it adds. */
    private static boolean renameIn(ScenarioDelta d, String oldKey, String next) {
        boolean changed = false;
        if (d.targetKey.startsWith("category:") && Categories.key(d.targetKey.substring(9)).equals(oldKey)) { d.targetKey = "category:" + next; changed = true; }
        try {
            org.json.JSONObject payload = new org.json.JSONObject(d.payloadJson);
            if (payload.has("category") && Categories.key(payload.getString("category")).equals(oldKey)) { d.payloadJson = payload.put("category", next).toString(); changed = true; }
        } catch (org.json.JSONException e) { throw new IllegalStateException("A trial plan change could not be read", e); }
        return changed;
    }

    /** Archived categories are no longer offered; everything recorded with them stays as it is. */
    public void setCategoryArchived(long id, boolean archived) {
        database.runInTransaction(() -> {
            Category c = dao.getGlobalCategory(id);
            if (c == null) throw new IllegalArgumentException("Category no longer exists");
            c.status = archived ? Category.ARCHIVED : Category.ACTIVE; c.updatedAt = System.currentTimeMillis(); dao.updateGlobalCategory(c);
        });
    }

    /** A budget's limit for a category. New limits also count what the budget already holds in that category. */
    public long saveCategory(BudgetCategory category) {
        if (category.globalCategoryId == null && (category.name == null || category.name.trim().isEmpty())) throw new IllegalArgumentException("Category name is required");
        if (category.allocationPercentBasisPoints < 0 || category.allocationPercentBasisPoints > 10000 || category.limitMinor < 0)
            throw new IllegalArgumentException("Check the category's allocation");
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            if (dao.getBudget(category.budgetId) == null) throw new IllegalArgumentException("Budget no longer exists");
            category.updatedAt = System.currentTimeMillis();
            Category named = category.globalCategoryId == null ? null : dao.getGlobalCategory(category.globalCategoryId);
            // no category yet, or an existing limit given another name: the name decides
            if (named == null || (category.id != 0 && !Categories.key(category.name).equals(named.nameKey))) named = Categories.named(database, category.name);
            category.globalCategoryId = named.id; category.name = named.name;
            if (category.id == 0) {
                if (Categories.line(dao.getCategories(), category.budgetId, named.id, null) != null) throw new IllegalArgumentException("This budget already has a limit for " + named.name);
                id[0] = dao.insertCategory(category);
                for (LedgerTransaction t : dao.unlimitedExpenses(category.budgetId, named.id)) {
                    t.categoryId = id[0]; LedgerWriter.updateExpense(database, t, "Counted in the budget's new " + named.name + " limit");
                }
            } else {
                dao.updateCategory(category); id[0] = category.id;   // past expenses keep their categoryNameSnapshot
                dao.moveExpenses(category.id, named.id); dao.moveSchedules(category.id, named.id);
            }
        });
        return id[0];
    }

    // ---- v7: budget periods

    private BudgetPeriods.Period repeatingPeriod(Budget b, String periodStart) {
        if (b == null) throw new IllegalArgumentException("Budget no longer exists");
        if (!b.repeats) throw new IllegalArgumentException("Only a repeating budget has periods");
        validateDate(periodStart);
        BudgetPeriods.Period p = BudgetPeriodPlans.periodAt(b, LocalDate.parse(periodStart));
        if (p == null || !p.start.toString().equals(periodStart)) throw new IllegalArgumentException("That date is not the start of one of this budget's periods");
        return p;
    }

    /**
     * Changes one period's plan: its income, reserves and any category limits given (others keep following the
     * budget). The whole plan must fit the period's income; a closed period cannot change.
     */
    public void savePeriodPlan(long budgetId, String periodStart, long income, long savings, long debt, Map<Long, Long> categoryLimits) {
        if (income < 0 || savings < 0 || debt < 0) throw new IllegalArgumentException("Amounts must not be negative");
        database.runInTransaction(() -> {
            Budget b = dao.getBudget(budgetId);
            BudgetPeriods.Period p = repeatingPeriod(b, periodStart);
            List<BudgetCategory> categories = new ArrayList<>();
            for (BudgetCategory c : dao.getCategories()) if (c.budgetId == budgetId) categories.add(c);
            Set<Long> ids = new HashSet<>(); for (BudgetCategory c : categories) ids.add(c.id);
            for (Map.Entry<Long, Long> e : categoryLimits.entrySet()) {
                if (!ids.contains(e.getKey())) throw new IllegalArgumentException("Category is not part of this budget");
                if (e.getValue() == null || e.getValue() < 0) throw new IllegalArgumentException("Amounts must not be negative");
            }
            BudgetPeriod row = dao.getPeriod(budgetId, periodStart);
            if (row != null && BudgetPeriod.CLOSED.equals(row.status)) throw new IllegalArgumentException("This period is closed. Reopen it to change its plan.");
            if (row == null) { row = new BudgetPeriod(); row.budgetId = budgetId; row.periodStart = periodStart; row.periodEnd = p.end.toString(); }
            row.incomeMinor = income; row.savingsAllocationMinor = savings; row.debtAllocationMinor = debt; row.updatedAt = System.currentTimeMillis();
            Budget effective = BudgetPeriodPlans.effective(b, p, row);
            Map<Long, Long> limits = BudgetPeriodPlans.limits(effective, categories, null, Collections.emptyList());
            limits.putAll(categoryLimits);
            if (BudgetPeriodPlans.allocated(effective, limits) > income) throw new IllegalArgumentException("This period's plan sets aside more than its income. Reduce a limit or raise the income.");
            if (row.id == 0) row.id = dao.insertPeriod(row); else dao.updatePeriod(row);
            dao.deletePeriodCategories(row.id);
            List<BudgetPeriodCategory> rows = new ArrayList<>();
            for (Map.Entry<Long, Long> e : categoryLimits.entrySet()) { BudgetPeriodCategory c = new BudgetPeriodCategory(); c.periodId = row.id; c.categoryId = e.getKey(); c.limitMinor = e.getValue(); rows.add(c); }
            dao.insertPeriodCategories(rows);
        });
    }

    /** Back to the budget's own plan for this period (only while it is open). */
    public void resetPeriodPlan(long budgetId, String periodStart) {
        database.runInTransaction(() -> {
            repeatingPeriod(dao.getBudget(budgetId), periodStart);
            BudgetPeriod row = dao.getPeriod(budgetId, periodStart);
            if (row == null) return;
            if (BudgetPeriod.CLOSED.equals(row.status)) throw new IllegalArgumentException("This period is closed. Reopen it first.");
            dao.deletePeriod(row);   // its category limits go with it (CASCADE)
        });
    }

    /**
     * Closes a period: its plan (every category limit) and what was actually spent are frozen, so later edits
     * to the budget or to old expenses never rewrite its history. Spending counts exactly as on the budget
     * screen: posted expenses in the budget's currency dated inside the period.
     */
    public void closePeriod(long budgetId, String periodStart) {
        database.runInTransaction(() -> {
            Budget b = dao.getBudget(budgetId);
            BudgetPeriods.Period p = repeatingPeriod(b, periodStart);
            if (p.end.isAfter(LocalDate.now())) throw new IllegalArgumentException("A period can be closed once it has ended.");
            BudgetPeriod row = dao.getPeriod(budgetId, periodStart);
            if (row != null && BudgetPeriod.CLOSED.equals(row.status)) return;
            List<BudgetCategory> categories = new ArrayList<>();
            for (BudgetCategory c : dao.getCategories()) if (c.budgetId == budgetId) categories.add(c);
            Map<Long, Long> limits = BudgetPeriodPlans.limits(BudgetPeriodPlans.effective(b, p, row), categories, row, row == null ? Collections.emptyList() : dao.getPeriodCategories(row.id));
            if (row == null) {
                row = new BudgetPeriod(); row.budgetId = budgetId; row.periodStart = periodStart; row.periodEnd = p.end.toString();
                row.incomeMinor = b.incomeMinor; row.savingsAllocationMinor = b.savingsAllocationMinor; row.debtAllocationMinor = b.debtAllocationMinor;
            }
            long spent = 0; Map<Long, Long> byCategory = new LinkedHashMap<>();
            for (BudgetCategory c : categories) byCategory.put(c.id, 0L);
            for (LedgerTransaction t : dao.getTransactions()) {
                if (!t.currency.equals(b.currency) || !p.contains(LocalDate.parse(t.date))) continue;
                if (Objects.equals(t.budgetId, b.id)) spent = Math.addExact(spent, t.amountMinor);
                if (t.categoryId != null && byCategory.containsKey(t.categoryId)) byCategory.put(t.categoryId, Math.addExact(byCategory.get(t.categoryId), t.amountMinor));
            }
            try {
                org.json.JSONObject snapshot = new org.json.JSONObject().put("spent", spent);
                org.json.JSONObject cats = new org.json.JSONObject();
                for (Map.Entry<Long, Long> e : byCategory.entrySet()) cats.put(String.valueOf(e.getKey()), (long) e.getValue());
                row.actualSnapshot = snapshot.put("categories", cats).toString();
            } catch (org.json.JSONException e) { throw new IllegalStateException(e); }
            row.status = BudgetPeriod.CLOSED; row.closedAt = System.currentTimeMillis(); row.updatedAt = row.closedAt;
            if (row.id == 0) row.id = dao.insertPeriod(row); else dao.updatePeriod(row);
            dao.deletePeriodCategories(row.id);
            List<BudgetPeriodCategory> frozen = new ArrayList<>();
            for (Map.Entry<Long, Long> e : limits.entrySet()) { BudgetPeriodCategory c = new BudgetPeriodCategory(); c.periodId = row.id; c.categoryId = e.getKey(); c.limitMinor = e.getValue(); frozen.add(c); }
            dao.insertPeriodCategories(frozen);
        });
    }

    /** Reopens a closed period: its plan stays as frozen (editable again); the frozen spending is dropped and counted live. */
    public void reopenPeriod(long budgetId, String periodStart) {
        database.runInTransaction(() -> {
            repeatingPeriod(dao.getBudget(budgetId), periodStart);
            BudgetPeriod row = dao.getPeriod(budgetId, periodStart);
            if (row == null || !BudgetPeriod.CLOSED.equals(row.status)) return;
            row.status = BudgetPeriod.OPEN; row.closedAt = null; row.actualSnapshot = ""; row.updatedAt = System.currentTimeMillis();
            dao.updatePeriod(row);
        });
    }

    public long createGoal(SavingsGoal goal) {
        if (goal.name == null || goal.name.trim().isEmpty() || goal.targetMinor <= 0) throw new IllegalArgumentException("Goal name and a positive target are required");
        validateCurrency(goal.currency);
        if (goal.currentMinor != 0) throw new IllegalArgumentException("Record savings as contributions so the balance has history");
        requireGoalStatus(goal.status);
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            goal.fundAccountId = requireGoalWallet(goal.fundAccountId, goal.currency);
            int last = -1;
            for (SavingsGoal g : dao.getGoals()) last = Math.max(last, g.position);
            goal.position = last + 1;   // P1.3: new goals go to the end of the user's order
            goal.priority = goal.position + 1;
            id[0] = dao.insertGoal(goal);
        });
        return id[0];
    }

    public long createDebt(Debt debt) {
        if (debt.creditor == null || debt.creditor.trim().isEmpty() || debt.originalMinor <= 0) throw new IllegalArgumentException("Creditor and a positive amount are required");
        validateCurrency(debt.currency);
        if (debt.outstandingMinor != debt.originalMinor) throw new IllegalArgumentException("A new debt starts fully outstanding; record repayments separately");
        final long[] id = new long[1];
        database.runInTransaction(() -> id[0] = dao.insertDebt(debt));
        return id[0];
    }

    public long saveRecurring(RecurringTransaction schedule) {
        if (schedule.name == null || schedule.name.trim().isEmpty() || schedule.amountMinor <= 0) throw new IllegalArgumentException("Name and a positive amount are required");
        validateCurrency(schedule.currency);
        validateDate(schedule.nextDate);
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            schedule.accountId = LedgerWriter.accountFor(database, schedule.accountId, schedule.currency);
            BudgetCategory line = schedule.categoryId == null ? null : dao.getCategory(schedule.categoryId);
            if (line != null) schedule.globalCategoryId = Categories.ofLine(database, line);
            schedule.updatedAt = System.currentTimeMillis();
            if (schedule.id == 0) id[0] = dao.insertRecurringTransaction(schedule);
            else { dao.updateRecurringTransaction(schedule); id[0] = schedule.id; }
        });
        return id[0];
    }

    /** A schedule only creates future entries, so removing it changes no history. */
    public void deleteRecurring(RecurringTransaction schedule) { dao.deleteRecurringTransaction(schedule); }

    public long saveReminder(FinancialReminder reminder) {
        if (reminder.title == null || reminder.title.trim().isEmpty()) throw new IllegalArgumentException("Reminder title is required");
        validateDate(reminder.dueDate);
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            reminder.updatedAt = System.currentTimeMillis();
            if (reminder.id == 0) id[0] = dao.insertReminder(reminder);
            else { dao.updateReminder(reminder); id[0] = reminder.id; }
        });
        return id[0];
    }

    public void deleteReminder(FinancialReminder reminder) { dao.deleteReminder(reminder); }

    private void validateBudgetRecord(Long budgetId, String currency, String date) {
        if (budgetId == null) return;
        Budget budget = dao.getBudget(budgetId);
        if (budget == null) throw new IllegalArgumentException("Budget no longer exists");
        if (!budget.currency.equals(currency)) throw new IllegalArgumentException("Currency must match the budget");
        if (!"ACTIVE".equals(budget.status)) throw new IllegalArgumentException("Choose an active budget");
        if (!BudgetPeriodPlans.covers(budget, date))
            throw new IllegalArgumentException("Transaction date must fall within the budget period");
        if (budget.repeats) {
            BudgetPeriod period = dao.getPeriod(budget.id, BudgetPeriodPlans.periodAt(budget, LocalDate.parse(date)).start.toString());
            if (period != null && BudgetPeriod.CLOSED.equals(period.status)) throw new IllegalArgumentException("That budget period is closed. Reopen it to record more in it.");
        }
    }

    /** Repayment and cached balance change either both commit or neither commits. */
    public void recordDebtPayment(long debtId, long amountMinor, String date, String notes) {
        recordDebtPayment(debtId, amountMinor, date, notes, java.util.UUID.randomUUID().toString());
    }

    public void recordDebtPayment(long debtId, long amountMinor, String date, String notes, String clientReference) {
        recordDebtPayment(debtId, amountMinor, date, notes, clientReference, null);
    }

    /** @param accountId wallet paid from; null = the Cash wallet of the debt's currency */
    public void recordDebtPayment(long debtId, long amountMinor, String date, String notes, String clientReference, Long accountId) {
        validateDate(date);
        if (amountMinor <= 0) throw new IllegalArgumentException("Payment must be positive");
        database.runInTransaction(() -> {
            Debt debt = dao.getDebt(debtId);
            if (debt == null) throw new IllegalArgumentException("Debt no longer exists");
            DebtPayment payment = new DebtPayment();
            List<DebtInstallment> installments = dao.getInstallments(debtId);
            if (installments.isEmpty()) {   // no loan terms: the whole payment reduces the balance, as before v6
                if (amountMinor > debt.outstandingMinor) throw new IllegalArgumentException("Payment exceeds outstanding debt");
                payment.principalMinor = amountMinor;
            } else {                        // loan terms: interest first, then principal (D8)
                long interestPaid = 0, principalPaid = 0;
                for (DebtPayment earlier : dao.getDebtPayments(debtId)) {
                    interestPaid = Math.addExact(interestPaid, earlier.interestMinor);
                    principalPaid = Math.addExact(principalPaid, earlier.principalMinor);
                }
                List<AmortisationEngine.Installment> schedule = new ArrayList<>();
                for (DebtInstallment i : installments)
                    schedule.add(new AmortisationEngine.Installment(i.number, LocalDate.parse(i.dueDate), i.principalMinor, i.interestMinor, i.balanceAfterMinor));
                AmortisationEngine.Split split = AmortisationEngine.split(schedule, interestPaid, principalPaid, LocalDate.parse(date), amountMinor);
                if (split.principal > debt.outstandingMinor) throw new IllegalArgumentException("Payment exceeds outstanding debt");
                payment.principalMinor = split.principal; payment.interestMinor = split.interest;
            }
            if (clientReference == null || clientReference.trim().isEmpty())
                throw new IllegalArgumentException("Financial event reference is required");
            payment.clientReference = clientReference;
            payment.debtId = debtId;
            payment.budgetId = debt.budgetId;
            payment.amountMinor = amountMinor;
            payment.currency = debt.currency;
            payment.date = date;
            payment.notes = notes == null ? "" : notes;
            payment.accountId = LedgerWriter.accountFor(database, accountId, debt.currency);
            dao.insertDebtPayment(payment);
            debt.outstandingMinor = Math.subtractExact(debt.outstandingMinor, payment.principalMinor);
            // v9: a debt at 0 stays ACTIVE until the user confirms it is fully paid (confirmDebtPaid).
            debt.updatedAt = System.currentTimeMillis();
            dao.updateDebt(debt);
        });
    }

    public static final String ALL_GOALS_FULL = "Every goal is already full, so nothing was set aside. The money stays free in your wallet.";

    /** Goals as the waterfall sees them, in the order given (the user's order). Paused and completed goals receive no extra. */
    public static List<com.example.financebuddy.domain.GoalWaterfall.Goal> waterfallGoals(List<SavingsGoal> goals) {
        List<com.example.financebuddy.domain.GoalWaterfall.Goal> result = new ArrayList<>();
        for (SavingsGoal g : goals)
            result.add(new com.example.financebuddy.domain.GoalWaterfall.Goal(g.id, g.currency, g.targetMinor, g.currentMinor, GOAL_ACTIVE.equals(g.status) || GOAL_NOT_STARTED.equals(g.status)));
        return result;
    }
    private String extraNote(Long extraFrom, String notes) {
        if (extraFrom == null) return notes == null ? "" : notes;
        return "Extra from " + dao.getGoal(extraFrom).name + (notes == null || notes.isEmpty() ? "" : " · " + notes);
    }

    /** A transfer made by saving or withdrawing: this, then the reference its contributions start with. */
    private static final String SAVING = "saving:";

    /** Moves the money (when the wallets differ) and adds each part to its goal. All parts share one pair of wallets. Call inside a transaction. */
    private void saveParts(List<com.example.financebuddy.domain.GoalWaterfall.Part> parts, long feeMinor, String date, String notes, String reference, Long incomeId) {
        long total = 0; List<String> names = new ArrayList<>();
        for (com.example.financebuddy.domain.GoalWaterfall.Part p : parts) { total = Math.addExact(total, p.amount); names.add(dao.getGoal(p.goalId).name); }
        com.example.financebuddy.domain.GoalWaterfall.Part first = parts.get(0);
        if (first.from != first.wallet) recordTransfer(first.from, first.wallet, total, feeMinor, date, "Savings for " + String.join(", ", names), SAVING + reference);
        for (int i = 0; i < parts.size(); i++) {   // the first part keeps the caller's reference, so a repeated save is refused as a whole
            com.example.financebuddy.domain.GoalWaterfall.Part p = parts.get(i);
            String ref = i == 0 ? reference : reference + ":" + i;
            recordSavingsContribution(p.goalId, p.amount, date, extraNote(p.extraFrom, notes), ref, p.wallet);
            if (incomeId != null) { Reservation r = dao.getReservationByReference("contribution:" + ref); if (r != null) { r.incomeId = incomeId; dao.updateReservation(r); } }
        }
    }
    private void requireFree(long walletId, long amountMinor) {
        Map<Long, Long> balances = WalletMath.balances(dao.getAccounts(), dao.getIncome(), dao.getTransactions(), dao.getDebtPayments(), dao.getTransfers());
        long free = WalletMath.free(balances.getOrDefault(walletId, 0L), WalletMath.reserved(dao.getReservations()).getOrDefault(walletId, 0L));
        Account wallet = dao.getAccount(walletId);
        if (amountMinor > free) throw new IllegalArgumentException("Only " + com.example.financebuddy.domain.FinanceMath.formatMoney(free, wallet.currency) + " is free in " + wallet.name);
    }

    /**
     * Saves for a goal: moves the money from one wallet into a savings wallet and keeps it there for the goal. The extra
     * beyond the target runs on to the next open goals in the user's order; what no goal needs ({@code left}) is not moved.
     * The transfer, its fee and every part are saved together or not at all. The goal remembers the savings wallet.
     * @param fromId where the money is now; null or the savings wallet itself: it only gets reserved there
     * @param intoId the savings wallet; null: the one the goal remembers, else Cash
     */
    public com.example.financebuddy.domain.GoalWaterfall.Split saveForGoal(long goalId, long amountMinor, long feeMinor, String date, String notes, String clientReference, Long fromId, Long intoId) {
        if (amountMinor <= 0) throw new IllegalArgumentException("Amounts must be positive");
        return database.runInTransaction(() -> {
            SavingsGoal goal = dao.getGoal(goalId);
            if (goal == null) throw new IllegalArgumentException("Goal no longer exists");
            long into = LedgerWriter.accountFor(database, intoId != null ? intoId : goal.fundAccountId, goal.currency), from = fromId == null ? into : fromId;
            com.example.financebuddy.domain.GoalWaterfall.Split split = com.example.financebuddy.domain.GoalWaterfall.split(
                    java.util.Collections.singletonList(new com.example.financebuddy.domain.GoalWaterfall.Request(goalId, from, into, amountMinor)), waterfallGoals(dao.getGoals()));
            if (split.parts.isEmpty()) throw new IllegalArgumentException(ALL_GOALS_FULL);
            requireFree(from, Math.addExact(split.total(), from == into ? 0 : feeMinor));
            saveParts(split.parts, feeMinor, date, notes, clientReference, null);
            SavingsGoal saved = dao.getGoal(goalId);
            saved.fundAccountId = into;
            dao.updateGoal(saved);
            return split;
        });
    }

    /** Takes money back out of a goal and moves it from its savings wallet to another one (or only frees it, when they are the same). */
    public void withdrawFromGoal(long goalId, long amountMinor, long feeMinor, String date, String notes, String clientReference, long fromId, long toId) {
        if (amountMinor <= 0) throw new IllegalArgumentException("Amounts must be positive");
        database.runInTransaction(() -> {
            recordSavingsContribution(goalId, -amountMinor, date, notes, clientReference, fromId);
            if (fromId == toId) return;
            requireFree(fromId, Math.addExact(amountMinor, feeMinor));
            recordTransfer(fromId, toId, amountMinor, feeMinor, date, "Withdrawn from " + dao.getGoal(goalId).name, SAVING + clientReference);
        });
    }

    /** Takes what a goal holds beyond its target, wallet by wallet, and gives it to the next open goals; the rest becomes free. */
    public com.example.financebuddy.domain.GoalWaterfall.Split moveExtra(long goalId, String date) {
        return database.runInTransaction(() -> {
            SavingsGoal goal = dao.getGoal(goalId);
            if (goal == null) throw new IllegalArgumentException("Goal no longer exists");
            long extra = goal.currentMinor - goal.targetMinor;
            if (extra <= 0) throw new IllegalArgumentException(goal.name + " has no extra money");
            Map<Long, Long> held = new java.util.TreeMap<>();
            for (Reservation r : dao.getReservations())
                if (r.goalId != null && r.goalId == goalId && Reservation.ACTIVE.equals(r.status)) held.merge(r.accountId, r.amountMinor, Math::addExact);
            List<com.example.financebuddy.domain.GoalWaterfall.Request> requests = new ArrayList<>();
            for (Map.Entry<Long, Long> h : held.entrySet()) {
                long take = Math.min(extra, h.getValue());
                if (take <= 0) continue;
                requests.add(new com.example.financebuddy.domain.GoalWaterfall.Request(goalId, h.getKey(), take));
                extra -= take;
            }
            if (extra > 0) throw new IllegalArgumentException("Part of this goal's money is not in any wallet");
            com.example.financebuddy.domain.GoalWaterfall.Split split = com.example.financebuddy.domain.GoalWaterfall.split(requests, waterfallGoals(dao.getGoals()));
            for (com.example.financebuddy.domain.GoalWaterfall.Request r : requests)
                recordSavingsContribution(goalId, -r.amount, date, "Extra moved on", java.util.UUID.randomUUID().toString(), r.wallet);
            for (com.example.financebuddy.domain.GoalWaterfall.Part p : split.parts)
                recordSavingsContribution(p.goalId, p.amount, date, extraNote(p.extraFrom, ""), java.util.UUID.randomUUID().toString(), p.wallet);
            return split;
        });
    }

    /** A negative amount is an explicit withdrawal; balances cannot become negative. */
    public void recordSavingsContribution(long goalId, long signedAmountMinor, String date, String notes) {
        recordSavingsContribution(goalId, signedAmountMinor, date, notes, java.util.UUID.randomUUID().toString());
    }

    public void recordSavingsContribution(long goalId, long signedAmountMinor, String date, String notes, String clientReference) {
        recordSavingsContribution(goalId, signedAmountMinor, date, notes, clientReference, null);
    }

    /**
     * v9: saving is a reservation inside a wallet. The money stays in the wallet (its balance is unchanged) and is
     * earmarked for the goal; a withdrawal releases it. The contribution row is kept as the goal's history.
     * @param accountId wallet the money is kept in. null: for saving, the goal's savings fund, else Cash; for a
     *                  withdrawal, the wallet holding most of this goal's money.
     */
    public void recordSavingsContribution(long goalId, long signedAmountMinor, String date, String notes, String clientReference, Long accountId) {
        validateDate(date);
        if (signedAmountMinor == 0) throw new IllegalArgumentException("Contribution cannot be zero");
        database.runInTransaction(() -> {
            SavingsGoal goal = dao.getGoal(goalId);
            if (goal == null) throw new IllegalArgumentException("Goal no longer exists");
            long balance = Math.addExact(goal.currentMinor, signedAmountMinor);
            if (balance < 0) throw new IllegalArgumentException("Withdrawal exceeds savings balance");
            Long chosen = accountId;
            if (chosen == null) chosen = signedAmountMinor > 0 ? goal.fundAccountId : dao.largestGoalWallet(goalId);
            long wallet = LedgerWriter.accountFor(database, chosen, goal.currency);
            if (signedAmountMinor < 0) {
                long here = dao.reservedForGoalIn(goalId, wallet);
                if (here < -signedAmountMinor) throw new IllegalArgumentException("Only " + com.example.financebuddy.domain.FinanceMath.formatMoney(here, goal.currency) + " of this goal is kept in that wallet");
            }
            SavingsContribution contribution = new SavingsContribution();
            if (clientReference == null || clientReference.trim().isEmpty())
                throw new IllegalArgumentException("Financial event reference is required");
            contribution.clientReference = clientReference;
            contribution.goalId = goalId;
            contribution.budgetId = goal.budgetId;
            contribution.amountMinor = signedAmountMinor;
            contribution.currency = goal.currency;
            contribution.date = date;
            contribution.notes = notes == null ? "" : notes;
            contribution.accountId = wallet;
            dao.insertContribution(contribution);
            Reservation r = new Reservation();
            r.clientReference = "contribution:" + clientReference;
            r.accountId = wallet;
            r.currency = goal.currency;
            r.amountMinor = signedAmountMinor;
            r.date = date;
            r.purpose = Reservation.GOAL;
            r.goalId = goalId;
            r.label = goal.name;
            r.notes = contribution.notes;
            dao.insertReservation(r);
            goal.currentMinor = balance;
            // v9: the status is the user's; saving only starts a goal that had not started. Reaching the target offers "completed".
            if (GOAL_NOT_STARTED.equals(goal.status) && signedAmountMinor > 0) goal.status = GOAL_ACTIVE;
            goal.updatedAt = System.currentTimeMillis();
            dao.updateGoal(goal);
        });
    }

    /** Archive instead of destroying budget references and historical reporting. */
    public void archiveBudget(long budgetId) {
        database.runInTransaction(() -> {
            Budget budget = dao.getBudget(budgetId);
            if (budget == null) throw new IllegalArgumentException("Budget no longer exists");
            budget.status = "ARCHIVED";
            budget.updatedAt = System.currentTimeMillis();
            dao.updateBudget(budget);
        });
    }

    /** Copy the plan and categories as one unit; financial history stays with its source. */
    public long duplicateBudget(long sourceId, String name, String startDate, String endDate) {
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Budget name is required");
        validateDate(startDate);
        validateDate(endDate);
        if (endDate.compareTo(startDate) < 0) throw new IllegalArgumentException("End date must follow start date");
        final long[] result = new long[1];
        database.runInTransaction(() -> {
            Budget source = dao.getBudget(sourceId);
            if (source == null) throw new IllegalArgumentException("Source budget no longer exists");
            Budget copy = new Budget();
            copy.name = name.trim();
            copy.description = source.description;
            copy.userId = source.userId;
            copy.currency = source.currency;
            copy.period = source.period; copy.repeats = source.repeats;
            copy.startDate = startDate;
            copy.endDate = endDate;
            copy.incomeMinor = source.incomeMinor;
            copy.savingsAllocationMinor = source.savingsAllocationMinor;
            copy.debtAllocationMinor = source.debtAllocationMinor;
            result[0] = dao.insertBudget(copy);
            for (BudgetCategory category : dao.getCategories()) {
                if (category.budgetId != sourceId) continue;
                BudgetCategory copiedCategory = new BudgetCategory();
                copiedCategory.budgetId = result[0];
                copiedCategory.name = category.name; copiedCategory.globalCategoryId = Categories.ofLine(database, category);
                copiedCategory.limitMinor = category.limitMinor;
                copiedCategory.allocationType = category.allocationType;
                copiedCategory.allocationPercentBasisPoints = category.allocationPercentBasisPoints;
                copiedCategory.status = category.status;
                dao.insertCategory(copiedCategory);
            }
        });
        return result[0];
    }

    public static void validateDate(String date) {
        if (date == null) throw new IllegalArgumentException("Date is required");
        try { LocalDate.parse(date); }
        catch (RuntimeException error) { throw new IllegalArgumentException("Use a valid YYYY-MM-DD date", error); }
    }

    public static void validateCurrency(String currency) {
        try {
            if (currency == null || Currency.getInstance(currency).getDefaultFractionDigits() < 0)
                throw new IllegalArgumentException("Select a supported currency");
        } catch (RuntimeException error) { throw new IllegalArgumentException("Select a valid currency", error); }
    }
}
