package com.astra.launcher;

import java.nio.charset.StandardCharsets;

/** Rules for names of files kept in ASTRA's private directories. */
public final class SafeFileNames {
    // Android file systems allow 255 bytes per name; leave some headroom.
    private static final int MAX_NAME_BYTES = 240;

    private SafeFileNames() { }

    /** Accepts any language and punctuation, but no separators, control or reserved characters. */
    public static boolean isSafe(String name) {
        return name != null && !name.isEmpty() && !name.startsWith(".")
                && name.getBytes(StandardCharsets.UTF_8).length <= MAX_NAME_BYTES
                && name.chars().noneMatch(c ->
                        Character.isISOControl(c) || "/\\:*?\"<>|".indexOf(c) >= 0);
    }
}
