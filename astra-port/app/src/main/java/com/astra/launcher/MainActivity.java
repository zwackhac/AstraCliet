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
    private static final int BG = 0xFF090716;
    private static final int PANEL = 0xFF17132B;
    private static final int PANEL_ALT = 0xFF211A3D;
    private static final int TEXT = 0xFFF4F7FF;
    private static final int MUTED = 0xFFAAA0C4;
    private static final int ACCENT = 0xFFB56CFF;
    private static final int BLUE = 0xFF8D8BFF;
    private static final int LINE = 0xFF3A2C5B;

    private TextView gameStatus;
    private TextView gameDetail;
    private TextView diagnosticsOutput;
    private View launchButton;
    private String lastInspectionReport = "";
    private String pendingEvidenceFormat = "json";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setClipToPadding(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(28));
        scroll.addView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView mark = text("A", 19, BG, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(round(ACCENT, 13));
        top.addView(mark, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout brandStack = new LinearLayout(this);
        brandStack.setOrientation(LinearLayout.VERTICAL);
        brandStack.setPadding(dp(11), 0, 0, 0);
        TextView brand = text("ASTRA", 22, TEXT, true);
        brandStack.addView(brand, matchWrap());
        TextView subtitle = text("BEDROCK TOOLKIT", 10, MUTED, true);
        LinearLayout.LayoutParams sub = matchWrap();
        sub.topMargin = dp(2);
        brandStack.addView(subtitle, sub);
        top.addView(brandStack, new LinearLayout.LayoutParams(0, -2, 1));
        TextView version = text("LANDSCAPE  •  ARM", 9, ACCENT, true);
        version.setPadding(dp(9), dp(7), dp(9), dp(7));
        version.setBackground(round(PANEL_ALT, 20));
        top.addView(version, wrap());
        root.addView(top, matchWrap());

        LinearLayout hero = panel(PANEL);
        hero.setPadding(dp(18), dp(19), dp(18), dp(18));
        LinearLayout.LayoutParams heroParams = matchWrap();
        heroParams.topMargin = dp(22);
        root.addView(hero, heroParams);

        TextView eyebrow = text("ASTRA GAME CENTER   /   YOUR DEVICE", 10, ACCENT, true);
        hero.addView(eyebrow, matchWrap());
        TextView heroTitle = text("Minecraft\nBedrock Edition", 26, TEXT, true);
        heroTitle.setLineSpacing(dp(1), 1.0f);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(9);
        hero.addView(heroTitle, titleParams);
        gameStatus = text("CHECKING INSTALLATION…", 11, ACCENT, true);
        LinearLayout.LayoutParams stateParams = matchWrap();
        stateParams.topMargin = dp(13);
        hero.addView(gameStatus, stateParams);
        gameDetail = text("Checking whether Minecraft is installed on this device.", 12, MUTED, false);
        LinearLayout.LayoutParams detailParams = matchWrap();
        detailParams.topMargin = dp(5);
        hero.addView(gameDetail, detailParams);

        launchButton = actionCard("▶   PLAY MINECRAFT", "Open the installed Bedrock game", ACCENT,
                view -> launchMinecraft());
        LinearLayout.LayoutParams playParams = matchWrap();
        playParams.topMargin = dp(12);
        root.addView(launchButton, playParams);

        section(root, "MANAGE", "Your Minecraft tools");
        root.addView(actionCard("▣   Version Manager",
                "Inspect installed and local Minecraft APK versions", PANEL_ALT,
                view -> startActivity(new Intent(this, VersionManagerActivity.class))), matchWrap());
        addGap(root, 8);
        root.addView(actionCard("⌘   ModPE Script Manager",
                "Manage and inspect local scripts", PANEL_ALT,
                view -> startActivity(new Intent(this, ScriptManagerActivity.class))), matchWrap());
        addGap(root, 8);
        root.addView(actionCard("◫   World Backup & Restore",
                "Export worlds to ZIP or restore a separate copy", PANEL_ALT,
                view -> startActivity(new Intent(this, WorldBackupActivity.class))), matchWrap());
        addGap(root, 8);
        root.addView(actionCard("◇   Resource & Behavior Packs",
                "Import packs and connect local pack folders", PANEL_ALT,
                view -> startActivity(new Intent(this, PackManagerActivity.class))), matchWrap());

        section(root, "INSPECTION", "Offline diagnostics");
        root.addView(actionCard("Analyze installed MCBE",
                "Read-only package and library inspection", PANEL,
                view -> inspectInstalledMinecraft()), matchWrap());
        addGap(root, 8);
        root.addView(actionCard("Inspect libminecraftpe.so",
                "Select a library for offline inspection", PANEL,
                view -> chooseNativeLibraryForInspection()), matchWrap());
        addGap(root, 8);
        root.addView(actionCard("Inspect native bundle ZIP",
                "Scan .so libraries and verify ELF architecture", PANEL,
                view -> chooseNativeBundleForInspection()), matchWrap());
        addGap(root, 8);
        root.addView(actionCard("Inspect MCPE APK",
                "Offline APK inspection only", PANEL,
                view -> chooseApkForInspection()), matchWrap());

        section(root, "REPORTS", "Save inspection evidence");
        root.addView(actionCard("Export evidence · JSON",
                "Structured metadata, hashes and ABI details", PANEL_ALT,
                view -> exportEvidence("json")), matchWrap());
        addGap(root, 8);
        root.addView(actionCard("Export evidence · TXT",
                "Readable copy of the latest inspection report", PANEL_ALT,
                view -> exportEvidence("txt")), matchWrap());

        diagnosticsOutput = text("Diagnostics reports will appear here when requested.", 11, MUTED, false);
        diagnosticsOutput.setPadding(dp(14), dp(13), dp(14), dp(13));
        diagnosticsOutput.setBackground(outlined(PANEL, LINE, 14));
        LinearLayout.LayoutParams outputParams = matchWrap();
        outputParams.topMargin = dp(12);
        root.addView(diagnosticsOutput, outputParams);

        TextView footer = text("ASTRA  /  BEDROCK TOOLKIT", 10, MUTED, true);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = matchWrap();
        footerParams.topMargin = dp(24);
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

    private void section(LinearLayout root, String eyebrow, String heading) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        TextView small = text(eyebrow, 9, ACCENT, true);
        block.addView(small, matchWrap());
        TextView title = text(heading, 17, TEXT, true);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(3);
        block.addView(title, titleParams);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(24);
        params.bottomMargin = dp(11);
        root.addView(block, params);
    }

    private void addGap(LinearLayout root, int height) {
        View gap = new View(this);
        root.addView(gap, new LinearLayout.LayoutParams(1, dp(height)));
    }

    private LinearLayout panel(int color) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(15), dp(14), dp(15), dp(14));
        layout.setBackground(round(color, 16));
        return layout;
    }

    private LinearLayout actionCard(String title, String detail, int color, View.OnClickListener listener) {
        LinearLayout card = panel(color);
        card.setGravity(Gravity.CENTER_VERTICAL);
        if (color == ACCENT) {
            TextView heading = text(title, 15, BG, true);
            card.addView(heading, matchWrap());
            TextView description = text(detail, 11, 0xFF18382F, true);
            LinearLayout.LayoutParams desc = matchWrap();
            desc.topMargin = dp(4);
            card.addView(description, desc);
        } else {
            TextView heading = text(title, 14, TEXT, true);
            card.addView(heading, matchWrap());
            TextView description = text(detail, 11, MUTED, false);
            LinearLayout.LayoutParams desc = matchWrap();
            desc.topMargin = dp(5);
            card.addView(description, desc);
        }
        card.setMinimumHeight(dp(64));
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

    private GradientDrawable outlined(int color, int stroke, int radius) {
        GradientDrawable shape = round(color, radius);
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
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
                if (!isFinishing() && !isDestroyed()) {
                    lastInspectionReport = report;
                    showDiagnostic(report);
                }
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
        if ((requestCode == 7104 || requestCode == 7105)
                && resultCode == RESULT_OK && data != null && data.getData() != null) {
            saveEvidence(data.getData());
            return;
        }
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
                    if (!isFinishing() && !isDestroyed()) {
                        lastInspectionReport = report;
                        showDiagnostic(report);
                    }
                });
            }, "astra-native-bundle-inspector").start();
        }
    }

    private void exportEvidence(String format) {
        if (lastInspectionReport == null || lastInspectionReport.trim().isEmpty()) {
            showDiagnostic("No completed inspection report is available to export yet.");
            return;
        }
        pendingEvidenceFormat = "txt".equals(format) ? "txt" : "json";
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("txt".equals(pendingEvidenceFormat) ? "text/plain" : "application/json");
        String version = NativeBuildEvidenceExporter.value(lastInspectionReport, "Version");
        String safeVersion = version.replaceAll("[^A-Za-z0-9._-]", "_");
        intent.putExtra(Intent.EXTRA_TITLE, "astra-build-evidence-" + safeVersion
                + ("txt".equals(pendingEvidenceFormat) ? ".txt" : ".json"));
        startActivityForResult(intent, "txt".equals(pendingEvidenceFormat) ? 7105 : 7104);
    }

    private void saveEvidence(android.net.Uri destination) {
        final String report = lastInspectionReport;
        final String format = pendingEvidenceFormat;
        if (report == null || report.trim().isEmpty()) {
            showDiagnostic("No completed inspection report is available to export.");
            return;
        }
        showDiagnostic("Saving build evidence…");
        new Thread(() -> {
            String result;
            try (java.io.OutputStream output = getContentResolver().openOutputStream(destination)) {
                if (output == null) throw new IllegalStateException("Cannot open destination document");
                String content = "txt".equals(format)
                        ? NativeBuildEvidenceExporter.toText(report)
                        : NativeBuildEvidenceExporter.toJson(report);
                output.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                result = "Build evidence exported successfully.\nFormat: "
                        + format.toUpperCase(java.util.Locale.ROOT);
            } catch (Exception exception) {
                result = "Evidence export failed: " + exception.getClass().getSimpleName()
                        + " — " + (exception.getMessage() == null ? "unknown error" : exception.getMessage());
            }
            final String message = result;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) showDiagnostic(message);
            });
        }, "astra-evidence-export").start();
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
