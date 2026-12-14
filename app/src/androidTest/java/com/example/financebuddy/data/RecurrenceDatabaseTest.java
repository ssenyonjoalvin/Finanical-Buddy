package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.Budget;
import com.example.financebuddy.data.entity.RecurringTransaction;
import java.time.LocalDate;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class RecurrenceDatabaseTest {
    private FinanceDatabase database;
    private FinanceRepository repository;
    private FinanceDao dao;
    @Before public void open() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),
                FinanceDatabase.class).allowMainThreadQueries().build();
        dao = database.dao();
        repository = new FinanceRepository(database);
    }
    @After public void close() { database.close(); }

    @Test public void processingAgainNeverDuplicatesAnOccurrence() {
        RecurringTransaction schedule = schedule("DAILY", "2026-11-01");
        long id = dao.insertRecurringTransaction(schedule);
        repository.processRecurring(LocalDate.of(2026, 11, 3));
        assertEquals(3, dao.getTransactions().size());
        assertEquals("2026-11-04", dao.getRecurringTransaction(id).nextDate);
        repository.processRecurring(LocalDate.of(2026, 11, 3));
        assertEquals(3, dao.getTransactions().size());
        assertEquals(3, dao.getTransactions().stream()
                .map(value -> value.clientReference).distinct().count());
    }

    @Test public void monthlyScheduleSafelyCrossesShortFebruary() {
        RecurringTransaction schedule = schedule("MONTHLY", "2026-01-31");
        schedule.type = "INCOME";
        long id = dao.insertRecurringTransaction(schedule);
        repository.processRecurring(LocalDate.of(2026, 2, 28));
        assertEquals(2, dao.getIncome().size());
        assertTrue(dao.getIncome().stream().anyMatch(value -> value.date.equals("2026-02-28")));
        // Anchored on the 31st: after February the schedule returns to the 31st (it used to drift to the 28th).
        assertEquals("2026-03-31", dao.getRecurringTransaction(id).nextDate);
        repository.processRecurring(LocalDate.of(2026, 4, 30));
        assertTrue(dao.getIncome().stream().anyMatch(value -> value.date.equals("2026-03-31")));
        assertTrue(dao.getIncome().stream().anyMatch(value -> value.date.equals("2026-04-30")));
        assertEquals("2026-05-31", dao.getRecurringTransaction(id).nextDate);
        assertEquals("2026-01-31", dao.getRecurringTransaction(id).anchorDate);
    }

    @Test public void rewindingScheduleRetainsExistingOccurrenceWithoutDuplicatingIt() {
        for (String type : new String[]{"INCOME", "EXPENSE"}) {
            RecurringTransaction schedule = schedule("DAILY", "2026-11-01");
            schedule.type = type;
            long id = dao.insertRecurringTransaction(schedule);
            repository.processRecurring(LocalDate.of(2026, 11, 1));
            RecurringTransaction rewind = dao.getRecurringTransaction(id);
            rewind.nextDate = "2026-11-01";
            dao.updateRecurringTransaction(rewind);
            repository.processRecurring(LocalDate.of(2026, 11, 1));
            assertEquals("2026-11-02", dao.getRecurringTransaction(id).nextDate);
            if (type.equals("INCOME")) {
                assertEquals(1, dao.getIncome().size());
                assertNotNull(dao.getIncomeByReference("recurring:" + id + ":2026-11-01"));
            } else {
                assertEquals(1, dao.getTransactions().size());
                assertNotNull(dao.getTransactionByReference("recurring:" + id + ":2026-11-01"));
            }
        }
    }

    @Test public void archivedBudgetStopsPostingWithoutDeletingHistory() {
        Budget budget = new Budget();
        budget.name = "Archived";
        budget.startDate = "2026-11-01";
        budget.endDate = "2026-11-30";
        budget.status = "ARCHIVED";
        long budgetId = dao.insertBudget(budget);
        RecurringTransaction schedule = schedule("DAILY", "2026-11-01");
        schedule.budgetId = budgetId;
        long id = dao.insertRecurringTransaction(schedule);
        java.util.List<String> attention = repository.processRecurring(LocalDate.of(2026, 11, 3));
        assertTrue(dao.getTransactions().isEmpty());
        assertFalse(dao.getRecurringTransaction(id).enabled);
        // Not silently disabled any more: the user is told and the schedule says why.
        assertEquals(FinanceRepository.NEEDS_ATTENTION, dao.getRecurringTransaction(id).status);
        assertEquals(java.util.Collections.singletonList("Routine transport"), attention);
        assertNotNull(dao.getBudget(budgetId));
    }

    @Test public void oneBrokenScheduleDoesNotBlockTheOthers() {
        RecurringTransaction broken = schedule("DAILY", "2026-11-01");
        broken.name = "Broken";
        broken.type = "TRANSFER";                           // unknown type: this schedule cannot post
        long brokenId = dao.insertRecurringTransaction(broken);
        RecurringTransaction healthy = schedule("DAILY", "2026-11-01");
        dao.insertRecurringTransaction(healthy);
        java.util.List<String> attention = repository.processRecurring(LocalDate.of(2026, 11, 2));
        assertEquals(2, dao.getTransactions().size());      // the healthy schedule still posted
        assertEquals(FinanceRepository.NEEDS_ATTENTION, dao.getRecurringTransaction(brokenId).status);
        assertEquals(java.util.Collections.singletonList("Broken"), attention);
    }

    /** D13: a year of missed entries is never posted silently; the user approves, then all are recorded. */
    @Test public void oldBacklogWaitsForReviewThenPostsEverythingOnApproval() {
        RecurringTransaction schedule = schedule("DAILY", "2025-01-01");
        long id = dao.insertRecurringTransaction(schedule);
        java.util.List<String> attention = repository.processRecurring(LocalDate.of(2026, 1, 3));
        assertTrue(dao.getTransactions().isEmpty());
        assertEquals(FinanceRepository.CATCH_UP, dao.getRecurringTransaction(id).status);
        assertEquals(java.util.Collections.singletonList("Routine transport"), attention);
        assertTrue(repository.processRecurring(LocalDate.of(2026, 1, 3)).isEmpty()); // notified once
        repository.postMissedEntries(id, LocalDate.of(2026, 1, 3));
        assertEquals(368, dao.getTransactions().size());     // more than one 366-entry pass
        assertEquals("2026-01-04", dao.getRecurringTransaction(id).nextDate);
        assertEquals("ACTIVE", dao.getRecurringTransaction(id).status);
    }

    @Test public void skippingMissedEntriesPostsNothingAndContinuesFromToday() {
        RecurringTransaction schedule = schedule("MONTHLY", "2025-01-31");   // e.g. an old backup restored
        schedule.type = "INCOME";
        long id = dao.insertRecurringTransaction(schedule);
        repository.processRecurring(LocalDate.of(2026, 4, 10));
        assertEquals(FinanceRepository.CATCH_UP, dao.getRecurringTransaction(id).status);
        repository.skipMissedEntries(id, LocalDate.of(2026, 4, 10));
        assertTrue(dao.getIncome().isEmpty());
        assertEquals("2026-04-30", dao.getRecurringTransaction(id).nextDate);   // still anchored on the 31st
        assertEquals("ACTIVE", dao.getRecurringTransaction(id).status);
    }

    @Test public void recentMissedEntriesStillPostAutomatically() {
        RecurringTransaction schedule = schedule("DAILY", "2026-11-01");
        dao.insertRecurringTransaction(schedule);
        assertTrue(repository.processRecurring(LocalDate.of(2026, 11, 30)).isEmpty());
        assertEquals(30, dao.getTransactions().size());
    }

    private RecurringTransaction schedule(String frequency, String date) {
        RecurringTransaction value = new RecurringTransaction();
        value.name = "Routine transport";
        value.amountMinor = 1000;
        value.currency = "UGX";
        value.frequency = frequency;
        value.nextDate = date;
        return value;
    }
}
