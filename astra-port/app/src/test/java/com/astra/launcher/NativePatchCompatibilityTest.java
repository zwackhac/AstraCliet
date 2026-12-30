package com.astra.launcher;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativePatchCompatibilityTest {
    private static final String PACKAGE = "com.mojang.minecraftpe";
    private static final String VERSION = "2671";
    private static final String ABI = "armeabi-v7a";
    private static final String HASH =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    public void rejectsWrongPackage() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate("not.minecraft", VERSION, true, true);
        assertFalse(result.allowed);
        assertEquals("WRONG_PACKAGE", result.statusCode);
    }

    @Test
    public void rejectsUnavailableVersionIdentity() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate(PACKAGE, "unavailable", true, true,
                        ABI, HASH, null);
        assertFalse(result.allowed);
        assertEquals("VERSION_UNAVAILABLE", result.statusCode);
    }

    @Test
    public void rejectsMissingArmv7Libraries() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate(PACKAGE, VERSION, false, true);
        assertFalse(result.allowed);
        assertEquals("ARMV7_MISSING", result.statusCode);
    }

    @Test
    public void rejectsMissingMinecraftLibrary() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate(PACKAGE, VERSION, true, false);
        assertFalse(result.allowed);
        assertEquals("MINECRAFT_LIBRARY_MISSING", result.statusCode);
    }

    @Test
    public void rejectsNonArmv7MinecraftLibraryEvenWhenArmv7LibrariesArePresent() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate(PACKAGE, VERSION, true, true,
                        "arm64-v8a", HASH, null);
        assertFalse(result.allowed);
        assertEquals("UNSUPPORTED_ABI", result.statusCode);
        assertFalse(result.profileMatched);
    }

    @Test
    public void rejectsInvalidLibraryHash() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate(PACKAGE, VERSION, true, true,
                        ABI, "not-a-sha256", null);
        assertFalse(result.allowed);
        assertEquals("INVALID_LIBRARY_HASH", result.statusCode);
    }

    @Test
    public void keepsUnprofiledBuildBlocked() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate(PACKAGE, VERSION, true, true,
                        ABI, HASH, null);
        assertFalse(result.allowed);
        assertFalse(result.profileMatched);
        assertFalse(result.runtimeAdapterApproved);
        assertEquals("PROFILE_NOT_MATCHED", result.statusCode);
    }

    @Test
    public void profileMatchStillDoesNotEnableRuntimePatching() {
        NativePatchProfile profile = new NativePatchProfile(
                PACKAGE, VERSION, ABI, HASH,
                java.util.Collections.singletonMap("JNI_OnLoad", "reviewed-fingerprint"), true);
        NativePatchCompatibility.Result result = NativePatchCompatibility.evaluate(
                PACKAGE, VERSION, true, true, ABI, HASH, profile);

        assertFalse(result.allowed);
        assertTrue(result.profileMatched);
        assertFalse(result.runtimeAdapterApproved);
        assertEquals("RUNTIME_ADAPTER_NOT_APPROVED", result.statusCode);
        assertTrue(result.reason.contains("runtime patching remains disabled"));
    }

    @Test
    public void rejectsDifferentVersionOrLibraryHash() {
        NativePatchProfile profile = new NativePatchProfile(
                PACKAGE, VERSION, ABI, HASH,
                java.util.Collections.singletonMap("JNI_OnLoad", "reviewed-fingerprint"), true);

        NativePatchCompatibility.Result wrongVersion = NativePatchCompatibility.evaluate(
                PACKAGE, "2672", true, true, ABI, HASH, profile);
        NativePatchCompatibility.Result wrongHash = NativePatchCompatibility.evaluate(
                PACKAGE, VERSION, true, true, ABI,
                "1123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", profile);

        assertFalse(wrongVersion.allowed);
        assertFalse(wrongVersion.profileMatched);
        assertEquals("PROFILE_NOT_MATCHED", wrongVersion.statusCode);
        assertFalse(wrongHash.allowed);
        assertFalse(wrongHash.profileMatched);
        assertEquals("PROFILE_NOT_MATCHED", wrongHash.statusCode);
    }
}
