package com.example.financebuddy.domain;

import org.junit.Test;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import static org.junit.Assert.*;

/** Stage 3.2 (R1.7, D8): spec §7 and §12.8, audit A.3(5) amortisation cases. */
public class AmortisationEngineTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static AmortisationEngine.Schedule reducing(long p, int yearBp, int n) {
        return AmortisationEngine.schedule(new AmortisationEngine.Terms(AmortisationEngine.REDUCING, p, yearBp, n, "MONTHLY", d("2027-01-31"), 0, 0));
    }
    private static void assertInvariants(AmortisationEngine.Schedule s, long principal) {
        long sum = 0, balance = principal;
        for (AmortisationEngine.Installment row : s.installments) {
            assertTrue(row.interest >= 0); assertTrue(row.principal >= 0);
            sum += row.principal; balance -= row.principal;
            assertEquals(balance, row.balanceAfter);
        }
        assertEquals("Σ principal = P", principal, sum);
        assertEquals("final balance", 0, s.installments.get(s.installments.size() - 1).balanceAfter);
    }
    /** IRR consistency: discounting the installments at the reported APR gives back the money received (±0.05 %). */
    private static void assertAprConsistent(AmortisationEngine.Schedule s, long received, int periodsPerYear) {
        BigDecimal i = s.aprPercent.divide(BigDecimal.valueOf(100L * periodsPerYear), MathContext.DECIMAL128), pv = BigDecimal.ZERO;
        for (int k = 0; k < s.installments.size(); k++)
            pv = pv.add(BigDecimal.valueOf(s.installments.get(k).total()).divide(BigDecimal.ONE.add(i).pow(k + 1, MathContext.DECIMAL128), MathContext.DECIMAL128));
        assertEquals(0, pv.subtract(BigDecimal.valueOf(received)).abs().compareTo(BigDecimal.valueOf(received).multiply(new BigDecimal("0.0005"))) <= 0 ? 0 : 1);
    }

    @Test public void reducingBalanceBankLoan() {
        AmortisationEngine.Schedule s = reducing(1_000_000, 2400, 12);   // 24 % a year = 2 % a month
        assertEquals(12, s.installments.size());
        assertEquals(94_560, s.installments.get(0).total());               // roundUP(94,559.60)
        assertEquals(20_000, s.installments.get(0).interest);
        assertEquals(d("2027-02-28"), s.installments.get(1).due);          // anchored on the 31st, no drift
        assertEquals(d("2027-03-31"), s.installments.get(2).due);
        assertInvariants(s, 1_000_000);
        assertTrue(s.installments.get(11).total() <= 94_560);              // the last installment absorbs the residue
        assertEquals(s.totalRepaid, 1_000_000 + s.totalInterest);
        assertEquals(24.0, s.aprPercent.doubleValue(), 0.05);              // no fees: true cost = quoted rate
        assertAprConsistent(s, 1_000_000, 12);
    }

    @Test public void sameLoanInUgxAndUsd() {
        AmortisationEngine.Schedule ugx = reducing(1_000_000, 1800, 6), usd = reducing(100_000, 1800, 6);   // USD 1,000.00 in cents
        assertInvariants(ugx, 1_000_000); assertInvariants(usd, 100_000);
        assertEquals(ugx.aprPercent.doubleValue(), usd.aprPercent.doubleValue(), 0.05);
    }

    @Test public void zeroRateAndSingleInstallment() {
        AmortisationEngine.Schedule free = reducing(100, 0, 3);
        assertEquals(34, free.installments.get(0).principal);
        assertEquals(34, free.installments.get(1).principal);
        assertEquals(32, free.installments.get(2).principal);
        assertEquals(0, free.totalInterest);
        assertInvariants(free, 100);
        AmortisationEngine.Schedule one = reducing(500_000, 1200, 1);
        assertEquals(1, one.installments.size());
        assertEquals(500_000, one.installments.get(0).principal);
        assertEquals(5_000, one.installments.get(0).interest);              // 1 % for one month
    }

    @Test public void installmentThatCannotCoverInterestIsRejected() {
        try { reducing(39, 6000, 600); fail("NON_AMORTISING"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().startsWith("NON_AMORTISING")); }
    }

    @Test public void flatRateSaccoLoanShowsItsTrueCost() {
        AmortisationEngine.Schedule s = AmortisationEngine.schedule(new AmortisationEngine.Terms(AmortisationEngine.FLAT, 1_200_000, 300, 12, "MONTHLY", d("2027-01-31"), 0, 0));
        for (AmortisationEngine.Installment row : s.installments) { assertEquals(36_000, row.interest); assertEquals(136_000, row.total()); }
        assertEquals(432_000, s.totalInterest);
        assertInvariants(s, 1_200_000);
        assertTrue("3 % a month flat costs far more than 36 % a year", s.aprPercent.doubleValue() > 55);
        assertAprConsistent(s, 1_200_000, 12);
    }

    @Test public void fixedFeeMobileMoneyLoan() {
        AmortisationEngine.Schedule s = AmortisationEngine.schedule(new AmortisationEngine.Terms(AmortisationEngine.FIXED_FEE, 100_000, 0, 1, "MONTHLY", d("2027-01-31"), 10_000, 0));
        assertEquals(1, s.installments.size());
        assertEquals(110_000, s.installments.get(0).total());
        assertEquals(120.0, s.aprPercent.doubleValue(), 0.01);              // 10 % for one month
        try { new AmortisationEngine.Terms(AmortisationEngine.FIXED_FEE, 1, 0, 2, "MONTHLY", d("2027-01-31"), 0, 0); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test public void upfrontFeeRaisesTheTrueCostAndWeeklyDatesStep7Days() {
        AmortisationEngine.Schedule fee = AmortisationEngine.schedule(new AmortisationEngine.Terms(AmortisationEngine.REDUCING, 1_000_000, 2400, 12, "MONTHLY", d("2027-01-31"), 0, 20_000));
        assertTrue(fee.aprPercent.doubleValue() > 27);
        assertAprConsistent(fee, 980_000, 12);
        AmortisationEngine.Schedule weekly = AmortisationEngine.schedule(new AmortisationEngine.Terms(AmortisationEngine.FLAT, 52_000, 100, 4, "WEEKLY", d("2027-01-01"), 0, 0));
        assertEquals(d("2027-01-22"), weekly.installments.get(3).due);
        assertInvariants(weekly, 52_000);
    }

    @Test public void repaymentsPayInterestFirstAndAcceptInterestOnlyAndFinalPaymentsWithInterest() {
        List<AmortisationEngine.Installment> s = reducing(1_000_000, 2400, 12).installments;
        AmortisationEngine.Split first = AmortisationEngine.split(s, 0, 0, d("2027-01-31"), 94_560);
        assertEquals(20_000, first.interest); assertEquals(74_560, first.principal);
        AmortisationEngine.Split interestOnly = AmortisationEngine.split(s, 0, 0, d("2027-01-31"), 20_000);
        assertEquals(20_000, interestOnly.interest); assertEquals(0, interestOnly.principal);   // accepted, balance unchanged
        // Late: two installments due; the payment covers installment 1 fully, then starts on installment 2 with its interest.
        AmortisationEngine.Split late = AmortisationEngine.split(s, 0, 0, d("2027-03-01"), 100_000);
        assertEquals(20_000 + 5_440, late.interest);                       // 100,000 − 94,560 for installment 1 = 5,440 of installment 2's interest
        assertEquals(74_560, late.principal);
        // D8 regression: the final payment includes interest, so it is MORE than the principal left, and is accepted.
        long interestPaid = 0, principalPaid = 0;
        for (int k = 0; k < 11; k++) { interestPaid += s.get(k).interest; principalPaid += s.get(k).principal; }
        AmortisationEngine.Split last = AmortisationEngine.split(s, interestPaid, principalPaid, s.get(11).due, s.get(11).total());
        assertEquals(s.get(11).principal, last.principal);
        assertTrue(s.get(11).total() > 1_000_000 - principalPaid);
        try { AmortisationEngine.split(s, interestPaid, principalPaid, s.get(11).due, s.get(11).total() + 1); fail("more than owed"); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void earlyPayoffPaysOnlyTheCurrentPeriodsInterest() {
        List<AmortisationEngine.Installment> s = reducing(1_000_000, 2400, 12).installments;
        AmortisationEngine.Split payoff = AmortisationEngine.split(s, 0, 0, d("2027-01-15"), 1_020_000);
        assertEquals(20_000, payoff.interest); assertEquals(1_000_000, payoff.principal);
        try { AmortisationEngine.split(s, 0, 0, d("2027-01-15"), 1_020_001); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test(expected = ArithmeticException.class) public void overflowIsReported() {
        AmortisationEngine.schedule(new AmortisationEngine.Terms(AmortisationEngine.FLAT, Long.MAX_VALUE / 2, 10_000, 12, "MONTHLY", d("2027-01-31"), 0, 0));
    }
}
