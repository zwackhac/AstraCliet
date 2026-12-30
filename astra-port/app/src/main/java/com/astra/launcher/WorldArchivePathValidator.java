package com.astra.launcher;

import java.io.IOException;
import java.util.Set;

/** Validates ZIP paths and rejects file/directory collisions before extraction. */
public final class WorldArchivePathValidator {
    private WorldArchivePathValidator() { }

    /**
     * Records one archive entry and returns its path without a trailing slash.
     * The supplied sets are shared across an archive inspection pass.
     */
    public static String record(String path, boolean directory,
                                Set<String> seenPaths, Set<String> filePaths,
                                Set<String> directoryPaths) throws IOException {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.contains("\\")
                || path.indexOf(':') >= 0
                || path.chars().anyMatch(Character::isISOControl)) {
            throw new IOException("Unsafe ZIP path rejected.");
        }

        boolean isDirectory = directory || path.endsWith("/");
        String clean = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        if (clean.isEmpty()) throw new IOException("Empty ZIP path rejected.");
        for (String part : clean.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new IOException("Unsafe ZIP path component rejected.");
            }
        }

        if (!seenPaths.add(clean)) throw new IOException("ZIP contains duplicate paths.");

        // No file may also serve as a directory or contain descendants.
        if (isDirectory) {
            if (filePaths.contains(clean)) {
                throw new IOException("ZIP file/directory path collision: " + clean);
            }
            rejectFileAncestor(clean, filePaths);
            directoryPaths.add(clean);
        } else {
            if (directoryPaths.contains(clean)) {
                throw new IOException("ZIP file/directory path collision: " + clean);
            }
            rejectFileAncestor(clean, filePaths);
            String prefix = clean + "/";
            for (String existing : seenPaths) {
                if (!existing.equals(clean) && existing.startsWith(prefix)) {
                    throw new IOException("ZIP file conflicts with a child path: " + clean);
                }
            }
            filePaths.add(clean);
        }
        return clean;
    }

    /**
     * Returns a world item's name unchanged, or fails. Renaming while backing up would
     * silently break the world's own references to the file.
     */
    static String entryName(String name) throws IOException {
        if (name == null || name.isEmpty() || name.equals(".") || name.equals("..")
                || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0
                || name.chars().anyMatch(Character::isISOControl)) {
            throw new IOException("World item name cannot be stored safely in a ZIP: "
                    + ReportText.oneLine(name));
        }
        return name;
    }

    private static void rejectFileAncestor(String path, Set<String> filePaths) throws IOException {
        int slash = path.indexOf('/');
        while (slash >= 0) {
            String ancestor = path.substring(0, slash);
            if (filePaths.contains(ancestor)) {
                throw new IOException("ZIP entry is nested inside a file: " + ancestor);
            }
            slash = path.indexOf('/', slash + 1);
        }
    }
}
