package com.example.financebuddy.ui;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MediatorLiveData;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Room is the only source of truth. Every affected screen observes one combined state. */
public class FinanceViewModel extends AndroidViewModel {
    public final FinanceRepository repository;
    public final MediatorLiveData<State> state = new MediatorLiveData<>();
    /** The latest published snapshot. Never changed after publishing: a change publishes a copy. */
    private State current = new State();
    /** The report the user asked for while the document picker is open. The report text is built
     *  only when the file location comes back, so it is never held in memory or in the saved-state
     *  Bundle (Binder size limit; financial data outside the database). */
    public com.example.financebuddy.data.ReportExporter.Request pendingReport;
    /** Ready-made CSV (the planner's comparison) waiting for the document picker. */
    public String pendingText;
    /** Phase 5: the statement being imported and the choices made (StatementImportScreen.State); survives rotation. */
    public Object statementImport;
    /** P1.2: the Allocate page's rows and amounts (AllocateScreen.State); survives rotation. */
    public Object allocate;
    public FinanceViewModel(@NonNull Application application) {
        super(application);
        repository = FinanceRepository.getInstance(application);
        state.setValue(current);
        state.addSource(repository.dao.observeBudgets(), value -> publish(next -> next.budgets = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeCategories(), value -> publish(next -> next.categories = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeGlobalCategories(), value -> publish(next -> next.globalCategories = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeIncome(), value -> publish(next -> next.income = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeTransactions(), value -> publish(next -> next.transactions = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeDebts(), value -> publish(next -> next.debts = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeDebtPayments(), value -> publish(next -> next.payments = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeGoals(), value -> publish(next -> next.goals = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeContributions(), value -> publish(next -> next.contributions = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeRecurringTransactions(), value -> publish(next -> next.recurring = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeReminders(), value -> publish(next -> next.reminders = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeAccounts(), value -> publish(next -> next.accounts = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeTransfers(), value -> publish(next -> next.transfers = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeFeeBands(), value -> publish(next -> next.feeBands = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeIncomeSources(), value -> publish(next -> next.incomeSources = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeVoidedTransactions(), value -> publish(next -> next.voidedTransactions = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeVoidedIncome(), value -> publish(next -> next.voidedIncome = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeDebtTerms(), value -> publish(next -> next.debtTerms = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeInstallments(), value -> publish(next -> next.installments = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observePeriods(), value -> publish(next -> next.periods = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observePeriodCategories(), value -> publish(next -> next.periodCategories = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeReservations(), value -> publish(next -> next.reservations = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeWishlist(), value -> publish(next -> next.wishlist = Collections.unmodifiableList(value)));
        state.addSource(repository.dao.observeAnnualPlans(), value -> publish(next -> next.annualPlans = Collections.unmodifiableList(value)));
    }
    /** Copy, change, publish: screens and background calculations can keep reading the State they were given. */
    private void publish(java.util.function.Consumer<State> change) {
        State next = current.copy(); change.accept(next); current = next; state.setValue(next);
    }
    /** A snapshot of all observed tables. The view model publishes a new one per change, with read-only lists. */
    public static class State {
        public List<Budget> budgets = new ArrayList<>();
        /** Budget limits: one line per category per budget. */
        public List<BudgetCategory> categories = new ArrayList<>();
        /** v10: the app-wide category list, archived ones included. */
        public List<Category> globalCategories = new ArrayList<>();
        public List<Income> income = new ArrayList<>();
        public List<LedgerTransaction> transactions = new ArrayList<>();
        public List<Debt> debts = new ArrayList<>();
        public List<DebtPayment> payments = new ArrayList<>();
        public List<SavingsGoal> goals = new ArrayList<>();
        public List<SavingsContribution> contributions = new ArrayList<>();
        public List<RecurringTransaction> recurring = new ArrayList<>();
        public List<FinancialReminder> reminders = new ArrayList<>();
        public List<Account> accounts = new ArrayList<>();
        public List<Transfer> transfers = new ArrayList<>();
        public List<MobileMoneyFeeBand> feeBands = new ArrayList<>();
        public List<IncomeSource> incomeSources = new ArrayList<>();
        /** Kept for history only; never part of a total. */
        public List<LedgerTransaction> voidedTransactions = new ArrayList<>();
        public List<Income> voidedIncome = new ArrayList<>();
        public List<DebtTerms> debtTerms = new ArrayList<>();
        public List<DebtInstallment> installments = new ArrayList<>();
        /** v7: budget periods the user changed or closed, and their category limits. */
        public List<BudgetPeriod> periods = new ArrayList<>();
        public List<BudgetPeriodCategory> periodCategories = new ArrayList<>();
        /** v9: money earmarked inside wallets, things wanted, and yearly plans. */
        public List<Reservation> reservations = new ArrayList<>();
        public List<WishlistItem> wishlist = new ArrayList<>();
        public List<AnnualPlan> annualPlans = new ArrayList<>();
        public Category category(Long id) { if (id != null) for (Category c : globalCategories) if (c.id == id) return c; return null; }
        /** What an expense was spent on, by today's name, or "Uncategorized". */
        public String categoryName(LedgerTransaction t) {
            Category c = category(t.globalCategoryId);
            if (c != null) return c.name;
            if (t.categoryId != null) for (BudgetCategory line : categories) if (line.id == t.categoryId) return line.name;
            return "Uncategorized";
        }
        State copy() {
            State s = new State();
            s.budgets = budgets;
            s.categories = categories;
            s.globalCategories = globalCategories;
            s.income = income;
            s.transactions = transactions;
            s.debts = debts;
            s.payments = payments;
            s.goals = goals;
            s.contributions = contributions;
            s.recurring = recurring;
            s.reminders = reminders;
            s.accounts = accounts;
            s.transfers = transfers;
            s.feeBands = feeBands;
            s.incomeSources = incomeSources;
            s.voidedTransactions = voidedTransactions;
            s.voidedIncome = voidedIncome;
            s.debtTerms = debtTerms;
            s.installments = installments;
            s.periods = periods;
            s.periodCategories = periodCategories;
            s.reservations = reservations;
            s.wishlist = wishlist;
            s.annualPlans = annualPlans;
            return s;
        }
    }
}
