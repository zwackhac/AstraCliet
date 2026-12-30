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

    @Test public void refusesToOverwriteExistingBackupOrOutput() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-existing").toFile();
        File source = new File(dir, "source.bin");
        File backup = new File(dir, "backup.bin");
        File output = new File(dir, "patched.bin");
        byte[] original = new byte[] {3, 4, 5};
        Files.write(source.toPath(), original);
        Files.write(output.toPath(), new byte[] {99});

        try {
            SafeBinaryPatchEngine.applyToCopy(source, backup, output, 1,
                    new byte[] {4}, new byte[] {8});
            fail("Existing output must never be overwritten");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("already exists"));
        }
        assertFalse(backup.exists());
        assertArrayEquals(original, Files.readAllBytes(source.toPath()));
        assertArrayEquals(new byte[] {99}, Files.readAllBytes(output.toPath()));
    }

    @Test public void rollbackRefusesToOverwriteExistingDestination() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-rollback-existing").toFile();
        File backup = new File(dir, "backup.bin");
        File restored = new File(dir, "restored.bin");
        Files.write(backup.toPath(), new byte[] {1, 2, 3});
        Files.write(restored.toPath(), new byte[] {9});

        try {
            SafeBinaryPatchEngine.rollbackToCopy(backup, restored);
            fail("Existing rollback destination must not be overwritten");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("already exists"));
        }
        assertArrayEquals(new byte[] {9}, Files.readAllBytes(restored.toPath()));
    }

    @Test public void rejectsBackupAndOutputThatResolveToSameFile() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-alias").toFile();
        File source = new File(dir, "source.bin");
        File shared = new File(dir, "shared.bin");
        Files.write(source.toPath(), new byte[] {1, 2, 3});

        try {
            SafeBinaryPatchEngine.applyToCopy(source, shared, shared, 1,
                    new byte[] {2}, new byte[] {7});
            fail("Backup and output must be distinct");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("backup and output"));
        }
        assertFalse(shared.exists());
        assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(source.toPath()));
    }

    private static final byte[] SOURCE = {10, 20, 30, 40, 50};
    private static final String SOURCE_SHA256 = sha256(SOURCE);

    private static String sha256(byte[] bytes) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : java.security.MessageDigest.getInstance("SHA-256").digest(bytes)) {
                hex.append(String.format("%02x", b & 255));
            }
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static SafeBinaryPatchEngine.Change change(long offset, int expected, int replacement) {
        return new SafeBinaryPatchEngine.Change(offset,
                new byte[] {(byte) expected}, new byte[] {(byte) replacement});
    }

    private static void assertRejected(String sha, SafeBinaryPatchEngine.Change... changes)
            throws Exception {
        File dir = Files.createTempDirectory("astra-patch-multi-reject").toFile();
        File source = new File(dir, "source.bin");
        Files.write(source.toPath(), SOURCE);
        try {
            SafeBinaryPatchEngine.applyAllToCopy(source, new File(dir, "backup.bin"),
                    new File(dir, "out.bin"), sha, java.util.Arrays.asList(changes));
            fail("Expected the patch set to be rejected");
        } catch (java.io.IOException expected) {
            assertArrayEquals(new String[] {"source.bin"}, dir.list());
            assertArrayEquals(SOURCE, Files.readAllBytes(source.toPath()));
        }
    }

    @Test public void appliesSeveralChangesWhenSourceHashMatches() throws Exception {
        File dir = Files.createTempDirectory("astra-patch-multi").toFile();
        File source = new File(dir, "source.bin");
        File output = new File(dir, "out.bin");
        Files.write(source.toPath(), SOURCE);
        SafeBinaryPatchEngine.Result result = SafeBinaryPatchEngine.applyAllToCopy(source,
                new File(dir, "backup.bin"), output, SOURCE_SHA256.toUpperCase(java.util.Locale.ROOT),
                java.util.Arrays.asList(change(3, 40, 4), change(0, 10, 1)));
        assertArrayEquals(new byte[] {1, 20, 30, 4, 50}, Files.readAllBytes(output.toPath()));
        assertEquals(0, result.offset);
        assertEquals(2, result.length);
    }

    @Test public void anyBadInputLeavesNoFiles() throws Exception {
        assertRejected(sha256(new byte[] {1}), change(0, 10, 1));
        assertRejected("not-a-hash", change(0, 10, 1));
        assertRejected(SOURCE_SHA256, change(0, 10, 1), change(3, 99, 4));
        assertRejected(SOURCE_SHA256, change(1, 20, 1), change(1, 20, 2));
        assertRejected(SOURCE_SHA256, change(0, 10, 1), change(5, 0, 4));
    }

    // The changed byte is outside the patch range, so only the whole-file check can catch it.
    @Test public void sourceChangedAfterCheckIsRejectedWithOrWithoutExpectedHash() throws Exception {
        for (String sha : new String[] {null, SOURCE_SHA256}) {
            File dir = Files.createTempDirectory("astra-patch-changed").toFile();
            File source = new File(dir, "source.bin");
            Files.write(source.toPath(), SOURCE);
            try {
                SafeBinaryPatchEngine.applyAllToCopy(source, new File(dir, "backup.bin"),
                        new File(dir, "out.bin"), sha,
                        java.util.Collections.singletonList(change(0, 10, 1)),
                        (from, to) -> {
                            if (from.equals(source)) {
                                Files.write(source.toPath(), new byte[] {10, 20, 30, 40, 99});
                            }
                            Files.copy(from.toPath(), to.toPath(),
                                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        });
                fail("Expected a changed source to be rejected");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("does not match"));
            }
            assertArrayEquals(new String[] {"source.bin"}, dir.list());
        }
    }

    @Test public void totalLengthOverflowIsRejected() throws Exception {
        assertEquals(Integer.MAX_VALUE,
                SafeBinaryPatchEngine.addLength(Integer.MAX_VALUE - 1, 1));
        try {
            SafeBinaryPatchEngine.addLength(Integer.MAX_VALUE, 1);
            fail("Expected overflow to be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("too large"));
        }
    }
}
