package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

/** One saved what-if change of a variant plan (v6), applied in {@link #position} order to the base plan. */
@Entity(tableName = "scenario_deltas",
        foreignKeys = @ForeignKey(entity = ScenarioPlan.class, parentColumns = "id", childColumns = "scenarioId", onDelete = ForeignKey.CASCADE),
        indices = @Index(value = {"scenarioId", "position"}, unique = true))
public class ScenarioDelta {
    @PrimaryKey(autoGenerate = true) public long id;
    public long scenarioId;
    public int position;
    /** A {@code domain.WhatIf.Type} name, e.g. SET_ITEM_AMOUNT. */
    @NonNull public String type = "";
    /** itemKey, incomeKey or category the change targets; empty when it adds something. */
    @NonNull public String targetKey = "";
    @NonNull public String payloadJson = "{}";
    public long createdAt = System.currentTimeMillis();
}
