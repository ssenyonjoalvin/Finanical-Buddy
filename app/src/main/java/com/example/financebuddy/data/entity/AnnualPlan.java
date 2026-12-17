package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** v9: the priorities for one year. Starting a new year's plan changes no records; startSnapshot keeps the starting totals for review. */
@Entity(tableName = "annual_plans", indices = {@Index(value = "year", unique = true)})
public class AnnualPlan {
    public static final String ACTIVE = "ACTIVE", ARCHIVED = "ARCHIVED";
    @PrimaryKey(autoGenerate = true) public long id;
    public int year;
    @NonNull public String title = "";
    @NonNull public String notes = "";
    @NonNull public String status = ACTIVE;
    /** JSON of totals when the plan started (money, reserved, debt, saved per currency). */
    @NonNull public String startSnapshot = "";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
