package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

public final class VersionManagerActivity extends Activity {
    private static final String GAME_PACKAGE = "com.mojang.minecraftpe";
    private static final String PREFS = "astra_version_manager";
    private static final String HISTORY = "inspection_history";
    private static final long MAX_APK_BYTES = 512L * 1024L * 1024L;
    private TextView report;
    private Button installButton;
    private Uri selectedGameApk;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0B1020);
        getWindow().setNavigationBarColor(0xFF0B1020);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1020);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(14));
        scroll.addView(root);

        root.addView(label("VERSION MANAGER", 19, 0xFFF4F7FF, true));
        TextView subtitle = label("Installed MCBE data loads automatically. No APK file selection is needed for the installed-game scan.", 11, 0xFFAAB6CC, false);
        LinearLayout.LayoutParams sub = params();
        sub.topMargin = dp(6);
        root.addView(subtitle, sub);

        addButton(root, "REFRESH INSTALLED MCBE DATA", v -> showInstalled(), 18);
        addButton(root, "INSPECT INSTALLED MCBE APK", v -> inspectInstalledGame(), 8);
        addButton(root, "INSPECT LOCAL APK", v -> chooseApk(), 8);
        addButton(root, "INSPECT libminecraftpe.so", v -> chooseNativeLibrary(), 8);
        installButton = button("INSTALL SELECTED BEDROCK APK", v -> installSelectedApk());
        installButton.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams installParams = params();
        installParams.topMargin = dp(8);
        root.addView(installButton, installParams);
        addButton(root, "CLEAR INSPECTION HISTORY", v -> {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(HISTORY).apply();
            showInstalled();
        }, 8);

        report = label("Choose an action to inspect a game version.", 13, 0xFFDCE5F5, false);
        report.setTextSize(11);
        report.setPadding(dp(10), dp(9), dp(10), dp(9));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFF151E32);
        bg.setCornerRadius(dp(5));
        bg.setStroke(dp(1), 0xFF34415B);
        report.setBackground(bg);
        ScrollView reportScroll = new ScrollView(this);
        reportScroll.setFillViewport(true);
        reportScroll.setBackgroundColor(0xFF151E32);
        reportScroll.addView(report);
        LinearLayout.LayoutParams reportParams = new LinearLayout.LayoutParams(-1, dp(112));
        reportParams.topMargin = dp(10);
        root.addView(reportScroll, reportParams);

        TextView note = label("ASTRA never patches game files. Installing a selected APK goes through Android's installer.", 11, 0xFFAAB6CC, false);
        LinearLayout.LayoutParams noteParams = params();
        noteParams.topMargin = dp(12);
        root.addView(note, noteParams);

        setContentView(scroll);
        inspectInstalledGame();
    }

    private void showInstalled() {
        installButton.setVisibility(android.view.View.GONE);
        StringBuilder text = new StringBuilder("INSTALLED MINECRAFT BEDROCK\n\n");
        try {
            PackageInfo info = getPackageManager().getPackageInfo(GAME_PACKAGE, 0);
            long code = android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            text.append("Package: ").append(info.packageName)
                    .append("\nVersion: ").append(ReportText.oneLine(info.versionName))
                    .append("\nVersion code: ").append(code)
                    .append("\nFirst installed: ").append(formatDate(info.firstInstallTime))
                    .append("\nLast updated: ").append(formatDate(info.lastUpdateTime));
        } catch (PackageManager.NameNotFoundException e) {
            text.append("Minecraft Bedrock is not installed or is not visible to ASTRA.")
                    .append("\nPackage checked: ").append(GAME_PACKAGE);
        }
        text.append("\n\nRECENT LOCAL APK INSPECTIONS\n");
        JSONArray history = readHistory();
        if (history.length() == 0) {
            text.append("\nNo local APK inspections saved yet.");
        } else {
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item == null) continue;
                text.append("\n").append(i + 1).append(". ")
                        .append(item.optString("package", "Unknown package"))
                        .append("\n   Version: ").append(item.optString("version", "unknown"))
                        .append(" (").append(item.optLong("code", 0)).append(")")
                        .append("\n   Checked: ").append(item.optString("checked", "unknown"))
                        .append("\n");
            }
        }
        report.setText(text.toString());
    }

    private void inspectInstalledGame() {
        report.setText("Inspecting installed Minecraft Bedrock APK…");
        installButton.setVisibility(android.view.View.GONE);
        new Thread(() -> {
            String output = ApkPatchInspector.inspectInstalled(this, GAME_PACKAGE);
            runOnUiThread(() -> report.setText(output));
        }, "astra-installed-apk-inspector").start();
    }

    private void chooseApk() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/vnd.android.package-archive");
        startActivityForResult(intent, 8201);
    }

    private void chooseNativeLibrary() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, 8202);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == 8202) {
            report.setText("Inspecting selected native library…");
            new Thread(() -> {
                String output = ApkPatchInspector.inspectNativeLibrary(this, uri);
                runOnUiThread(() -> report.setText(output));
            }, "astra-native-library-inspector").start();
            return;
        }
        if (requestCode != 8201) return;
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
        } catch (SecurityException ignored) { }
        selectedGameApk = null;
        installButton.setVisibility(android.view.View.GONE);
        report.setText("Reading selected APK metadata…");
        new Thread(() -> {
            String result;
            String tempPath = getCacheDir().getAbsolutePath() + "/astra-version-inspect-" + System.nanoTime() + ".apk";
            try {
                try (java.io.InputStream in = getContentResolver().openInputStream(uri);
                     java.io.FileOutputStream out = new java.io.FileOutputStream(tempPath)) {
                    if (in == null) throw new java.io.IOException("Unable to open selected document.");
                    byte[] buffer = new byte[8192];
                    int count;
                    long total = 0;
                    while ((count = in.read(buffer)) != -1) {
                        total += count;
                        if (total > MAX_APK_BYTES) {
                            throw new java.io.IOException("APK exceeds the 512 MiB inspection limit.");
                        }
                        out.write(buffer, 0, count);
                    }
                }
                PackageInfo info = getPackageManager().getPackageArchiveInfo(tempPath, 0);
                if (info == null) {
                    result = "The selected file is not a readable Android APK.";
                } else {
                    long code = android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
                    String version = info.versionName == null ? "unknown" : info.versionName;
                    saveInspection(info.packageName, version, code);
                    if (GAME_PACKAGE.equals(info.packageName)) selectedGameApk = uri;
                    String comparison = compareWithInstalled(info.packageName, version, code);
                    String nativeReport = ApkPatchInspector.inspect(this, uri);
                    result = "SELECTED APK\n\nPackage: " + info.packageName
                            + "\nVersion: " + ReportText.oneLine(version)
                            + "\nVersion code: " + code + "\n\n"
                            + comparison
                            + "\n\nARMv7 NATIVE COMPATIBILITY CHECK\n"
                            + nativeReport
                            + "\n\nInspection saved to local history.";
                }
            } catch (Exception e) {
                result = "Could not inspect APK: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            } finally {
                new java.io.File(tempPath).delete();
            }
            final String output = result;
            runOnUiThread(() -> {
                report.setText(output);
                installButton.setVisibility(selectedGameApk != null ? android.view.View.VISIBLE : android.view.View.GONE);
            });
        }, "astra-version-inspector").start();
    }

    private String compareWithInstalled(String packageName, String version, long code) {
        if (!GAME_PACKAGE.equals(packageName)) {
            return "Compatibility: package name does not match Minecraft Bedrock.";
        }
        try {
            PackageInfo installed = getPackageManager().getPackageInfo(GAME_PACKAGE, 0);
            long installedCode = android.os.Build.VERSION.SDK_INT >= 28
                    ? installed.getLongVersionCode() : installed.versionCode;
            String installedVersion = installed.versionName == null ? "unknown" : installed.versionName;
            if (code == installedCode && version.equals(installedVersion)) {
                return "Version comparison: same package and version as the installed game.";
            }
            return "Version comparison: same package, but different version from installed game."
                    + "\nInstalled: " + installedVersion + " (" + installedCode + ")";
        } catch (PackageManager.NameNotFoundException e) {
            return "Package matches Minecraft Bedrock; no installed game version is available to compare.";
        }
    }

    private void installSelectedApk() {
        if (selectedGameApk == null) return;
        try {
            Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE);
            install.setDataAndType(selectedGameApk, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install);
        } catch (Exception error) {
            report.setText("Could not open Android package installer: " + error.getMessage());
        }
    }

    private JSONArray readHistory() {
        try {
            return new JSONArray(getSharedPreferences(PREFS, MODE_PRIVATE).getString(HISTORY, "[]"));
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    private void saveInspection(String packageName, String version, long code) throws Exception {
        JSONArray old = readHistory();
        JSONArray updated = new JSONArray();
        updated.put(new JSONObject()
                .put("package", packageName)
                .put("version", version)
                .put("code", code)
                .put("checked", new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                        .format(new java.util.Date())));
        for (int i = 0; i < old.length() && updated.length() < 10; i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null) updated.put(item);
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(HISTORY, updated.toString()).apply();
    }

    private void addButton(LinearLayout root, String value, android.view.View.OnClickListener listener, int top) {
        Button button = button(value, listener);
        LinearLayout.LayoutParams p = params();
        p.topMargin = dp(Math.min(top, 8));
        root.addView(button, p);
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return view;
    }

    private Button button(String value, android.view.View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(11);
        button.setAllCaps(false);
        button.setMinHeight(dp(38));
        button.setMinimumHeight(dp(38));
        button.setPadding(dp(8), dp(3), dp(8), dp(3));
        button.setOnClickListener(listener);
        return button;
    }

    private LinearLayout.LayoutParams params() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private String formatDate(long millis) {
        if (millis <= 0) return "unknown";
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date(millis));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}