package com.example.financebuddy.data;

import androidx.lifecycle.LiveData;
import androidx.room.*;
import com.example.financebuddy.data.entity.*;
import java.util.List;

@Dao
public interface ScenarioDao {
    @Query("SELECT * FROM scenario_plans ORDER BY updatedAt DESC, id DESC") LiveData<List<ScenarioPlan>> observePlans();
    @Query("SELECT * FROM scenario_items ORDER BY position, id") LiveData<List<ScenarioItem>> observeItems();
    @Query("SELECT * FROM scenario_revisions ORDER BY id DESC") LiveData<List<ScenarioRevision>> observeRevisions();
    @Query("SELECT * FROM scenario_actuals ORDER BY id DESC") LiveData<List<ScenarioActual>> observeActuals();
    @Query("SELECT * FROM scenario_plans ORDER BY id") List<ScenarioPlan> plans();
    @Query("SELECT * FROM scenario_items ORDER BY position, id") List<ScenarioItem> items();
    @Query("SELECT * FROM scenario_revisions ORDER BY id") List<ScenarioRevision> revisions();
    @Query("SELECT * FROM scenario_actuals ORDER BY id") List<ScenarioActual> actuals();
    @Query("SELECT * FROM scenario_plans WHERE id=:id") ScenarioPlan plan(long id);
    @Query("SELECT * FROM scenario_items WHERE id=:id") ScenarioItem item(long id);
    @Query("SELECT * FROM scenario_actuals WHERE transactionId=:id") ScenarioActual actualForTransaction(long id);
    @Query("SELECT id FROM scenario_revisions WHERE scenarioId=:id ORDER BY id DESC LIMIT 1") long latestRevision(long id);
    @Query("SELECT * FROM scenario_revisions WHERE id=:id") ScenarioRevision revision(long id);
    @Query("SELECT * FROM scenario_items WHERE scenarioId=:id AND removed=0 ORDER BY position,id") List<ScenarioItem> activeItems(long id);
    @Insert long insertPlan(ScenarioPlan value);
    @Update void updatePlan(ScenarioPlan value);
    @Insert long insertItem(ScenarioItem value);
    @Update void updateItem(ScenarioItem value);
    @Insert long insertRevision(ScenarioRevision value);
    @Insert long insertActual(ScenarioActual value);

    // v6: plan income lines, base/variant plans and saved what-if changes
    @Query("SELECT * FROM scenario_incomes ORDER BY scenarioId, position, id") LiveData<List<ScenarioIncome>> observeIncomes();
    @Query("SELECT * FROM scenario_incomes ORDER BY scenarioId, position, id") List<ScenarioIncome> incomes();
    @Query("SELECT * FROM scenario_incomes WHERE scenarioId=:id ORDER BY position, id") List<ScenarioIncome> incomes(long id);
    @Query("SELECT * FROM scenario_incomes WHERE id=:id") ScenarioIncome income(long id);
    @Insert long insertIncome(ScenarioIncome value);
    @Update void updateIncome(ScenarioIncome value);
    @Delete void deleteIncome(ScenarioIncome value);
    @Query("SELECT * FROM scenario_deltas ORDER BY scenarioId, position") LiveData<List<ScenarioDelta>> observeDeltas();
    @Query("SELECT * FROM scenario_deltas ORDER BY scenarioId, position") List<ScenarioDelta> deltas();
    @Update void updateDelta(ScenarioDelta value);
    @Query("SELECT * FROM scenario_deltas WHERE scenarioId=:id ORDER BY position") List<ScenarioDelta> deltas(long id);
    @Insert long insertDelta(ScenarioDelta value);
    @Query("DELETE FROM scenario_deltas WHERE scenarioId=:id") void deleteDeltas(long id);
    @Query("SELECT * FROM scenario_plans WHERE baseScenarioId=:id ORDER BY id") List<ScenarioPlan> variants(long id);
}
