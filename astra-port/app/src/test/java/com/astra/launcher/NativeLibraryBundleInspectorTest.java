package com.astra.launcher;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public final class NativeLibraryBundleInspectorTest {

    @Test
    public void scansAndExtractsVerifiedArmv7Libraries() throws Exception {
        File base = Files.createTempDirectory("astra-bundle-test").toFile();
        File zip = createZip(base, entry("lib/armeabi-v7a/libminecraftpe.so", elf32Arm()),
                entry("lib/armeabi-v7a/libc++_shared.so", elf32Arm()));
        File output = new File(base, "extracted");

        NativeLibraryBundleInspector.Report report =
                NativeLibraryBundleInspector.inspectArchive(zip, output);

        assertEquals(2, report.nativeLibraryCount);
        assertEquals(2, report.verifiedArmv7Count);
        assertEquals(0, report.verifiedArm64Count);
        assertEquals(0, report.invalidNativeHeaders);
        assertTrue(report.minecraftLibraryValid);
        assertEquals("armeabi-v7a", report.minecraftLibraryAbi);
        assertEquals(2, report.libraries.size());
        assertTrue(new File(output, "lib/armeabi-v7a/libminecraftpe.so").isFile());
        assertEquals(64L, new File(output, "lib/armeabi-v7a/libminecraftpe.so").length());
        assertTrue(report.minecraftLibrarySha256.matches("[0-9a-f]{64}"));
        deleteTree(base);
    }

    @Test
    public void derivesAbiFromElfRatherThanZipFolderName() throws Exception {
        File base = Files.createTempDirectory("astra-bundle-abi").toFile();
        File zip = createZip(base, entry("lib/arm64-v8a/mislabelled.so", elf32Arm()));

        NativeLibraryBundleInspector.Report report =
                NativeLibraryBundleInspector.inspectArchive(zip, new File(base, "extracted"));

        assertEquals(1, report.verifiedArmv7Count);
        assertEquals(0, report.verifiedArm64Count);
        assertEquals("armeabi-v7a", report.libraries.get(0).abi);
        deleteTree(base);
    }

    @Test
    public void rejectsZipSlipPathsAndRemovesPartialExtraction() throws Exception {
        File base = Files.createTempDirectory("astra-bundle-slip").toFile();
        File zip = createZip(base, entry("../escape.so", elf32Arm()));
        File output = new File(base, "extracted");

        try {
            NativeLibraryBundleInspector.inspectArchive(zip, output);
            fail("Expected unsafe path to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unsafe ZIP path"));
        }

        assertFalse(new File(base.getParentFile(), "escape.so").exists());
        assertFalse(output.exists());
        deleteTree(base);
    }

    @Test
    public void doesNotExtractNonSharedElfFiles() throws Exception {
        File base = Files.createTempDirectory("astra-bundle-type").toFile();
        File zip = createZip(base, entry("lib/armeabi-v7a/not-shared.so", elf32ArmWithType(1)));

        NativeLibraryBundleInspector.Report report =
                NativeLibraryBundleInspector.inspectArchive(zip, new File(base, "extracted"));

        assertEquals(1, report.nativeLibraryCount);
        assertEquals(0, report.verifiedArmv7Count);
        assertEquals(1, report.invalidNativeHeaders);
        assertTrue(report.libraries.isEmpty());
        deleteTree(base);
    }

    @Test
    public void marksMultipleMinecraftLibrariesAsAmbiguous() throws Exception {
        File base = Files.createTempDirectory("astra-bundle-duplicate-mc").toFile();
        File zip = createZip(base,
                entry("one/libminecraftpe.so", elf32Arm()),
                entry("two/libminecraftpe.so", elf32Arm()));

        NativeLibraryBundleInspector.Report report =
                NativeLibraryBundleInspector.inspectArchive(zip, new File(base, "extracted"));

        assertEquals(2, report.minecraftLibraryOccurrences);
        assertFalse(report.minecraftLibraryValid);
        assertEquals("ambiguous", report.minecraftLibraryAbi);
        assertTrue(report.minecraftLibraryPath.contains("ambiguous"));
        deleteTree(base);
    }

    @Test
    public void rejectsFileAndDirectoryPathCollisions() throws Exception {
        File base = Files.createTempDirectory("astra-bundle-collision").toFile();
        File zip = createZip(base,
                entry("lib", new byte[]{1}),
                entry("lib/armeabi-v7a/game.so", elf32Arm()));
        File output = new File(base, "extracted");

        try {
            NativeLibraryBundleInspector.inspectArchive(zip, output);
            fail("Expected file/directory collision to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("ZIP"));
        }
        assertFalse(output.exists());
        deleteTree(base);
    }

    private static File createZip(File directory, TestEntry... entries) throws IOException {
        File file = new File(directory, "bundle.zip");
        try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(file))) {
            for (TestEntry item : entries) {
                output.putNextEntry(new ZipEntry(item.path));
                output.write(item.bytes);
                output.closeEntry();
            }
        }
        return file;
    }

    private static TestEntry entry(String path, byte[] bytes) {
        return new TestEntry(path, bytes);
    }

    private static byte[] elf32Arm() {
        return elf32ArmWithType(3);
    }

    private static byte[] elf32ArmWithType(int type) {
        byte[] bytes = new byte[64];
        bytes[0] = 0x7f;
        bytes[1] = 'E';
        bytes[2] = 'L';
        bytes[3] = 'F';
        bytes[4] = 1; // ELF32
        bytes[5] = 1; // little endian
        bytes[6] = 1; // ELF version
        ByteBuffer header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        header.putShort(16, (short) type);
        header.putShort(18, (short) 40); // EM_ARM
        header.putInt(20, 1);
        header.putShort(40, (short) 52); // ELF32 header size
        return bytes;
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static final class TestEntry {
        final String path;
        final byte[] bytes;

        TestEntry(String path, byte[] bytes) {
            this.path = path;
            this.bytes = bytes;
        }
    }
}