package com.astra.launcher;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.*;

public final class NativePatchProfileTest {
    private static final String HASH = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    public void matchesOnlyExactReviewedBinaryIdentity() {
        NativePatchProfile profile = new NativePatchProfile(
                "com.mojang.minecraftpe", "2671", "armeabi-v7a", HASH,
                Collections.singletonMap("JNI_OnLoad", "sha256:verified-fingerprint"), true);

        assertTrue(profile.matches("com.mojang.minecraftpe", "2671",
                "armeabi-v7a", HASH.toUpperCase(java.util.Locale.ROOT)));
        assertFalse(profile.matches("com.mojang.minecraftpe", "2672", "armeabi-v7a", HASH));
        assertFalse(profile.matches("com.mojang.minecraftpe", "2671", "arm64-v8a", HASH));
        assertFalse(profile.matches("com.mojang.minecraftpe", "2671", "armeabi-v7a",
                "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"));
    }

    @Test
    public void unreviewedOrSymbolFreeProfileNeverMatches() {
        NativePatchProfile unreviewed = new NativePatchProfile(
                "com.mojang.minecraftpe", "2671", "armeabi-v7a", HASH,
                Collections.singletonMap("JNI_OnLoad", "fingerprint"), false);
        NativePatchProfile noSymbols = new NativePatchProfile(
                "com.mojang.minecraftpe", "2671", "armeabi-v7a", HASH,
                Collections.<String, String>emptyMap(), true);

        assertFalse(unreviewed.matches("com.mojang.minecraftpe", "2671", "armeabi-v7a", HASH));
        assertFalse(noSymbols.matches("com.mojang.minecraftpe", "2671", "armeabi-v7a", HASH));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMalformedLibraryHash() {
        new NativePatchProfile("com.mojang.minecraftpe", "2671", "armeabi-v7a",
                "not-a-hash", Collections.singletonMap("JNI_OnLoad", "fingerprint"), true);
    }
}
