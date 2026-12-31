package com.astra.launcher;

import com.astra.launcher.events.AstraAppEventBus;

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
        root.setPadding(dp(20), dp(18), dp(20), dp(24));
        scroll.addView(root);
        root.addView(label("WORLD BACKUP / RESTORE", 23, 0xFFF4F7FF, true));
        root.addView(label("Choose the Minecraft minecraftWorlds folder using Android's folder picker. ASTRA only reads and writes the folder you select.", 13, 0xFFAAB6CC, false));
        add(root, "SELECT MINECRAFT WORLDS FOLDER", v -> chooseTree(), 14);
        add(root, "REFRESH WORLD LIST", v -> refreshWorlds(), 8);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list, params());
        add(root, "BACK UP SELECTED WORLD (.ZIP)", v -> backupSelected(), 12);
        add(root, "RESTORE WORLD FROM ZIP / .MCWORLD", v -> chooseZip(), 8);
        status = label("No folder selected yet.", 12, 0xFFDCE5F5, false);
        status.setPadding(dp(12), dp(12), dp(12), dp(12));
        status.setBackground(round(PANEL));
        LinearLayout.LayoutParams sp = params(); sp.topMargin = dp(14); root.addView(status, sp);
        root.addView(label("Important: backups are verified and limited to 1 GiB / 50,000 items. Restoring creates a new folder and never overwrites an existing world. Keep a separate copy of important worlds.", 11, 0xFFFFC27A, false));
        setContentView(scroll);
        String saved = getSharedPreferences(PREFS, MODE_PRIVATE).getString(TREE, null);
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
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(TREE, uri.toString()).apply();
            DocumentFile selectedRoot = DocumentFile.fromTreeUri(this, uri);
            String selectedName = selectedRoot == null || selectedRoot.getName() == null
                    ? "Selected folder" : selectedRoot.getName();
            AstraAppEventBus.getDefault().publish(
                    AstraAppEventBus.Type.WORLD_FOLDER_SELECTED, selectedName);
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
            AstraAppEventBus.getDefault().publish(
                    AstraAppEventBus.Type.BACKUP_COMPLETED,
                    world.getName() == null ? "World" : world.getName(),
                    stats.files, stats.bytes);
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
            AstraAppEventBus.getDefault().publish(
                    AstraAppEventBus.Type.BACKUP_FAILED,
                    world == null || world.getName() == null ? "World" : world.getName(),
                    message);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) status.setText("Backup failed: " + message);
            });
        }
    }

    private void zipFolder(DocumentFile folder, String prefix, ZipOutputStream zip,
                           BackupStats stats, Set<String> writtenPaths) throws Exception {
        for (DocumentFile child : folder.listFiles()) {
            String name = safeName(child.getName());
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
        DocumentFile dest = null;
        String base = "Restored-" + System.currentTimeMillis();
        try {
            // Inspect the ZIP before creating files and detect a common single parent folder.
            String stripPrefix = inspectZip(source);
            DocumentFile root = DocumentFile.fromTreeUri(this, worldsTree);
            if (root == null || !root.isDirectory())
                throw new java.io.IOException("Selected Minecraft worlds folder is no longer accessible.");
            dest = root.createDirectory(base);
            if (dest == null) throw new java.io.IOException("Cannot create a new world folder in the selected location.");

            long total = 0;
            Set<String> restoredPaths = new HashSet<>();
            Set<String> restoredFiles = new HashSet<>();
            Set<String> restoredDirectories = new HashSet<>();
            try (InputStream raw = getContentResolver().openInputStream(source);
                 ZipInputStream zip = new ZipInputStream(raw)) {
                if (raw == null) throw new java.io.IOException("Cannot read ZIP.");
                ZipEntry entry;
                byte[] buf = new byte[32768];
                while ((entry = zip.getNextEntry()) != null) {
                    String originalPath = entry.getName();
                    boolean directoryEntry = entry.isDirectory() || originalPath.endsWith("/");
                    String cleanPath = WorldArchivePathValidator.record(
                            originalPath, directoryEntry, restoredPaths, restoredFiles, restoredDirectories);
                    String path = directoryEntry ? cleanPath + "/" : cleanPath;
                    if (!stripPrefix.isEmpty()) {
                        if (!path.startsWith(stripPrefix))
                            throw new java.io.IOException("ZIP structure changed during restore.");
                        path = path.substring(stripPrefix.length());
                        if (path.isEmpty()) { zip.closeEntry(); continue; }
                    }
                    String[] parts = path.split("/");
                    DocumentFile parent = dest;
                    for (int i = 0; i < parts.length - 1; i++) {
                        if (parts[i].isEmpty()) continue;
                        DocumentFile next = parent.findFile(parts[i]);
                        if (next == null) next = parent.createDirectory(parts[i]);
                        if (next == null || !next.isDirectory())
                            throw new java.io.IOException("Cannot create ZIP folder: " + parts[i]);
                        parent = next;
                    }
                    String leaf = parts[parts.length - 1];
                    if (entry.isDirectory() || path.endsWith("/")) {
                        if (!leaf.isEmpty()) {
                            DocumentFile dir = parent.findFile(leaf);
                            if (dir == null) dir = parent.createDirectory(leaf);
                            if (dir == null || !dir.isDirectory())
                                throw new java.io.IOException("Cannot create ZIP folder: " + leaf);
                        }
                    } else {
                        DocumentFile file = parent.createFile("application/octet-stream", leaf);
                        if (file == null) throw new java.io.IOException("Cannot create restored file: " + leaf);
                        try (OutputStream out = getContentResolver().openOutputStream(file.getUri())) {
                            if (out == null) throw new java.io.IOException("Cannot write restored file.");
                            int n;
                            while ((n = zip.read(buf)) != -1) {
                                total += n;
                                if (total > MAX_RESTORE_BYTES)
                                    throw new java.io.IOException("ZIP exceeds 1 GiB restore limit.");
                                out.write(buf, 0, n);
                            }
                        }
                    }
                    zip.closeEntry();
                }
            }
            DocumentFile level = dest.findFile("level.dat");
            if (level == null || !level.isFile())
                throw new java.io.IOException("ZIP is not a world backup: level.dat is missing at the world root.");
            runOnUiThread(() -> {
                refreshWorlds();
                status.setText("Restore finished in folder: " + base + ". Check the game before deleting any backup.");
                AstraAppEventBus.getDefault().publish(
                        AstraAppEventBus.Type.RESTORE_COMPLETED, base);
            });
        } catch (Exception e) {
            boolean cleaned = dest == null || deleteTree(dest);
            final String message = (e.getMessage() == null ? "Unknown ZIP error." : e.getMessage())
                    + (cleaned ? "" : " Cleanup was incomplete; inspect the Restored folder before retrying.");
            AstraAppEventBus.getDefault().publish(
                    AstraAppEventBus.Type.RESTORE_FAILED, message);
            runOnUiThread(() -> status.setText("Restore failed: " + message));
        }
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
        try (InputStream raw = getContentResolver().openInputStream(source);
             ZipInputStream zip = new ZipInputStream(raw)) {
            if (raw == null) throw new java.io.IOException("Cannot read ZIP or .mcworld file.");
            ZipEntry entry;
            byte[] buffer = new byte[32768];
            while ((entry = zip.getNextEntry()) != null) {
                String path = entry.getName();
                boolean directoryEntry = entry.isDirectory() || path.endsWith("/");
                String clean = WorldArchivePathValidator.record(
                        path, directoryEntry, seenEntries, fileEntries, directoryEntries);
                if (++entryCount > 50000)
                    throw new java.io.IOException("ZIP contains too many entries (limit: 50,000).");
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

    private boolean deleteTree(DocumentFile node) {
        if (node == null) return true;
        boolean childrenDeleted = true;
        if (node.isDirectory()) {
            for (DocumentFile child : node.listFiles()) {
                if (!deleteTree(child)) childrenDeleted = false;
            }
        }
        return node.delete() && childrenDeleted;
    }

    private String safeName(String name) {
        if (name == null || name.trim().isEmpty()) return "world";
        return name.replaceAll("[^A-Za-z0-9._ -]", "_").replace("/", "_").replace("\\", "_");
    }
    private void add(LinearLayout root, String title, android.view.View.OnClickListener click, int top) {
        Button b = new Button(this); b.setText(title); b.setOnClickListener(click);
        LinearLayout.LayoutParams p = params(); p.topMargin = dp(top); root.addView(b, p);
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