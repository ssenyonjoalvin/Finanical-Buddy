package com.example.financebuddy.ui.common;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class A11yTest {
    @Test public void tableRowsAreReadWithTheirHeaders() {
        String[] header = {"Category", "Amount", "% income"};
        assertEquals("Category Food, Amount 4,000, % income 12.5", A11y.row(header, new String[]{"Food", "4,000", "12.5"}));
        assertEquals("Amount 4,000", A11y.row(header, new String[]{"", "4,000"}));                 // empty cells skipped
        assertEquals("Money in wallets, 50,000", A11y.row(new String[0], new String[]{"Money in wallets", "50,000"}));   // no header
    }
}
