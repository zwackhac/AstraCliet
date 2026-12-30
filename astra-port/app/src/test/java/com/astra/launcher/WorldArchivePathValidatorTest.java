package com.astra.launcher;

import org.junit.Test;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public final class WorldArchivePathValidatorTest {
    private final Set<String> seen = new HashSet<>();
    private final Set<String> files = new HashSet<>();
    private final Set<String> directories = new HashSet<>();

    @Test
    public void acceptsNormalNestedWorldEntries() throws Exception {
        assertEquals("db", add("db/", true));
        assertEquals("db/leveldb", add("db/leveldb/", true));
        assertEquals("level.dat", add("level.dat", false));
        assertEquals("db/leveldb/CURRENT", add("db/leveldb/CURRENT", false));
    }

    @Test
    public void rejectsDuplicateEntriesWithOrWithoutTrailingSlash() throws Exception {
        add("db/", true);
        expectInvalid("db", true);
    }

    @Test
    public void rejectsFileUsedAsDirectoryAncestor() throws Exception {
        add("db", false);
        expectInvalid("db/CURRENT", false);
        expectInvalid("db/", true);
    }

    @Test
    public void rejectsFileThatConflictsWithPreviouslySeenChildren() throws Exception {
        add("db/CURRENT", false);
        expectInvalid("db", false);
    }

    @Test
    public void rejectsUnsafePaths() {
        expectInvalid("../level.dat", false);
        expectInvalid("/absolute/level.dat", false);
        expectInvalid("db\\CURRENT", false);
        expectInvalid("db//CURRENT", false);
        expectInvalid("db/./CURRENT", false);
        expectInvalid("db/../level.dat", false);
        expectInvalid("C:/level.dat", false);
        expectInvalid("", false);
    }

    @Test
    public void permitsDirectoryEntryAfterImplicitParentWasUsed() throws Exception {
        add("db/CURRENT", false);
        assertEquals("db", add("db/", true));
    }

    private String add(String path, boolean directory) throws IOException {
        return WorldArchivePathValidator.record(path, directory, seen, files, directories);
    }

    private void expectInvalid(String path, boolean directory) {
        try {
            add(path, directory);
            fail("Expected invalid ZIP path: " + path);
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void entryCountLimitIsInclusive() throws Exception {
        WorldArchivePathValidator.requireEntryCount(WorldArchivePathValidator.MAX_ENTRIES);
        try {
            WorldArchivePathValidator.requireEntryCount(WorldArchivePathValidator.MAX_ENTRIES + 1);
            org.junit.Assert.fail("Expected the entry limit");
        } catch (java.io.IOException expected) {
            org.junit.Assert.assertTrue(expected.getMessage().contains("too many"));
        }
    }

    @Test(expected = java.io.IOException.class)
    public void missingStreamFailsWithIoException() throws Exception {
        WorldArchivePathValidator.requireStream(null);
    }

    // NFC and NFD spellings are different names here: nothing is normalized or merged.
    // Whether a given device's storage treats them as one file is not tested.
    @Test
    public void unicodeAndUnusualNamesSurviveAZipRoundTripUnchanged() throws Exception {
        String[] names = {
                "caf\u00e9.txt", "cafe\u0301.txt",          // NFC, NFD
                "\uff0e\uff0e", "a\uff0fb",                  // full-width dots and slash
                "\ud83d\udc68\u200d\ud83d\udc69",            // emoji joined by ZWJ
                "lib\u202eos.so", " leading and trailing. ", "..hidden", "a?*\"<>|b"
        };
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes)) {
            for (String name : names) {
                zip.putNextEntry(new java.util.zip.ZipEntry(
                        WorldArchivePathValidator.entryName(name)));
                zip.closeEntry();
            }
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.Set<String> files = new java.util.HashSet<>();
        java.util.Set<String> directories = new java.util.HashSet<>();
        java.util.List<String> read = new java.util.ArrayList<>();
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                read.add(WorldArchivePathValidator.record(
                        entry.getName(), false, seen, files, directories));
            }
        }
        org.junit.Assert.assertEquals(java.util.Arrays.asList(names), read);
    }
}
