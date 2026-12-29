package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";
    private static final int BG = 0xFF0B1020;
    private static final int PANEL = 0xFF151E32;
    private static final int PANEL_ALT = 0xFF1B2942;
    private static final int TEXT = 0xFFF4F7FF;
    private static final int MUTED = 0xFFAAB6CC;
    private static final int ACCENT = 0xFF75E0C0;

    private TextView gameStatus;
    private TextView gameDetail;
    private TextView diagnosticsOutput;
    private View launchButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(16), dp(22), dp(22));
        scroll.addView(root);

        TextView brand = text("ASTRA", 27, TEXT, true);
        root.addView(brand, matchWrap());

        TextView subtitle = text("BEDROCK LAUNCHER  /  ARMv7 EDITION", 11, MUTED, true);
        LinearLayout.LayoutParams subParams = matchWrap();
        subParams.topMargin = dp(3);
        root.addView(subtitle, subParams);

        LinearLayout hero = panel(PANEL);
        LinearLayout.LayoutParams heroParams = matchWrap();
        heroParams.topMargin = dp(18);
        root.addView(hero, heroParams);

        TextView heroEyebrow = text("YOUR GAME", 11, ACCENT, true);
        hero.addView(heroEyebrow, matchWrap());

        TextView heroTitle = text("Minecraft Bedrock", 22, TEXT, true);
        LinearLayout.LayoutParams heroTitleParams = matchWrap();
        heroTitleParams.topMargin = dp(7);
        hero.addView(heroTitle, heroTitleParams);

        gameStatus = text("CHECKING INSTALLATION…", 12, ACCENT, true);
        LinearLayout.LayoutParams stateParams = matchWrap();
        stateParams.topMargin = dp(8);
        hero.addView(gameStatus, stateParams);

        gameDetail = text("Checking whether Minecraft is installed on this device.", 12, MUTED, false);
        LinearLayout.LayoutParams detailParams = matchWrap();
        detailParams.topMargin = dp(4);
        hero.addView(gameDetail, detailParams);

        launchButton = actionCard("▶   PLAY MINECRAFT", "Launch the installed Bedrock game", ACCENT,
                view -> launchMinecraft());
        LinearLayout.LayoutParams playParams = matchWrap();
        playParams.topMargin = dp(12);
        root.addView(launchButton, playParams);

        TextView toolsHeading = text("YOUR TOOLS", 13, TEXT, true);
        LinearLayout.LayoutParams toolsHeadingParams = matchWrap();
        toolsHeadingParams.topMargin = dp(18);
        root.addView(toolsHeading, toolsHeadingParams);

        root.addView(actionCard("VERSION MANAGER", "Inspect installed and local Minecraft APK versions", PANEL_ALT,
                view -> startActivity(new Intent(this, VersionManagerActivity.class))), matchWrap());

        root.addView(actionCard("MODPE SCRIPT MANAGER", "Manage and inspect local scripts", PANEL_ALT,
                view -> startActivity(new Intent(this, ScriptManagerActivity.class))), matchWrap());

        LinearLayout.LayoutParams worldParams = matchWrap();
        worldParams.topMargin = dp(8);
        root.addView(actionCard("WORLD BACKUP / RESTORE", "Export worlds to ZIP and restore a separate copy", PANEL_ALT,
                view -> startActivity(new Intent(this, WorldBackupActivity.class))), worldParams);

        LinearLayout.LayoutParams packParams = matchWrap();
        packParams.topMargin = dp(8);
        root.addView(actionCard("RESOURCE / BEHAVIOR PACKS", "Browse supported local pack tools", PANEL_ALT,
                view -> startActivity(new Intent(this, PackManagerActivity.class))), packParams);

        TextView diagnosticsHeading = text("DIAGNOSTICS", 13, TEXT, true);
        LinearLayout.LayoutParams diagHeadingParams = matchWrap();
        diagHeadingParams.topMargin = dp(18);
        root.addView(diagnosticsHeading, diagHeadingParams);

        root.addView(actionCard("Analyze installed MCBE", "Read-only package and library inspection", PANEL,
                view -> inspectInstalledMinecraft()), matchWrap());

        LinearLayout.LayoutParams nativeParams = matchWrap();
        nativeParams.topMargin = dp(8);
        root.addView(actionCard("Inspect libminecraftpe.so", "Select a library for offline inspection", PANEL,
                view -> chooseNativeLibraryForInspection()), nativeParams);

        LinearLayout.LayoutParams bundleParams = matchWrap();
        bundleParams.topMargin = dp(8);
        root.addView(actionCard("Inspect native bundle ZIP",
                "Scan .so libraries, verify ELF ABI, and safely extract verified files",
                PANEL, view -> chooseNativeBundleForInspection()), bundleParams);

        LinearLayout.LayoutParams apkParams = matchWrap();
        apkParams.topMargin = dp(8);
        root.addView(actionCard("Inspect MCPE APK", "Offline APK inspection only", PANEL,
                view -> chooseApkForInspection()), apkParams);

        diagnosticsOutput = text("Diagnostics reports will appear here when requested.", 11, MUTED, false);
        diagnosticsOutput.setPadding(dp(12), dp(10), dp(12), dp(10));
        diagnosticsOutput.setBackground(round(PANEL, 12));
        LinearLayout.LayoutParams outputParams = matchWrap();
        outputParams.topMargin = dp(8);
        root.addView(diagnosticsOutput, outputParams);

        TextView footer = text("ASTRA  •  COMMUNITY PORT", 10, MUTED, true);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = matchWrap();
        footerParams.topMargin = dp(18);
        root.addView(footer, footerParams);

        setContentView(scroll);
        boolean nativeReady = NativeEngineBridge.initialize();
        showDiagnostic("ASTRA NATIVE DIAGNOSTICS\n"
                + (nativeReady ? NativeEngineBridge.getStatus()
                : "Astra native engine core: initialization failed or unavailable"));
        refreshInstallState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshInstallState();
    }

    private LinearLayout panel(int color) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(15), dp(16), dp(15));
        layout.setBackground(round(color, 16));
        return layout;
    }

    private LinearLayout actionCard(String title, String detail, int color, View.OnClickListener listener) {
        LinearLayout card = panel(color);
        TextView heading = text(title, 14, TEXT, true);
        card.addView(heading, matchWrap());
        TextView description = text(detail, 11, MUTED, false);
        LinearLayout.LayoutParams descriptionParams = matchWrap();
        descriptionParams.topMargin = dp(4);
        card.addView(description, descriptionParams);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(listener);
        return card;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void showDiagnostic(String value) {
        diagnosticsOutput.setText(value);
    }

    private void refreshInstallState() {
        boolean installed = getPackageManager()
                .getLaunchIntentForPackage(MINECRAFT_PACKAGE) != null;
        gameStatus.setText(installed ? "●  MINECRAFT DETECTED" : "●  MINECRAFT NOT DETECTED");
        gameStatus.setTextColor(installed ? ACCENT : 0xFFFFB86B);
        gameDetail.setText(installed
                ? "Ready to launch the installed game."
                : "Install Minecraft Bedrock to enable the Play button.");
        launchButton.setEnabled(installed);
        launchButton.setAlpha(installed ? 1.0f : 0.48f);
    }

    private void inspectInstalledMinecraft() {
        showDiagnostic("Inspecting installed Minecraft package…");
        new Thread(() -> {
            String report = ApkPatchInspector.inspectInstalled(this, MINECRAFT_PACKAGE);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) showDiagnostic(report);
            });
        }, "astra-installed-mcbe-inspector").start();
    }

    private void chooseNativeLibraryForInspection() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, 7102);
    }

    private void chooseNativeBundleForInspection() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        startActivityForResult(intent, 7103);
    }

    private void chooseApkForInspection() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/vnd.android.package-archive");
        startActivityForResult(intent, 7101);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == 7101 || requestCode == 7102 || requestCode == 7103)
                && resultCode == RESULT_OK && data != null && data.getData() != null) {
            boolean nativeLibrary = requestCode == 7102;
            boolean nativeBundle = requestCode == 7103;
            showDiagnostic(nativeBundle ? "Scanning native bundle ZIP and validating ELF files…"
                    : nativeLibrary ? "Inspecting native library offline…"
                    : "Inspecting APK offline…");
            android.net.Uri selectedUri = data.getData();
            new Thread(() -> {
                String report = nativeBundle
                        ? NativeLibraryBundleInspector.inspect(this, selectedUri)
                        : nativeLibrary
                        ? ApkPatchInspector.inspectNativeLibrary(this, selectedUri)
                        : ApkPatchInspector.inspect(this, selectedUri);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) showDiagnostic(report);
                });
            }, "astra-native-bundle-inspector").start();
        }
    }

    private void launchMinecraft() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(MINECRAFT_PACKAGE);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } else {
            refreshInstallState();
        }
    }

    @Override
    protected void onDestroy() {
        NativeEngineBridge.shutdown();
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
