package com.astra.launcher;

import org.junit.Test;

import static org.junit.Assert.*;

public final class PackArchiveNameTest {
    @Test
    public void acceptsSupportedLowercaseExtensions() {
        assertTrue(PackArchiveName.isSupported("sample.mcpack"));
        assertTrue(PackArchiveName.isSupported("sample.mcaddon"));
    }

    @Test
    public void acceptsSupportedMixedCaseExtensions() {
        assertTrue(PackArchiveName.isSupported("sample.MCPACK"));
        assertTrue(PackArchiveName.isSupported("sample.McAddon"));
    }

    @Test
    public void rejectsOtherAndMissingNames() {
        assertFalse(PackArchiveName.isSupported("sample.zip"));
        assertFalse(PackArchiveName.isSupported("sample.mcworld"));
        assertFalse(PackArchiveName.isSupported(""));
        assertFalse(PackArchiveName.isSupported(null));
    }
}
