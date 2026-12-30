package com.astra.launcher.compat.legacy.script;

import android.content.Context;
import android.content.SharedPreferences;

import com.astra.launcher.SafeFileNames;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Storage-only migration of BlockLauncher's script library.
 * It deliberately does not execute JavaScript or expose Minecraft internals.
 */
public final class ScriptRepository implements ModPeScriptSource {
    public static final int MAX_SCRIPT_BYTES = 256 * 1024;
    public static final int MAX_SCRIPTS = 64;
    private static final String PREFS = "astra_legacy_scripts";
    private final File directory;
    private final ScriptEnabledStore enabledStore;

    public ScriptRepository(Context context) throws IOException {
        Context app = context.getApplicationContext();
        directory = new File(app.getFilesDir(), "legacy-modpe-scripts");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Cannot create script directory");
        }
        SharedPreferences preferences = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        enabledStore = new ScriptEnabledStore() {
            @Override public boolean isEnabled(String id) {
                return preferences.getBoolean(id, false);
            }
            @Override public void setEnabled(String id, boolean enabled) {
                preferences.edit().putBoolean(id, enabled).apply();
            }
            @Override public void remove(String id) {
                preferences.edit().remove(id).apply();
            }
        };
    }

    ScriptRepository(File directory) throws IOException {
        this(directory, null);
    }

    ScriptRepository(File directory, ScriptEnabledStore enabledStore) throws IOException {
        if (directory == null) throw new IOException("Missing script directory");
        this.directory = directory;
        if (!this.directory.exists() && !this.directory.mkdirs()) {
            throw new IOException("Cannot create script directory");
        }
        this.enabledStore = enabledStore;
    }

    public synchronized ScriptDescriptor importScript(String fileName, InputStream input)
            throws IOException {
        String id = normalizeId(fileName);
        if (input == null) throw new IOException("Missing script content");
        File target = new File(directory, id);
        if (!target.isFile() && scriptCount() >= MAX_SCRIPTS) {
            throw new IOException("Script library limit reached (64)");
        }
        File temp = File.createTempFile("script-", ".tmp", directory);
        try {
            try (InputStream in = input; FileOutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[8192];
                int count;
                int total = 0;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_SCRIPT_BYTES) {
                        throw new IOException("Script exceeds 256 KiB limit");
                    }
                    out.write(buffer, 0, count);
                }
                out.getFD().sync();
            }
            // Replace an existing script only after the complete new file is ready.
            // Prefer an atomic rename so an interrupted import cannot truncate the old script.
            try {
                Files.move(temp.toPath(), target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp.toPath(), target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            return describe(id, target);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    private int scriptCount() {
        File[] files = directory.listFiles((dir, name) ->
                name.endsWith(".js") && new File(dir, name).isFile());
        return files == null ? 0 : files.length;
    }

    public synchronized String readSource(String fileName) throws IOException {
        File file = scriptFile(fileName);
        if (!file.isFile() || file.length() > MAX_SCRIPT_BYTES) {
            throw new IOException("Script is missing or too large");
        }
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public synchronized List<ScriptDescriptor> listScripts() {
        File[] files = directory.listFiles((dir, name) ->
                name.endsWith(".js") && new File(dir, name).isFile());
        List<ScriptDescriptor> result = new ArrayList<>();
        if (files != null) {
            for (File file : files) result.add(describe(file.getName(), file));
        }
        Collections.sort(result, Comparator.comparing(item -> item.id.toLowerCase(Locale.ROOT)));
        return result;
    }

    public synchronized void setEnabled(String fileName, boolean enabled) throws IOException {
        File file = scriptFile(fileName);
        if (!file.isFile()) throw new IOException("Script not found");
        if (enabledStore == null) throw new IOException("Enabled state storage is unavailable");
        enabledStore.setEnabled(file.getName(), enabled);
    }

    public synchronized boolean isEnabled(String fileName) throws IOException {
        File file = scriptFile(fileName);
        return file.isFile() && enabledStore != null
                && enabledStore.isEnabled(file.getName());
    }

    public synchronized void deleteScript(String fileName) throws IOException {
        File file = scriptFile(fileName);
        if (file.exists() && !file.delete()) throw new IOException("Cannot delete script");
        if (enabledStore != null) enabledStore.remove(file.getName());
    }

    private ScriptDescriptor describe(String id, File file) {
        return new ScriptDescriptor(id, file,
                enabledStore != null && enabledStore.isEnabled(id));
    }

    private File scriptFile(String fileName) throws IOException {
        return new File(directory, normalizeId(fileName));
    }

    private static String normalizeId(String input) throws IOException {
        if (input == null) throw new IOException("Missing script filename");
        String name = new File(input).getName();
        if (!name.equals(input) || name.contains("..") || name.length() <= 3
                || !name.toLowerCase(Locale.ROOT).endsWith(".js")) {
            throw new IOException("Only simple .js filenames are allowed");
        }
        // Store one canonical extension so .JS imports also appear in the script list.
        name = name.substring(0, name.length() - 3) + ".js";
        if (!SafeFileNames.isSafe(name)) {
            throw new IOException("Only simple .js filenames are allowed");
        }
        return name;
    }
}
