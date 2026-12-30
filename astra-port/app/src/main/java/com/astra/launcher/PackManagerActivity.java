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
    private static final int REQUEST_PACK_TREE = 5103;
    private static final String PREFS = "astra_pack_storage";
    private static final String TREE = "pack_tree_uri";
    private PackRepository repository;
    private LinearLayout list;
    private TextView log;
    private String pendingExport;
    private Uri packTree;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        try { repository = new PackRepository(this); }
        catch (Exception error) { finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView title = new TextView(this);
        title.setText("ASTRA · Bedrock Pack Library");
        title.setTextSize(22);
        root.addView(title);

        Button connectButton = new Button(this);
        connectButton.setText("Connect Minecraft behavior_packs / resource_packs folder");
        connectButton.setOnClickListener(v -> choosePackFolder());
        root.addView(connectButton);

        Button scanButton = new Button(this);
        scanButton.setText("Scan folder and import installed packs");
        scanButton.setOnClickListener(v -> scanPackFolder());
        root.addView(scanButton);

        Button importButton = new Button(this);
        importButton.setText("Import .mcpack / .mcaddon manually");
        importButton.setOnClickListener(v -> importPack());
        root.addView(importButton);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView logTitle = new TextView(this);
        logTitle.setText("Pack log");
        logTitle.setTextSize(16);
        root.addView(logTitle);
        ScrollView logScroll = new ScrollView(this);
        log = new TextView(this);
        log.setText("Connect a Minecraft pack folder once. ASTRA will remember the granted folder and scan it when requested. Manual import remains available.");
        log.setTextIsSelectable(true);
        logScroll.addView(log);
        root.addView(logScroll, new LinearLayout.LayoutParams(-1, dp(100)));

        setContentView(root);
        String saved = getSharedPreferences(PREFS, MODE_PRIVATE).getString(TREE, null);
        if (saved != null) {
            packTree = Uri.parse(saved);
            append("Previously connected pack folder is ready. Tap Scan to refresh.");
        }
        refresh();
    }

    private void choosePackFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_PACK_TREE);
    }

    private void scanPackFolder() {
        if (packTree == null) {
            append("Connect the Minecraft behavior_packs or resource_packs folder first.");
            return;
        }
        append("Scanning the selected folder…");
        new Thread(() -> {
            int imported = 0;
            int skipped = 0;
            try {
                DocumentFile root = DocumentFile.fromTreeUri(this, packTree);
                if (root == null || !root.isDirectory()) {
                    throw new java.io.IOException("The selected folder is no longer accessible. Connect it again.");
                }
                DocumentFile[] children = root.listFiles();
                for (DocumentFile child : children) {
                    if (!child.isDirectory()) continue;
                    DocumentFile manifest = child.findFile("manifest.json");
                    if (manifest == null || !manifest.isFile()) { skipped++; continue; }
                    String base = safeBaseName(child.getName());
                    File archive = File.createTempFile("astra-pack-scan-", ".mcpack", getCacheDir());
                    try {
                        zipPackFolder(child, archive);
                        try (InputStream in = new FileInputStream(archive)) {
                            repository.importArchive(base + ".mcpack", in);
                        }
                        imported++;
                    } finally {
                        //noinspection ResultOfMethodCallIgnored
                        archive.delete();
                    }
                }
                final int done = imported;
                final int ignored = skipped;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    append("Scan complete: imported/updated " + done + " pack(s); skipped " + ignored
                            + " folder(s) without a root manifest. Existing same-name archive is replaced.");
                    refresh();
                });
            } catch (Exception error) {
                final String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                runOnUiThread(() -> append("Folder scan failed: " + message));
            }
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
        if (requestCode == REQUEST_PACK_TREE) {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try { getContentResolver().takePersistableUriPermission(uri, flags); }
            catch (SecurityException ignored) { }
            packTree = uri;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(TREE, uri.toString()).apply();
            append("Minecraft pack folder connected. Tap Scan to import its installed packs.");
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
            details.setTextSize(14);
            item.addView(details);
            LinearLayout actions = new LinearLayout(this);
            Button open = new Button(this);
            open.setText("Open in Minecraft");
            open.setOnClickListener(v -> openInMinecraft(pack.fileName));
            actions.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
            Button export = new Button(this);
            export.setText("Export");
            export.setOnClickListener(v -> exportPack(pack.fileName));
            actions.addView(export, new LinearLayout.LayoutParams(0, -2, 1));
            Button delete = new Button(this);
            delete.setText("Delete");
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

    private void append(String message) { log.append("\\n" + message); }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
