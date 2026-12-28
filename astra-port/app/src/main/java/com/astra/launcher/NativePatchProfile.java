package com.astra.launcher;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable description of one reviewed Minecraft native build.
 * A profile is useful only when its binary identity and symbol fingerprints
 * were independently verified. The repository intentionally ships no active
 * profiles until a real target APK has been audited.
 */
public final class NativePatchProfile {
    public final String packageName;
    public final String versionCode;
    public final String abi;
    public final String minecraftLibrarySha256;
    public final Map<String, String> verifiedSymbolFingerprints;
    public final boolean reviewed;

    public NativePatchProfile(String packageName, String versionCode, String abi,
                               String minecraftLibrarySha256,
                               Map<String, String> verifiedSymbolFingerprints,
                               boolean reviewed) {
        this.packageName = requireText(packageName, "packageName");
        this.versionCode = requireText(versionCode, "versionCode");
        this.abi = requireText(abi, "abi");
        this.minecraftLibrarySha256 = requireSha256(minecraftLibrarySha256);
        Map<String, String> copy = new LinkedHashMap<>();
        if (verifiedSymbolFingerprints != null) {
            for (Map.Entry<String, String> entry : verifiedSymbolFingerprints.entrySet()) {
                String symbol = requireText(entry.getKey(), "symbol name");
                String fingerprint = requireText(entry.getValue(), "symbol fingerprint");
                copy.put(symbol, fingerprint);
            }
        }
        this.verifiedSymbolFingerprints = Collections.unmodifiableMap(copy);
        this.reviewed = reviewed;
    }

    public boolean matches(String packageName, String versionCode, String abi,
                           String minecraftLibrarySha256) {
        return reviewed
                && !verifiedSymbolFingerprints.isEmpty()
                && this.packageName.equals(packageName)
                && this.versionCode.equals(versionCode)
                && this.abi.equals(abi)
                && this.minecraftLibrarySha256.equalsIgnoreCase(minecraftLibrarySha256 == null
                    ? "" : minecraftLibrarySha256);
    }

    private static String requireText(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(label + " is required");
        }
        return value.trim();
    }

    private static String requireSha256(String value) {
        String hash = requireText(value, "SHA-256");
        if (!hash.matches("(?i)[0-9a-f]{64}")) {
            throw new IllegalArgumentException("SHA-256 must contain exactly 64 hexadecimal characters");
        }
        return hash.toLowerCase(java.util.Locale.ROOT);
    }
}
