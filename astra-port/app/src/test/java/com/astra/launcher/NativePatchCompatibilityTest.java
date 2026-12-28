package com.astra.launcher;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativePatchCompatibilityTest {
    @Test
    public void rejectsWrongPackage() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate("not.minecraft", "2671", true, true);
        assertFalse(result.allowed);
        assertTrue(result.reason.contains("Wrong package"));
    }

    @Test
    public void rejectsMissingArmv7Libraries() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate("com.mojang.minecraftpe", "2671", false, true);
        assertFalse(result.allowed);
        assertTrue(result.reason.contains("armeabi-v7a"));
    }

    @Test
    public void rejectsMissingMinecraftLibrary() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate("com.mojang.minecraftpe", "2671", true, false);
        assertFalse(result.allowed);
        assertTrue(result.reason.contains("libminecraftpe.so"));
    }

    @Test
    public void keepsUnverifiedBuildBlocked() {
        NativePatchCompatibility.Result result =
                NativePatchCompatibility.evaluate("com.mojang.minecraftpe", "2671", true, true);
        assertFalse(result.allowed);
        assertTrue(result.reason.contains("No reviewed native profile"));
        assertFalse(result.profileMatched);
    }

    @Test
    public void profileMatchStillDoesNotEnableUnimplementedRuntimePatching() {
        String hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        NativePatchProfile profile = new NativePatchProfile(
                "com.mojang.minecraftpe", "2671", "armeabi-v7a", hash,
                java.util.Collections.singletonMap("JNI_OnLoad", "reviewed-fingerprint"), true);
        NativePatchCompatibility.Result result = NativePatchCompatibility.evaluate(
                "com.mojang.minecraftpe", "2671", true, true,
                "armeabi-v7a", hash, profile);

        assertFalse(result.allowed);
        assertTrue(result.profileMatched);
        assertTrue(result.reason.contains("runtime patching remains disabled"));
    }
}
