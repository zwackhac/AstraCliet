package com.astra.launcher;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Fail-closed compatibility gate for the legacy BlockLauncher native patch path.
 *
 * No Minecraft build is approved yet. A build must be explicitly reviewed and
 * added to the allow-list after its ARMv7 binary, symbols and layouts are verified.
 */
public final class NativePatchCompatibility {
    private static final String EXPECTED_PACKAGE = "com.mojang.minecraftpe";
    private static final Set<String> VERIFIED_VERSION_CODES =
            Collections.unmodifiableSet(new HashSet<String>());

    private NativePatchCompatibility() { }

    public static Result evaluate(String packageName, String versionCode,
                                  boolean hasArmv7, boolean hasMinecraftNativeLibrary) {
        if (!EXPECTED_PACKAGE.equals(packageName)) {
            return new Result(false, "Wrong package; expected " + EXPECTED_PACKAGE);
        }
        if (!hasArmv7) {
            return new Result(false, "APK has no armeabi-v7a native libraries");
        }
        if (!hasMinecraftNativeLibrary) {
            return new Result(false, "libminecraftpe.so was not found in the APK");
        }
        if (versionCode == null || !VERIFIED_VERSION_CODES.contains(versionCode)) {
            return new Result(false, "Build is not verified for native patching; binary symbols and layouts must be audited first");
        }
        return new Result(false, "Native patching remains disabled until a reviewed patch profile is implemented");
    }

    public static final class Result {
        public final boolean allowed;
        public final String reason;

        private Result(boolean allowed, String reason) {
            this.allowed = allowed;
            this.reason = reason;
        }
    }
}
