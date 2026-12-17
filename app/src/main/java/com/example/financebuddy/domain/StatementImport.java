package com.example.financebuddy.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Phase 5 (R3.2): reading a CSV bank or mobile-money statement. Pure and file-format agnostic: the CSV is read,
 * the columns are guessed from the header (the user can correct them), each row becomes a dated money-in or
 * money-out line in minor units, and lines are matched against what is already recorded. Nothing here saves.
 */
public final class StatementImport {
    private StatementImport() {}

    // ---- 1. CSV ------------------------------------------------------------------------------------------

    public static final class Table {
        public final List<String> header;
        public final List<List<String>> rows;
        Table(List<String> header, List<List<String>> rows) { this.header = header; this.rows = rows; }
    }

    /**
     * RFC 4180 CSV with the delimiter guessed from the header line (comma, semicolon or tab). Quoted fields may
     * hold delimiters, doubled quotes and line breaks. Blank lines are skipped; a leading byte-order mark is dropped.
     * Lines above the real header (a bank's title, account number…) are skipped: the header is the first line
     * with at least two non-empty cells that also has the most cells among the first lines.
     */
    public static Table read(String text) {
        if (text.startsWith("﻿")) text = text.substring(1);
        char delimiter = guessDelimiter(text);
        List<List<String>> all = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false, any = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') { if (i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; } else quoted = false; }
                else cell.append(c);
            } else if (c == '"' && cell.toString().trim().isEmpty()) { quoted = true; cell.setLength(0); any = true; }
            else if (c == delimiter) { row.add(cell.toString().trim()); cell.setLength(0); any = true; }
            else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString().trim()); cell.setLength(0);
                if (any || row.size() > 1 || !row.get(0).isEmpty()) all.add(row);
                row = new ArrayList<>(); any = false;
            } else { cell.append(c); any = true; }
        }
        if (quoted) throw new IllegalArgumentException("The file ends inside a quoted value");
        row.add(cell.toString().trim());
        if (any || row.size() > 1 || !row.get(0).isEmpty()) all.add(row);
        all.removeIf(r -> r.stream().allMatch(String::isEmpty));
        if (all.isEmpty()) throw new IllegalArgumentException("The file is empty");
        int headerAt = 0, widest = 0;
        for (int i = 0; i < Math.min(all.size(), 15); i++) {
            int filled = 0; for (String s : all.get(i)) if (!s.isEmpty()) filled++;
            if (filled >= 2 && filled > widest) { widest = filled; headerAt = i; }
        }
        List<String> header = all.get(headerAt);
        List<List<String>> rows = new ArrayList<>();
        for (int i = headerAt + 1; i < all.size(); i++) {
            List<String> r = new ArrayList<>(all.get(i));
            while (r.size() < header.size()) r.add("");
            rows.add(r);
        }
        return new Table(header, rows);
    }

    private static char guessDelimiter(String text) {
        int end = 0;
        for (int lines = 0; end < text.length() && lines < 15; end++) if (text.charAt(end) == '\n') lines++;
        String head = text.substring(0, end);
        char best = ','; int bestCount = -1;
        for (char d : new char[]{',', ';', '\t'}) {
            int count = 0; boolean q = false;
            for (char c : head.toCharArray()) { if (c == '"') q = !q; else if (c == d && !q) count++; }
            if (count > bestCount) { best = d; bestCount = count; }
        }
        return best;
    }

    // ---- 2. Columns and formats ----------------------------------------------------------------------------

    public static final int NONE = -1;

    /** Which column holds what; NONE when absent. Either {@code amount} (signed) or {@code debit}/{@code credit}. */
    public static final class Mapping {
        public int date = NONE, description = NONE, amount = NONE, debit = NONE, credit = NONE, reference = NONE, fee = NONE;
        public String dateFormat = "";
        /** More than one date format fits every row (e.g. 03/04/2027): the user should confirm. */
        public boolean dateAmbiguous;
        /** With a single signed amount column: true when money out is positive (some banks). */
        public boolean outIsPositive;
        public boolean complete() { return date != NONE && (amount != NONE || debit != NONE || credit != NONE); }
    }

    private static final String[][] NAMES = {
            {"date", "transaction date", "trans date", "value date", "posting date", "posted", "txn date", "completion time", "initiation time", "time"},
            {"description", "details", "detail", "narration", "narrative", "particulars", "memo", "remarks", "transaction details", "to/from", "name", "payee"},
            {"amount", "transaction amount", "amount (ugx)", "amt"},
            {"debit", "withdrawal", "withdrawals", "money out", "paid out", "out", "dr", "debit amount"},
            {"credit", "deposit", "deposits", "money in", "paid in", "in", "cr", "credit amount"},
            {"reference", "ref", "ref no", "reference number", "transaction id", "txn id", "receipt", "receipt no", "id", "transaction reference"},
            {"fee", "fees", "charge", "charges", "transaction fee"}};

    private static String normal(String s) { return s.toLowerCase(Locale.ROOT).replace('_', ' ').replaceAll("[.:#]", "").replaceAll("\\s+", " ").trim(); }

    /** Guesses the columns from the header names and the date format from the date column. */
    public static Mapping detect(Table t) {
        Mapping m = new Mapping();
        int[] found = {NONE, NONE, NONE, NONE, NONE, NONE, NONE};
        for (int kind = 0; kind < NAMES.length; kind++)
            outer:
            for (String name : NAMES[kind])        // exact names first, in order of preference
                for (int c = 0; c < t.header.size(); c++)
                    if (normal(t.header.get(c)).equals(name) && !taken(found, c)) { found[kind] = c; break outer; }
        for (int kind = 0; kind < NAMES.length; kind++) if (found[kind] == NONE)
            outer:
            for (String name : NAMES[kind]) {
                if (name.length() < 4) continue;   // "in", "out", "dr", "id" only as whole names
                for (int c = 0; c < t.header.size(); c++)
                    if (normal(t.header.get(c)).contains(name) && !taken(found, c)) { found[kind] = c; break outer; }
            }
        m.date = found[0]; m.description = found[1]; m.amount = found[2]; m.debit = found[3]; m.credit = found[4]; m.reference = found[5]; m.fee = found[6];
        if (m.amount != NONE && (m.debit != NONE || m.credit != NONE)) m.amount = NONE;   // split columns win
        if (m.date != NONE) {
            List<String> formats = dateFormats(t, m.date);
            m.dateFormat = formats.isEmpty() ? "" : formats.get(0);
            m.dateAmbiguous = formats.size() > 1;
        }
        return m;
    }
    private static boolean taken(int[] found, int c) { for (int f : found) if (f == c) return true; return false; }

    /** Date formats the importer understands; day-first comes before month-first (East African statements). */
    public static final String[] DATE_FORMATS = {"yyyy-MM-dd", "dd/MM/yyyy", "MM/dd/yyyy", "dd-MM-yyyy", "dd.MM.yyyy", "yyyy/MM/dd",
            "d MMM yyyy", "dd-MMM-yyyy", "dd MMM yyyy", "d-MMM-yy", "dd/MM/yy", "MMM d, yyyy"};

    /**
     * The formats that read the most non-empty cells of the column (ignoring a time part), best first. Most, not all:
     * one mistyped date must not hide the format; that row is reported as a problem instead.
     */
    public static List<String> dateFormats(Table t, int column) {
        List<String> ok = new ArrayList<>();
        int best = 0;
        for (String f : DATE_FORMATS) {
            int read = 0;
            for (List<String> r : t.rows) {
                String v = column < r.size() ? r.get(column) : "";
                if (!v.isEmpty() && parseDate(v, f) != null) read++;
            }
            if (read > best) { best = read; ok.clear(); }
            if (read == best && read > 0) ok.add(f);
        }
        return ok;
    }

    /** The date in {@code value} read with {@code format}; a trailing time ("14:05", "T09:00:00") is ignored. Null if it doesn't fit. */
    public static LocalDate parseDate(String value, String format) {
        String v = value.trim();
        int t = v.indexOf('T'); if (t == 10 && v.length() > 10) v = v.substring(0, 10);
        String[] parts = v.split("\\s+");
        StringBuilder kept = new StringBuilder();
        for (String p : parts) { if (p.matches("\\d{1,2}:\\d{2}(:\\d{2})?([.,]\\d+)?") || p.matches("(?i)[ap]m")) continue; if (kept.length() > 0) kept.append(' '); kept.append(p); }
        try {
            // STRICT: 31/02 is an error, not 28 Feb. Strict needs "u" (proleptic year) instead of "y" (year of era).
            DateTimeFormatter f = new java.time.format.DateTimeFormatterBuilder().parseCaseInsensitive()
                    .appendPattern(format.replace('y', 'u')).toFormatter(Locale.ENGLISH).withResolverStyle(java.time.format.ResolverStyle.STRICT);
            return LocalDate.parse(kept.toString(), f);
        }
        catch (DateTimeParseException | IllegalArgumentException e) { return null; }
    }

    /**
     * An amount in minor units with its sign: "1,500", "-1,500", "(1,500)", "1,500 DR", "UGX 1,500.00", "1 500".
     * Null for an empty cell. More decimals than the currency has (other than zeros) is an error.
     */
    public static Long parseAmount(String value, String currency) {
        String v = value.trim();
        if (v.isEmpty() || v.equals("-")) return null;
        boolean negative = false;
        String upper = v.toUpperCase(Locale.ROOT);
        if (upper.endsWith("DR")) { negative = true; v = v.substring(0, v.length() - 2); }
        else if (upper.endsWith("CR")) v = v.substring(0, v.length() - 2);
        v = v.replaceAll("(?i)[a-z]{3}", "").replace(" ", "").replace(" ", "").replace(",", "").trim();
        if (v.startsWith("(") && v.endsWith(")")) { negative = !negative; v = v.substring(1, v.length() - 1); }
        if (v.startsWith("-")) { negative = !negative; v = v.substring(1); }
        else if (v.startsWith("+")) v = v.substring(1);
        if (v.endsWith("-")) { negative = !negative; v = v.substring(0, v.length() - 1); }
        if (!v.matches("\\d+(\\.\\d+)?")) throw new IllegalArgumentException("Not an amount: " + value);
        BigDecimal minor = new BigDecimal(v).movePointRight(FinanceMath.precision(currency));
        if (minor.stripTrailingZeros().scale() > 0) throw new IllegalArgumentException("Too many decimals for " + currency + ": " + value);
        long m = minor.setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        return negative ? -m : m;
    }

    // ---- 3. Lines -------------------------------------------------------------------------------------------

    public static final class Line {
        /** 1-based row in the file's data (after the header). */
        public final int row;
        public final LocalDate date;
        public final String description, reference;
        /** Positive, minor units. */
        public final long amount;
        public final boolean moneyIn, fee;
        /** Stable identity for "already imported": the reference, else date/amount/direction/description and its repeat number. */
        public final String key;
        Line(int row, LocalDate date, String description, String reference, long amount, boolean moneyIn, boolean fee, String key) {
            this.row = row; this.date = date; this.description = description; this.reference = reference; this.amount = amount;
            this.moneyIn = moneyIn; this.fee = fee; this.key = key;
        }
    }

    public static final class Problem {
        public final int row; public final String message;
        Problem(int row, String message) { this.row = row; this.message = message; }
    }

    public static final class Result {
        public final List<Line> lines = new ArrayList<>();
        public final List<Problem> problems = new ArrayList<>();
    }

    /**
     * Turns rows into lines. Rows with neither amount (balance lines, totals) are skipped silently; rows whose
     * date or amount can't be read are reported, never guessed. A fee column becomes its own money-out line.
     */
    public static Result lines(Table t, Mapping m, String currency) {
        if (!m.complete()) throw new IllegalArgumentException("Choose the date column and an amount column");
        if (m.dateFormat.isEmpty()) throw new IllegalArgumentException("Choose the date format");
        Result result = new Result();
        Map<String, Integer> repeats = new HashMap<>();
        for (int i = 0; i < t.rows.size(); i++) {
            List<String> r = t.rows.get(i);
            int n = i + 1;
            try {
                Long signed = null;
                if (m.amount != NONE) {
                    Long a = parseAmount(cell(r, m.amount), currency);
                    if (a != null) signed = m.outIsPositive ? -a : a;
                } else {
                    Long out = m.debit == NONE ? null : parseAmount(cell(r, m.debit), currency);
                    Long in = m.credit == NONE ? null : parseAmount(cell(r, m.credit), currency);
                    long net = (in == null ? 0 : Math.abs(in)) - (out == null ? 0 : Math.abs(out));
                    if (in != null || out != null) signed = net;
                }
                Long fee = m.fee == NONE ? null : parseAmount(cell(r, m.fee), currency);
                if ((signed == null || signed == 0) && (fee == null || fee == 0)) continue;   // balance, total or empty row
                String dateText = cell(r, m.date);
                LocalDate date = parseDate(dateText, m.dateFormat);
                if (date == null) { result.problems.add(new Problem(n, "Date not read: \"" + dateText + "\"")); continue; }
                String description = m.description == NONE ? "" : cell(r, m.description).replaceAll("\\s+", " ");
                String reference = m.reference == NONE ? "" : cell(r, m.reference);
                if (signed != null && signed != 0) {
                    boolean in = signed > 0;
                    result.lines.add(new Line(n, date, description, reference, Math.abs(signed), in, false, key(date, Math.abs(signed), in, description, reference, false, repeats)));
                }
                if (fee != null && fee != 0)
                    result.lines.add(new Line(n, date, "Fee" + (description.isEmpty() ? "" : ": " + description), reference, Math.abs(fee), false, true,
                            key(date, Math.abs(fee), false, description, reference, true, repeats)));
            } catch (IllegalArgumentException | ArithmeticException e) {
                result.problems.add(new Problem(n, e.getMessage() == null ? "Amount not read" : e.getMessage()));
            }
        }
        return result;
    }
    private static String cell(List<String> r, int c) { return c >= 0 && c < r.size() ? r.get(c) : ""; }

    private static String key(LocalDate date, long amount, boolean in, String description, String reference, boolean fee, Map<String, Integer> repeats) {
        String base = reference.isEmpty()
                ? "row:" + date + "|" + amount + "|" + (in ? "in" : "out") + "|" + description.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim()
                : "ref:" + reference.trim();
        if (fee) base += "#fee";
        int seen = repeats.merge(base, 1, Integer::sum);
        return seen == 1 ? base : base + "#" + seen;   // two identical taxi rides the same day are two lines
    }

    // ---- 4. Matching against what is recorded ---------------------------------------------------------------

    /** Something already recorded, as matching needs it. */
    public static final class Existing {
        public final long id; public final LocalDate date; public final long amount; public final boolean moneyIn; public final String importKey;
        public Existing(long id, LocalDate date, long amount, boolean moneyIn, String importKey) {
            this.id = id; this.date = date; this.amount = amount; this.moneyIn = moneyIn; this.importKey = importKey == null ? "" : importKey;
        }
    }

    public enum Status { NEW, LIKELY_DUPLICATE, ALREADY_IMPORTED }

    public static final class Match {
        public final Line line; public final Status status; public final Existing existing;
        Match(Line line, Status status, Existing existing) { this.line = line; this.status = status; this.existing = existing; }
    }

    /**
     * ALREADY_IMPORTED when a record carries the line's key (this file was imported before). LIKELY_DUPLICATE when
     * a record without an import key has the same amount and direction within a day — each record pairs with at
     * most one line, nearest date first, so two equal payments don't hide each other. Everything else is NEW.
     */
    public static List<Match> match(List<Line> lines, List<Existing> existing) {
        Map<String, Existing> byKey = new HashMap<>();
        for (Existing e : existing) if (!e.importKey.isEmpty()) byKey.put(e.importKey, e);
        Set<Long> claimed = new HashSet<>();
        Match[] out = new Match[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            Existing e = byKey.get(lines.get(i).key);
            if (e != null) { out[i] = new Match(lines.get(i), Status.ALREADY_IMPORTED, e); claimed.add(e.id * 2 + (e.moneyIn ? 1 : 0)); }
        }
        for (int gap = 0; gap <= 1; gap++)
            for (int i = 0; i < lines.size(); i++) {
                if (out[i] != null) continue;
                Line l = lines.get(i);
                for (Existing e : existing) {
                    long id = e.id * 2 + (e.moneyIn ? 1 : 0);
                    if (!e.importKey.isEmpty() || claimed.contains(id) || e.moneyIn != l.moneyIn || e.amount != l.amount) continue;
                    if (Math.abs(ChronoUnit.DAYS.between(e.date, l.date)) != gap) continue;
                    out[i] = new Match(l, Status.LIKELY_DUPLICATE, e); claimed.add(id); break;
                }
            }
        List<Match> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) result.add(out[i] != null ? out[i] : new Match(lines.get(i), Status.NEW, null));
        return result;
    }

    /** The key stored on a record: scoped to the wallet, so reference 1001 in two wallets are two lines. */
    public static String storedKey(long walletId, String lineKey) { return walletId + ":" + lineKey; }

    /** A stored key back to the line key, if it belongs to this wallet; else null. */
    public static String lineKey(long walletId, String storedKey) {
        String prefix = walletId + ":";
        return storedKey != null && storedKey.startsWith(prefix) ? storedKey.substring(prefix.length()) : null;
    }
}
