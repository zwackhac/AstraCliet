package com.astra.launcher;

import java.io.IOException;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Writes an inspected world ZIP into a new folder. Storage sits behind {@link Node} so the
 * flow can be tested without Android. Any failure removes the partly restored folder.
 */
final class WorldRestore {
    /** The parts of DocumentFile that a restore needs. */
    interface Node {
        String name();
        boolean isDirectory();
        boolean isFile();
        Node find(String name);
        Node createDirectory(String name);
        Node createFile(String name);
        OutputStream openOutput() throws IOException;
        Node[] children();
        boolean delete();
    }

    private WorldRestore() { }

    static void restore(ZipInputStream zip, Node worlds, String folderName,
                        String stripPrefix, long maxBytes) throws IOException {
        Node destination = worlds.createDirectory(folderName);
        if (destination == null) {
            throw new IOException("Cannot create a new world folder in the selected location.");
        }
        boolean finished = false;
        IOException failure = null;
        try {
            requireName(destination, folderName);
            extract(zip, destination, stripPrefix, maxBytes);
            Node level = destination.find("level.dat");
            if (level == null || !level.isFile()) {
                throw new IOException(
                        "ZIP is not a world backup: level.dat is missing at the world root.");
            }
            finished = true;
        } catch (IOException | RuntimeException error) {
            failure = new IOException(error.getMessage() == null
                    ? "Unknown ZIP error." : error.getMessage(), error);
        } finally {
            if (!finished) {
                boolean cleaned = deleteTree(destination);
                if (!cleaned) {
                    String message = (failure == null ? "Restore stopped." : failure.getMessage())
                            + " Cleanup was incomplete; inspect the Restored folder before retrying.";
                    failure = new IOException(message, failure);
                }
            }
        }
        if (failure != null) throw failure;
    }

    private static void extract(ZipInputStream zip, Node destination, String stripPrefix,
                                long maxBytes) throws IOException {
        long total = 0;
        int entryCount = 0;
        Set<String> seen = new HashSet<>();
        Set<String> files = new HashSet<>();
        Set<String> directories = new HashSet<>();
        byte[] buffer = new byte[32768];
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
            WorldArchivePathValidator.requireEntryCount(++entryCount);
            String original = entry.getName();
            boolean directory = entry.isDirectory() || original.endsWith("/");
            String clean = WorldArchivePathValidator.record(
                    original, directory, seen, files, directories);
            String path = directory ? clean + "/" : clean;
            if (directory) {
                int count;
                while ((count = zip.read(buffer)) != -1) {
                    total = requireSize(total + count, maxBytes);
                }
            }
            if (!stripPrefix.isEmpty()) {
                if (!path.startsWith(stripPrefix)) {
                    throw new IOException("ZIP structure changed during restore.");
                }
                path = path.substring(stripPrefix.length());
                if (path.isEmpty()) continue;
            }
            String[] parts = path.split("/");
            Node parent = destination;
            for (int i = 0; i < parts.length - 1; i++) {
                parent = directoryIn(parent, parts[i]);
            }
            String leaf = parts[parts.length - 1];
            if (directory) {
                directoryIn(parent, leaf);
            } else {
                Node file = parent.createFile(leaf);
                if (file == null) {
                    throw new IOException("Cannot create restored file: " + ReportText.oneLine(leaf));
                }
                requireName(file, leaf);
                try (OutputStream out = file.openOutput()) {
                    if (out == null) throw new IOException("Cannot write restored file.");
                    int count;
                    while ((count = zip.read(buffer)) != -1) {
                        total = requireSize(total + count, maxBytes);
                        out.write(buffer, 0, count);
                    }
                }
            }
        }
    }

    private static Node directoryIn(Node parent, String name) throws IOException {
        Node directory = parent.find(name);
        if (directory == null) {
            directory = parent.createDirectory(name);
            if (directory != null) requireName(directory, name);
        }
        if (directory == null || !directory.isDirectory()) {
            throw new IOException("Cannot create ZIP folder: " + ReportText.oneLine(name));
        }
        return directory;
    }

    /** Storage providers may silently rename what they create, which would break the world. */
    private static void requireName(Node created, String requested) throws IOException {
        String actual = created.name();
        if (!requested.equals(actual)) {
            throw new IOException("Storage renamed \"" + ReportText.oneLine(requested) + "\" to \""
                    + ReportText.oneLine(actual) + "\"; restore stopped.");
        }
    }

    private static long requireSize(long total, long maxBytes) throws IOException {
        if (total > maxBytes) throw new IOException("ZIP exceeds 1 GiB restore limit.");
        return total;
    }

    /**
     * Best-effort cleanup. A broken provider must not replace the original restore failure.
     * Continue by attempting to delete the parent even when listing children throws.
     */
    private static boolean deleteTree(Node node) {
        boolean childrenDeleted = true;
        try {
            if (node.isDirectory()) {
                Node[] children = node.children();
                if (children == null) {
                    childrenDeleted = false;
                } else {
                    for (Node child : children) {
                        if (child == null || !deleteTree(child)) childrenDeleted = false;
                    }
                }
            }
        } catch (RuntimeException cleanupError) {
            childrenDeleted = false;
        }

        boolean nodeDeleted;
        try {
            nodeDeleted = node.delete();
        } catch (RuntimeException cleanupError) {
            nodeDeleted = false;
        }
        return nodeDeleted && childrenDeleted;
    }
}
