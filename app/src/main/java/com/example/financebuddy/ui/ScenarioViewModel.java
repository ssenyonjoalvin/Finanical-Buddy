package com.example.financebuddy.ui;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.*;
import com.example.financebuddy.data.*;
import com.example.financebuddy.data.entity.*;
import java.util.*;

public class ScenarioViewModel extends AndroidViewModel {
    public final ScenarioRepository repository;
    public final DailyScenarioRepository dailyRepository;
    public final MediatorLiveData<Integer> changes = new MediatorLiveData<>();
    public final MutableLiveData<String> message = new MutableLiveData<>();
    public List<ScenarioPlan> plans = new ArrayList<>();
    public List<ScenarioItem> items = new ArrayList<>();
    public List<ScenarioIncome> incomes = new ArrayList<>();
    public List<ScenarioDelta> deltas = new ArrayList<>();
    public List<IncomeSource> incomeSources = new ArrayList<>();
    public List<ScenarioRevision> revisions = new ArrayList<>();
    public List<ScenarioActual> actuals = new ArrayList<>();
    public List<LedgerTransaction> transactions = new ArrayList<>();
    public List<DailyScenarioSession> dailySessions = new ArrayList<>();
    public List<DailyScenarioItem> dailyItems = new ArrayList<>();
    public List<ActualExpenseRecord> dailyRecords = new ArrayList<>();
    public List<ExpenseAdjustmentHistory> adjustments = new ArrayList<>();
    private final FinanceRepository finance;
    private int version;
    private boolean plansRead, itemsRead, sessionsRead;
    /** The saved plans have arrived; before that, "no plans" only means "not read yet". */
    public boolean ready() { return plansRead && itemsRead && sessionsRead; }
    public ScenarioViewModel(@NonNull Application application) {
        super(application); finance = FinanceRepository.getInstance(application); repository = finance.scenarios(); dailyRepository = finance.dailyScenarios();
        changes.addSource(repository.dao.observePlans(), v -> { plans = v; plansRead = true; changed(); });
        changes.addSource(repository.dao.observeItems(), v -> { items = v; itemsRead = true; changed(); });
        changes.addSource(repository.dao.observeIncomes(), v -> { incomes = v; changed(); });
        changes.addSource(repository.dao.observeDeltas(), v -> { deltas = v; changed(); });
        changes.addSource(finance.dao.observeIncomeSources(), v -> { incomeSources = v; changed(); });
        changes.addSource(repository.dao.observeRevisions(), v -> { revisions = v; changed(); });
        changes.addSource(repository.dao.observeActuals(), v -> { actuals = v; changed(); });
        changes.addSource(finance.dao.observeTransactions(), v -> { transactions = v; changed(); });
        changes.addSource(dailyRepository.dao.observeSessions(), v -> { dailySessions = v; sessionsRead = true; changed(); });
        changes.addSource(dailyRepository.dao.observeItems(), v -> { dailyItems = v; changed(); });
        changes.addSource(dailyRepository.dao.observeRecords(), v -> { dailyRecords = v; changed(); });
        changes.addSource(dailyRepository.dao.observeHistory(), v -> { adjustments = v; changed(); });
    }
    private void changed() { changes.setValue(++version); }
    public ActualExpenseRecord dailyRecord(long itemId) {
        for (ActualExpenseRecord r : dailyRecords) if (r.dailyItemId == itemId) return r;
        return null;
    }
    public List<DailyScenarioItem> dailyItems(long sessionId) {
        List<DailyScenarioItem> result = new ArrayList<>();
        for (DailyScenarioItem item : dailyItems) if (item.sessionId == sessionId) result.add(item);
        return result;
    }
    public void write(Runnable action) {
        finance.execute(() -> {
            try { action.run(); message.postValue("Saved"); }
            catch (Exception error) { message.postValue(error.getMessage() == null ? "Unable to save changes" : error.getMessage()); }
        });
    }
    /** Like write(), but on success runs then on the main thread (e.g. an Undo snackbar) instead of posting "Saved". */
    public void write(Runnable action, Runnable then) {
        finance.execute(() -> {
            try { action.run(); MAIN.post(then); }
            catch (Exception error) { message.postValue(error.getMessage() == null ? "Unable to save changes" : error.getMessage()); }
        });
    }
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());
    public List<com.example.financebuddy.domain.WhatIf.Delta> deltas(long variantId) {
        List<com.example.financebuddy.domain.WhatIf.Delta> result = new ArrayList<>();
        for (ScenarioDelta row : deltas) if (row.scenarioId == variantId) result.add(ScenarioRepository.toDelta(row));
        return result;
    }
    public List<ScenarioIncome> incomes(long id) {
        List<ScenarioIncome> result = new ArrayList<>();
        for (ScenarioIncome line : incomes) if (line.scenarioId == id) result.add(line);
        return result;
    }
    public List<ScenarioItem> items(long id) {
        List<ScenarioItem> result = new ArrayList<>();
        for (ScenarioItem i : items) if (i.scenarioId == id && !i.removed) result.add(i);
        return result;
    }
}
