package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.documentfile.provider.DocumentFile;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class WorldBackupActivity extends Activity {
    private static final String PREFS = "astra_world_backup";
    private static final String TREE = "worlds_tree";
    private static final int PICK_TREE = 9301;
    private static final int SAVE_ZIP = 9302;
    private static final int PICK_ZIP = 9303;
    private static final long MAX_RESTORE_BYTES = 1024L * 1024L * 1024L;
    private static final int BG = 0xFF0B1020;
    private static final int PANEL = 0xFF151E32;
    private Uri worldsTree;
    private final List<DocumentFile> worlds = new ArrayList<>();
    private int selected = -1;
    private LinearLayout list;
    private TextView status;
    private DocumentFile pendingBackupWorld;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(10), dp(12), dp(14));
        scroll.addView(root);
        root.addView(label("WORLD BACKUP / RESTORE", 19, 0xFFF4F7FF, true));
        root.addView(label("Choose the Minecraft minecraftWorlds folder using Android's folder picker. ASTRA only reads and writes the folder you select.", 11, 0xFFAAB6CC, false));
        add(root, "SELECT MINECRAFT WORLDS FOLDER", v -> chooseTree(), 14);
        add(root, "REFRESH WORLD LIST", v -> refreshWorlds(), 8);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView worldScroll = new ScrollView(this);
        worldScroll.setFillViewport(true);
        worldScroll.addView(list);
        LinearLayout.LayoutParams worldParams = new LinearLayout.LayoutParams(-1, dp(104));
        worldParams.topMargin = dp(6);
        root.addView(worldScroll, worldParams);
        add(root, "BACK UP SELECTED WORLD (.ZIP)", v -> backupSelected(), 12);
        add(root, "RESTORE WORLD FROM ZIP / .MCWORLD", v -> chooseZip(), 8);
        status = label("No folder selected yet.", 12, 0xFFDCE5F5, false);
        status.setTextSize(10);
        status.setPadding(dp(9), dp(8), dp(9), dp(8));
        status.setBackground(round(PANEL));
        status.setMaxLines(100);
        ScrollView statusScroll = new ScrollView(this);
        statusScroll.setFillViewport(true);
        statusScroll.setBackground(round(PANEL));
        statusScroll.addView(status);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(76));
        sp.topMargin = dp(8);
        root.addView(statusScroll, sp);
        TextView note = label("Important: backups are verified and limited to 1 GiB / 50,000 items. Restoring creates a new folder and never overwrites an existing world. Keep a separate copy of important worlds.", 9, 0xFFFFC27A, false);
        LinearLayout.LayoutParams noteParams = params(); noteParams.topMargin = dp(6); root.addView(note, noteParams);
        setContentView(scroll);
        String saved = getPreferences(MODE_PRIVATE).getString(TREE, null);
        if (saved != null) {
            worldsTree = Uri.parse(saved);
            refreshWorlds();
        }
    }

    private void chooseTree() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, PICK_TREE);
    }

    private void chooseZip() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, PICK_ZIP);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == PICK_TREE) {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try { getContentResolver().takePersistableUriPermission(uri, flags); } catch (SecurityException ignored) { }
            worldsTree = uri;
            getPreferences(MODE_PRIVATE).edit().putString(TREE, uri.toString()).apply();
            refreshWorlds();
        } else if (request == SAVE_ZIP) {
            DocumentFile world = pendingBackupWorld;
            pendingBackupWorld = null;
            if (world == null) { status.setText("Select a world again before backup."); return; }
            new Thread(() -> writeBackup(world, uri), "astra-world-backup").start();
        } else if (request == PICK_ZIP) {
            if (worldsTree == null) { status.setText("Select the Minecraft worlds folder first."); return; }
            new Thread(() -> restoreZip(uri), "astra-world-restore").start();
        }
    }

    private void refreshWorlds() {
        list.removeAllViews(); worlds.clear(); selected = -1;
        if (worldsTree == null) { status.setText("Select the minecraftWorlds folder first."); return; }
        DocumentFile root = DocumentFile.fromTreeUri(this, worldsTree);
        if (root == null || !root.isDirectory()) { status.setText("Selected folder is not accessible. Select it again."); return; }
        for (DocumentFile f : root.listFiles()) if (f.isDirectory()) worlds.add(f);
        if (worlds.isEmpty()) status.setText("No world folders found. Make sure you selected minecraftWorlds, not its parent.");
        for (int n = 0; n < worlds.size(); n++) {
            final int index = n;
            Button b = new Button(this);
            b.setText(worlds.get(n).getName() == null ? "World " + (n + 1) : worlds.get(n).getName());
            styleButton(b);
            b.setOnClickListener(v -> {
                selected = index;
                status.setText("Selected world: " + worlds.get(index).getName());
                for (int x = 0; x < list.getChildCount(); x++) list.getChildAt(x).setAlpha(x == index ? 1f : 0.65f);
            });
            list.addView(b, params());
        }
        status.setText("Found " + worlds.size() + " world folder(s). Tap one to select it.");
    }

    private void backupSelected() {
        if (selected < 0 || selected >= worlds.size()) { status.setText("Select a world first."); return; }
        DocumentFile world = worlds.get(selected);
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        pendingBackupWorld = world;
        String name = safeName(world.getName());
        i.putExtra(Intent.EXTRA_TITLE, name + "-backup.zip");
        startActivityForResult(i, SAVE_ZIP);
    }

    private void writeBackup(DocumentFile world, Uri target) {
        try {
            DocumentFile level = world.findFile("level.dat");
            if (level == null || !level.isFile())
                throw new java.io.IOException("This folder does not look like a Minecraft world: level.dat is missing.");

            BackupStats stats = new BackupStats();
            Set<String> writtenPaths = new HashSet<>();
            try (OutputStream raw = getContentResolver().openOutputStream(target)) {
                if (raw == null) throw new java.io.IOException("Cannot create output file.");
                try (ZipOutputStream zip = new ZipOutputStream(raw)) {
                    zipFolder(world, "", zip, stats, writtenPaths);
                }
            }

            String wrapper = inspectZip(target);
            if (!wrapper.isEmpty())
                throw new java.io.IOException("Backup verification failed: unexpected archive folder.");
            String detail = "Backup verified: " + world.getName() + " • " + stats.files
                    + " file(s) • " + formatBytes(stats.bytes) + " uncompressed.";
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) status.setText(detail);
            });
        } catch (Exception e) {
            try {
                DocumentFile partial = DocumentFile.fromSingleUri(this, target);
                if (partial != null) partial.delete();
                else getContentResolver().delete(target, null, null);
            } catch (Exception ignored) { }
            String message = e.getMessage() == null ? "Unknown backup error." : e.getMessage();
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) status.setText("Backup failed: " + message);
            });
        }
    }

    private void zipFolder(DocumentFile folder, String prefix, ZipOutputStream zip,
                           BackupStats stats, Set<String> writtenPaths) throws Exception {
        for (DocumentFile child : folder.listFiles()) {
            String name = WorldArchivePathValidator.entryName(child.getName());
            String path = prefix + name;
            if (!writtenPaths.add(path))
                throw new java.io.IOException("Two world items map to the same ZIP path: " + path);
            if (++stats.entries > 50000)
                throw new java.io.IOException("World contains too many items (limit: 50,000).");

            if (child.isDirectory()) {
                zip.putNextEntry(new ZipEntry(path + "/"));
                zip.closeEntry();
                zipFolder(child, path + "/", zip, stats, writtenPaths);
            } else if (child.isFile()) {
                zip.putNextEntry(new ZipEntry(path));
                try (InputStream in = getContentResolver().openInputStream(child.getUri())) {
                    if (in == null) throw new java.io.IOException("Cannot read " + path);
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        stats.bytes += n;
                        if (stats.bytes > MAX_RESTORE_BYTES)
                            throw new java.io.IOException("World exceeds the 1 GiB backup limit.");
                        zip.write(buf, 0, n);
                    }
                }
                zip.closeEntry();
                stats.files++;
            }
        }
    }

    private static final class BackupStats {
        long bytes;
        int entries;
        int files;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(java.util.Locale.US, "%.1f KiB", bytes / 1024.0);
        return String.format(java.util.Locale.US, "%.1f MiB", bytes / (1024.0 * 1024.0));
    }

    private void restoreZip(Uri source) {
        String base = "Restored-" + System.currentTimeMillis();
        try {
            // Inspect the ZIP before creating files and detect a common single parent folder.
            String stripPrefix = inspectZip(source);
            DocumentFile root = DocumentFile.fromTreeUri(this, worldsTree);
            if (root == null || !root.isDirectory())
                throw new java.io.IOException("Selected Minecraft worlds folder is no longer accessible.");
            try (InputStream raw = WorldArchivePathValidator.requireStream(
                         getContentResolver().openInputStream(source));
                 ZipInputStream zip = new ZipInputStream(raw)) {
                WorldRestore.restore(zip, new DocumentNode(root), base, stripPrefix, MAX_RESTORE_BYTES);
            }
            runOnUiThread(() -> {
                refreshWorlds();
                status.setText("Restore finished in folder: " + base + ". Check the game before deleting any backup.");
            });
        } catch (Exception e) {
            final String message = e.getMessage() == null ? "Unknown ZIP error." : e.getMessage();
            runOnUiThread(() -> status.setText("Restore failed: " + message));
        }
    }

    private final class DocumentNode implements WorldRestore.Node {
        private final DocumentFile file;

        DocumentNode(DocumentFile file) { this.file = file; }

        private WorldRestore.Node wrap(DocumentFile other) {
            return other == null ? null : new DocumentNode(other);
        }

        @Override public String name() { return file.getName(); }
        @Override public boolean isDirectory() { return file.isDirectory(); }
        @Override public boolean isFile() { return file.isFile(); }
        @Override public WorldRestore.Node find(String name) { return wrap(file.findFile(name)); }
        @Override public WorldRestore.Node createDirectory(String name) {
            return wrap(file.createDirectory(name));
        }
        @Override public WorldRestore.Node createFile(String name) {
            return wrap(file.createFile("application/octet-stream", name));
        }
        @Override public OutputStream openOutput() throws java.io.IOException {
            return getContentResolver().openOutputStream(file.getUri());
        }
        @Override public WorldRestore.Node[] children() {
            DocumentFile[] found = file.listFiles();
            WorldRestore.Node[] nodes = new WorldRestore.Node[found.length];
            for (int i = 0; i < found.length; i++) nodes[i] = new DocumentNode(found[i]);
            return nodes;
        }
        @Override public boolean delete() { return file.delete(); }
    }

    private String inspectZip(Uri source) throws Exception {
        Set<String> seenEntries = new HashSet<>();
        Set<String> fileEntries = new HashSet<>();
        Set<String> directoryEntries = new HashSet<>();
        String commonRoot = null;
        boolean oneRoot = true;
        boolean rootLevelDat = false;
        boolean nestedLevelDat = false;
        long total = 0;
        int entryCount = 0;
        try (InputStream raw = WorldArchivePathValidator.requireStream(
                     getContentResolver().openInputStream(source));
             ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;
            byte[] buffer = new byte[32768];
            while ((entry = zip.getNextEntry()) != null) {
                String path = entry.getName();
                boolean directoryEntry = entry.isDirectory() || path.endsWith("/");
                String clean = WorldArchivePathValidator.record(
                        path, directoryEntry, seenEntries, fileEntries, directoryEntries);
                WorldArchivePathValidator.requireEntryCount(++entryCount);
                int slash = clean.indexOf("/");
                if (slash < 0) {
                    if (entry.isDirectory()) {
                        if (commonRoot == null) commonRoot = clean;
                        else if (!commonRoot.equals(clean)) oneRoot = false;
                    } else {
                        oneRoot = false;
                        if ("level.dat".equals(clean)) rootLevelDat = true;
                    }
                } else {
                    String top = clean.substring(0, slash);
                    if (commonRoot == null) commonRoot = top;
                    else if (!commonRoot.equals(top)) oneRoot = false;
                    if (!entry.isDirectory() && "level.dat".equals(clean.substring(slash + 1)))
                        nestedLevelDat = true;
                }
                int n;
                while ((n = zip.read(buffer)) != -1) {
                    total += n;
                    if (total > MAX_RESTORE_BYTES)
                        throw new java.io.IOException("ZIP exceeds 1 GiB restore limit.");
                }
                zip.closeEntry();
            }
        }
        if (entryCount == 0) throw new java.io.IOException("The selected file is not a readable world ZIP.");
        if (rootLevelDat) return "";
        if (oneRoot && commonRoot != null && nestedLevelDat) return commonRoot + "/";
        throw new java.io.IOException("No level.dat found at the archive root or inside one parent folder.");
    }

    private String safeName(String name) {
        if (name == null || name.trim().isEmpty()) return "world";
        return name.replaceAll("[^A-Za-z0-9._ -]", "_").replace("/", "_").replace("\\", "_");
    }
    private void add(LinearLayout root, String title, android.view.View.OnClickListener click, int top) {
        Button b = new Button(this); b.setText(title); styleButton(b); b.setOnClickListener(click);
        LinearLayout.LayoutParams p = params(); p.topMargin = dp(Math.min(top, 8)); root.addView(b, p);
    }
    private void styleButton(Button button) {
        button.setTextSize(10);
        button.setAllCaps(false);
        button.setMinHeight(dp(36));
        button.setMinimumHeight(dp(36));
        button.setPadding(dp(6), dp(2), dp(6), dp(2));
        button.setTextColor(0xFF171329);
    }
    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD); return t;
    }
    private LinearLayout.LayoutParams params() { return new LinearLayout.LayoutParams(-1, -2); }
    private android.graphics.drawable.GradientDrawable round(int color) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(14)); return d;
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}