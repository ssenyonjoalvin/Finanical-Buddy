package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "scenario_revisions", foreignKeys = @ForeignKey(entity = ScenarioPlan.class,
        parentColumns = "id", childColumns = "scenarioId", onDelete = ForeignKey.CASCADE), indices = @Index("scenarioId"))
public class ScenarioRevision {
    @PrimaryKey(autoGenerate = true) public long id;
    public long scenarioId;
    public long createdAt = System.currentTimeMillis();
    @NonNull public String snapshot = "";
}
