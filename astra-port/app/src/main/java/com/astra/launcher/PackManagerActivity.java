package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import androidx.core.content.FileProvider;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.documentfile.provider.DocumentFile;

import com.astra.launcher.packs.PackRepository;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Private Bedrock pack library with explicit SAF access to installed pack folders.
 * Android does not allow silent reads of Minecraft's private app data.
 */
public final class PackManagerActivity extends Activity {
    private static final int REQUEST_IMPORT = 5101;
    private static final int REQUEST_EXPORT = 5102;
    private static final int REQUEST_BEHAVIOR_TREE = 5103;
    private static final int REQUEST_RESOURCE_TREE = 5104;
    private static final String PREFS = "astra_pack_storage";
    private static final String BEHAVIOR_TREE = "behavior_tree_uri";
    private static final String RESOURCE_TREE = "resource_tree_uri";
    private PackRepository repository;
    private LinearLayout list;
    private TextView log;
    private String pendingExport;
    private Uri behaviorTree;
    private Uri resourceTree;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        try { repository = new PackRepository(this); }
        catch (Exception error) { finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.setBackgroundColor(0xFF0B1020);

        TextView title = new TextView(this);
        title.setText("ASTRA · Bedrock Pack Library");
        title.setTextSize(18);
        title.setTextColor(0xFFF4F7FF);
        root.addView(title);

        Button behaviorButton = new Button(this);
        behaviorButton.setText("Connect Minecraft behavior_packs folder");
        behaviorButton.setOnClickListener(v -> choosePackFolder(REQUEST_BEHAVIOR_TREE));
        styleButton(behaviorButton);
        root.addView(behaviorButton);

        Button resourceButton = new Button(this);
        resourceButton.setText("Connect Minecraft resource_packs folder");
        resourceButton.setOnClickListener(v -> choosePackFolder(REQUEST_RESOURCE_TREE));
        styleButton(resourceButton);
        root.addView(resourceButton);

        Button scanButton = new Button(this);
        scanButton.setText("Auto-scan connected pack folders");
        scanButton.setOnClickListener(v -> scanConnectedPackFolders());
        styleButton(scanButton);
        root.addView(scanButton);

        Button importButton = new Button(this);
        importButton.setText("Import .mcpack / .mcaddon manually");
        importButton.setOnClickListener(v -> importPack());
        styleButton(importButton);
        root.addView(importButton);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView logTitle = new TextView(this);
        logTitle.setText("Pack log");
        logTitle.setTextSize(12);
        logTitle.setTextColor(0xFFDCE5F5);
        root.addView(logTitle);
        ScrollView logScroll = new ScrollView(this);
        log = new TextView(this);
        log.setText("Connect behavior_packs and resource_packs once. ASTRA will remember each granted folder and scan them automatically on later opens. Manual import remains available.");
        log.setTextIsSelectable(true);
        log.setTextSize(10);
        log.setTextColor(0xFFDCE5F5);
        log.setPadding(dp(8), dp(7), dp(8), dp(7));
        android.graphics.drawable.GradientDrawable logBg = new android.graphics.drawable.GradientDrawable();
        logBg.setColor(0xFF151E32);
        logBg.setCornerRadius(dp(5));
        logBg.setStroke(dp(1), 0xFF34415B);
        logScroll.setBackground(logBg);
        logScroll.setFillViewport(true);
        logScroll.addView(log);
        LinearLayout.LayoutParams logParams = new LinearLayout.LayoutParams(-1, dp(76));
        logParams.topMargin = dp(3);
        root.addView(logScroll, logParams);

        setContentView(root);
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String behavior = prefs.getString(BEHAVIOR_TREE, null);
        String resource = prefs.getString(RESOURCE_TREE, null);
        if (behavior != null) behaviorTree = Uri.parse(behavior);
        if (resource != null) resourceTree = Uri.parse(resource);
        refresh();
        if (behaviorTree != null || resourceTree != null) scanConnectedPackFolders();
    }

    private void choosePackFolder(int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, requestCode);
    }

    private void scanConnectedPackFolders() {
        if (behaviorTree == null && resourceTree == null) {
            append("Connect behavior_packs and/or resource_packs first.");
            return;
        }
        append("Scanning connected behavior/resource pack folders…");
        new Thread(() -> {
            int imported = 0, skipped = 0, failed = 0;
            Uri[] trees = new Uri[]{behaviorTree, resourceTree};
            String[] labels = new String[]{"behavior", "resource"};
            for (int i = 0; i < trees.length; i++) {
                if (trees[i] == null) continue;
                try {
                    DocumentFile root = DocumentFile.fromTreeUri(this, trees[i]);
                    if (root == null || !root.isDirectory()) throw new java.io.IOException("Connected " + labels[i] + " folder is no longer accessible.");
                    for (DocumentFile child : root.listFiles()) {
                        if (!child.isDirectory()) continue;
                        DocumentFile manifest = child.findFile("manifest.json");
                        if (manifest == null || !manifest.isFile()) { skipped++; continue; }
                        String base = safeBaseName(child.getName());
                        File archive = File.createTempFile("astra-pack-scan-", ".mcpack", getCacheDir());
                        try {
                            zipPackFolder(child, archive);
                            try (InputStream in = new FileInputStream(archive)) {
                                repository.importArchive(labels[i] + "-" + base + ".mcpack", in);
                            }
                            imported++;
                        } finally { archive.delete(); }
                    }
                } catch (Exception error) {
                    failed++;
                    final String message = labels[i] + " scan: " + (error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
                    runOnUiThread(() -> append(message));
                }
            }
            final int done = imported, ignored = skipped, errors = failed;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                append("Scan complete: " + done + " pack(s) imported/updated; " + ignored + " skipped; " + errors + " folder error(s). Same-type/name archives are refreshed from the connected source.");
                refresh();
            });
        }, "astra-pack-folder-scan").start();
    }

    private void zipPackFolder(DocumentFile folder, File destination) throws Exception {
        try (OutputStream raw = new FileOutputStream(destination);
             ZipOutputStream zip = new ZipOutputStream(raw)) {
            zipDocumentFolder(folder, "", zip, new int[]{0}, new long[]{0});
        }
    }

    private void zipDocumentFolder(DocumentFile folder, String prefix, ZipOutputStream zip,
                                   int[] entries, long[] bytes) throws Exception {
        for (DocumentFile child : folder.listFiles()) {
            String name = child.getName();
            if (name == null || name.isEmpty() || name.contains("/") || name.contains("\\")
                    || ".".equals(name) || "..".equals(name)) {
                throw new java.io.IOException("Pack contains an unsafe file name.");
            }
            String path = prefix + name;
            if (++entries[0] > 10000) throw new java.io.IOException("Pack has too many files.");
            if (child.isDirectory()) {
                zip.putNextEntry(new ZipEntry(path + "/"));
                zip.closeEntry();
                zipDocumentFolder(child, path + "/", zip, entries, bytes);
            } else if (child.isFile()) {
                zip.putNextEntry(new ZipEntry(path));
                try (InputStream in = getContentResolver().openInputStream(child.getUri())) {
                    if (in == null) throw new java.io.IOException("Cannot read " + path);
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        bytes[0] += count;
                        if (bytes[0] > PackRepository.MAX_ARCHIVE_BYTES)
                            throw new java.io.IOException("Pack folder exceeds 64 MiB.");
                        zip.write(buffer, 0, count);
                    }
                }
                zip.closeEntry();
            }
        }
    }

    private String safeBaseName(String value) {
        String name = value == null ? "bedrock-pack" : value.trim();
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) name = "bedrock-pack";
        if (name.length() > 80) name = name.substring(0, 80);
        return name;
    }

    private void importPack() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    private void exportPack(String fileName) {
        pendingExport = fileName;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        startActivityForResult(intent, REQUEST_EXPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_BEHAVIOR_TREE || requestCode == REQUEST_RESOURCE_TREE) {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try { getContentResolver().takePersistableUriPermission(uri, flags); } catch (SecurityException ignored) { }
            boolean behavior = requestCode == REQUEST_BEHAVIOR_TREE;
            if (behavior) behaviorTree = uri; else resourceTree = uri;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(behavior ? BEHAVIOR_TREE : RESOURCE_TREE, uri.toString()).apply();
            append((behavior ? "behavior_packs" : "resource_packs") + " folder connected. Scanning both connected folders…");
            scanConnectedPackFolders();
            return;
        }
        try {
            if (requestCode == REQUEST_IMPORT) {
                String name = displayName(uri);
                String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
                if (!(lower.endsWith(".mcpack") || lower.endsWith(".mcaddon"))) {
                    append("Import failed: choose a .mcpack or .mcaddon archive.");
                    return;
                }
                InputStream input = getContentResolver().openInputStream(uri);
                if (input == null) throw new java.io.IOException("Cannot open selected file");
                PackRepository.PackInfo info = repository.importArchive(name, input);
                append("Imported and validated: " + info.name + " (" + info.type + ")");
                refresh();
            } else if (requestCode == REQUEST_EXPORT && pendingExport != null) {
                try (InputStream input = new FileInputStream(repository.getArchive(pendingExport));
                     OutputStream output = getContentResolver().openOutputStream(uri)) {
                    if (output == null) throw new java.io.IOException("Cannot create destination");
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                }
                append("Exported: " + pendingExport);
            }
        } catch (Exception error) {
            append("ERROR: " + error.getMessage());
        } finally {
            pendingExport = null;
        }
    }

    private String displayName(Uri uri) {
        android.database.Cursor cursor = getContentResolver().query(uri,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
        if (cursor == null) return null;
        try { return cursor.moveToFirst() ? cursor.getString(0) : null; }
        finally { cursor.close(); }
    }

    private void refresh() {
        list.removeAllViews();
        java.util.List<PackRepository.PackInfo> packs = repository.list();
        if (packs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No packs imported yet.");
            list.addView(empty);
            return;
        }
        for (PackRepository.PackInfo pack : packs) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, dp(8), 0, dp(8));
            TextView details = new TextView(this);
            details.setText(pack.name + "\\n" + pack.type + " · " + pack.fileName
                    + "\\nVersion: " + pack.version + " · " + pack.manifestCount + " manifest(s)\\n" + pack.description);
            details.setTextSize(11);
            details.setTextColor(0xFFDCE5F5);
            item.addView(details);
            LinearLayout actions = new LinearLayout(this);
            Button open = new Button(this);
            open.setText("Open in Minecraft");
            styleButton(open);
            open.setOnClickListener(v -> openInMinecraft(pack.fileName));
            actions.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
            Button export = new Button(this);
            export.setText("Export");
            styleButton(export);
            export.setOnClickListener(v -> exportPack(pack.fileName));
            actions.addView(export, new LinearLayout.LayoutParams(0, -2, 1));
            Button delete = new Button(this);
            delete.setText("Delete");
            styleButton(delete);
            delete.setOnClickListener(v -> {
                try { repository.delete(pack.fileName); append("Deleted " + pack.fileName); refresh(); }
                catch (Exception error) { append("Delete error: " + error.getMessage()); }
            });
            actions.addView(delete, new LinearLayout.LayoutParams(0, -2, 1));
            item.addView(actions);
            list.addView(item);
        }
    }

    private void openInMinecraft(String fileName) {
        try {
            File archive = repository.getArchive(fileName);
            Uri contentUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", archive);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(contentUri, "application/zip");
            intent.setPackage("com.mojang.minecraftpe");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
            append("Sent " + fileName + " to Minecraft. Confirm the import in-game.");
        } catch (ActivityNotFoundException error) {
            append("Minecraft has no compatible pack-import handler. Use Export instead.");
        } catch (Exception error) {
            append("Open in Minecraft failed: " + error.getMessage());
        }
    }

    private void styleButton(Button button) {
        button.setTextSize(10);
        button.setAllCaps(false);
        button.setMinHeight(dp(36));
        button.setMinimumHeight(dp(36));
        button.setPadding(dp(6), dp(2), dp(6), dp(2));
        button.setTextColor(0xFF171329);
    }

    private void append(String message) { log.append("\n" + message); }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
