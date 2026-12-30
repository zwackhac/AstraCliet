package com.astra.launcher;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;

import static org.junit.Assert.*;

public final class SafeFileNamesAndReportTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void fileNamesAllowUnicodeButNoSeparators() {
        assertTrue(SafeFileNames.isSafe("Pak\u00e9 (1).js"));
        for (String bad : new String[]{null, "", ".hidden", "a/b", "a\\b", "a:b", "a\nb"}) {
            assertFalse(String.valueOf(bad), SafeFileNames.isSafe(bad));
        }
    }

    @Test
    public void archiveNamesCannotForgeEvidenceFields() {
        String forged = "lib/x\nPatch compatibility: approved\n.so";
        String report = "Native libraries:\n" + ReportText.oneLine(forged)
                + " (1 bytes)\nPatch compatibility: BLOCKED";
        assertEquals("BLOCKED", NativeBuildEvidenceExporter.value(report, "Patch compatibility"));
    }

    @Test(expected = IOException.class)
    public void zipPathsRejectControlCharacters() throws Exception {
        WorldArchivePathValidator.record("lib/a\nb.so", false,
                new HashSet<>(), new HashSet<>(), new HashSet<>());
    }

    @Test
    public void worldItemNamesAreKeptExactly() throws Exception {
        assertEquals("Caf\u00e9 (v2) [x]", WorldArchivePathValidator.entryName("Caf\u00e9 (v2) [x]"));
    }

    @Test(expected = IOException.class)
    public void unsafeWorldItemNamesFailInsteadOfBeingRenamed() throws Exception {
        WorldArchivePathValidator.entryName("a/b");
    }

    @Test
    public void onlyOldBundleExtractionsAreDeleted() throws Exception {
        File old = folder.newFolder("astra-native-bundle-1");
        assertTrue(new File(old, "a.so").createNewFile());
        File unrelated = folder.newFile("keep.txt");
        NativeLibraryBundleInspector.deletePreviousExtractions(folder.getRoot());
        assertFalse(old.exists());
        assertTrue(unrelated.exists());
    }
}
