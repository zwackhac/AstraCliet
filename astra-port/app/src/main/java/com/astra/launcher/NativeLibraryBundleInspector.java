package com.astra.launcher;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Read-only native-library inventory with bounded, app-private extraction.
 *
 * ZIP folder labels are never trusted as ABI evidence. Every extracted .so
 * must have a valid ARM ELF identity and ET_DYN file type. Extracted files
 * are data for offline inspection only and are never loaded into the process.
 */
public final class NativeLibraryBundleInspector {
    private static final long MAX_ARCHIVE_BYTES = 2L * 1024L * 1024L * 1024L;
    private static final long MAX_TOTAL_UNCOMPRESSED_BYTES = 5L * 1024L * 1024L * 1024L;
    private static final long MAX_ENTRY_BYTES = 1024L * 1024L * 1024L;
    private static final long MAX_NATIVE_EXTRACTION_BYTES = 768L * 1024L * 1024L;
    private static final long MAX_NATIVE_COMPRESSION_RATIO = 200L;
    private static final int MAX_ENTRIES = 20000;
    private static final int ELF_HEADER_BYTES = 64;

    private NativeLibraryBundleInspector() { }

    /** Copies a user-selected ZIP to cache, scans it, and extracts verified ARM .so files to cache. */
    public static String inspect(Context context, Uri uri) {
        return inspectInCache(context.getCacheDir(),
                destination -> copyDocument(context, uri, destination));
    }

    interface ArchiveSource {
        void copyTo(File destination) throws IOException;
    }

    /**
     * One inspection at a time: each run first deletes what earlier runs left behind, which
     * must never include the files of a run that is still going.
     */
    static synchronized String inspectInCache(File cacheDir, ArchiveSource source) {
        deletePreviousExtractions(cacheDir);
        File archive = null;
        File extractionRoot = null;
        try {
            archive = File.createTempFile("astra-native-bundle-", ".zip", cacheDir);
            source.copyTo(archive);
            extractionRoot = new File(cacheDir,
                    "astra-native-bundle-" + Long.toString(System.nanoTime()));
            Report report = inspectArchive(archive, extractionRoot);
            return report.format();
        } catch (Exception exception) {
            if (extractionRoot != null) deleteTree(extractionRoot);
            return "Native bundle inspection failed: " + exception.getClass().getSimpleName()
                    + " — " + ReportText.oneLine(safe(exception.getMessage()))
                    + "\nNo Minecraft runtime changes were made.";
        } finally {
            if (archive != null) {
                //noinspection ResultOfMethodCallIgnored
                archive.delete();
            }
        }
    }

    /** Each scan can extract up to 768 MiB, so only the latest one is kept. */
    static void deletePreviousExtractions(File cacheDir) {
        File[] old = cacheDir.listFiles((dir, name) -> name.startsWith("astra-native-bundle-"));
        if (old != null) {
            for (File file : old) deleteTree(file);
        }
    }

    /** Package-private file entry point used by JVM tests and offline verification. */
    static Report inspectArchive(File archive, File extractionRoot) throws IOException {
        if (archive == null || !archive.isFile() || !archive.canRead()) {
            throw new IOException("Selected ZIP is not a readable file.");
        }
        if (archive.length() <= 0 || archive.length() > MAX_ARCHIVE_BYTES) {
            throw new IOException("ZIP file is empty or exceeds the 2 GiB input limit.");
        }
        if (extractionRoot == null) throw new IOException("Extraction directory is missing.");
        if (extractionRoot.exists()) {
            String[] children = extractionRoot.list();
            if (!extractionRoot.isDirectory() || children == null || children.length != 0) {
                throw new IOException("Extraction directory must be a new or empty directory.");
            }
        } else if (!extractionRoot.mkdirs()) {
            throw new IOException("Could not create private extraction directory.");
        }

        boolean success = false;
        try {
            String rootCanonical = extractionRoot.getCanonicalPath();
            Report report = new Report(rootCanonical);
            Set<String> seenPaths = new HashSet<>();
            Set<String> filePaths = new HashSet<>();
            Set<String> directoryPaths = new HashSet<>();
            long totalUncompressed = 0;
            long extractedNativeBytes = 0;

            try (ZipFile zip = new ZipFile(archive)) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    report.entryCount++;
                    if (report.entryCount > MAX_ENTRIES) {
                        throw new IOException("ZIP contains more than 20,000 entries.");
                    }

                    String safePath = WorldArchivePathValidator.record(
                            entry.getName(), entry.isDirectory(),
                            seenPaths, filePaths, directoryPaths);
                    if (entry.isDirectory()) continue;

                    long declaredSize = entry.getSize();
                    if (declaredSize < 0 || declaredSize > MAX_ENTRY_BYTES) {
                        throw new IOException("ZIP entry has unknown or excessive size: " + safePath);
                    }
                    if (declaredSize > MAX_TOTAL_UNCOMPRESSED_BYTES - totalUncompressed) {
                        throw new IOException("ZIP exceeds the 5 GiB uncompressed data limit.");
                    }
                    totalUncompressed += declaredSize;

                    if (!safePath.toLowerCase(Locale.ROOT).endsWith(".so")) continue;

                    report.nativeLibraryCount++;
                    long compressedSize = entry.getCompressedSize();
                    if (compressedSize < 0 || (declaredSize > 0 && compressedSize == 0)
                            || (compressedSize > 0
                            && declaredSize > compressedSize * MAX_NATIVE_COMPRESSION_RATIO)) {
                        throw new IOException("Native library has an invalid or excessive compression ratio: "
                                + safePath);
                    }

                    if (safePath.substring(safePath.lastIndexOf('/') + 1)
                            .equalsIgnoreCase("libminecraftpe.so")) {
                        report.minecraftLibraryOccurrences++;
                    }

                    NativeEntryResult nativeResult = inspectAndExtractEntry(
                            zip, entry, safePath, rootCanonical,
                            MAX_NATIVE_EXTRACTION_BYTES - extractedNativeBytes);
                    if (nativeResult.extracted) {
                        extractedNativeBytes += nativeResult.size;
                        report.libraries.add(new LibraryInfo(
                                safePath, nativeResult.abi, nativeResult.size, nativeResult.sha256));
                        if ("armeabi-v7a".equals(nativeResult.abi)) report.verifiedArmv7Count++;
                        if ("arm64-v8a".equals(nativeResult.abi)) report.verifiedArm64Count++;
                    } else {
                        report.invalidNativeHeaders++;
                    }

                    if (safePath.substring(safePath.lastIndexOf('/') + 1)
                            .equalsIgnoreCase("libminecraftpe.so")) {
                        report.minecraftLibraryPath = safePath;
                        report.minecraftLibraryAbi = nativeResult.abi == null
                                ? "invalid/unsupported" : nativeResult.abi;
                        report.minecraftLibrarySha256 = nativeResult.sha256;
                        report.minecraftLibraryValid = nativeResult.extracted;
                    }
                }
            }

            if (report.minecraftLibraryOccurrences > 1) {
                report.minecraftLibraryPath = "ambiguous: multiple libminecraftpe.so entries";
                report.minecraftLibraryAbi = "ambiguous";
                report.minecraftLibrarySha256 = "unavailable";
                report.minecraftLibraryValid = false;
            }
            report.extractedNativeBytes = extractedNativeBytes;
            report.totalUncompressedBytes = totalUncompressed;
            success = true;
            return report;
        } finally {
            if (!success) deleteTree(extractionRoot);
        }
    }

    private static NativeEntryResult inspectAndExtractEntry(
            ZipFile zip, ZipEntry entry, String relativePath, String rootCanonical,
            long remainingExtractionBudget) throws IOException {
        long expectedSize = entry.getSize();
        MessageDigest digest = sha256Digest();
        File output = null;
        boolean outputCreated = false;

        try (InputStream input = new BufferedInputStream(zip.getInputStream(entry))) {
            byte[] header = readHeader(input, ELF_HEADER_BYTES);
            digest.update(header);
            ElfIdentityInspector.Identity identity = null;
            String abi = null;
            try {
                identity = ElfIdentityInspector.inspect(header);
                if (identity.type != 3) {
                    throw new IllegalArgumentException("ELF is not a shared object (ET_DYN)");
                }
                abi = identity.abi;
            } catch (IllegalArgumentException invalidElf) {
                drainAndHash(input, digest, expectedSize - header.length, null);
                return new NativeEntryResult(false, null, expectedSize, hex(digest.digest()));
            }

            if (expectedSize > remainingExtractionBudget) {
                throw new IOException("Verified native libraries exceed the 768 MiB extraction limit.");
            }

            output = resolveOutputFile(rootCanonical, relativePath);
            File parent = output.getParentFile();
            if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
                throw new IOException("Could not create extraction subdirectory for " + relativePath);
            }
            String parentCanonical = parent.getCanonicalPath();
            if (!parentCanonical.equals(rootCanonical)
                    && !parentCanonical.startsWith(rootCanonical + File.separator)) {
                throw new IOException("Extraction path escaped the private output directory.");
            }
            if (output.exists()) throw new IOException("Extraction target already exists: " + relativePath);

            try (FileOutputStream fileOutput = new FileOutputStream(output)) {
                outputCreated = true;
                fileOutput.write(header);
                drainAndHash(input, digest, expectedSize - header.length, fileOutput);
                fileOutput.getFD().sync();
            }
            if (output.length() != expectedSize) {
                throw new IOException("Extracted library size did not match ZIP metadata: " + relativePath);
            }
            return new NativeEntryResult(true, abi, expectedSize, hex(digest.digest()));
        } catch (IOException | RuntimeException exception) {
            if (outputCreated && output != null) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
            }
            throw exception;
        }
    }

    private static File resolveOutputFile(String rootCanonical, String relativePath) throws IOException {
        File root = new File(rootCanonical);
        File output = new File(root, relativePath.replace('/', File.separatorChar));
        String canonical = output.getCanonicalPath();
        if (!canonical.startsWith(rootCanonical + File.separator)) {
            throw new IOException("Unsafe extraction target rejected.");
        }
        return output;
    }

    private static byte[] readHeader(InputStream input, int maxBytes) throws IOException {
        byte[] buffer = new byte[maxBytes];
        int offset = 0;
        while (offset < buffer.length) {
            int count = input.read(buffer, offset, buffer.length - offset);
            if (count < 0) break;
            if (count == 0) continue;
            offset += count;
        }
        return offset == buffer.length ? buffer : Arrays.copyOf(buffer, offset);
    }

    private static void drainAndHash(InputStream input, MessageDigest digest,
                                     long expectedRemaining, FileOutputStream output) throws IOException {
        if (expectedRemaining < 0) throw new IOException("Native library is shorter than its ELF header.");
        byte[] buffer = new byte[32 * 1024];
        long copied = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (count == 0) continue;
            copied += count;
            if (copied > expectedRemaining) throw new IOException("ZIP entry expanded beyond its declared size.");
            digest.update(buffer, 0, count);
            if (output != null) output.write(buffer, 0, count);
        }
        if (copied != expectedRemaining) {
            throw new IOException("ZIP entry size did not match its declared size.");
        }
    }

    private static void copyDocument(Context context, Uri uri, File destination) throws IOException {
        long total = 0;
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(destination)) {
            if (input == null) throw new IOException("Cannot open the selected ZIP document.");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (count == 0) continue;
                total += count;
                if (total > MAX_ARCHIVE_BYTES) {
                    throw new IOException("Selected ZIP exceeds the 2 GiB input limit.");
                }
                output.write(buffer, 0, count);
            }
            if (total == 0) throw new IOException("Selected ZIP is empty.");
            output.getFD().sync();
        }
    }

    private static MessageDigest sha256Digest() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IOException("SHA-256 is unavailable on this Android runtime.", impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    private static String safe(String value) {
        return value == null || value.trim().isEmpty() ? "unknown error" : value;
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteTree(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    static final class Report {
        final String extractionDirectory;
        final List<LibraryInfo> libraries = new ArrayList<>();
        int entryCount;
        int nativeLibraryCount;
        int verifiedArmv7Count;
        int verifiedArm64Count;
        int invalidNativeHeaders;
        int minecraftLibraryOccurrences;
        long totalUncompressedBytes;
        long extractedNativeBytes;
        String minecraftLibraryPath = "not found";
        String minecraftLibraryAbi = "unavailable";
        String minecraftLibrarySha256 = "unavailable";
        boolean minecraftLibraryValid;

        Report(String extractionDirectory) {
            this.extractionDirectory = extractionDirectory;
        }

        String format() {
            StringBuilder output = new StringBuilder();
            output.append("Native library bundle inspection complete")
                    .append("\nZIP entries: ").append(entryCount)
                    .append("\nNative .so entries: ").append(nativeLibraryCount)
                    .append("\nVerified ARMv7 libraries: ").append(verifiedArmv7Count)
                    .append("\nVerified ARM64 libraries: ").append(verifiedArm64Count)
                    .append("\nInvalid/unsupported ELF libraries: ").append(invalidNativeHeaders)
                    .append("\nTotal uncompressed ZIP data: ").append(totalUncompressedBytes)
                    .append(" bytes")
                    .append("\nVerified libraries extracted: ").append(libraries.size())
                    .append("\nExtracted native data: ").append(extractedNativeBytes).append(" bytes")
                    .append("\nlibminecraftpe.so: ").append(ReportText.oneLine(minecraftLibraryPath))
                    .append("\nMinecraft library ELF ABI: ").append(minecraftLibraryAbi)
                    .append("\nMinecraft library SHA-256: ").append(minecraftLibrarySha256)
                    .append("\nMinecraft library validated: ").append(minecraftLibraryValid)
                    .append("\nExtraction directory (private cache): ").append(extractionDirectory)
                    .append("\n\nVerified native libraries:");
            if (libraries.isEmpty()) output.append("\nnone");
            for (LibraryInfo library : libraries) {
                output.append("\n").append(library.abi).append("  ")
                        .append(ReportText.oneLine(library.path)).append("  ")
                        .append(library.size).append(" bytes")
                        .append("\nSHA-256: ").append(library.sha256);
            }
            output.append("\n\nABI evidence comes from ELF headers, not ZIP folder names.")
                    .append("\nInspection/extraction only: no library was loaded and no Minecraft process was modified.")
                    .append("\nPatch compatibility: BLOCKED until a reviewed exact-build profile and adapter exist.");
            return output.toString();
        }
    }

    static final class LibraryInfo {
        final String path;
        final String abi;
        final long size;
        final String sha256;

        LibraryInfo(String path, String abi, long size, String sha256) {
            this.path = path;
            this.abi = abi;
            this.size = size;
            this.sha256 = sha256;
        }
    }

    private static final class NativeEntryResult {
        final boolean extracted;
        final String abi;
        final long size;
        final String sha256;

        NativeEntryResult(boolean extracted, String abi, long size, String sha256) {
            this.extracted = extracted;
            this.abi = abi;
            this.size = size;
            this.sha256 = sha256;
        }
    }
}