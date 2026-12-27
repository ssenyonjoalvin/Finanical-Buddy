package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.ScenarioEngine;
import com.example.financebuddy.domain.WhatIf;
import com.example.financebuddy.domain.Windows;
import java.time.LocalDate;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Stage 3.3 and spec criteria 3 and 7: Discard writes nothing, Save as variant, Apply to base = exactly one revision. */
@RunWith(AndroidJUnit4.class)
public class WhatIfRepositoryTest {
    private FinanceDatabase db;
    private ScenarioRepository plans;
    private ScenarioPlan plan;
    private ScenarioItem lunch, taxi;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        plans = new ScenarioRepository(db);
        plan = new ScenarioPlan(); plan.name = "Working day"; plan.startDate = "2027-01-01"; plan.weekdays = 31; plans.savePlan(plan);
        lunch = item("Lunch", "Food", 8_000); taxi = item("Taxi", "Transport", 10_000);
        ScenarioIncome salary = new ScenarioIncome(); salary.scenarioId = plan.id; salary.name = "Salary"; salary.byMonthDay = 25;
        salary.minMinor = 700_000; salary.typicalMinor = 800_000; salary.maxMinor = 900_000; plans.saveIncome(salary);
    }
    @After public void close() { db.close(); }

    private ScenarioItem item(String name, String category, long amount) {
        ScenarioItem i = new ScenarioItem(); i.scenarioId = plan.id; i.name = name; i.category = category;
        i.bestMinor = amount; i.realisticMinor = amount; i.worstMinor = amount; plans.saveItem(i); return plans.dao.item(i.id);
    }
    private int rows() {
        return plans.dao.plans().size() + plans.dao.items().size() + plans.dao.revisions().size() + plans.dao.incomes().size() + plans.dao.deltas().size();
    }
    private long january(long planId) {
        return WhatIf.project(plans.resolve(planId).plan, Windows.calendarMonth(LocalDate.parse("2027-01-15"))).net(1);
    }

    @Test public void discardWritesNothingAndTheBaseIsUnchanged() {
        int before = rows(); String base = plans.resolve(plan.id).plan.toString();
        WhatIf.apply(plans.resolve(plan.id).plan, Collections.singletonList(WhatIf.Delta.setItemAmount(lunch.itemKey, "ALL", 5_000)));   // the sheet's work, then Discard
        assertEquals(before, rows());
        assertEquals(base, plans.resolve(plan.id).plan.toString());
    }

    @Test public void savedVariantFollowsItsBaseAndKeepsItsChanges() {
        long revision = plans.dao.latestRevision(plan.id);
        String base = plans.resolve(plan.id).plan.toString();
        long variant = plans.saveAsVariant(plan.id, "Rent 200k", Arrays.asList(
                WhatIf.Delta.addItem("rent", "Rent", "Housing", "MONTHLY", 200_000, 200_000, 200_000),
                WhatIf.Delta.oneOff("Fridge", LocalDate.parse("2027-01-10"), 250_000, 0)), revision);
        assertEquals(base, plans.resolve(plan.id).plan.toString());         // criterion 3
        ScenarioPlan saved = plans.dao.plan(variant);
        assertEquals(ScenarioPlan.VARIANT, saved.kind); assertEquals(Long.valueOf(plan.id), saved.baseScenarioId);
        assertEquals(ScenarioPlan.BASE, plans.dao.plan(plan.id).kind);
        assertEquals(2, plans.dao.deltas(variant).size());
        assertTrue(plans.dao.revisions().stream().anyMatch(r -> r.scenarioId == variant));   // criterion 7: with a revision
        assertEquals(january(plan.id) - 450_000, january(variant));
        lunch.realisticMinor = 9_000; plans.saveItem(lunch);                  // the variant follows its base
        assertEquals(january(plan.id) - 450_000, january(variant));
        try { ScenarioItem x = new ScenarioItem(); x.scenarioId = variant; x.name = "x"; x.category = "x"; plans.saveItem(x); fail(); } catch (IllegalArgumentException expected) { }
        try { plans.saveAsVariant(plan.id, "Stale", Collections.singletonList(WhatIf.Delta.removeItem(taxi.itemKey)), revision); fail("stale"); } catch (IllegalArgumentException expected) { }
    }

    @Test public void applyToBaseWritesExactlyOneRevisionAndKeepsTheOldOne() throws Exception {
        long revision = plans.dao.latestRevision(plan.id);
        int revisions = plans.dao.revisions().size();
        String oldSnapshot = plans.dao.revision(revision).snapshot;
        String salaryKey = plans.dao.incomes(plan.id).get(0).incomeKey;
        plans.applyToBase(plan.id, Arrays.asList(WhatIf.Delta.setItemAmount(lunch.itemKey, "ALL", 5_000), WhatIf.Delta.removeItem(taxi.itemKey),
                WhatIf.Delta.addItem("rent", "Rent", "Housing", "MONTHLY", 200_000, 200_000, 200_000), WhatIf.Delta.setIncome(salaryKey, 800_000, 900_000, 1_000_000)), revision);
        assertEquals(revisions + 1, plans.dao.revisions().size());
        assertEquals(oldSnapshot, plans.dao.revision(revision).snapshot);    // the previous version stays in the history
        List<ScenarioItem> active = plans.dao.activeItems(plan.id);
        assertEquals(2, active.size());
        assertEquals(5_000, active.get(0).realisticMinor);
        assertEquals("rent", active.get(1).itemKey);
        assertTrue(plans.dao.item(taxi.id).removed);                        // removed, not deleted: history keeps it
        assertEquals(900_000, plans.dao.incomes(plan.id).get(0).typicalMinor);
        try { plans.applyToBase(plan.id, Collections.singletonList(WhatIf.Delta.oneOff("TV", LocalDate.parse("2027-01-10"), 1, 0)), plans.dao.latestRevision(plan.id)); fail(); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("not plan items")); }
    }
}
