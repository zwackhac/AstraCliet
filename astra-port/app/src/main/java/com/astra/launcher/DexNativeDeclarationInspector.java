package com.astra.launcher;

import org.jf.dexlib2.AccessFlags;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.Method;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Read-only inventory of native Java declarations stored in APK DEX files.
 * It reports method descriptors only; it does not resolve addresses or patch code.
 */
public final class DexNativeDeclarationInspector {
    private static final long MAX_DEX_ENTRY_BYTES = 64L * 1024L * 1024L;
    private static final long MAX_TOTAL_DEX_BYTES = 256L * 1024L * 1024L;
    private static final int MAX_DEX_ENTRIES = 32;
    private static final int MAX_DISPLAYED_DECLARATIONS = 100;

    private DexNativeDeclarationInspector() { }

    public static String inspect(File apk) {
        if (apk == null || !apk.isFile() || !apk.canRead()) {
            return "unavailable: APK is not readable";
        }

        int dexFiles = 0;
        int nativeDeclarations = 0;
        int classesScanned = 0;
        int staticNativeDeclarations = 0;
        int instanceNativeDeclarations = 0;
        long totalDexBytes = 0;
        List<String> samples = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !isDexEntry(name)) continue;

                dexFiles++;
                if (dexFiles > MAX_DEX_ENTRIES) {
                    warnings.add("DEX entry limit exceeded");
                    break;
                }
                long size = entry.getSize();
                if (size <= 0 || size > MAX_DEX_ENTRY_BYTES
                        || size > MAX_TOTAL_DEX_BYTES - totalDexBytes) {
                    warnings.add(ReportText.oneLine(name) + ": skipped (DEX size limit or invalid size)");
                    continue;
                }

                File temp = File.createTempFile("astra-dex-", ".dex");
                try {
                    copyEntry(zip, entry, temp, size);
                    DexBackedDexFile dex = DexFileFactory.loadDexFile(temp, Opcodes.getDefault());
                    totalDexBytes += size;
                    for (ClassDef type : dex.getClasses()) {
                        classesScanned++;
                        for (Method method : type.getMethods()) {
                            if (!AccessFlags.NATIVE.isSet(method.getAccessFlags())) continue;
                            nativeDeclarations++;
                            if (AccessFlags.STATIC.isSet(method.getAccessFlags())) {
                                staticNativeDeclarations++;
                            } else {
                                instanceNativeDeclarations++;
                            }
                            if (samples.size() < MAX_DISPLAYED_DECLARATIONS) {
                                samples.add(ReportText.oneLine(
                                        formatDeclaration(type.getType(), method)));
                            }
                        }
                    }
                } catch (Exception exception) {
                    warnings.add(name + ": parse failed (" + exception.getClass().getSimpleName() + ")");
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                }
            }
        } catch (Exception exception) {
            return "unavailable: " + exception.getClass().getSimpleName()
                    + (exception.getMessage() == null ? "" : " — " + exception.getMessage());
        }

        StringBuilder report = new StringBuilder();
        report.append("DEX files scanned: ").append(dexFiles)
                .append("\nDEX bytes parsed: ").append(totalDexBytes)
                .append("\nDEX classes scanned: ").append(classesScanned)
                .append("\nNative Java declarations: ").append(nativeDeclarations)
                .append("\nStatic native declarations: ").append(staticNativeDeclarations)
                .append("\nInstance native declarations: ").append(instanceNativeDeclarations)
                .append("\nDeclaration samples (class->method descriptor):");
        if (samples.isEmpty()) report.append("\nnone found");
        else for (String sample : samples) report.append("\n").append(sample);
        if (nativeDeclarations > samples.size()) {
            report.append("\n… ").append(nativeDeclarations - samples.size())
                    .append(" additional declarations omitted");
        }
        if (!warnings.isEmpty()) {
            report.append("\nDEX warnings:");
            for (String warning : warnings) report.append("\n").append(warning);
        }
        report.append("\nNote: declarations alone do not prove native symbol or runtime compatibility.");
        return report.toString();
    }

    static boolean isDexEntry(String name) {
        return name != null && name.matches("classes(?:[2-9]|[1-9][0-9]+)\\.dex|classes\\.dex");
    }

    static String descriptor(String classDescriptor, String methodName,
                             Iterable<? extends CharSequence> parameters,
                             String returnType) {
        StringBuilder result = new StringBuilder();
        result.append(classDescriptor).append("->").append(methodName).append('(');
        for (CharSequence parameter : parameters) result.append(parameter);
        return result.append(')').append(returnType).toString();
    }

    private static String formatDeclaration(String classDescriptor, Method method) {
        return descriptor(classDescriptor, method.getName(),
                method.getParameterTypes(), method.getReturnType());
    }

    private static void copyEntry(ZipFile zip, ZipEntry entry, File output, long expectedSize)
            throws IOException {
        long total = 0;
        try (InputStream input = zip.getInputStream(entry);
             FileOutputStream stream = new FileOutputStream(output)) {
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_DEX_ENTRY_BYTES || total > expectedSize) {
                    throw new IOException("DEX entry expanded beyond its declared size");
                }
                stream.write(buffer, 0, count);
            }
        }
        if (total != expectedSize) throw new IOException("DEX entry size mismatch");
    }
}
