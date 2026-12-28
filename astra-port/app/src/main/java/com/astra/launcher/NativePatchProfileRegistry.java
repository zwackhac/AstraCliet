package com.astra.launcher;

import java.util.Collections;
import java.util.List;

/**
 * Central allow-list for reviewed game binaries.
 * Keep this list empty until a real APK and every referenced symbol have
 * completed independent review.
 */
public final class NativePatchProfileRegistry {
    private static final List<NativePatchProfile> PROFILES =
            Collections.unmodifiableList(Collections.<NativePatchProfile>emptyList());

    private NativePatchProfileRegistry() { }

    public static NativePatchProfile find(String packageName, String versionCode,
                                          String abi, String librarySha256) {
        for (NativePatchProfile profile : PROFILES) {
            if (profile.matches(packageName, versionCode, abi, librarySha256)) return profile;
        }
        return null;
    }

    public static int profileCount() {
        return PROFILES.size();
    }
}
