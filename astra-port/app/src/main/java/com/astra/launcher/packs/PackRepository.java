package com.astra.launcher.packs;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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
        directory = new File(context.getApplicationContext().getFilesDir(), "bedrock-pack-library");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Cannot create pack library");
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
            PackInfo info = inspectFile(temp, safeName);
            if (!temp.renameTo(target)) {
                try (FileInputStream in = new FileInputStream(temp);
                     FileOutputStream out = new FileOutputStream(target)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    out.getFD().sync();
                }
            }
            return inspectFile(target, safeName);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    public synchronized List<PackInfo> list() {
        File[] files = directory.listFiles((dir, name) ->
                name.endsWith(".mcpack") || name.endsWith(".mcaddon"));
        List<PackInfo> result = new ArrayList<>();
        if (files != null) {
            for (File file : files) {
                try { result.add(inspectFile(file, file.getName())); }
                catch (IOException ignored) { }
            }
        }
        Collections.sort(result, Comparator.comparing(p -> p.name.toLowerCase()));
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

    private PackInfo inspectFile(File archive, String fileName) throws IOException {
        byte[] manifest = null;
        int manifestCount = 0;
        long expandedBytes = 0;
        int entryCount = 0;
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(archive))) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw new IOException("Archive contains too many entries");
                }
                String entryName = entry.getName();
                if (!isSafeEntryPath(entryName)) {
                    throw new IOException("Unsafe archive entry path");
                }
                boolean isManifest = !entry.isDirectory()
                        && (entryName.equals("manifest.json")
                        || entryName.endsWith("/manifest.json"));
                if (isManifest) manifestCount++;

                java.io.ByteArrayOutputStream manifestOutput = isManifest
                        ? new java.io.ByteArrayOutputStream() : null;
                int count;
                while ((count = zip.read(buffer)) != -1) {
                    expandedBytes += count;
                    if (expandedBytes > MAX_UNCOMPRESSED_BYTES) {
                        throw new IOException("Archive expands beyond 256 MiB");
                    }
                    if (manifestOutput != null) {
                        if (manifestOutput.size() + count > MAX_MANIFEST_BYTES) {
                            throw new IOException("Manifest exceeds size limit");
                        }
                        manifestOutput.write(buffer, 0, count);
                    }
                }
                if (manifestOutput != null && manifest == null) {
                    manifest = manifestOutput.toByteArray();
                }
                zip.closeEntry();
            }
        } catch (IOException error) {
            throw new IOException("Invalid pack archive: " + error.getMessage(), error);
        }
        if (manifest == null) manifest = current;
                }
                zip.closeEntry();
            }
        } catch (IOException error) {
            throw new IOException("Invalid pack archive: " + error.getMessage(), error);
        }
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
            if (fileName.toLowerCase().endsWith(".mcaddon") && manifestCount > 1) {
                type = "Addon bundle · " + manifestCount + " manifests";
            }
            return new PackInfo(fileName, name, description, uuid, version, type,
                    archive.length(), manifestCount);
        } catch (Exception error) {
            throw new IOException("Invalid Bedrock manifest: " + error.getMessage(), error);
        }
    }

    private static boolean isSafeEntryPath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/")
                || path.indexOf('\\') >= 0 || path.indexOf(':') >= 0) return false;
        String[] segments = path.split("/");
        for (String segment : segments) {
            if ("..".equals(segment) || ".".equals(segment)) return false;
        }
        return true;
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > limit) throw new IOException("Manifest exceeds size limit");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private File safeFile(String name) throws IOException {
        String normalized = normalizeName(name);
        File file = new File(directory, normalized);
        if (!file.getCanonicalFile().getParentFile().equals(directory.getCanonicalFile())) {
            throw new IOException("Invalid pack path");
        }
        return file;
    }

    private static String normalizeName(String name) throws IOException {
        if (name == null || !name.matches("[A-Za-z0-9_. -]+\\.(mcpack|mcaddon)")) {
            throw new IOException("Only simple .mcpack or .mcaddon filenames are allowed");
        }
        return name;
    }
}
