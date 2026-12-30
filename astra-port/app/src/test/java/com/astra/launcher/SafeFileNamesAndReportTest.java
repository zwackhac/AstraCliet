package com.astra.launcher;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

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

    @Test
    public void invisibleAndBidiCharactersAreShownInReports() {
        assertEquals("lib<U+202E>os.so", ReportText.oneLine("lib\u202Eos.so"));
        assertEquals("a<U+200B><U+2066><U+FEFF>b", ReportText.oneLine("a\u200B\u2066\uFEFFb"));
        assertEquals("<U+E0041>", ReportText.oneLine(new String(Character.toChars(0xE0041))));
        assertEquals("Caf\u00e9 \ud83d\ude00", ReportText.oneLine("Caf\u00e9 \ud83d\ude00"));
    }

    @Test(timeout = 20_000)
    public void secondBundleInspectionWaitsForTheFirst() throws Exception {
        File cache = folder.newFolder("cache");
        CountDownLatch firstCopying = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch secondCopying = new CountDownLatch(1);
        AtomicReference<String> firstReport = new AtomicReference<>();
        Thread first = new Thread(() -> firstReport.set(
                NativeLibraryBundleInspector.inspectInCache(cache, destination -> {
                    firstCopying.countDown();
                    try { release.await(); } catch (InterruptedException e) { throw new IOException(e); }
                    writeZip(destination);
                })));
        first.start();
        firstCopying.await();
        Thread second = new Thread(() -> NativeLibraryBundleInspector.inspectInCache(cache,
                destination -> {
                    secondCopying.countDown();
                    writeZip(destination);
                }));
        second.start();
        assertFalse(secondCopying.await(300, TimeUnit.MILLISECONDS));
        release.countDown();
        first.join();
        second.join();
        assertTrue(firstReport.get(), firstReport.get().startsWith("Native library bundle inspection complete"));
    }

    private static void writeZip(File destination) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(destination))) {
            zip.putNextEntry(new ZipEntry("readme.txt"));
            zip.closeEntry();
        }
    }
}
