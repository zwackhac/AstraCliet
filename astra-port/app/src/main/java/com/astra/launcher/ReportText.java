package com.astra.launcher;

/**
 * Inspection reports are line based and parsed back by the evidence exporter, so text taken
 * from an inspected file must never be able to start a new line.
 */
final class ReportText {
    private ReportText() { }

    static String oneLine(String value) {
        if (value == null) return "";
        return value.replaceAll("[\\p{Cc}\\u2028\\u2029]", "?");
    }
}
