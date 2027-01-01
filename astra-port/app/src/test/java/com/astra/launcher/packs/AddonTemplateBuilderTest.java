package com.astra.launcher.packs;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.Assert.*;

public final class AddonTemplateBuilderTest {
    @Rule public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void writesStandardFolderLayoutWithTwoDistinctManifests() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        AddonTemplateBuilder.writeStarterAddon("ASTRA Starter", output);

        Set<String> paths = new HashSet<>();
        Set<String> uuids = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(output.toByteArray()), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            byte[] buffer = new byte[4096];
            while ((entry = zip.getNextEntry()) != null) {
                paths.add(entry.getName());
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                int count;
                while ((count = zip.read(buffer)) != -1) bytes.write(buffer, 0, count);
                String manifest = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
                assertTrue(manifest.contains("\"format_version\": 2"));
                assertTrue(manifest.contains("\"version\": [1, 0, 0]"));
                Matcher matcher = Pattern.compile(
                        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                        .matcher(manifest);
                while (matcher.find()) uuids.add(matcher.group());
            }
        }

        assertEquals(2, paths.size());
        assertTrue(paths.contains("BehaviorPack/manifest.json"));
        assertTrue(paths.contains("ResourcePack/manifest.json"));
        assertEquals("Each pack needs a unique header and module UUID", 4, uuids.size());
    }

    @Test
    public void generatedAddonCanBeImportedByPackRepository() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        AddonTemplateBuilder.writeStarterAddon("ASTRA Test", output);
        PackRepository repository = new PackRepository(
                new File(temporaryFolder.getRoot(), "packs"));

        PackRepository.PackInfo info = repository.importArchive(
                "astra-test.mcaddon",
                new ByteArrayInputStream(output.toByteArray()));

        assertEquals(2, info.manifestCount);
        assertTrue(info.type.contains("2 manifests"));
        assertEquals("ASTRA Test Behavior", info.name);
    }

    @Test
    public void rejectsUnsafeOrEmptyDisplayNames() throws Exception {
        assertInvalid(null);
        assertInvalid("");
        assertInvalid("   ");
        assertInvalid("../escape");
        assertInvalid("name/other");
        assertInvalid(repeat('a', 49));
    }

    private static void assertInvalid(String value) throws Exception {
        try {
            AddonTemplateBuilder.writeStarterAddon(value, new ByteArrayOutputStream());
            fail("Expected invalid add-on name to be rejected");
        } catch (java.io.IOException expected) {
            // Expected validation failure.
        }
    }

    private static String repeat(char value, int count) {
        StringBuilder result = new StringBuilder(count);
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
    }
}
