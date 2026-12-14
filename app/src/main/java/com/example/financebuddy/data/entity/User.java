package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "users")
public class User {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    @NonNull public String name = "Local user";
    @NonNull public String defaultCurrency = "UGX";
}

