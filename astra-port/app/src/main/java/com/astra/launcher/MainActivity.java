package com.astra.launcher;

import com.astra.launcher.events.AstraAppEventBus;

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
import androidx.documentfile.provider.DocumentFile;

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
    private LinearLayout recentWorldsContainer;
    private View launchButton;
    private String lastInspectionReport = "";
    private String pendingEvidenceFormat = "json";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.HORIZONTAL);
        shell.setBackgroundColor(BG);

        LinearLayout sidebar = new LinearLayout(this);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setPadding(dp(15), dp(18), dp(12), dp(16));
        sidebar.setBackground(round(0xFF120D25, 0));
        shell.addView(sidebar, new LinearLayout.LayoutParams(dp(174), -1));
        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView mark = text("A", 20, BG, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(round(ACCENT, 12));
        brandRow.addView(mark, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView brand = text("ASTRA", 20, TEXT, true);
        LinearLayout.LayoutParams bp = wrap(); bp.leftMargin = dp(9);
        brandRow.addView(brand, bp);
        sidebar.addView(brandRow, matchWrap());
        TextView sub = text("BEDROCK TOOLKIT", 9, MUTED, true);
        LinearLayout.LayoutParams sp = matchWrap(); sp.topMargin = dp(5);
        sidebar.addView(sub, sp);
        TextView nav = text("WORKSPACE", 9, MUTED, true);
        LinearLayout.LayoutParams np = matchWrap(); np.topMargin = dp(32); np.bottomMargin = dp(10);
        sidebar.addView(nav, np);
        sidebar.addView(navItem("⌂   Dashboard", true, v -> {}), matchWrap());
        sidebar.addView(navItem("▣   Manage", false, v -> startActivity(new Intent(this, VersionManagerActivity.class))), matchWrap());
        sidebar.addView(navItem("◇   Packs", false, v -> startActivity(new Intent(this, PackManagerActivity.class))), matchWrap());
        sidebar.addView(navItem("◫   World Backup", false, v -> startActivity(new Intent(this, WorldBackupActivity.class))), matchWrap());
        sidebar.addView(navItem("⌘   Scripts", false, v -> startActivity(new Intent(this, ScriptManagerActivity.class))), matchWrap());
        sidebar.addView(navItem("◎   Inspection", false, v -> inspectInstalledMinecraft()), matchWrap());
        sidebar.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        sidebar.addView(text("ASTRA CLIENT  •  ARM", 8, MUTED, true), matchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(17), dp(22), dp(20));
        scroll.addView(content);
        shell.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(text("Dashboard", 23, TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView mode = text("●  LANDSCAPE MODE", 9, ACCENT, true);
        mode.setPadding(dp(11), dp(8), dp(11), dp(8)); mode.setBackground(round(PANEL_ALT, 18));
        header.addView(mode, wrap());
        content.addView(header, matchWrap());
        TextView intro = text("Your Minecraft Bedrock workspace", 11, MUTED, false);
        LinearLayout.LayoutParams ip = matchWrap(); ip.topMargin = dp(3); content.addView(intro, ip);

        LinearLayout hero = panel(0xFF21143B);
        hero.setOrientation(LinearLayout.HORIZONTAL); hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(20), dp(16), dp(20), dp(16));
        LinearLayout.LayoutParams hp = matchWrap(); hp.topMargin = dp(17); content.addView(hero, hp);
        LinearLayout info = new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL);
        hero.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        info.addView(text("ASTRA GAME CENTER  /  YOUR DEVICE", 9, ACCENT, true), matchWrap());
        TextView game = text("Minecraft Bedrock Edition", 23, TEXT, true);
        LinearLayout.LayoutParams gp = matchWrap(); gp.topMargin = dp(7); info.addView(game, gp);
        gameStatus = text("CHECKING INSTALLATION…", 10, ACCENT, true);
        LinearLayout.LayoutParams st = matchWrap(); st.topMargin = dp(9); info.addView(gameStatus, st);
        gameDetail = text("Checking whether Minecraft is installed on this device.", 10, MUTED, false);
        LinearLayout.LayoutParams dt = matchWrap(); dt.topMargin = dp(3); info.addView(gameDetail, dt);
        launchButton = actionCard("▶  PLAY MINECRAFT", "Launch Bedrock Edition", ACCENT, v -> launchMinecraft());
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(190), dp(66)); pp.leftMargin = dp(18);
        hero.addView(launchButton, pp);

        section(content, "QUICK ACCESS", "Manage your content");
        LinearLayout quick = new LinearLayout(this); quick.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(quick, matchWrap());
        quick.addView(actionCard("▣  Manage", "Versions & scripts", PANEL_ALT, v -> startActivity(new Intent(this, VersionManagerActivity.class))), new LinearLayout.LayoutParams(0, dp(76), 1));
        addHorizontalGap(quick, 9);
        quick.addView(actionCard("◎  Inspection", "APK & native checks", PANEL_ALT, v -> inspectInstalledMinecraft()), new LinearLayout.LayoutParams(0, dp(76), 1));
        addHorizontalGap(quick, 9);
        quick.addView(actionCard("◫  Backup", "Worlds & restore", PANEL_ALT, v -> startActivity(new Intent(this, WorldBackupActivity.class))), new LinearLayout.LayoutParams(0, dp(76), 1));
        addHorizontalGap(quick, 9);
        quick.addView(actionCard("▤  Reports", "Export evidence", PANEL_ALT, v -> exportEvidence("json")), new LinearLayout.LayoutParams(0, dp(76), 1));

        section(content, "LIBRARY", "Recent worlds");
        recentWorldsContainer = new LinearLayout(this);
        recentWorldsContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(recentWorldsContainer, matchWrap());
        refreshRecentWorlds();

        section(content, "TOOLS", "Inspection & reports");
        LinearLayout tools = new LinearLayout(this); tools.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(tools, matchWrap());
        tools.addView(actionCard("Inspect native library", "Choose libminecraftpe.so for offline checks", PANEL, v -> chooseNativeLibraryForInspection()), new LinearLayout.LayoutParams(0, dp(68), 1));
        addHorizontalGap(tools, 9);
        tools.addView(actionCard("Inspect APK / ZIP", "Review APK and native bundle metadata", PANEL, v -> chooseApkForInspection()), new LinearLayout.LayoutParams(0, dp(68), 1));
        diagnosticsOutput = text("Diagnostics reports will appear here when requested.", 10, MUTED, false);
        diagnosticsOutput.setPadding(dp(13), dp(10), dp(13), dp(10));
        diagnosticsOutput.setBackground(outlined(PANEL, LINE, 12));
        LinearLayout.LayoutParams op = matchWrap(); op.topMargin = dp(12); content.addView(diagnosticsOutput, op);

        setContentView(shell);
        AstraAppEventBus.getDefault().publish(AstraAppEventBus.Type.APP_STARTED);
        boolean nativeReady = NativeEngineBridge.initialize();
        showDiagnostic("ASTRA NATIVE DIAGNOSTICS\n" + (nativeReady ? NativeEngineBridge.getStatus() : "Astra native engine core: initialization failed or unavailable"));
        refreshInstallState();
    }

    private View navItem(String label, boolean selected, View.OnClickListener listener) {
        TextView item = text(label, 11, selected ? TEXT : MUTED, selected);
        item.setPadding(dp(10), dp(11), dp(7), dp(11));
        item.setBackground(round(selected ? PANEL_ALT : 0x0017132B, 9));
        item.setClickable(true); item.setFocusable(true); item.setOnClickListener(listener);
        return item;
    }

    private void addHorizontalGap(LinearLayout root, int width) {
        root.addView(new View(this), new LinearLayout.LayoutParams(dp(width), 1));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshInstallState();
        refreshRecentWorlds();
    }

    private void refreshRecentWorlds() {
        if (recentWorldsContainer == null) return;
        recentWorldsContainer.removeAllViews();
        android.content.SharedPreferences prefs =
                getSharedPreferences("astra_world_backup", MODE_PRIVATE);
        String savedTree = prefs.getString("worlds_tree", null);
        if (savedTree == null || savedTree.trim().isEmpty()) {
            addWorldLibraryMessage("World library not connected",
                    "Open World Backup and select your minecraftWorlds folder.");
            return;
        }
        try {
            DocumentFile root = DocumentFile.fromTreeUri(this, android.net.Uri.parse(savedTree));
            if (root == null || !root.isDirectory()) {
                addWorldLibraryMessage("World folder unavailable",
                        "Select the minecraftWorlds folder again in World Backup.");
                return;
            }
            DocumentFile[] entries = root.listFiles();
            if (entries == null) entries = new DocumentFile[0];
            java.util.ArrayList<DocumentFile> worlds = new java.util.ArrayList<>();
            for (DocumentFile entry : entries) {
                if (entry != null && entry.isDirectory()
                        && entry.findFile("level.dat") != null) {
                    worlds.add(entry);
                }
            }
            java.util.Collections.sort(worlds, new java.util.Comparator<DocumentFile>() {
                @Override
                public int compare(DocumentFile left, DocumentFile right) {
                    return Long.compare(right.lastModified(), left.lastModified());
                }
            });
            int totalWorlds = worlds.size();
            int shown = Math.min(totalWorlds, 4);
            for (int i = 0; i < shown; i++) {
                DocumentFile entry = worlds.get(i);
                String name = entry.getName();
                if (name == null || name.trim().isEmpty()) name = "Unnamed world";
                LinearLayout card = panel(PANEL);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                TextView symbol = text("◈", 20, ACCENT, true);
                card.addView(symbol, new LinearLayout.LayoutParams(dp(36), -2));
                LinearLayout details = new LinearLayout(this);
                details.setOrientation(LinearLayout.VERTICAL);
                details.addView(text(name, 12, TEXT, true), matchWrap());
                details.addView(text("Minecraft world", 9, MUTED, false), matchWrap());
                card.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
                card.addView(text("OPEN  →", 9, ACCENT, true), wrap());
                card.setClickable(true);
                card.setFocusable(true);
                card.setOnClickListener(v ->
                        startActivity(new Intent(this, WorldBackupActivity.class)));
                LinearLayout.LayoutParams cp = matchWrap();
                cp.bottomMargin = dp(6);
                recentWorldsContainer.addView(card, cp);
            }
            if (totalWorlds == 0) {
                addWorldLibraryMessage("No Minecraft worlds found",
                        "Only folders containing level.dat are listed. Check the selected minecraftWorlds folder.");
            } else if (totalWorlds > shown) {
                addWorldLibraryMessage("Showing " + shown + " of " + totalWorlds + " worlds",
                        "Open World Backup to browse the complete list.");
            }
        } catch (SecurityException | IllegalStateException error) {
            addWorldLibraryMessage("World folder access expired",
                    "Select the minecraftWorlds folder again in World Backup.");
        }
    }

    private void addWorldLibraryMessage(String title, String detail) {
        LinearLayout card = panel(PANEL);
        card.setOrientation(LinearLayout.VERTICAL);
        card.addView(text(title, 12, TEXT, true), matchWrap());
        TextView description = text(detail, 10, MUTED, false);
        LinearLayout.LayoutParams dp = matchWrap();
        dp.topMargin = dp(4);
        card.addView(description, dp);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v ->
                startActivity(new Intent(this, WorldBackupActivity.class)));
        recentWorldsContainer.addView(card, matchWrap());
    }

    private void section(LinearLayout root, String eyebrow, String heading) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        TextView small = text(eyebrow, 9, ACCENT, true);
        block.addView(small, matchWrap());
        TextView title = text(heading, 15, TEXT, true);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(2);
        block.addView(title, titleParams);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(15);
        params.bottomMargin = dp(8);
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
        card.setOnClickListener(v -> {
            AstraAppEventBus.getDefault().publish(
                    AstraAppEventBus.Type.DASHBOARD_ACTION, title);
            listener.onClick(v);
        });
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
