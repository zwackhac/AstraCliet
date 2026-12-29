package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class VersionManagerActivity extends Activity {
    private static final String GAME_PACKAGE = "com.mojang.minecraftpe";
    private TextView report;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0B1020);
        getWindow().setNavigationBarColor(0xFF0B1020);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0B1020);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(24));
        scroll.addView(root);

        TextView title = label("VERSION MANAGER", 24, 0xFFF4F7FF, true);
        root.addView(title);
        TextView subtitle = label("Inspect installed and locally selected Bedrock APK versions.", 13, 0xFFAAB6CC, false);
        LinearLayout.LayoutParams sub = params();
        sub.topMargin = dp(6);
        root.addView(subtitle, sub);

        Button refresh = button("REFRESH INSTALLED VERSION", v -> showInstalled());
        LinearLayout.LayoutParams refreshParams = params();
        refreshParams.topMargin = dp(18);
        root.addView(refresh, refreshParams);

        Button choose = button("INSPECT LOCAL APK", v -> chooseApk());
        LinearLayout.LayoutParams chooseParams = params();
        chooseParams.topMargin = dp(8);
        root.addView(choose, chooseParams);

        report = label("Choose an action to inspect a game version.", 13, 0xFFDCE5F5, false);
        report.setPadding(dp(14), dp(14), dp(14), dp(14));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFF151E32);
        bg.setCornerRadius(dp(14));
        report.setBackground(bg);
        LinearLayout.LayoutParams reportParams = params();
        reportParams.topMargin = dp(14);
        root.addView(report, reportParams);

        TextView note = label("This screen only reads package metadata. It does not patch, replace, or install game files.", 11, 0xFFAAB6CC, false);
        LinearLayout.LayoutParams noteParams = params();
        noteParams.topMargin = dp(12);
        root.addView(note, noteParams);

        setContentView(scroll);
        showInstalled();
    }

    private void showInstalled() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(GAME_PACKAGE, 0);
            long versionCode = android.os.Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            report.setText("INSTALLED MINECRAFT BEDROCK\n\n"
                    + "Package: " + info.packageName + "\n"
                    + "Version: " + info.versionName + "\n"
                    + "Version code: " + versionCode + "\n"
                    + "First installed: " + info.firstInstallTime + "\n"
                    + "Last updated: " + info.lastUpdateTime);
        } catch (PackageManager.NameNotFoundException e) {
            report.setText("Minecraft Bedrock is not installed or is not visible to ASTRA.\n\n"
                    + "Package checked: " + GAME_PACKAGE);
        }
    }

    private void chooseApk() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/vnd.android.package-archive");
        startActivityForResult(intent, 8201);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != 8201 || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        report.setText("Reading selected APK metadata…");
        new Thread(() -> {
            String result;
            try {
                String path = getCacheDir().getAbsolutePath() + "/astra-version-inspect-" + System.nanoTime() + ".apk";
                try (java.io.InputStream in = getContentResolver().openInputStream(uri);
                     java.io.FileOutputStream out = new java.io.FileOutputStream(path)) {
                    if (in == null) throw new java.io.IOException("Unable to open selected document.");
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                }
                PackageInfo info = getPackageManager().getPackageArchiveInfo(path, 0);
                new java.io.File(path).delete();
                if (info == null) {
                    result = "The selected file is not a readable Android APK.";
                } else {
                    long versionCode = android.os.Build.VERSION.SDK_INT >= 28
                            ? info.getLongVersionCode() : info.versionCode;
                    result = "SELECTED APK\n\n"
                            + "Package: " + info.packageName + "\n"
                            + "Version: " + info.versionName + "\n"
                            + "Version code: " + versionCode + "\n\n"
                            + (GAME_PACKAGE.equals(info.packageName)
                                ? "Package matches Minecraft Bedrock."
                                : "Warning: package does not match Minecraft Bedrock.");
                }
            } catch (Exception e) {
                result = "Could not inspect APK: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            }
            final String output = result;
            runOnUiThread(() -> report.setText(output));
        }, "astra-version-inspector").start();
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
        button.setOnClickListener(listener);
        return button;
    }

    private LinearLayout.LayoutParams params() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
