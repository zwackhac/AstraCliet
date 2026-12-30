package com.astra.launcher;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.File;
import java.util.Arrays;

/**
 * Read-only preflight information for the installed Minecraft package.
 *
 * This does not read, modify, copy, or attach to Minecraft's private files.
 */
public final class GameTargetInspector {
    public static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";

    private GameTargetInspector() { }

    public static String inspect(Context context) {
        PackageManager manager = context.getPackageManager();
        try {
            PackageInfo info = manager.getPackageInfo(MINECRAFT_PACKAGE, 0);
            ApplicationInfo app = info.applicationInfo;
            String versionCode = Build.VERSION.SDK_INT >= 28
                    ? String.valueOf(info.getLongVersionCode())
                    : String.valueOf(info.versionCode);
            String[] splits = app.splitSourceDirs;
            String splitSummary = splits == null || splits.length == 0
                    ? "none reported"
                    : String.valueOf(splits.length) + " split APK(s)";

            File nativeDir = app.nativeLibraryDir == null
                    ? null : new File(app.nativeLibraryDir);

            // Use real newline characters. A double-escaped "\\n" is displayed literally.
            return "MCPE package: installed"
                    + "\nVersion name: " + safe(info.versionName)
                    + "\nVersion code: " + versionCode
                    + "\nApp target SDK: " + app.targetSdkVersion
                    + "\nNative library directory: " + safe(app.nativeLibraryDir)
                    + "\nNative directory exists: " + (nativeDir != null && nativeDir.isDirectory())
                    + "\nSplit APKs: " + splitSummary
                    + "\nDevice ABIs: " + Arrays.toString(Build.SUPPORTED_ABIS)
                    + "\nAPK source path: " + safe(app.sourceDir)
                    + "\nAccess note: Android app sandbox prevents ASTRA from reading MCPE private native files directly.";
        } catch (PackageManager.NameNotFoundException exception) {
            return "MCPE package: not found (" + MINECRAFT_PACKAGE + ")";
        } catch (RuntimeException exception) {
            return "MCPE inspection failed: " + exception.getClass().getSimpleName();
        }
    }

    private static String safe(String value) {
        return value == null || value.isEmpty() ? "unavailable" : value;
    }
}
