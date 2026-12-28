package com.astra.launcher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Offline, fail-closed binary patcher. It only writes a separate output copy;
 * the source is never modified. Callers must supply reviewed byte patterns.
 */
public final class OfflineBinaryPatchEngine {
    private static final int MAX_BINARY_BYTES = 512 * 1024 * 1024;

    private OfflineBinaryPatchEngine() { }

    public static final class Patch {
        public final long offset;
        public final byte[] expected;
        public final byte[] replacement;

        public Patch(long offset, byte[] expected, byte[] replacement) {
            if (offset < 0 || expected == null || replacement == null
                    || expected.length == 0 || expected.length != replacement.length) {
                throw new IllegalArgumentException("Patch requires non-empty equal-length byte arrays and a non-negative offset");
            }
            this.offset = offset;
            this.expected = expected.clone();
            this.replacement = replacement.clone();
        }
    }

    public static final class Result {
        public final boolean success;
        public final String message;
        public final File output;
        public final File backup;

        private Result(boolean success, String message, File output, File backup) {
            this.success = success;
            this.message = message;
            this.output = output;
            this.backup = backup;
        }
    }

    /** Creates output and backup copies only after identity and every byte guard match. */
    public static Result apply(File source, File output, String expectedSha256,
                               List<Patch> patches) {
        if (source == null || output == null || expectedSha256 == null || patches == null) {
            return fail("Source, output, expected SHA-256, and patch list are required");
        }
        File backup = new File(output.getAbsolutePath() + ".original.bak");
        File temp = new File(output.getAbsolutePath() + ".tmp");
        try {
            if (!source.isFile() || !source.canRead()) return fail("Source file is not readable");
            if (source.getCanonicalFile().equals(output.getCanonicalFile())) {
                return fail("Refusing in-place modification; choose a separate output file");
            }
            if (!expectedSha256.matches("(?i)[0-9a-f]{64}")) return fail("Expected SHA-256 is invalid");
            long length = source.length();
            if (length <= 0 || length > MAX_BINARY_BYTES) return fail("Source size is outside the 1..512 MiB limit");
            String actual = sha256(source);
            if (!actual.equalsIgnoreCase(expectedSha256)) return fail("Source SHA-256 mismatch; no files changed");

            List<Patch> ordered = new ArrayList<>(patches);
            Collections.sort(ordered, Comparator.comparingLong(p -> p.offset));
            long previousEnd = -1;
            for (Patch patch : ordered) {
                long end = patch.offset + patch.expected.length;
                if (end < patch.offset || end > length) return fail("Patch range is outside source file");
                if (patch.offset < previousEnd) return fail("Overlapping patch ranges are not allowed");
                previousEnd = end;
            }

            copy(source, backup);
            try (FileInputStream input = new FileInputStream(source);
                 FileOutputStream stream = new FileOutputStream(temp)) {
                byte[] buffer = new byte[32 * 1024];
                long position = 0;
                int patchIndex = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    int cursor = 0;
                    while (patchIndex < ordered.size()) {
                        Patch patch = ordered.get(patchIndex);
                        long patchEnd = patch.offset + patch.expected.length;
                        long chunkEnd = position + count;
                        if (patch.offset >= chunkEnd) break;
                        if (patchEnd > chunkEnd) {
                            return cleanupFailure(temp, backup, "Patch crosses an internal read boundary; retry with aligned patch range");
                        }
                        int local = (int) (patch.offset - position);
                        for (int i = 0; i < patch.expected.length; i++) {
                            if (buffer[local + i] != patch.expected[i]) {
                                return cleanupFailure(temp, backup, "Expected bytes mismatch at offset " + patch.offset);
                            }
                        }
                        System.arraycopy(patch.replacement, 0, buffer, local, patch.replacement.length);
                        patchIndex++;
                    }
                    stream.write(buffer, cursor, count - cursor);
                    position += count;
                }
                if (patchIndex != ordered.size()) return cleanupFailure(temp, backup, "Not all patches were applied");
            }
            if (output.exists() && !output.delete()) return cleanupFailure(temp, backup, "Cannot replace existing output file");
            if (!temp.renameTo(output)) return cleanupFailure(temp, backup, "Cannot finalize patched output");
            return new Result(true, "Patched copy created; original source preserved", output, backup);
        } catch (Exception exception) {
            temp.delete();
            backup.delete();
            return fail("Patch failed safely: " + exception.getClass().getSimpleName());
        }
    }

    /** Restores an output from its original backup without touching the source binary. */
    public static Result rollback(File output, File backup) {
        if (output == null || backup == null || !backup.isFile() || !backup.canRead()) {
            return fail("A readable backup is required");
        }
        try {
            File restored = new File(output.getAbsolutePath() + ".rollback");
            copy(backup, restored);
            if (output.exists() && !output.delete()) {
                restored.delete();
                return fail("Cannot replace output during rollback");
            }
            if (!restored.renameTo(output)) return fail("Cannot finalize rollback copy");
            return new Result(true, "Output restored from backup", output, backup);
        } catch (Exception exception) {
            return fail("Rollback failed: " + exception.getClass().getSimpleName());
        }
    }

    private static Result cleanupFailure(File temp, File backup, String message) {
        temp.delete();
        backup.delete();
        return fail(message);
    }

    private static Result fail(String message) {
        return new Result(false, message, null, null);
    }

    private static void copy(File source, File destination) throws IOException {
        try (FileInputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[32 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.getFD().sync();
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[32 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        StringBuilder result = new StringBuilder(64);
        for (byte value : digest.digest()) result.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }
}
