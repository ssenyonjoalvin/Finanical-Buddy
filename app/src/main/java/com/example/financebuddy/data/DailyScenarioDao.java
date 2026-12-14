package com.example.financebuddy.data;

import androidx.lifecycle.LiveData;
import androidx.room.*;
import com.example.financebuddy.data.entity.*;
import java.util.List;

@Dao
public interface DailyScenarioDao {
    @Query("SELECT * FROM daily_scenario_sessions ORDER BY date DESC,id DESC") LiveData<List<DailyScenarioSession>> observeSessions();
    @Query("SELECT * FROM daily_scenario_items ORDER BY position,id") LiveData<List<DailyScenarioItem>> observeItems();
    @Query("SELECT * FROM actual_expense_records ORDER BY id") LiveData<List<ActualExpenseRecord>> observeRecords();
    @Query("SELECT * FROM expense_adjustment_history ORDER BY id DESC") LiveData<List<ExpenseAdjustmentHistory>> observeHistory();
    @Query("SELECT * FROM daily_scenario_sessions ORDER BY id") List<DailyScenarioSession> sessions();
    @Query("SELECT * FROM daily_scenario_items ORDER BY position,id") List<DailyScenarioItem> items();
    @Query("SELECT * FROM actual_expense_records ORDER BY id") List<ActualExpenseRecord> records();
    @Query("SELECT * FROM expense_adjustment_history ORDER BY id") List<ExpenseAdjustmentHistory> history();
    @Query("SELECT * FROM daily_scenario_sessions WHERE id=:id") DailyScenarioSession session(long id);
    @Query("SELECT * FROM daily_scenario_sessions WHERE scenarioId=:scenarioId AND date=:date LIMIT 1") DailyScenarioSession existing(long scenarioId, String date);
    @Query("SELECT * FROM daily_scenario_items WHERE id=:id") DailyScenarioItem item(long id);
    @Query("SELECT * FROM daily_scenario_items WHERE sessionId=:id ORDER BY position,id") List<DailyScenarioItem> items(long id);
    @Query("SELECT * FROM actual_expense_records WHERE dailyItemId=:id") ActualExpenseRecord record(long id);
    @Query("SELECT * FROM actual_expense_records WHERE transactionId=:id") ActualExpenseRecord linked(long id);
    @Insert long insertSession(DailyScenarioSession value);
    @Update void updateSession(DailyScenarioSession value);
    @Insert long insertItem(DailyScenarioItem value);
    @Update void updateItem(DailyScenarioItem value);
    @Insert long insertRecord(ActualExpenseRecord value);
    @Update void updateRecord(ActualExpenseRecord value);
    @Insert long insertHistory(ExpenseAdjustmentHistory value);
}
