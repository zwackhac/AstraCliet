package com.astra.launcher;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Read-only APK preflight. It never changes or installs the selected APK. */
public final class ApkPatchInspector {
    private static final long MAX_APK_BYTES = 5L * 1024L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 20000;
    private static final int ELF_HEADER_BYTES = 64;

    private ApkPatchInspector() { }

    /** Read-only inspection of the installed package's base APK. Android may deny direct access. */
    public static String inspectInstalled(Context context, String packageName) {
        try {
            ApplicationInfo info = context.getPackageManager().getApplicationInfo(packageName, 0);
            if (info.sourceDir == null) {
                return "Installed package found, but Android did not expose its base APK path.";
            }
            File apk = new File(info.sourceDir);
            if (!apk.isFile() || !apk.canRead()) {
                return "Installed MCBE was found, but Android denied read access to its APK. "
                        + "Use the offline APK picker if you can access an APK copy.";
            }
            if (apk.length() > MAX_APK_BYTES) {
                return "Installed APK exceeds the 5 GiB inspection limit.";
            }
            return inspectArchive(context, apk, hashFile(apk));
        } catch (Exception exception) {
            return "Installed MCBE inspection failed: " + exception.getClass().getSimpleName()
                    + " — " + safe(exception.getMessage())
                    + "\nAndroid may restrict access to another app's private install location.";
        }
    }

    private static String hashFile(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[32 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return hex(digest.digest());
    }

    public static String inspect(Context context, Uri uri) {
        File temp = new File(context.getCacheDir(), "astra-apk-inspect-" + System.nanoTime() + ".apk");
        try {
            String digest = copyAndHash(context, uri, temp);
            return inspectArchive(context, temp, digest);
        } catch (Exception exception) {
            return "APK inspection failed: " + exception.getClass().getSimpleName()
                    + " — " + safe(exception.getMessage());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    /** Read-only inspection of a selected standalone .so file. */
    public static String inspectNativeLibrary(Context context, Uri uri) {
        File temp = new File(context.getCacheDir(),
                "astra-so-inspect-" + System.nanoTime() + ".so");
        try {
            String digest = copyAndHash(context, uri, temp);
            if (temp.length() < ELF_HEADER_BYTES) {
                throw new IllegalArgumentException("Selected native library is too small to be an ELF file");
            }
            byte[] header;
            try (InputStream input = new java.io.FileInputStream(temp)) {
                header = new byte[ELF_HEADER_BYTES];
                int offset = 0;
                while (offset < header.length) {
                    int count = input.read(header, offset, header.length - offset);
                    if (count < 0) break;
                    offset += count;
                }
                if (offset < 52) throw new IllegalArgumentException("Truncated ELF header");
            }
            ElfIdentityInspector.Identity identity = ElfIdentityInspector.inspect(header);
            ElfSectionInspector.Summary summary = ElfFileSectionInspector.inspect(temp);
            java.util.List<String> names = ElfSymbolNameInspector.inspect(temp);
            return "Standalone native library inspection complete"
                    + "\nFile size: " + temp.length()
                    + "\nSHA-256: " + digest
                    + "\nELF class: " + (identity.elfClass == 1 ? "ELF32" : "ELF64")
                    + "\nABI: " + identity.abi
                    + "\nELF type: " + identity.type
                    + "\nMachine: " + identity.machine
                    + "\nSections: " + summary.sectionCount
                    + "\nSymbol tables: " + summary.symbolTableCount
                    + "\nDynamic symbol tables: " + summary.dynamicSymbolTableCount
                    + "\nSymbols: " + summary.symbolCount
                    + "\nNamed symbols: " + summary.namedSymbolCount
                    + "\nDefined global/weak symbols: " + summary.definedGlobalSymbolCount
                    + "\nSample symbol names: " + names
                    + "\nBuild identity: not independently verified by a standalone .so"
                    + "\nPatch status: not patched; read-only inspection only.";
        } catch (Exception exception) {
            return "Native library inspection failed: " + exception.getClass().getSimpleName()
                    + " — " + safe(exception.getMessage());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    private static String copyAndHash(Context context, Uri uri, File destination) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long total = 0;
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(destination)) {
            if (input == null) throw new IllegalStateException("Cannot open selected document");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_APK_BYTES) throw new IllegalArgumentException("Selected file exceeds 5 GiB inspection limit");
                digest.update(buffer, 0, count);
                output.write(buffer, 0, count);
            }
        }
        if (total == 0) throw new IllegalArgumentException("Selected file is empty");
        return hex(digest.digest());
    }

    private static String inspectArchive(Context context, File apk, String sha256) throws Exception {
        StringBuilder nativeLibraries = new StringBuilder();
        boolean hasArmv7 = false;
        boolean hasArm64 = false;
        int verifiedArmv7Libraries = 0;
        int verifiedArm64Libraries = 0;
        int invalidNativeHeaders = 0;
        boolean hasMinecraft = false;
        boolean hasFmod = false;
        String minecraftLibrarySha256 = "unavailable";
        String minecraftElfAbi = "unavailable";
        String minecraftSymbols = "unavailable";
        int entryCount = 0;

        try (ZipFile zip = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (++entryCount > MAX_ENTRIES) {
                    throw new IllegalArgumentException("APK contains too many ZIP entries");
                }
                String name = entry.getName();
                if (!entry.isDirectory() && name.startsWith("lib/") && name.endsWith(".so")) {
                    if (nativeLibraries.length() > 0) nativeLibraries.append("\n");
                    nativeLibraries.append(name).append(" (").append(entry.getSize()).append(" bytes)");
                    // Verify ELF machine/class rather than trusting the ZIP folder name.
                    try {
                        ElfIdentityInspector.Identity libraryIdentity =
                                ElfIdentityInspector.inspect(readElfHeader(zip, entry));
                        if ("armeabi-v7a".equals(libraryIdentity.abi)) {
                            hasArmv7 = true;
                            verifiedArmv7Libraries++;
                        } else if ("arm64-v8a".equals(libraryIdentity.abi)) {
                            hasArm64 = true;
                            verifiedArm64Libraries++;
                        }
                    } catch (Exception invalidHeader) {
                        invalidNativeHeaders++;
                    }
                    if (name.endsWith("/libminecraftpe.so")) {
                        hasMinecraft = true;
                        minecraftLibrarySha256 = hashEntry(zip, entry);
                        try {
                            minecraftElfAbi = ElfIdentityInspector.inspect(readElfHeader(zip, entry)).abi;
                            minecraftSymbols = inspectSymbolMetadata(context, zip, entry);
                        } catch (Exception invalidElf) {
                            minecraftSymbols = "unavailable: " + safe(invalidElf.getMessage());
                            if ("unavailable".equals(minecraftElfAbi)) {
                                minecraftElfAbi = "invalid: " + safe(invalidElf.getMessage());
                            }
                        }
                    }
                    if (name.endsWith("/libfmod.so") || name.endsWith("/libfmodL.so")) hasFmod = true;
                }
            }
        }

        PackageInfo packageInfo = Build.VERSION.SDK_INT >= 33
                ? context.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(),
                    PackageManager.PackageInfoFlags.of(0))
                : context.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);

        String packageName = packageInfo == null || packageInfo.packageName == null
                ? "unavailable" : packageInfo.packageName;
        String versionName = packageInfo == null || packageInfo.versionName == null
                ? "unavailable" : packageInfo.versionName;
        String versionCode = packageInfo == null ? "unavailable"
                : Build.VERSION.SDK_INT >= 28 ? String.valueOf(packageInfo.getLongVersionCode())
                : String.valueOf(packageInfo.versionCode);

        String detectedAbi = "armeabi-v7a".equals(minecraftElfAbi) ? minecraftElfAbi : "";
        NativePatchProfile profile = NativePatchProfileRegistry.find(
                packageName, versionCode, detectedAbi, minecraftLibrarySha256);
        NativePatchCompatibility.Result compatibility = NativePatchCompatibility.evaluate(
                packageName, versionCode, hasArmv7, hasMinecraft,
                detectedAbi, minecraftLibrarySha256, profile);
        String dexDeclarations = DexNativeDeclarationInspector.inspect(apk);

        return "Offline APK inspection complete"
                + "\nPackage: " + packageName
                + "\nVersion: " + versionName
                + "\nVersion code: " + versionCode
                + "\nAPK SHA-256: " + sha256
                + "\nZIP entries: " + entryCount
                + "\nVerified ARMv7 ELF libraries: " + verifiedArmv7Libraries
                + "\nVerified ARM64 ELF libraries: " + verifiedArm64Libraries
                + "\nInvalid/unsupported native ELF headers: " + invalidNativeHeaders
                + "\nARMv7 ABI present: " + hasArmv7
                + "\nARM64 ABI present: " + hasArm64
                + "\nlibminecraftpe.so: " + hasMinecraft
                + "\nlibminecraftpe.so SHA-256: " + minecraftLibrarySha256
                + "\nlibminecraftpe.so ELF ABI: " + minecraftElfAbi
                + "\nlibminecraftpe.so symbol inventory: " + minecraftSymbols
                + "\n" + dexDeclarations
                + "\nFMOD library: " + hasFmod
                + "\nNative libraries:\n" + (nativeLibraries.length() == 0 ? "none found" : nativeLibraries)
                + "\nABI note: ELF class and machine were checked; folder names alone are not trusted."
                + "\nRuntime note: ABI presence does not prove full game/device compatibility."
                + "\nDevice ABIs: " + java.util.Arrays.toString(Build.SUPPORTED_ABIS)
                + "\nCompatibility status code: " + compatibility.statusCode
                + "\nProfile matched: " + compatibility.profileMatched
                + "\nRuntime adapter approved: " + compatibility.runtimeAdapterApproved
                + "\nPatch compatibility: " + (compatibility.allowed ? "approved" : "BLOCKED")
                + "\nCompatibility reason: " + compatibility.reason
                + "\nPatch status: not patched; this is metadata and library inventory only.";
    }

    private static byte[] readElfHeader(ZipFile zip, ZipEntry entry) throws Exception {
        byte[] header = new byte[ELF_HEADER_BYTES];
        int offset = 0;
        try (InputStream input = zip.getInputStream(entry)) {
            while (offset < header.length) {
                int count = input.read(header, offset, header.length - offset);
                if (count == -1) break;
                offset += count;
            }
        }
        if (offset < 52) throw new IllegalArgumentException("Truncated ELF header");
        return offset == header.length ? header : java.util.Arrays.copyOf(header, offset);
    }

    private static String inspectSymbolMetadata(Context context, ZipFile zip,
                                                ZipEntry entry) throws Exception {
        if (entry.getSize() > MAX_APK_BYTES) {
            throw new IllegalArgumentException("Native library exceeds 5 GiB inspection limit");
        }
        File temp = File.createTempFile("astra-elf-inspect-", ".so", context.getCacheDir());
        try {
            long total = 0;
            try (InputStream input = zip.getInputStream(entry);
                 FileOutputStream output = new FileOutputStream(temp)) {
                byte[] buffer = new byte[32 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_APK_BYTES) {
                        throw new IllegalArgumentException("Expanded native library exceeds 5 GiB limit");
                    }
                    output.write(buffer, 0, count);
                }
            }
            ElfSectionInspector.Summary summary = ElfFileSectionInspector.inspect(temp);
            java.util.List<String> symbolNames = ElfSymbolNameInspector.inspect(temp);
            return "sections=" + summary.sectionCount
                    + ", symtabs=" + summary.symbolTableCount
                    + ", dynsyms=" + summary.dynamicSymbolTableCount
                    + ", symbols=" + summary.symbolCount
                    + ", named=" + summary.namedSymbolCount
                    + ", defined-global/weak=" + summary.definedGlobalSymbolCount
                    + ", sample-names=" + symbolNames;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    private static String hashEntry(ZipFile zip, ZipEntry entry) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = zip.getInputStream(entry)) {
            byte[] buffer = new byte[32 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return hex(digest.digest());
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    private static String safe(String value) {
        return value == null || value.isEmpty() ? "unknown error" : value;
    }
}
