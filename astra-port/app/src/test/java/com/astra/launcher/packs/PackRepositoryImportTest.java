package com.astra.launcher.packs;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public final class PackRepositoryImportTest {
    @Rule public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void importsMcpackAndReadsManifestMetadata() throws Exception {
        PackRepository repository = new PackRepository(new File(temporaryFolder.getRoot(), "packs"));

        PackRepository.PackInfo info = repository.importArchive(
                "sample.MCPACK", archive("First Pack", "resources"));

        assertEquals("First Pack", info.name);
        assertEquals("Resource Pack", info.type);
        assertEquals(1, info.manifestCount);
        assertTrue(info.sizeBytes > 0);
        assertTrue(repository.getArchive("sample.MCPACK").isFile());
        assertEquals(1, repository.list().size());
    }

    @Test
    public void rejectsCorruptArchiveWithoutReplacingExistingPack() throws Exception {
        PackRepository repository = new PackRepository(new File(temporaryFolder.getRoot(), "packs"));
        repository.importArchive("sample.mcpack", archive("Good Pack", "resources"));

        try {
            repository.importArchive("sample.mcpack",
                    new ByteArrayInputStream("not a zip".getBytes(StandardCharsets.UTF_8)));
            fail("Expected corrupt archive to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Invalid pack archive")
                    || expected.getMessage().contains("manifest.json"));
        }

        List<PackRepository.PackInfo> packs = repository.list();
        assertEquals(1, packs.size());
        assertEquals("Good Pack", packs.get(0).name);
    }

    @Test
    public void rejectsArchiveWithoutManifest() throws Exception {
        PackRepository repository = new PackRepository(new File(temporaryFolder.getRoot(), "packs"));
        try {
            repository.importArchive("empty.mcpack", zipWithEntry("readme.txt", "no manifest"));
            fail("Expected missing manifest to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("manifest.json"));
        }
        assertTrue(repository.list().isEmpty());
    }

    @Test
    public void rejectsOversizedArchiveBeforeInspectingIt() throws Exception {
        PackRepository repository = new PackRepository(new File(temporaryFolder.getRoot(), "packs"));
        InputStream oversized = new InputStream() {
            private long remaining = (long) PackRepository.MAX_ARCHIVE_BYTES + 1;

            @Override public int read() {
                if (remaining-- <= 0) return -1;
                return 0;
            }

            @Override public int read(byte[] buffer, int offset, int length) {
                if (remaining <= 0) return -1;
                int count = (int) Math.min(remaining, length);
                java.util.Arrays.fill(buffer, offset, offset + count, (byte) 0);
                remaining -= count;
                return count;
            }
        };
        try {
            repository.importArchive("large.mcpack", oversized);
            fail("Expected oversized archive to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("64 MiB"));
        }
        assertTrue(repository.list().isEmpty());
    }

    @Test
    public void importsMcaddonAndCountsMultipleManifests() throws Exception {
        PackRepository repository = new PackRepository(new File(temporaryFolder.getRoot(), "addons"));
        String first = manifest("Behavior Pack", "data");
        String second = manifest("Resource Pack", "resources");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("Behavior/manifest.json"));
            zip.write(first.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("Resources/manifest.json"));
            zip.write(second.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        PackRepository.PackInfo info = repository.importArchive(
                "combined.mcaddon", new ByteArrayInputStream(bytes.toByteArray()));

        assertEquals(2, info.manifestCount);
        assertTrue(info.type.contains("2 manifests"));
    }

    @Test
    public void rejectsDuplicateAndConflictingArchiveEntries() throws Exception {
        PackRepository repository = new PackRepository(
                new File(temporaryFolder.getRoot(), "conflicts"));

        ByteArrayOutputStream duplicateBytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(duplicateBytes)) {
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(manifest("First", "resources").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(manifest("Second", "resources").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        try {
            repository.importArchive("duplicate.mcpack",
                    new ByteArrayInputStream(duplicateBytes.toByteArray()));
            fail("Duplicate ZIP entries must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unsafe or conflicting"));
        }

        ByteArrayOutputStream collisionBytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(collisionBytes)) {
            zip.putNextEntry(new ZipEntry("folder/child.txt"));
            zip.write("child".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("folder"));
            zip.write("not a directory".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(manifest("Collision", "resources").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        try {
            repository.importArchive("collision.mcpack",
                    new ByteArrayInputStream(collisionBytes.toByteArray()));
            fail("File/directory collisions must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unsafe or conflicting"));
        }
        assertTrue(repository.list().isEmpty());
    }

    @Test
    public void rejectsArchiveWithTraversalEntry() throws Exception {
        PackRepository repository = new PackRepository(new File(temporaryFolder.getRoot(), "unsafe"));
        try {
            repository.importArchive("../escape.mcpack",
                    zipWithEntry("manifest.json", manifest("Unsafe", "resources")));
            fail("Unsafe archive filename must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("filename"));
        }
        try {
            repository.importArchive("unsafe.mcpack",
                    zipWithEntry("../manifest.json", manifest("Unsafe", "resources")));
            fail("Traversal entry must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unsafe archive entry path"));
        }
        assertTrue(repository.list().isEmpty());
    }

    private static String manifest(String name, String moduleType) {
        return "{\"format_version\":2,\"header\":{"
                + "\"name\":\"" + name + "\","
                + "\"description\":\"integration test\","
                + "\"uuid\":\"11111111-1111-4111-8111-111111111111\","
                + "\"version\":[1,0,0]},"
                + "\"modules\":[{\"type\":\"" + moduleType + "\","
                + "\"uuid\":\"22222222-2222-4222-8222-222222222222\","
                + "\"version\":[1,0,0]}]}";
    }

    private static ByteArrayInputStream archive(String name, String moduleType) throws Exception {
        String manifest = "{\"format_version\":2,\"header\":{"
                + "\"name\":\"" + name + "\","
                + "\"description\":\"integration test\","
                + "\"uuid\":\"11111111-1111-4111-8111-111111111111\","
                + "\"version\":[1,0,0]},"
                + "\"modules\":[{\"type\":\"" + moduleType + "\","
                + "\"uuid\":\"22222222-2222-4222-8222-222222222222\","
                + "\"version\":[1,0,0]}]}";
        return zipWithEntry("manifest.json", manifest);
    }

    private static ByteArrayInputStream zipWithEntry(String path, String value) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(path));
            zip.write(value.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
}
