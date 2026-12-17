package com.example.financebuddy.ui.main;

import com.example.financebuddy.data.entity.Debt;
import com.example.financebuddy.data.entity.DebtInstallment;
import com.example.financebuddy.data.entity.DebtPayment;
import com.example.financebuddy.domain.DebtPlanner;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DebtPayoffCardTest {
    private static Debt debt(long id, String currency, long outstanding, String status) {
        Debt d = new Debt(); d.id = id; d.creditor = "D" + id; d.currency = currency; d.outstandingMinor = outstanding;
        d.status = status; d.interestRateBasisPoints = 1200; d.minimumPaymentMinor = 1_000; return d;
    }
    private static DebtInstallment inst(long debt, int n, long principal, long interest) {
        DebtInstallment i = new DebtInstallment(); i.debtId = debt; i.number = n; i.principalMinor = principal; i.interestMinor = interest; return i;
    }

    @Test public void onlyOpenDebtsInTheCurrencyAndPaymentsCoverInstallmentsInterestFirst() {
        List<Debt> debts = Arrays.asList(debt(1, "UGX", 30_000, "ACTIVE"), debt(2, "USD", 500, "ACTIVE"), debt(3, "UGX", 0, "ACTIVE"),
                debt(4, "UGX", 9_000, "ARCHIVED"), debt(5, "UGX", 8_000, "ACTIVE"));
        // Loan 1: installments of 10,000 + 1,000 interest; 11,000 + 400 already paid = the first one, then 400 of the second's interest
        List<DebtInstallment> schedule = Arrays.asList(inst(1, 2, 10_000, 1_000), inst(1, 1, 10_000, 1_000), inst(1, 3, 10_000, 1_000));
        DebtPayment a = new DebtPayment(); a.debtId = 1; a.amountMinor = 11_400;
        List<DebtPlanner.Debt> in = DebtPayoffCard.inputs(debts, schedule, Collections.singletonList(a), "UGX");
        assertEquals(2, in.size());
        DebtPlanner.Debt loan = in.get(0);
        assertEquals(20_000, loan.balance);
        assertEquals(2, loan.schedule.size());
        assertArrayEquals(new long[]{10_000, 600}, loan.schedule.get(0));
        assertNull(in.get(1).schedule);
        assertEquals(8_000, in.get(1).balance);
    }
}
