package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "daily_scenario_sessions", foreignKeys = @ForeignKey(entity = ScenarioPlan.class,
        parentColumns = "id", childColumns = "scenarioId", onDelete = ForeignKey.SET_NULL),
        indices = {@Index(value = {"scenarioId", "date"}, unique = true)})
public class DailyScenarioSession {
    @PrimaryKey(autoGenerate = true) public long id;
    public Long scenarioId;
    public long sourceRevision;
    @NonNull public String scenarioName = "";
    @NonNull public String currency = "UGX";
    @NonNull public String date = "";
    @NonNull public String estimateType = "REALISTIC";
    @NonNull public String sourceSnapshot = "";
    @NonNull public String status = "OPEN";
    public long createdAt = System.currentTimeMillis();
    public int version;
}
