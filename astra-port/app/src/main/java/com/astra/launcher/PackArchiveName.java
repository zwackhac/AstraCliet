package com.astra.launcher;

import java.util.Locale;

/** Case-insensitive filename validation for supported Bedrock pack archives. */
public final class PackArchiveName {
    private PackArchiveName() { }

    public static boolean isSupported(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mcpack") || lower.endsWith(".mcaddon");
    }
}
