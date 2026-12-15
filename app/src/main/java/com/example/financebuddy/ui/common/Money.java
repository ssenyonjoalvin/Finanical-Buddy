package com.example.financebuddy.ui.common;

import android.widget.EditText;
import com.example.financebuddy.domain.FinanceMath;
import java.math.BigDecimal;

/** Money and text-field helpers shared by every screen. Amounts are minor units; parsing is exact (BigDecimal). */
public final class Money {
    private Money() {}
    /** "UGX414,000" */
    public static String format(long minor, String currency) { return FinanceMath.formatMoney(minor, currency); }
    /** "414000" or "12.50": for pre-filling a field. */
    public static String plain(long minor, String currency) { return BigDecimal.valueOf(minor, FinanceMath.precision(currency)).toPlainString(); }
    /** "414,000": for tables whose heading already names the currency. */
    public static String bare(long minor, String currency) { return format(minor, currency).replace(currency, "").trim(); }
    /** A non-negative amount from a field, in minor units. */
    public static long parse(EditText field, String currency) {
        long value = FinanceMath.parseMoney(value(field), currency);
        if (value < 0) throw new IllegalArgumentException("Amounts must not be negative");
        return value;
    }
    public static String value(EditText field) { return field.getText().toString().trim(); }
    public static String required(EditText field, String message) {
        String text = value(field);
        if (text.isEmpty()) throw new IllegalArgumentException(message);
        return text;
    }
}
