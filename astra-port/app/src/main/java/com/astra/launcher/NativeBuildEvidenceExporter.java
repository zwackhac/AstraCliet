package com.astra.launcher;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Exports read-only inspection evidence. Exported evidence never activates a patch profile. */
public final class NativeBuildEvidenceExporter {
    private static final Pattern LIBRARY_LINE =
            Pattern.compile("^(lib/[^\\s]+) \\(([0-9]+) bytes\\)$");
    private static final Pattern SYMBOL_COUNT =
            Pattern.compile("(sections|symtabs|dynsyms|symbols|named|defined-global/weak)=([0-9]+)");

    private NativeBuildEvidenceExporter() { }

    public static String value(String report, String label) {
        if (report == null || label == null) return "";
        String prefix = label + ":";
        for (String line : report.split("\\r?\\n")) {
            if (line.startsWith(prefix)) return line.substring(prefix.length()).trim();
        }
        return "";
    }

    public static String toText(String report) {
        return "ASTRA BUILD EVIDENCE\n"
                + "Evidence status: UNREVIEWED\n"
                + "This file records offline inspection only. It does not approve or enable patching.\n\n"
                + (report == null ? "" : report)
                + "\n\nEvidence status: UNREVIEWED\n"
                + "Patch status remains unchanged. No game process was modified by exporting this file.\n";
    }

    public static String toJson(String report) {
        String source = report == null ? "" : report;
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("package_name", value(source, "Package"));
        fields.put("version_name", value(source, "Version"));
        fields.put("version_code", value(source, "Version code"));
        fields.put("apk_sha256", value(source, "APK SHA-256"));
        fields.put("zip_entries", value(source, "ZIP entries"));
        fields.put("verified_armv7_elf_libraries", value(source, "Verified ARMv7 ELF libraries"));
        fields.put("verified_arm64_elf_libraries", value(source, "Verified ARM64 ELF libraries"));
        fields.put("invalid_or_unsupported_elf_headers", value(source, "Invalid/unsupported native ELF headers"));
        fields.put("armv7_abi_present", value(source, "ARMv7 ABI present"));
        fields.put("arm64_abi_present", value(source, "ARM64 ABI present"));
        fields.put("minecraft_library_present", value(source, "libminecraftpe.so"));
        fields.put("minecraft_library_sha256", value(source, "libminecraftpe.so SHA-256"));
        fields.put("minecraft_library_elf_abi", value(source, "libminecraftpe.so ELF ABI"));
        fields.put("fmod_present", value(source, "FMOD library"));
        fields.put("device_abis", value(source, "Device ABIs"));
        fields.put("profile_matched", value(source, "Profile matched"));
        fields.put("patch_compatibility", value(source, "Patch compatibility"));
        fields.put("compatibility_reason", value(source, "Compatibility reason"));
        fields.put("patch_status", value(source, "Patch status"));

        StringBuilder json = new StringBuilder(4096);
        json.append("{\n  \"schema\": \"astra.build-evidence.v1\",");
        json.append("\n  \"evidence_status\": \"UNREVIEWED\",");
        json.append("\n  \"generated_at_utc\": ").append(quote(timestamp())).append(",");
        json.append("\n  \"source_type\": ")
                .append(quote(source.startsWith("Offline APK inspection complete")
                        ? "offline_apk_inspection" : "inspection_report")).append(",");
        json.append("\n  \"build\": {");
        int index = 0;
        for (Map.Entry<String, String> field : fields.entrySet()) {
            json.append(index++ == 0 ? "\n" : ",\n")
                    .append("    ").append(quote(field.getKey())).append(": ")
                    .append(jsonValue(field.getKey(), field.getValue()));
        }
        json.append("\n  },");
        json.append("\n  \"native_library_inventory\": ")
                .append(nativeLibraries(source)).append(",");
        json.append("\n  \"symbol_inventory_summary\": ")
                .append(symbolSummary(value(source, "libminecraftpe.so symbol inventory"))).append(",");
        json.append("\n  \"dex_inventory\": ").append(dexInventory(source)).append(",");
        json.append("\n  \"raw_report\": ").append(quote(source));
        json.append("\n}\n");
        return json.toString();
    }

    private static String jsonValue(String key, String value) {
        if ("zip_entries".equals(key)
                || "verified_armv7_elf_libraries".equals(key)
                || "verified_arm64_elf_libraries".equals(key)
                || "invalid_or_unsupported_elf_headers".equals(key)) {
            try { return String.valueOf(Long.parseLong(value)); }
            catch (Exception ignored) { return "null"; }
        }
        if ("armv7_abi_present".equals(key) || "arm64_abi_present".equals(key)
                || "minecraft_library_present".equals(key) || "fmod_present".equals(key)
                || "profile_matched".equals(key)) {
            if ("true".equalsIgnoreCase(value)) return "true";
            if ("false".equalsIgnoreCase(value)) return "false";
            return "null";
        }
        if ("device_abis".equals(key)) return stringArray(value);
        if ("version_code".equals(key)) {
            try { return String.valueOf(Long.parseLong(value)); }
            catch (Exception ignored) { return "null"; }
        }
        return quote(value);
    }

    private static String stringArray(String value) {
        if (value == null) return "[]";
        String trimmed = value.trim();
        if (trimmed.length() < 2 || trimmed.charAt(0) != '['
                || trimmed.charAt(trimmed.length() - 1) != ']') return "[]";
        String body = trimmed.substring(1, trimmed.length() - 1).trim();
        if (body.isEmpty()) return "[]";
        List<String> values = new ArrayList<>();
        for (String item : body.split(",")) {
            String entry = item.trim();
            if (!entry.isEmpty()) values.add(quote(entry));
        }
        return "[" + join(values) + "]";
    }

    private static String nativeLibraries(String report) {
        List<String> entries = new ArrayList<>();
        boolean inList = false;
        for (String line : report.split("\\r?\\n")) {
            if ("Native libraries:".equals(line)) {
                inList = true;
                continue;
            }
            if (inList && line.startsWith("ABI note:")) break;
            if (inList) {
                Matcher matcher = LIBRARY_LINE.matcher(line.trim());
                if (matcher.matches()) {
                    entries.add("{\"path\":" + quote(matcher.group(1))
                            + ",\"size_bytes\":" + matcher.group(2) + "}");
                }
            }
        }
        return "[" + join(entries) + "]";
    }

    private static String dexInventory(String report) {
        String files = value(report, "DEX files scanned");
        String bytes = value(report, "DEX bytes parsed");
        String classes = value(report, "DEX classes scanned");
        String declarations = value(report, "Native Java declarations");
        String staticDeclarations = value(report, "Static native declarations");
        String instanceDeclarations = value(report, "Instance native declarations");
        List<String> samples = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        boolean inSamples = false;
        boolean inWarnings = false;
        for (String line : (report == null ? "" : report).split("\\r?\\n")) {
            if (line.startsWith("Declaration samples (")) {
                inSamples = true;
                inWarnings = false;
                continue;
            }
            if ("DEX warnings:".equals(line)) {
                inSamples = false;
                inWarnings = true;
                continue;
            }
            if (line.startsWith("Note:")) {
                inSamples = false;
                inWarnings = false;
            }
            if (inSamples && !line.isEmpty() && !"none found".equals(line)
                    && !line.startsWith("… ")) samples.add(quote(line));
            if (inWarnings && !line.isEmpty()) warnings.add(quote(line));
        }
        return "{\\\"files_scanned\\\":" + numberOrNull(files)
                + ",\\\"bytes_parsed\\\":" + numberOrNull(bytes)
                + ",\\\"classes_scanned\\\":" + numberOrNull(classes)
                + ",\\\"native_declarations\\\":" + numberOrNull(declarations)
                + ",\\\"static_native_declarations\\\":" + numberOrNull(staticDeclarations)
                + ",\\\"instance_native_declarations\\\":" + numberOrNull(instanceDeclarations)
                + ",\\\"samples\\\":[" + join(samples) + "]"
                + ",\\\"warnings\\\":[" + join(warnings) + "]}";
    }

    private static String numberOrNull(String value) {
        try { return String.valueOf(Long.parseLong(value)); }
        catch (Exception ignored) { return "null"; }
    }

    private static String symbolSummary(String value) {
        Map<String, String> counts = new LinkedHashMap<>();
        Matcher matcher = SYMBOL_COUNT.matcher(value == null ? "" : value);
        while (matcher.find()) counts.put(matcher.group(1), matcher.group(2));
        StringBuilder result = new StringBuilder("{");
        int index = 0;
        for (Map.Entry<String, String> entry : counts.entrySet()) {
            result.append(index++ == 0 ? "" : ",")
                    .append(quote(entry.getKey())).append(":").append(entry.getValue());
        }
        return result.append("}").toString();
    }

    private static String join(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (result.length() > 0) result.append(",");
            result.append(value);
        }
        return result.toString();
    }

    private static String timestamp() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }

    private static String quote(String value) {
        String text = value == null ? "" : value;
        StringBuilder escaped = new StringBuilder(text.length() + 2).append('"');
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            switch (ch) {
                case '"': escaped.append("\\\""); break;
                case '\\': escaped.append("\\\\"); break;
                case '\b': escaped.append("\\b"); break;
                case '\f': escaped.append("\\f"); break;
                case '\n': escaped.append("\\n"); break;
                case '\r': escaped.append("\\r"); break;
                case '\t': escaped.append("\\t"); break;
                default:
                    if (ch < 0x20) {
                        escaped.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
                    } else escaped.append(ch);
            }
        }
        return escaped.append('"').toString();
    }
}