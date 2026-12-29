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
}
