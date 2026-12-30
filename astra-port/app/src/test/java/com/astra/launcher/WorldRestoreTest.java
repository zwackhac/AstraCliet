package com.astra.launcher;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public final class WorldRestoreTest {
    /** In-memory storage that can rename, refuse to write, or fail during cleanup. */
    private static final class Fake implements WorldRestore.Node {
        final String name;
        final boolean directory;
        final Fake parent;
        final Fake root;
        final List<Fake> items = new ArrayList<>();
        final ByteArrayOutputStream data = new ByteArrayOutputStream();
        String rename;
        String failWrite;
        String failDelete;
        String throwChildren;
        String throwDelete;

        Fake() { name = "worlds"; directory = true; parent = null; root = this; }

        private Fake(String name, boolean directory, Fake parent) {
            this.name = name; this.directory = directory; this.parent = parent; this.root = parent.root;
        }

        private Fake add(String requested, boolean isDirectory) {
            boolean renamed = root.rename != null && requested.startsWith(root.rename);
            Fake child = new Fake(renamed ? requested + " (1)" : requested, isDirectory, this);
            items.add(child);
            return child;
        }

        @Override public String name() { return name; }
        @Override public boolean isDirectory() { return directory; }
        @Override public boolean isFile() { return !directory; }
        @Override public WorldRestore.Node find(String wanted) {
            for (Fake item : items) if (item.name.equals(wanted)) return item;
            return null;
        }
        @Override public WorldRestore.Node createDirectory(String n) { return add(n, true); }
        @Override public WorldRestore.Node createFile(String n) { return add(n, false); }
        @Override public OutputStream openOutput() throws IOException {
            if (name.equals(root.failWrite)) throw new IOException("disk full");
            return data;
        }
        @Override public WorldRestore.Node[] children() {
            if (name.equals(root.throwChildren)) throw new IllegalStateException("provider listing failed");
            return items.toArray(new Fake[0]);
        }
        @Override public boolean delete() {
            if (name.equals(root.throwDelete)) throw new IllegalStateException("provider delete failed");
            if (name.equals(root.failDelete)) return false;
            return parent.items.remove(this);
        }
    }

    private static ZipInputStream zip(String... paths) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (String path : paths) {
                out.putNextEntry(new ZipEntry(path));
                if (!path.endsWith("/")) out.write(path.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }

    /** A world that already exists and must survive every failed restore. */
    private static Fake storage() {
        Fake worlds = new Fake();
        ((Fake) worlds.createDirectory("MyWorld")).createFile("level.dat");
        return worlds;
    }

    private static String failure(Fake worlds, ZipInputStream zip) {
        try {
            WorldRestore.restore(zip, worlds, "Restored-1", "", 1024);
        } catch (IOException expected) {
            return expected.getMessage();
        }
        throw new AssertionError("Expected the restore to fail");
    }

    private static void assertOnlyExistingWorld(Fake worlds) {
        assertEquals(1, worlds.items.size());
        assertEquals("MyWorld", worlds.items.get(0).name);
        assertEquals(1, worlds.items.get(0).items.size());
    }

    @Test
    public void restoresFilesUnderTheirRequestedNames() throws Exception {
        Fake worlds = storage();
        WorldRestore.restore(zip("W/", "W/level.dat", "W/db/000001.ldb", "W/empty/"),
                worlds, "Restored-1", "W/", 1024);
        Fake restored = (Fake) worlds.find("Restored-1");
        assertEquals("W/level.dat", ((Fake) restored.find("level.dat")).data.toString("UTF-8"));
        assertNotNull(restored.find("db").find("000001.ldb"));
        assertNotNull(restored.find("empty"));
    }

    @Test
    public void renamedFileStopsAndCleansUp() throws Exception {
        Fake worlds = storage();
        worlds.rename = "levelname";
        assertTrue(failure(worlds, zip("level.dat", "levelname.txt")).contains("renamed"));
        assertOnlyExistingWorld(worlds);
    }

    @Test
    public void renamedFolderStopsAndCleansUp() throws Exception {
        for (String path : new String[]{"db/000001.ldb", "db/"}) {
            Fake worlds = storage();
            worlds.rename = "db";
            assertTrue(failure(worlds, zip("level.dat", path)).contains("renamed"));
            assertOnlyExistingWorld(worlds);
        }
    }

    @Test
    public void renamedDestinationFolderIsRemoved() throws Exception {
        Fake worlds = storage();
        worlds.rename = "Restored-";
        assertTrue(failure(worlds, zip("level.dat")).contains("renamed"));
        assertOnlyExistingWorld(worlds);
    }

    @Test
    public void writeErrorCleansUp() throws Exception {
        Fake worlds = storage();
        worlds.failWrite = "b";
        String message = failure(worlds, zip("level.dat", "b"));
        assertTrue(message.contains("disk full"));
        assertOnlyExistingWorld(worlds);
    }

    @Test
    public void unsafePathSizeLimitAndMissingLevelDatCleanUp() throws Exception {
        for (ZipInputStream bad : new ZipInputStream[]{
                zip("level.dat", "../escape"), zip("level.dat", new String(new char[2000]).replace('\\0', 'a')),
                zip("other.txt")}) {
            Fake worlds = storage();
            failure(worlds, bad);
            assertOnlyExistingWorld(worlds);
        }
    }

    @Test
    public void incompleteCleanupIsReported() throws Exception {
        Fake worlds = storage();
        worlds.failWrite = "b";
        worlds.failDelete = "a";
        assertTrue(failure(worlds, zip("level.dat", "a", "b")).contains("Cleanup was incomplete"));
    }

    @Test
    public void childListingExceptionDoesNotHideRestoreFailure() throws Exception {
        Fake worlds = storage();
        worlds.failWrite = "b";
        worlds.throwChildren = "Restored-1";
        String message = failure(worlds, zip("level.dat", "b"));
        assertTrue(message.contains("disk full"));
        assertTrue(message.contains("Cleanup was incomplete"));
        assertOnlyExistingWorld(worlds);
    }

    @Test
    public void deleteExceptionIsReportedWithoutTouchingOriginalWorld() throws Exception {
        Fake worlds = storage();
        worlds.failWrite = "b";
        worlds.throwDelete = "Restored-1";
        String message = failure(worlds, zip("level.dat", "b"));
        assertTrue(message.contains("disk full"));
        assertTrue(message.contains("Cleanup was incomplete"));
        assertNotNull(worlds.find("MyWorld"));
        assertNotNull(worlds.find("Restored-1"));
        assertEquals(1, worlds.find("MyWorld").children().length);
    }
}
