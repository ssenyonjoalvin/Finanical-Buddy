package com.example.financebuddy.ui.main;

import java.time.LocalDate;

/**
 * What Money › History shows. The filter sheet edits a copy (a draft); the screen only changes when the draft is applied,
 * so closing the sheet leaves everything as it was.
 */
final class HistoryFilter {
    static final String[] SHOW = {"All", "Income", "Expenses"};
    static final String DEFAULT_PERIOD = "This month", CUSTOM = "Custom range";

    /** An index into {@link #SHOW}. */
    int show;
    String period, currency;
    /** Used only when the period is {@link #CUSTOM}. */
    LocalDate start, end;

    HistoryFilter(int show, String period, String currency, LocalDate start, LocalDate end) {
        this.show = show; this.period = period; this.currency = currency; this.start = start; this.end = end;
    }

    /** Everything, this month. The currency stays: it is the app's currency, not a way to narrow the list. */
    void reset() { show = 0; period = DEFAULT_PERIOD; }

    /** The line above the list, so a filter in use is never hidden: "Expenses · Last month · UGX". */
    String summary() { return (show == 0 ? "All entries" : SHOW[show]) + " · " + period + " · " + currency; }

    /** Why the draft cannot be applied, or null. */
    String problem() { return CUSTOM.equals(period) && end.isBefore(start) ? "The end date must be on or after the start date" : null; }
}
