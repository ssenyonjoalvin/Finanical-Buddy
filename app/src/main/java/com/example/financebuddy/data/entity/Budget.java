package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "budgets",
        foreignKeys = {@ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("userId")})
public class Budget {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    @NonNull public String name = "";
    @NonNull public String description = "";
    @NonNull public String period = "MONTHLY";
    @NonNull public String currency = "UGX";
    @NonNull public String startDate = "";
    @NonNull public String endDate = "";
    @NonNull public String status = "ACTIVE";
    public long incomeMinor;
    public long savingsAllocationMinor;
    public long debtAllocationMinor;
}

