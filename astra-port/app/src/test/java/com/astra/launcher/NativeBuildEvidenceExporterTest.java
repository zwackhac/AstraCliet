package com.astra.launcher;

import org.junit.Test;
import static org.junit.Assert.*;

public final class NativeBuildEvidenceExporterTest {
    private static final String REPORT =
            "Offline APK inspection complete\n"
            + "Package: com.mojang.minecraftpe\n"
            + "Version: 1.26.71.1\n"
            + "Version code: 982607101\n"
            + "APK SHA-256: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\n"
            + "ZIP entries: 13326\n"
            + "Verified ARMv7 ELF libraries: 11\n"
            + "Verified ARM64 ELF libraries: 0\n"
            + "Invalid/unsupported native ELF headers: 0\n"
            + "ARMv7 ABI present: true\n"
            + "ARM64 ABI present: false\n"
            + "libminecraftpe.so: true\n"
            + "libminecraftpe.so SHA-256: bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb\n"
            + "libminecraftpe.so ELF ABI: armeabi-v7a\n"
            + "libminecraftpe.so symbol inventory: sections=27, symtabs=0, dynsyms=1, symbols=94239, named=94237, defined-global/weak=93208, sample-names=[symbol]\n"
            + "FMOD library: true\n"
            + "Native libraries:\n"
            + "lib/armeabi-v7a/libminecraftpe.so (231349184 bytes)\n"
            + "lib/armeabi-v7a/libfmod.so (1129576 bytes)\n"
            + "ABI note: checked\n"
            + "Device ABIs: [armeabi-v7a, armeabi]\n"
            + "Profile matched: false\n"
            + "Patch compatibility: BLOCKED\n"
            + "Compatibility reason: No reviewed native profile matches\n"
            + "Patch status: not patched; metadata only.";

    @Test public void exportsExactBuildIdentityAndHashes() {
        String json = NativeBuildEvidenceExporter.toJson(REPORT);
        assertTrue(json.contains("\"package_name\": \"com.mojang.minecraftpe\""));
        assertTrue(json.contains("\"version_name\": \"1.26.71.1\""));
        assertTrue(json.contains("\"version_code\": 982607101"));
        assertTrue(json.contains("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"));
        assertTrue(json.contains("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"));
    }

    @Test public void exportsNativeLibraryInventoryAndSymbolCounts() {
        String json = NativeBuildEvidenceExporter.toJson(REPORT);
        assertTrue(json.contains("\"native_library_inventory\": [{\"path\":\"lib/armeabi-v7a/libminecraftpe.so\",\"size_bytes\":231349184}"));
        assertTrue(json.contains("\"sections\":27"));
        assertTrue(json.contains("\"symbols\":94239"));
    }

    @Test public void exportsStructuredDexInventoryAndWarnings() {
        String report = "DEX files scanned: 2\n"
                + "DEX bytes parsed: 4096\n"
                + "DEX classes scanned: 12\n"
                + "Native Java declarations: 1\n"
                + "Static native declarations: 1\n"
                + "Instance native declarations: 0\n"
                + "Declaration samples (class->method descriptor):\n"
                + "Lcom/example/NativeBridge;->nativeInit(I)Z\n"
                + "DEX warnings:\n"
                + "classes3.dex: parse failed (Exception)\n"
                + "Note: declarations alone do not prove compatibility.";
        String json = NativeBuildEvidenceExporter.toJson(report);
        assertTrue(json.contains("\"dex_inventory\": {\"files_scanned\":2"));
        assertTrue(json.contains("\"bytes_parsed\":4096"));
        assertTrue(json.contains("\"classes_scanned\":12"));
        assertTrue(json.contains("\"native_declarations\":1"));
        assertTrue(json.contains("\"static_native_declarations\":1"));
        assertTrue(json.contains("\"instance_native_declarations\":0"));
        assertTrue(json.contains("Lcom/example/NativeBridge;->nativeInit(I)Z"));
        assertTrue(json.contains("classes3.dex: parse failed (Exception)"));
    }

    @Test public void missingDexInventoryNumbersExportAsNull() {
        String json = NativeBuildEvidenceExporter.toJson("Package: com.mojang.minecraftpe");
        assertTrue(json.contains("\"dex_inventory\": {\"files_scanned\":null"));
        assertTrue(json.contains("\"bytes_parsed\":null"));
        assertTrue(json.contains("\"classes_scanned\":null"));
        assertTrue(json.contains("\"native_declarations\":null"));
        assertTrue(json.contains("\"static_native_declarations\":null"));
        assertTrue(json.contains("\"instance_native_declarations\":null"));
    }

    @Test public void exportsDeviceAbisAsArrayAndVersionCodeAsNumber() {
        String json = NativeBuildEvidenceExporter.toJson(REPORT);
        assertTrue(json.contains("\"device_abis\": [\"armeabi-v7a\",\"armeabi\"]"));
        assertTrue(json.contains("\"version_code\": 982607101"));
    }

    @Test public void missingTypedValuesExportAsNullOrEmptyArray() {
        String json = NativeBuildEvidenceExporter.toJson("Package: com.mojang.minecraftpe");
        assertTrue(json.contains("\"version_code\": null"));
        assertTrue(json.contains("\"device_abis\": []"));
    }

    @Test public void evidenceAlwaysRemainsUnreviewedAndBlocked() {
        String json = NativeBuildEvidenceExporter.toJson(REPORT);
        assertTrue(json.contains("\"evidence_status\": \"UNREVIEWED\""));
        assertTrue(json.contains("\"patch_compatibility\": \"BLOCKED\""));
        assertTrue(json.contains("\"profile_matched\": false"));
        String text = NativeBuildEvidenceExporter.toText(REPORT);
        assertTrue(text.contains("Evidence status: UNREVIEWED"));
        assertTrue(text.contains("No game process was modified"));
    }

    @Test public void escapesQuotesAndNewlinesInRawReport() {
        String report = "Offline APK inspection complete\nCompatibility reason: quote \" and slash \\\\";
        String json = NativeBuildEvidenceExporter.toJson(report);
        assertTrue(json.contains("\\\""));
        assertTrue(json.contains("\\n"));
        assertTrue(json.endsWith("\n"));
    }

    @Test public void returnsEmptyValueWhenFieldIsMissing() {
        assertEquals("", NativeBuildEvidenceExporter.value("No metadata", "Package"));
    }
}