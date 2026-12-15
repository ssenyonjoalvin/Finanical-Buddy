package com.example.financebuddy.ui;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MediatorLiveData;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import java.util.ArrayList;
import java.util.List;

/** Room is the only source of truth. Every affected screen observes one combined state. */
public class FinanceViewModel extends AndroidViewModel {
    public final FinanceRepository repository;
    public final MediatorLiveData<State> state = new MediatorLiveData<>();
    private final State current = new State();
    /** The report the user asked for while the document picker is open. The report text is built
     *  only when the file location comes back, so it is never held in memory or in the saved-state
     *  Bundle (Binder size limit; financial data outside the database). */
    public com.example.financebuddy.data.ReportExporter.Request pendingReport;
    /** Ready-made CSV (the planner's comparison) waiting for the document picker. */
    public String pendingText;
    public FinanceViewModel(@NonNull Application application) {
        super(application);
        repository = FinanceRepository.getInstance(application);
        state.setValue(current);
        state.addSource(repository.dao.observeBudgets(), value -> { current.budgets = value; state.setValue(current); });
        state.addSource(repository.dao.observeCategories(), value -> { current.categories = value; state.setValue(current); });
        state.addSource(repository.dao.observeIncome(), value -> { current.income = value; state.setValue(current); });
        state.addSource(repository.dao.observeTransactions(), value -> { current.transactions = value; state.setValue(current); });
        state.addSource(repository.dao.observeDebts(), value -> { current.debts = value; state.setValue(current); });
        state.addSource(repository.dao.observeDebtPayments(), value -> { current.payments = value; state.setValue(current); });
        state.addSource(repository.dao.observeGoals(), value -> { current.goals = value; state.setValue(current); });
        state.addSource(repository.dao.observeContributions(), value -> { current.contributions = value; state.setValue(current); });
        state.addSource(repository.dao.observeRecurringTransactions(), value -> { current.recurring = value; state.setValue(current); });
        state.addSource(repository.dao.observeReminders(), value -> { current.reminders = value; state.setValue(current); });
        state.addSource(repository.dao.observeAccounts(), value -> { current.accounts = value; state.setValue(current); });
        state.addSource(repository.dao.observeTransfers(), value -> { current.transfers = value; state.setValue(current); });
        state.addSource(repository.dao.observeFeeBands(), value -> { current.feeBands = value; state.setValue(current); });
        state.addSource(repository.dao.observeIncomeSources(), value -> { current.incomeSources = value; state.setValue(current); });
        state.addSource(repository.dao.observeVoidedTransactions(), value -> { current.voidedTransactions = value; state.setValue(current); });
        state.addSource(repository.dao.observeVoidedIncome(), value -> { current.voidedIncome = value; state.setValue(current); });
        state.addSource(repository.dao.observeDebtTerms(), value -> { current.debtTerms = value; state.setValue(current); });
        state.addSource(repository.dao.observeInstallments(), value -> { current.installments = value; state.setValue(current); });
    }
    public static class State {
        public List<Budget> budgets = new ArrayList<>();
        public List<BudgetCategory> categories = new ArrayList<>();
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
    }
}
