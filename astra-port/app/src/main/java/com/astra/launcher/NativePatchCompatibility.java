package com.astra.launcher;

/**
 * Fail-closed compatibility gate for the legacy BlockLauncher native patch path.
 * A matching profile is necessary but not sufficient: runtime patching remains
 * disabled until the native adapter itself has been reviewed and implemented.
 */
public final class NativePatchCompatibility {
    private static final String EXPECTED_PACKAGE = "com.mojang.minecraftpe";

    private NativePatchCompatibility() { }

    public static Result evaluate(String packageName, String versionCode,
                                  boolean hasArmv7, boolean hasMinecraftNativeLibrary) {
        return evaluate(packageName, versionCode, hasArmv7, hasMinecraftNativeLibrary,
                null, null, null);
    }

    public static Result evaluate(String packageName, String versionCode,
                                  boolean hasArmv7, boolean hasMinecraftNativeLibrary,
                                  String abi, String minecraftLibrarySha256,
                                  NativePatchProfile profile) {
        if (!EXPECTED_PACKAGE.equals(packageName)) {
            return new Result(false, false, "Wrong package; expected " + EXPECTED_PACKAGE);
        }
        if (!hasArmv7) {
            return new Result(false, false, "APK has no armeabi-v7a native libraries");
        }
        if (!hasMinecraftNativeLibrary) {
            return new Result(false, false, "libminecraftpe.so was not found in the APK");
        }
        if (profile == null || !profile.matches(packageName, versionCode, abi, minecraftLibrarySha256)) {
            return new Result(false, false,
                    "No reviewed native profile matches this exact version, ABI, and libminecraftpe.so SHA-256");
        }
        return new Result(false, true,
                "Binary profile matched, but runtime patching remains disabled until the native adapter is reviewed");
    }

    public static final class Result {
        public final boolean allowed;
        public final boolean profileMatched;
        public final String reason;

        private Result(boolean allowed, boolean profileMatched, String reason) {
            this.allowed = allowed;
            this.profileMatched = profileMatched;
            this.reason = reason;
        }
    }
}
