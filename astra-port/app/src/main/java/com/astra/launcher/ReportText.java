package com.astra.launcher;

/**
 * Inspection reports are line based and parsed back by the evidence exporter, so text taken
 * from an inspected file must never be able to start a new line.
 */
final class ReportText {
    private ReportText() { }

    static String oneLine(String value) {
        if (value == null) return "";
        StringBuilder result = new StringBuilder(value.length());
        value.codePoints().forEach(c -> {
            // Controls, invisible and bidi format characters, separators, lone surrogates.
            int type = Character.getType(c);
            if (type == Character.CONTROL || type == Character.FORMAT
                    || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR
                    || type == Character.SURROGATE) {
                result.append(String.format(java.util.Locale.ROOT, "<U+%04X>", c));
            } else {
                result.appendCodePoint(c);
            }
        });
        return result.toString();
    }
}
