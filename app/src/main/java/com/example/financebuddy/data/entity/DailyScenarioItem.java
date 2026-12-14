package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "daily_scenario_items", foreignKeys = {
        @ForeignKey(entity = DailyScenarioSession.class, parentColumns = "id", childColumns = "sessionId", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = ScenarioItem.class, parentColumns = "id", childColumns = "sourceItemId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("sessionId"), @Index("sourceItemId")})
public class DailyScenarioItem {
    @PrimaryKey(autoGenerate = true) public long id;
    public long sessionId;
    public Long sourceItemId;
    @NonNull public String name = "";
    @NonNull public String category = "";
    @NonNull public String notes = "";
    @NonNull public String sourceFrequency = "ONCE";
    public long originalPlannedMinor;
    public long plannedMinor;
    public int position;
    public boolean unplanned;
    public int version;
}
