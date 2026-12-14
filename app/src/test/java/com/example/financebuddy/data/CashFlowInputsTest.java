package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.CashFlow;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

public class CashFlowInputsTest {
    private static Account wallet(long id, String currency, boolean liquid, String status, long opening) {
        Account a = new Account(); a.id = id; a.currency = currency; a.liquid = liquid; a.status = status; a.openingBalanceMinor = opening; return a;
    }

    @Test public void liquidCountsOnlyActiveLiquidWalletsInTheCurrency() {
        List<Account> accounts = Arrays.asList(wallet(1, "UGX", true, "ACTIVE", 0), wallet(2, "UGX", false, "ACTIVE", 0),
                wallet(3, "USD", true, "ACTIVE", 0), wallet(4, "UGX", true, "ARCHIVED", 0), wallet(5, "UGX", true, "ACTIVE", 0));
        Map<Long, Long> balances = new HashMap<>();
        balances.put(1L, 300_000L); balances.put(2L, 5_000_000L); balances.put(3L, 100L); balances.put(4L, 9L); balances.put(5L, -20_000L);
        assertEquals(280_000, CashFlowInputs.liquid(accounts, balances, "UGX"));
    }

    @Test public void paymentsCoverInstallmentsInOrderAndOverdueIsDueToday() {
        Debt debt = new Debt(); debt.id = 7; debt.creditor = "SACCO"; debt.outstandingMinor = 500_000;
        List<DebtInstallment> schedule = new ArrayList<>();
        for (int n = 1; n <= 3; n++) {
            DebtInstallment i = new DebtInstallment(); i.debtId = 7; i.number = n; i.dueDate = LocalDate.of(2027, n, 28).toString();
            i.principalMinor = 100_000; i.interestMinor = 18_000; schedule.add(i);
        }
        DebtPayment p = new DebtPayment(); p.debtId = 7; p.amountMinor = 50_000;
        List<CashFlow.Event> due = CashFlowInputs.debtInstallments(Collections.singletonList(debt), schedule, Collections.singletonList(p), "UGX", LocalDate.of(2027, 2, 10));
        assertEquals(3, due.size());
        assertEquals(LocalDate.of(2027, 2, 10), due.get(0).date);   // January was not fully paid: due now
        assertEquals(68_000, due.get(0).amount);
        assertEquals(118_000, due.get(1).amount);
        assertTrue(CashFlowInputs.debtsWithoutSchedule(Collections.singletonList(debt), schedule, "UGX").isEmpty());
        assertEquals(Collections.singletonList("SACCO"), CashFlowInputs.debtsWithoutSchedule(Collections.singletonList(debt), Collections.emptyList(), "UGX"));
    }

    @Test public void goalContributionsStopWhenTheGoalIsCovered() {
        SavingsGoal g = new SavingsGoal(); g.name = "Fees"; g.targetMinor = 250_000; g.currentMinor = 0; g.monthlyContributionMinor = 100_000;
        List<CashFlow.Event> due = CashFlowInputs.goalContributions(Collections.singletonList(g), "UGX", LocalDate.of(2027, 1, 4), LocalDate.of(2027, 12, 31));
        assertEquals(3, due.size());
        assertEquals(LocalDate.of(2027, 2, 1), due.get(0).date);
        assertEquals(50_000, due.get(2).amount);
    }
}
