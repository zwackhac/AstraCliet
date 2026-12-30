package com.astra.launcher;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Offline, fail-closed binary patch utility.
 *
 * It only writes a separate output file. The source file is never modified.
 * Callers must supply independently verified expected bytes and replacement
 * bytes of identical length. This class does not locate game functions,
 * inject code, or attach to another process.
 */
public final class SafeBinaryPatchEngine {
    private SafeBinaryPatchEngine() { }

    public static Result preview(File source, long offset,
                                 byte[] expected, byte[] replacement) throws IOException {
        validatePlan(source, offset, expected, replacement);
        byte[] actual = readAt(source, offset, expected.length);
        return new Result(Arrays.equals(actual, expected), offset, expected.length,
                sha256(source), Arrays.equals(actual, expected)
                ? "Expected bytes match; preview only, no file changed."
                : "Expected bytes do not match; patch rejected.");
    }

    /**
     * Creates a backup and a distinct patched output. Never overwrites source.
     */
    public static Result applyToCopy(File source, File backup, File output, long offset,
                                     byte[] expected, byte[] replacement) throws IOException {
        validatePlan(source, offset, expected, replacement);
        requireDistinct(source, backup, "backup");
        requireDistinct(source, output, "output");
        requireDistinct(backup, output, "backup and output");
        if (backup.exists() || output.exists()) {
            throw new IOException("Backup/output already exists; refusing to overwrite");
        }

        byte[] actual = readAt(source, offset, expected.length);
        if (!Arrays.equals(actual, expected)) {
            throw new IOException("Expected bytes mismatch at offset; patch rejected");
        }

        File parent = output.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Cannot create output directory");
        }
        File backupParent = backup.getAbsoluteFile().getParentFile();
        if (backupParent != null && !backupParent.isDirectory() && !backupParent.mkdirs()) {
            throw new IOException("Cannot create backup directory");
        }

        Files.copy(source.toPath(), backup.toPath());
        try {
            Files.copy(source.toPath(), output.toPath());
            try (RandomAccessFile file = new RandomAccessFile(output, "rw")) {
                file.seek(offset);
                file.write(replacement);
                file.getFD().sync();
            }
            byte[] written = readAt(output, offset, replacement.length);
            if (!Arrays.equals(written, replacement)) {
                throw new IOException("Output verification failed");
            }
            return new Result(true, offset, replacement.length, sha256(output),
                    "Patch applied to separate output; source remains unchanged.");
        } catch (IOException | RuntimeException failure) {
            Files.deleteIfExists(output.toPath());
            throw failure;
        }
    }

    /** Restores a backup as a new file; refuses to overwrite an existing destination. */
    public static void rollbackToCopy(File backup, File restoredOutput) throws IOException {
        if (backup == null || !backup.isFile() || !backup.canRead()) {
            throw new IOException("Readable backup file is required");
        }
        requireDistinct(backup, restoredOutput, "rollback output");
        if (restoredOutput.exists()) throw new IOException("Rollback output already exists");
        File parent = restoredOutput.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Cannot create rollback directory");
        }
        Files.copy(backup.toPath(), restoredOutput.toPath());
        if (!sha256(backup).equals(sha256(restoredOutput))) {
            Files.deleteIfExists(restoredOutput.toPath());
            throw new IOException("Rollback verification failed");
        }
    }

    private static void validatePlan(File source, long offset,
                                     byte[] expected, byte[] replacement) throws IOException {
        if (source == null || !source.isFile() || !source.canRead()) {
            throw new IOException("Readable source file is required");
        }
        if (offset < 0 || expected == null || replacement == null || expected.length == 0) {
            throw new IllegalArgumentException("Valid offset and non-empty byte arrays are required");
        }
        if (expected.length != replacement.length) {
            throw new IllegalArgumentException("Replacement must be the same length as expected bytes");
        }
        if (offset > source.length() || expected.length > source.length() - offset) {
            throw new IOException("Patch range is outside source file");
        }
    }

    private static void requireDistinct(File first, File second, String label) throws IOException {
        if (second == null) throw new IOException(label + " file is required");
        if (first.getCanonicalFile().equals(second.getCanonicalFile())) {
            throw new IOException(label + " must be different from source");
        }
    }

    private static byte[] readAt(File file, long offset, int length) throws IOException {
        byte[] bytes = new byte[length];
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            input.seek(offset);
            input.readFully(bytes);
        }
        return bytes;
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (java.io.InputStream input = Files.newInputStream(file.toPath())) {
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            }
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest.digest()) result.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IOException("SHA-256 unavailable", impossible);
        }
    }

    public static final class Result {
        public final boolean expectedBytesMatched;
        public final long offset;
        public final int length;
        public final String outputSha256;
        public final String message;

        private Result(boolean matched, long offset, int length, String hash, String message) {
            this.expectedBytesMatched = matched;
            this.offset = offset;
            this.length = length;
            this.outputSha256 = hash;
            this.message = message;
        }
    }
}
