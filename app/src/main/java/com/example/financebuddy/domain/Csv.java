package com.example.financebuddy.domain;

/** CSV rows for exports. Every cell is quoted; text that a spreadsheet would run as a formula is neutralised
 *  with a leading apostrophe, while plain negative numbers stay numbers (D18). */
public final class Csv {
    private Csv() {}
    public static void row(StringBuilder out, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) out.append(',');
            String value = values[i] == null ? "" : values[i];
            if (value.startsWith("=") || value.startsWith("+") || value.startsWith("@") || (value.startsWith("-") && !value.matches("-\\d+(\\.\\d+)?")))
                value = "'" + value;
            out.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        out.append('\n');
    }
}
