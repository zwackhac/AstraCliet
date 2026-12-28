package com.astra.launcher;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class SafeBinaryPatchEngineTest {
    @Test public void previewAndApplyToCopyPreserveSourceAndCreateBackup() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-test").toFile();
        File source = new File(dir, "source.bin");
        File backup = new File(dir, "backup.bin");
        File output = new File(dir, "patched.bin");
        byte[] original = new byte[] {10, 20, 30, 40, 50};
        Files.write(source.toPath(), original);

        SafeBinaryPatchEngine.Result preview = SafeBinaryPatchEngine.preview(
                source, 1, new byte[] {20, 30}, new byte[] {7, 8});
        assertTrue(preview.expectedBytesMatched);
        assertArrayEquals(original, Files.readAllBytes(source.toPath()));

        SafeBinaryPatchEngine.applyToCopy(source, backup, output, 1,
                new byte[] {20, 30}, new byte[] {7, 8});
        assertArrayEquals(original, Files.readAllBytes(source.toPath()));
        assertArrayEquals(original, Files.readAllBytes(backup.toPath()));
        assertArrayEquals(new byte[] {10, 7, 8, 40, 50}, Files.readAllBytes(output.toPath()));
    }

    @Test public void rejectsMismatchedExpectedBytesWithoutWritingOutput() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-reject").toFile();
        File source = new File(dir, "source.bin");
        File backup = new File(dir, "backup.bin");
        File output = new File(dir, "patched.bin");
        Files.write(source.toPath(), new byte[] {1, 2, 3});

        try {
            SafeBinaryPatchEngine.applyToCopy(source, backup, output, 1,
                    new byte[] {9}, new byte[] {8});
            fail("Expected mismatch to reject patch");
        } catch (java.io.IOException expected) {
            assertFalse(backup.exists());
            assertFalse(output.exists());
        }
    }

    @Test public void rollbackCreatesVerifiedCopy() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-rollback").toFile();
        File backup = new File(dir, "backup.bin");
        File restored = new File(dir, "restored.bin");
        byte[] bytes = new byte[] {4, 5, 6};
        Files.write(backup.toPath(), bytes);

        SafeBinaryPatchEngine.rollbackToCopy(backup, restored);
        assertArrayEquals(bytes, Files.readAllBytes(restored.toPath()));
    }

    @Test public void rejectsUnequalByteLengthsAndOutOfBoundsRanges() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-bounds").toFile();
        File source = new File(dir, "source.bin");
        Files.write(source.toPath(), new byte[] {1, 2});
        try {
            SafeBinaryPatchEngine.preview(source, 0, new byte[] {1}, new byte[] {2, 3});
            fail("Expected unequal lengths to reject");
        } catch (IllegalArgumentException expected) { }
        try {
            SafeBinaryPatchEngine.preview(source, 2, new byte[] {1}, new byte[] {2});
            fail("Expected out-of-bounds to reject");
        } catch (java.io.IOException expected) { }
    }
}
