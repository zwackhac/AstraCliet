package com.astra.launcher.packs;

import android.content.Context;

import com.astra.launcher.SafeFileNames;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Private archive library for Bedrock .mcpack/.mcaddon files.
 * Archives are inspected without extracting arbitrary entries or modifying Minecraft data.
 */
public final class PackRepository {
    public static final int MAX_ARCHIVE_BYTES = 64 * 1024 * 1024;
    private static final int MAX_MANIFEST_BYTES = 256 * 1024;
    private static final int MAX_ARCHIVE_ENTRIES = 10_000;
    private static final long MAX_UNCOMPRESSED_BYTES = 256L * 1024 * 1024;
    private final File directory;

    public static final class PackInfo {
        public final String fileName;
        public final String name;
        public final String description;
        public final String uuid;
        public final String version;
        public final String type;
        public final long sizeBytes;
        public final int manifestCount;

        PackInfo(String fileName, String name, String description, String uuid,
                 String version, String type, long sizeBytes, int manifestCount) {
            this.fileName = fileName;
            this.name = name;
            this.description = description;
            this.uuid = uuid;
            this.version = version;
            this.type = type;
            this.sizeBytes = sizeBytes;
            this.manifestCount = manifestCount;
        }
    }

    public PackRepository(Context context) throws IOException {
        this(new File(context.getApplicationContext().getFilesDir(), "bedrock-pack-library"));
    }

    // Package-private constructor keeps archive import testable without an Android runtime.
    PackRepository(File directory) throws IOException {
        this.directory = directory;
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Cannot create pack library");
        }
        if (!directory.isDirectory()) {
            throw new IOException("Pack library path is not a directory");
        }
    }

    public synchronized PackInfo importArchive(String originalName, InputStream source)
            throws IOException {
        String safeName = normalizeName(originalName);
        File temp = File.createTempFile("pack-", ".tmp", directory);
        File target = new File(directory, safeName);
        try {
            try (InputStream in = source; FileOutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[8192];
                int count;
                long total = 0;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_ARCHIVE_BYTES) throw new IOException("Archive exceeds 64 MiB");
                    out.write(buffer, 0, count);
                }
                out.getFD().sync();
            }
            inspectFile(temp, safeName);
            try {
                Files.move(temp.toPath(), target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return inspectFile(target, safeName);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    public synchronized List<PackInfo> list() {
        File[] files = directory.listFiles((dir, name) -> {
            String lower = name.toLowerCase(Locale.ROOT);
            return lower.endsWith(".mcpack") || lower.endsWith(".mcaddon");
        });
        List<PackInfo> result = new ArrayList<>();
        if (files != null) {
            for (File file : files) {
                try { result.add(inspectFile(file, file.getName())); }
                catch (IOException ignored) { }
            }
        }
        Collections.sort(result, Comparator.comparing(p -> p.name.toLowerCase(Locale.ROOT)));
        return result;
    }

    public synchronized File getArchive(String fileName) throws IOException {
        File file = safeFile(fileName);
        if (!file.isFile()) throw new IOException("Pack not found");
        return file;
    }

    public synchronized void delete(String fileName) throws IOException {
        File file = safeFile(fileName);
        if (file.exists() && !file.delete()) throw new IOException("Cannot delete pack");
    }

    /** Totals shared by an archive and the packs nested in it, so limits cannot be multiplied. */
    private static final class Scan {
        byte[] manifest;
        int manifestCount;
        long expandedBytes;
        int entryCount;

        void addBytes(int count) throws IOException {
            expandedBytes += count;
            if (expandedBytes > MAX_UNCOMPRESSED_BYTES) {
                throw new IOException("Archive expands beyond 256 MiB");
            }
        }
    }

    private static void scan(ZipInputStream zip, Scan scan, boolean allowNested)
            throws IOException {
        ZipEntry entry;
        byte[] buffer = new byte[8192];
        while ((entry = zip.getNextEntry()) != null) {
            if (++scan.entryCount > MAX_ARCHIVE_ENTRIES) {
                throw new IOException("Archive contains too many entries");
            }
            String entryName = entry.getName();
            if (!isSafeEntryPath(entryName)) {
                throw new IOException("Unsafe archive entry path");
            }
            boolean isManifest = !entry.isDirectory()
                    && (entryName.equals("manifest.json")
                    || entryName.endsWith("/manifest.json"));
            boolean isNestedPack = allowNested && !entry.isDirectory()
                    && entryName.toLowerCase(Locale.ROOT).endsWith(".mcpack");
            if (isManifest) scan.manifestCount++;

            if (isNestedPack) {
                // Closing the inner stream must not close the outer archive.
                ZipInputStream nested = new ZipInputStream(new FilterInputStream(zip) {
                    @Override public void close() { }
                });
                scan(nested, scan, false);
            }

            ByteArrayOutputStream manifestOutput = isManifest
                    ? new ByteArrayOutputStream() : null;
            int count;
            // Also drains (and counts) whatever the nested reader left behind.
            while ((count = zip.read(buffer)) != -1) {
                scan.addBytes(count);
                if (manifestOutput != null) {
                    if (manifestOutput.size() + count > MAX_MANIFEST_BYTES) {
                        throw new IOException("Manifest exceeds size limit");
                    }
                    manifestOutput.write(buffer, 0, count);
                }
            }
            if (manifestOutput != null && scan.manifest == null) {
                scan.manifest = manifestOutput.toByteArray();
            }
            zip.closeEntry();
        }
    }

    private PackInfo inspectFile(File archive, String fileName) throws IOException {
        boolean isAddon = fileName.toLowerCase(Locale.ROOT).endsWith(".mcaddon");
        Scan scan = new Scan();
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(archive))) {
            scan(zip, scan, isAddon);
        } catch (IOException error) {
            throw new IOException("Invalid pack archive: " + error.getMessage(), error);
        }
        byte[] manifest = scan.manifest;
        int manifestCount = scan.manifestCount;
        if (manifest == null) throw new IOException("manifest.json not found");
        try {
            JSONObject root = new JSONObject(new String(manifest, StandardCharsets.UTF_8));
            JSONObject header = root.getJSONObject("header");
            String name = header.optString("name", "Unnamed Bedrock Pack");
            String description = header.optString("description", "");
            String uuid = header.optString("uuid", "");
            JSONArray versionArray = header.optJSONArray("version");
            String version = versionArray == null ? "unknown" : versionArray.toString();
            JSONArray modules = root.optJSONArray("modules");
            String type = "Unknown pack";
            if (modules != null && modules.length() > 0) {
                String moduleType = modules.getJSONObject(0).optString("type", "");
                if ("resources".equals(moduleType)) type = "Resource Pack";
                else if ("data".equals(moduleType) || "script".equals(moduleType)) type = "Behavior Pack";
            }
            if (isAddon && manifestCount > 1) {
                type = "Addon bundle · " + manifestCount + " manifests";
            }
            return new PackInfo(fileName, name, description, uuid, version, type,
                    archive.length(), manifestCount);
        } catch (Exception error) {
            throw new IOException("Invalid Bedrock manifest: " + error.getMessage(), error);
        }
    }

    static boolean isSafeEntryPath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/")
                || path.indexOf('\\') >= 0 || path.indexOf(':') >= 0) return false;
        String[] segments = path.split("/");
        for (String segment : segments) {
            if ("..".equals(segment) || ".".equals(segment)) return false;
        }
        return true;
    }

    private File safeFile(String name) throws IOException {
        String normalized = normalizeName(name);
        File file = new File(directory, normalized);
        if (!file.getCanonicalFile().getParentFile().equals(directory.getCanonicalFile())) {
            throw new IOException("Invalid pack path");
        }
        return file;
    }

    static String normalizeName(String name) throws IOException {
        if (!SafeFileNames.isSafe(name)
                || !name.toLowerCase(Locale.ROOT).matches(".+\\.(mcpack|mcaddon)")) {
            throw new IOException("Only simple .mcpack or .mcaddon filenames are allowed");
        }
        return name;
    }
}
