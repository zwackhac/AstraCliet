package com.astra.launcher;

/**
 * Read-only, fail-closed compatibility gate for the legacy native patch path.
 *
 * This checker can confirm binary identity only. It can never approve runtime
 * patching: a separate, reviewed runtime adapter does not exist in this build.
 */
public final class NativePatchCompatibility {
    private static final String EXPECTED_PACKAGE = "com.mojang.minecraftpe";
    private static final String EXPECTED_ABI = "armeabi-v7a";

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
            return blocked("WRONG_PACKAGE", false,
                    "Wrong package; expected " + EXPECTED_PACKAGE);
        }
        if (versionCode == null || versionCode.trim().isEmpty()
                || "unavailable".equalsIgnoreCase(versionCode.trim())) {
            return blocked("VERSION_UNAVAILABLE", false,
                    "Exact application version code is unavailable");
        }
        if (!hasArmv7) {
            return blocked("ARMV7_MISSING", false,
                    "APK has no verified armeabi-v7a native libraries");
        }
        if (!hasMinecraftNativeLibrary) {
            return blocked("MINECRAFT_LIBRARY_MISSING", false,
                    "libminecraftpe.so was not found in the APK");
        }
        if (!EXPECTED_ABI.equals(abi)) {
            return blocked("UNSUPPORTED_ABI", false,
                    "This ASTRA build only checks armeabi-v7a libminecraftpe.so binaries");
        }
        if (!isSha256(minecraftLibrarySha256)) {
            return blocked("INVALID_LIBRARY_HASH", false,
                    "A valid SHA-256 for libminecraftpe.so is required");
        }
        if (profile == null || !profile.matches(
                packageName, versionCode, abi, minecraftLibrarySha256)) {
            return blocked("PROFILE_NOT_MATCHED", false,
                    "No reviewed native profile matches this exact version, ABI, and libminecraftpe.so SHA-256");
        }

        // A profile match is an identity result, not runtime patch authorization.
        return blocked("RUNTIME_ADAPTER_NOT_APPROVED", true,
                "Binary profile matched, but runtime patching remains disabled because no reviewed runtime adapter is implemented");
    }

    private static boolean isSha256(String value) {
        return value != null && value.matches("(?i)[0-9a-f]{64}");
    }

    private static Result blocked(String statusCode, boolean profileMatched, String reason) {
        // Intentionally hard-coded false. No profile or caller can enable runtime patching.
        return new Result(false, profileMatched, false, statusCode, reason);
    }

    public static final class Result {
        /** Always false in this build; retained for existing UI integrations. */
        public final boolean allowed;
        public final boolean profileMatched;
        public final boolean runtimeAdapterApproved;
        public final String statusCode;
        public final String reason;

        private Result(boolean allowed, boolean profileMatched,
                       boolean runtimeAdapterApproved, String statusCode, String reason) {
            this.allowed = allowed;
            this.profileMatched = profileMatched;
            this.runtimeAdapterApproved = runtimeAdapterApproved;
            this.statusCode = statusCode;
            this.reason = reason;
        }
    }
}
