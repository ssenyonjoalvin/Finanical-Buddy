package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "scenario_plans")
public class ScenarioPlan {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String name = "";
    @NonNull public String currency = "UGX";
    @NonNull public String startDate = "";
    /** Monday = bit 0, Sunday = bit 6. */
    public int weekdays = 127;
    /** Zero uses all matching dates; otherwise use the first N matching dates each month. */
    public int monthlyDays;
    /** Optional comma-separated ISO dates; when present these replace weekdays. */
    @NonNull public String customDates = "";
    public boolean hasIncome;
    public long incomeMinor;
    public boolean archived;
    public long updatedAt = System.currentTimeMillis();
}
