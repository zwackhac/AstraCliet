package com.astra.launcher;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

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

    /** One guarded same-length replacement. */
    public static final class Change {
        final long offset;
        final byte[] expected;
        final byte[] replacement;

        public Change(long offset, byte[] expected, byte[] replacement) {
            if (offset < 0 || expected == null || replacement == null || expected.length == 0
                    || expected.length != replacement.length) {
                throw new IllegalArgumentException(
                        "A change needs a non-negative offset and equal-length, non-empty byte arrays");
            }
            this.offset = offset;
            this.expected = expected.clone();
            this.replacement = replacement.clone();
        }
    }

    /**
     * Creates a backup and a distinct patched output. Never overwrites source.
     */
    public static Result applyToCopy(File source, File backup, File output, long offset,
                                     byte[] expected, byte[] replacement) throws IOException {
        validatePlan(source, offset, expected, replacement);
        return applyAllToCopy(source, backup, output, null,
                Collections.singletonList(new Change(offset, expected, replacement)));
    }

    /**
     * All changes or none. When {@code expectedSha256} is not null the source must hash to it.
     * The result describes the first change by offset and the total number of bytes replaced.
     */
    public static Result applyAllToCopy(File source, File backup, File output,
                                        String expectedSha256, List<Change> changes)
            throws IOException {
        return applyAllToCopy(source, backup, output, expectedSha256, changes, SafeBinaryPatchEngine::copy);
    }

    /** Lets tests change the source between the identity check and the copy. */
    interface Copier {
        void copy(File from, File to) throws IOException;
    }

    private static void copy(File from, File to) throws IOException {
        Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    static Result applyAllToCopy(File source, File backup, File output, String expectedSha256,
                                 List<Change> changes, Copier copier) throws IOException {
        if (source == null || !source.isFile() || !source.canRead()) {
            throw new IOException("Readable source file is required");
        }
        if (changes == null || changes.isEmpty()) {
            throw new IllegalArgumentException("At least one change is required");
        }
        requireDistinct(source, backup, "backup");
        requireDistinct(source, output, "output");
        requireDistinct(backup, output, "backup and output");
        if (backup.exists() || output.exists()) {
            throw new IOException("Backup/output already exists; refusing to overwrite");
        }

        List<Change> ordered = new ArrayList<>(changes);
        ordered.sort(Comparator.comparingLong(change -> change.offset));
        long previousEnd = 0;
        int totalLength = 0;
        for (Change change : ordered) {
            if (change.offset > source.length()
                    || change.expected.length > source.length() - change.offset) {
                throw new IOException("Patch range is outside source file");
            }
            if (change.offset < previousEnd) throw new IOException("Patch ranges overlap");
            previousEnd = change.offset + change.expected.length;
            totalLength = addLength(totalLength, change.expected.length);
        }
        // Identity of the source as checked; the copies must match it even without expectedSha256.
        String sourceSha256 = sha256(source);
        if (expectedSha256 != null && !sourceSha256.equalsIgnoreCase(expectedSha256)) {
            throw new IOException("SHA-256 mismatch; patch rejected");
        }
        requireExpectedBytes(source, ordered);

        File parent = output.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Cannot create output directory");
        }
        File backupParent = backup.getAbsoluteFile().getParentFile();
        if (backupParent != null && !backupParent.isDirectory() && !backupParent.mkdirs()) {
            throw new IOException("Cannot create backup directory");
        }

        // createFile fails if the path exists, so cleanup only ever removes our own files.
        boolean ownBackup = false;
        boolean ownOutput = false;
        boolean finished = false;
        try {
            Files.createFile(backup.toPath());
            ownBackup = true;
            Files.createFile(output.toPath());
            ownOutput = true;
            copier.copy(source, backup);
            requireSameAsSource(backup, sourceSha256);
            copier.copy(backup, output);
            requireSameAsSource(output, sourceSha256);
            try (RandomAccessFile file = new RandomAccessFile(output, "rw")) {
                for (Change change : ordered) {
                    file.seek(change.offset);
                    file.write(change.replacement);
                }
                file.getFD().sync();
            }
            for (Change change : ordered) {
                byte[] written = readAt(output, change.offset, change.replacement.length);
                if (!Arrays.equals(written, change.replacement)) {
                    throw new IOException("Output verification failed");
                }
            }
            Result result = new Result(true, ordered.get(0).offset, totalLength, sha256(output),
                    "Patch applied to separate output; source remains unchanged.");
            finished = true;
            return result;
        } finally {
            if (!finished) {
                if (ownOutput) Files.deleteIfExists(output.toPath());
                if (ownBackup) Files.deleteIfExists(backup.toPath());
            }
        }
    }

    private static void requireSameAsSource(File copy, String sourceSha256) throws IOException {
        if (!sha256(copy).equals(sourceSha256)) {
            throw new IOException("Copy does not match the checked source; patch rejected");
        }
    }

    static int addLength(int total, int next) throws IOException {
        if (next > Integer.MAX_VALUE - total) {
            throw new IOException("Total patch length is too large");
        }
        return total + next;
    }

    private static void requireExpectedBytes(File file, List<Change> changes) throws IOException {
        for (Change change : changes) {
            if (!Arrays.equals(readAt(file, change.offset, change.expected.length), change.expected)) {
                throw new IOException("Expected bytes mismatch at offset; patch rejected");
            }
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
