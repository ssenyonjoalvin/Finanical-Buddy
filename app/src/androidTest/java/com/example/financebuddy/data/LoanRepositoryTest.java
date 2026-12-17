package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Stage 3.2 (R1.7, D8): stored loan schedules and principal/interest split of real repayments. */
@RunWith(AndroidJUnit4.class)
public class LoanRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private long debtId;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        Debt debt = new Debt(); debt.creditor = "Bank loan"; debt.originalMinor = 1_000_000; debt.outstandingMinor = 1_000_000;
        debtId = repository.createDebt(debt);
    }
    @After public void close() { db.close(); }

    private void bankTerms() {
        DebtTerms t = new DebtTerms(); t.debtId = debtId; t.method = DebtTerms.REDUCING; t.rateBasisPoints = 2400; t.termCount = 12; t.firstDueDate = "2027-01-31";
        repository.saveDebtTerms(t);
    }

    @Test public void termsStoreTheScheduleAndSetTheMinimumPayment() {
        bankTerms();
        List<DebtInstallment> rows = db.dao().getInstallments(debtId);
        assertEquals(12, rows.size());
        long principal = 0; for (DebtInstallment r : rows) principal += r.principalMinor;
        assertEquals(1_000_000, principal);
        assertEquals("2027-02-28", rows.get(1).dueDate);
        assertEquals(94_560, db.dao().getDebt(debtId).minimumPaymentMinor);
        DebtTerms flat = db.dao().getDebtTerms(debtId); flat.method = DebtTerms.FLAT; flat.rateBasisPoints = 300; flat.termCount = 6;
        repository.saveDebtTerms(flat);                                      // editing regenerates, never duplicates
        assertEquals(1, db.dao().getDebtTerms().size());
        assertEquals(6, db.dao().getInstallments(debtId).size());
        assertEquals(30_000, db.dao().getInstallments(debtId).get(0).interestMinor);
    }

    /** D8: paying the schedule exactly, interest included, clears the debt and records every shilling of interest. */
    @Test public void payingEveryInstallmentCompletesTheDebtWithInterestRecorded() {
        bankTerms();
        List<DebtInstallment> rows = db.dao().getInstallments(debtId);
        long interest = 0;
        for (DebtInstallment r : rows) {
            assertEquals("ACTIVE", db.dao().getDebt(debtId).status);
            repository.recordDebtPayment(debtId, r.principalMinor + r.interestMinor, r.dueDate, "");
            interest += r.interestMinor;
        }
        Debt debt = db.dao().getDebt(debtId);
        assertEquals(0, debt.outstandingMinor);
        assertEquals("ACTIVE", debt.status);               // v9: completed only when the user confirms
        long recordedInterest = 0, recordedPrincipal = 0;
        for (DebtPayment p : db.dao().getDebtPayments(debtId)) {
            assertEquals(p.amountMinor, p.principalMinor + p.interestMinor);
            recordedInterest += p.interestMinor; recordedPrincipal += p.principalMinor;
        }
        assertEquals(interest, recordedInterest);
        assertEquals(1_000_000, recordedPrincipal);
    }

    @Test public void interestOnlyPaymentIsAcceptedAndOverpaymentWritesNothing() {
        bankTerms();
        repository.recordDebtPayment(debtId, 20_000, "2027-01-31", "Interest only this month");
        assertEquals(1_000_000, db.dao().getDebt(debtId).outstandingMinor);
        assertEquals(20_000, db.dao().getDebtPayments(debtId).get(0).interestMinor);
        try { repository.recordDebtPayment(debtId, 2_000_000, "2027-02-01", ""); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(1, db.dao().getDebtPayments(debtId).size());
        assertEquals(1_000_000, db.dao().getDebt(debtId).outstandingMinor);
    }

    @Test public void debtWithoutTermsBehavesAsBefore() {
        repository.recordDebtPayment(debtId, 200_000, "2026-12-10", "");
        DebtPayment p = db.dao().getDebtPayments(debtId).get(0);
        assertEquals(200_000, p.principalMinor); assertEquals(0, p.interestMinor);
        assertEquals(800_000, db.dao().getDebt(debtId).outstandingMinor);
        try { repository.recordDebtPayment(debtId, 800_001, "2026-12-11", ""); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test public void fixedFeeLoanIsOneRepaymentOfAmountPlusFee() {
        DebtTerms t = new DebtTerms(); t.debtId = debtId; t.method = DebtTerms.FIXED_FEE; t.termCount = 5; t.rateBasisPoints = 999;
        t.financeFeeMinor = 100_000; t.firstDueDate = "2027-01-31";
        repository.saveDebtTerms(t);
        DebtTerms saved = db.dao().getDebtTerms(debtId);
        assertEquals(1, saved.termCount); assertEquals(0, saved.rateBasisPoints);   // normalised for the loan type
        repository.recordDebtPayment(debtId, 1_100_000, "2027-01-31", "");
        assertEquals(0, db.dao().getDebt(debtId).outstandingMinor);
        repository.confirmDebtPaid(debtId);
        assertEquals("COMPLETED", db.dao().getDebt(debtId).status);
        assertEquals(100_000, db.dao().getDebtPayments(debtId).get(0).interestMinor);
    }
}
