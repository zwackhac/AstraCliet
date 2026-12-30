package com.astra.launcher.packs;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.*;

public final class PackRepositoryValidationTest {
    @Test
    public void acceptsSupportedExtensionsWithoutCaseSensitivity() throws Exception {
        assertEquals("My Pack.mcpack", PackRepository.normalizeName("My Pack.mcpack"));
        assertEquals("Addon.MCADDON", PackRepository.normalizeName("Addon.MCADDON"));
    }

    @Test
    public void acceptsCommonDownloadNames() throws Exception {
        assertEquals("pack (1).mcpack", PackRepository.normalizeName("pack (1).mcpack"));
        assertEquals("Pak\u00e9 [v2].mcaddon", PackRepository.normalizeName("Pak\u00e9 [v2].mcaddon"));
    }

    @Test
    public void rejectsTraversalAndUnsupportedNames() {
        assertInvalid("../outside.mcpack");
        assertInvalid("folder/pack.mcpack");
        assertInvalid("pack.zip");
        assertInvalid("pack.mcpack/../other.mcpack");
        assertInvalid("");
        assertInvalid(null);
    }

    @Test
    public void acceptsSafeZipEntryPaths() {
        assertTrue(PackRepository.isSafeEntryPath("manifest.json"));
        assertTrue(PackRepository.isSafeEntryPath("textures/blocks/stone.png"));
        assertTrue(PackRepository.isSafeEntryPath("nested/addon/manifest.json"));
    }

    @Test
    public void rejectsUnsafeZipEntryPaths() {
        assertFalse(PackRepository.isSafeEntryPath("../manifest.json"));
        assertFalse(PackRepository.isSafeEntryPath("nested/../../outside.txt"));
        assertFalse(PackRepository.isSafeEntryPath("/absolute/file"));
        assertFalse(PackRepository.isSafeEntryPath("C:/windows/file"));
        assertFalse(PackRepository.isSafeEntryPath("folder\\file"));
        assertFalse(PackRepository.isSafeEntryPath(""));
        assertFalse(PackRepository.isSafeEntryPath(null));
    }

    private static void assertInvalid(String name) {
        try {
            PackRepository.normalizeName(name);
            fail("Expected invalid pack filename: " + name);
        } catch (IOException expected) {
            // Expected validation failure.
        }
    }
}
