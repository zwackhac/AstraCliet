package com.astra.launcher.packs;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds a small Bedrock Behavior Pack for checking Script API event delivery.
 *
 * The dependency is a candidate baseline, not a promise that every Minecraft
 * release or device exposes the same API surface. The pack runs only inside
 * Minecraft's supported add-on script runtime; it is not a native ModPE hook.
 */
public final class ScriptApiTestAddonBuilder {
    public static final String SERVER_API_VERSION = "2.12.0";
    private static final String MANIFEST_PATH = "BehaviorPack/manifest.json";
    private static final String SCRIPT_PATH = "BehaviorPack/scripts/main.js";

    private ScriptApiTestAddonBuilder() { }

    public static void writeProbeAddon(String displayName, OutputStream destination)
            throws IOException {
        String name = AddonTemplateBuilder.normalizeDisplayName(displayName);
        if (destination == null) throw new IOException("Output stream is required");

        String manifest = manifest(name + " Script API Probe");
        String script = scriptSource();

        try (ZipOutputStream zip = new ZipOutputStream(destination, StandardCharsets.UTF_8)) {
            addEntry(zip, MANIFEST_PATH, manifest);
            addEntry(zip, SCRIPT_PATH, script);
            zip.finish();
        }
    }

    private static String manifest(String packName) {
        String headerUuid = UUID.randomUUID().toString();
        String moduleUuid = UUID.randomUUID().toString();
        return "{\n"
                + "  \"format_version\": 2,\n"
                + "  \"header\": {\n"
                + "    \"name\": \"" + escape(packName) + "\",\n"
                + "    \"description\": \"ASTRA Script API event probe. Candidate API baseline: "
                + SERVER_API_VERSION + ".\",\n"
                + "    \"uuid\": \"" + headerUuid + "\",\n"
                + "    \"version\": [1, 0, 0],\n"
                + "    \"min_engine_version\": [1, 26, 70]\n"
                + "  },\n"
                + "  \"modules\": [{\n"
                + "    \"type\": \"script\",\n"
                + "    \"language\": \"javascript\",\n"
                + "    \"uuid\": \"" + moduleUuid + "\",\n"
                + "    \"version\": [1, 0, 0],\n"
                + "    \"entry\": \"scripts/main.js\"\n"
                + "  }],\n"
                + "  \"dependencies\": [{\n"
                + "    \"module_name\": \"@minecraft/server\",\n"
                + "    \"version\": \"" + SERVER_API_VERSION + "\"\n"
                + "  }]\n"
                + "}\n";
    }

    private static String scriptSource() {
        return "import { world, system } from \"@minecraft/server\";\n"
                + "\n"
                + "world.afterEvents.playerJoin.subscribe((event) => {\n"
                + "  event.player.sendMessage(\"§a[ASTRA] Script API playerJoin: OK\");\n"
                + "});\n"
                + "\n"
                + "world.afterEvents.playerPlaceBlock.subscribe((event) => {\n"
                + "  event.player.sendMessage(\"§b[ASTRA] Script API playerPlaceBlock: OK\");\n"
                + "});\n"
                + "\n"
                + "system.afterEvents.scriptEventReceive.subscribe((event) => {\n"
                + "  if (event.id !== \"astra:event_test\") return;\n"
                + "  world.sendMessage(\"§d[ASTRA] Script API scriptEventReceive: \" + event.message);\n"
                + "});\n";
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void addEntry(ZipOutputStream zip, String path, String value)
            throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
