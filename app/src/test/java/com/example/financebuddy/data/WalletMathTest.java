package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

public class WalletMathTest {
    private static Account account(long id, long opening) { Account a = new Account(); a.id = id; a.openingBalanceMinor = opening; return a; }

    @Test public void balancesFollowEveryMoneyMovementAndIgnoreVoided() {
        Income salary = new Income(); salary.accountId = 2L; salary.amountMinor = 1_500_000;
        Income voidedIncome = new Income(); voidedIncome.accountId = 2L; voidedIncome.amountMinor = 999; voidedIncome.status = "VOID";
        LedgerTransaction taxi = new LedgerTransaction(); taxi.accountId = 1L; taxi.amountMinor = 14_000;
        LedgerTransaction fee = new LedgerTransaction(); fee.accountId = 2L; fee.amountMinor = 1_500;
        LedgerTransaction voided = new LedgerTransaction(); voided.accountId = 1L; voided.amountMinor = 50_000; voided.status = "VOID";
        DebtPayment sacco = new DebtPayment(); sacco.accountId = 2L; sacco.amountMinor = 200_000;
        Transfer cashOut = new Transfer(); cashOut.fromAccountId = 2; cashOut.toAccountId = 1; cashOut.amountMinor = 100_000;
        Transfer voidedTransfer = new Transfer(); voidedTransfer.fromAccountId = 1; voidedTransfer.toAccountId = 2; voidedTransfer.amountMinor = 7; voidedTransfer.status = "VOID";
        Map<Long, Long> b = WalletMath.balances(Arrays.asList(account(1, 20_000), account(2, 0)),
                Arrays.asList(salary, voidedIncome), Arrays.asList(taxi, fee, voided), Collections.singletonList(sacco),
                Arrays.asList(cashOut, voidedTransfer));
        assertEquals(20_000 - 14_000 + 100_000, (long) b.get(1L));                 // 106,000 cash
        assertEquals(1_500_000 - 1_500 - 200_000 - 100_000, (long) b.get(2L));     // 1,198,500 mobile money
    }

    @Test public void providersAreSuggestedOnceInTheFeeBandsSpelling() {
        Account lower = account(1, 0), bank = account(2, 0), cash = account(3, 0);
        lower.provider = "mtn "; bank.provider = "Centenary";   // cash keeps the default empty provider
        MobileMoneyFeeBand mtn = new MobileMoneyFeeBand(), airtel = new MobileMoneyFeeBand();
        mtn.provider = "MTN"; airtel.provider = "Airtel";
        assertEquals(Arrays.asList("Airtel", "Centenary", "MTN"),
                WalletMath.providers(Arrays.asList(lower, bank, cash), Arrays.asList(mtn, airtel, mtn)));
        assertTrue(WalletMath.providers(Collections.singletonList(cash), Collections.emptyList()).isEmpty());
    }

    /** v9: 300,000 in the bank with 200,000 for land: the bank still holds 300,000, of which 100,000 is free. */
    @Test public void reservationsSplitABalanceWithoutChangingIt() {
        Reservation land = reservation(1, 250_000), released = reservation(1, -50_000), rent = reservation(2, 40_000), voided = reservation(1, 999);
        voided.status = Reservation.VOID;
        Map<Long, Long> r = WalletMath.reserved(Arrays.asList(land, released, rent, voided));
        assertEquals(200_000, (long) r.get(1L));
        assertEquals(40_000, (long) r.get(2L));
        assertEquals(100_000, WalletMath.free(300_000, r.get(1L)));
        assertEquals(0, WalletMath.free(30_000, r.get(2L)));          // reserved more than is there: nothing free, never negative
        Account bank = account(1, 0), momo = account(2, 0), sacco = account(3, 0); sacco.liquid = false;
        bank.currency = momo.currency = sacco.currency = "UGX";
        Map<Long, Long> balances = new HashMap<>(); balances.put(1L, 300_000L); balances.put(2L, 50_000L); balances.put(3L, 900_000L);
        assertEquals(100_000 + 10_000, CashFlowInputs.free(Arrays.asList(bank, momo, sacco), balances, r, "UGX"));   // SACCO is not free money
    }
    private static Reservation reservation(long wallet, long amount) { Reservation r = new Reservation(); r.accountId = wallet; r.amountMinor = amount; return r; }

    @Test(expected = ArithmeticException.class) public void overflowIsReported() {
        Income huge = new Income(); huge.accountId = 1L; huge.amountMinor = Long.MAX_VALUE;
        WalletMath.balances(Collections.singletonList(account(1, 1)), Collections.singletonList(huge), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
    }

    private static MobileMoneyFeeBand band(long min, long max, long fee, String from) {
        MobileMoneyFeeBand b = new MobileMoneyFeeBand(); b.provider = "MTN"; b.operation = MobileMoneyFeeBand.SEND; b.currency = "UGX";
        b.minAmountMinor = min; b.maxAmountMinor = max; b.feeMinor = fee; b.effectiveFrom = from; return b;
    }

    @Test public void feeComesFromTheNewestBandInEffectAndIsNeverGuessed() {
        List<MobileMoneyFeeBand> bands = Arrays.asList(band(500, 2_500, 500, "2026-01-01"), band(2_501, 45_000, 1_000, "2026-01-01"),
                band(2_501, 45_000, 1_200, "2026-12-01"));
        LocalDate nov = LocalDate.of(2026, 11, 15), dec = LocalDate.of(2026, 12, 15);
        assertEquals(Optional.of(1_000L), WalletMath.suggestFee(bands, "mtn ", MobileMoneyFeeBand.SEND, "UGX", 45_000, nov));
        assertEquals(Optional.of(1_200L), WalletMath.suggestFee(bands, "MTN", MobileMoneyFeeBand.SEND, "UGX", 45_000, dec));
        assertEquals(Optional.of(500L), WalletMath.suggestFee(bands, "MTN", MobileMoneyFeeBand.SEND, "UGX", 2_500, dec));
        assertFalse(WalletMath.suggestFee(bands, "MTN", MobileMoneyFeeBand.SEND, "UGX", 45_001, dec).isPresent());
        assertFalse(WalletMath.suggestFee(bands, "Airtel", MobileMoneyFeeBand.SEND, "UGX", 10_000, dec).isPresent());
        assertFalse(WalletMath.suggestFee(bands, "MTN", MobileMoneyFeeBand.WITHDRAW, "UGX", 10_000, dec).isPresent());
    }
}
