package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "scenario_items", foreignKeys = @ForeignKey(entity = ScenarioPlan.class,
        parentColumns = "id", childColumns = "scenarioId", onDelete = ForeignKey.CASCADE), indices = {@Index("scenarioId"), @Index(value = "itemKey", unique = true)})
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
    /** Stable identity across revisions, used by what-if changes (v5). */
    @androidx.annotation.NonNull @androidx.room.ColumnInfo(defaultValue = "") public String itemKey = java.util.UUID.randomUUID().toString();
    /** MONTHLY only: 1–31 for that day (clamped to short months), -1 for the last day, 0 = first applicable day (v5). */
    @androidx.room.ColumnInfo(defaultValue = "0") public int byMonthDay;
    /** v9: the wallet a routine item is usually paid from. */
    public Long accountId;
}
