package com.astra.launcher.packs;

import org.json.JSONArray;
import org.json.JSONObject;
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

public final class ScriptApiTestAddonBuilderTest {
    @Rule public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void writesScriptBehaviorPackWithCandidateApiDependency() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ScriptApiTestAddonBuilder.writeProbeAddon("ASTRA Probe", output);

        Set<String> paths = new HashSet<>();
        Set<String> uuids = new HashSet<>();
        String manifest = null;
        String script = null;
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(output.toByteArray()), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            byte[] buffer = new byte[4096];
            while ((entry = zip.getNextEntry()) != null) {
                paths.add(entry.getName());
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                int count;
                while ((count = zip.read(buffer)) != -1) bytes.write(buffer, 0, count);
                String value = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
                if (entry.getName().endsWith("manifest.json")) manifest = value;
                if (entry.getName().endsWith("main.js")) script = value;
            }
        }

        assertEquals(2, paths.size());
        assertTrue(paths.contains("BehaviorPack/manifest.json"));
        assertTrue(paths.contains("BehaviorPack/scripts/main.js"));
        assertNotNull(manifest);
        assertNotNull(script);

        JSONObject parsedManifest = new JSONObject(manifest);
        assertEquals(2, parsedManifest.getInt("format_version"));
        JSONObject header = parsedManifest.getJSONObject("header");
        assertEquals("ASTRA Probe Script API Probe", header.getString("name"));
        assertEquals(3, header.getJSONArray("min_engine_version").length());
        JSONArray modules = parsedManifest.getJSONArray("modules");
        assertEquals(1, modules.length());
        JSONObject module = modules.getJSONObject(0);
        assertEquals("script", module.getString("type"));
        assertEquals("javascript", module.getString("language"));
        assertEquals("scripts/main.js", module.getString("entry"));
        JSONArray dependencies = parsedManifest.getJSONArray("dependencies");
        assertEquals(1, dependencies.length());
        assertEquals("@minecraft/server", dependencies.getJSONObject(0).getString("module_name"));
        assertEquals(ScriptApiTestAddonBuilder.SERVER_API_VERSION,
                dependencies.getJSONObject(0).getString("version"));

        assertTrue(manifest.contains("\"type\": \"script\""));
        assertTrue(manifest.contains("\"language\": \"javascript\""));
        assertTrue(manifest.contains("\"module_name\": \"@minecraft/server\""));
        assertTrue(manifest.contains("\"version\": \"" +
                ScriptApiTestAddonBuilder.SERVER_API_VERSION + "\""));
        assertTrue(manifest.contains("\"entry\": \"scripts/main.js\""));
        Matcher matcher = Pattern.compile(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                .matcher(manifest);
        while (matcher.find()) uuids.add(matcher.group());
        assertEquals(2, uuids.size());

        assertTrue(script.contains("world.afterEvents.playerJoin.subscribe"));
        assertTrue(script.contains("world.afterEvents.playerPlaceBlock.subscribe"));
        assertTrue(script.contains("system.afterEvents.scriptEventReceive.subscribe"));
        assertTrue(script.contains("astra:event_test"));
        assertFalse(script.contains("modTick"));
    }

    @Test
    public void generatedProbeCanBeInspectedByPackRepository() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ScriptApiTestAddonBuilder.writeProbeAddon("ASTRA Probe", output);
        PackRepository repository = new PackRepository(
                new File(temporaryFolder.getRoot(), "packs"));

        PackRepository.PackInfo info = repository.importArchive(
                "astra-script-api-probe.mcaddon",
                new ByteArrayInputStream(output.toByteArray()));

        assertEquals(1, info.manifestCount);
        assertEquals("ASTRA Probe Script API Probe", info.name);
        assertEquals("Behavior Pack", info.type);
    }

    @Test
    public void rejectsUnsafeProbeNamesAndNullOutput() throws Exception {
        try {
            ScriptApiTestAddonBuilder.writeProbeAddon("../bad", new ByteArrayOutputStream());
            fail("Expected unsafe name to be rejected");
        } catch (java.io.IOException expected) {
            // Expected.
        }
        try {
            ScriptApiTestAddonBuilder.writeProbeAddon("ASTRA", null);
            fail("Expected null output to be rejected");
        } catch (java.io.IOException expected) {
            // Expected.
        }
    }
}
