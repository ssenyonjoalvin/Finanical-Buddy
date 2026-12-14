package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "scenario_items", foreignKeys = @ForeignKey(entity = ScenarioPlan.class,
        parentColumns = "id", childColumns = "scenarioId", onDelete = ForeignKey.CASCADE), indices = @Index("scenarioId"))
public class ScenarioItem {
    @PrimaryKey(autoGenerate = true) public long id;
    public long scenarioId;
    @NonNull public String name = "";
    @NonNull public String category = "";
    @NonNull public String notes = "";
    @NonNull public String frequency = "DAILY";
    public int customInterval = 1;
    public int position;
    public long bestMinor;
    public long realisticMinor;
    public long worstMinor;
    public boolean removed;
}
