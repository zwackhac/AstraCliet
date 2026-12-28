package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.astra.launcher.compat.legacy.script.ModPeApi;
import com.astra.launcher.compat.legacy.script.ModPeScriptSession;
import com.astra.launcher.compat.legacy.script.ScriptDescriptor;
import com.astra.launcher.compat.legacy.script.ScriptRepository;

import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

/**
 * Basic local ModPE script manager. Scripts run in Rhino's restricted scope;
 * game-related APIs remain inert until a verified Minecraft adapter exists.
 */
public final class ScriptManagerActivity extends Activity {
    private static final int REQUEST_IMPORT = 4102;
    private ScriptRepository repository;
    private LinearLayout scriptList;
    private TextView logView;
    private ScrollView logScroll;
    private final StringBuilder logBuffer = new StringBuilder();
    private static final int MAX_LOG_CHARS = 16 * 1024;
    private final Map<String, ModPeScriptSession> activeSessions = new HashMap<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            repository = new ScriptRepository(this);
        } catch (IOException error) {
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView title = new TextView(this);
        title.setText("ASTRA · ModPE Scripts");
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        Button importButton = new Button(this);
        importButton.setText("Import .js");
        importButton.setOnClickListener(v -> openImporter());
        root.addView(importButton, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scriptList = new LinearLayout(this);
        scriptList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(scriptList);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout logHeader = new LinearLayout(this);
        logHeader.setOrientation(LinearLayout.HORIZONTAL);
        logHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView logTitle = new TextView(this);
        logTitle.setText("Script log");
        logTitle.setTextSize(16);
        logHeader.addView(logTitle, new LinearLayout.LayoutParams(0, -2, 1));

        Button clearLog = new Button(this);
        clearLog.setText("Clear");
        clearLog.setOnClickListener(v -> {
            logBuffer.setLength(0);
            logView.setText("");
        });
        logHeader.addView(clearLog, new LinearLayout.LayoutParams(-2, -2));
        root.addView(logHeader);

        logScroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextIsSelectable(true);
        logScroll.addView(logView);
        root.addView(logScroll, new LinearLayout.LayoutParams(-1, dp(100)));

        setContentView(root);
        appendLog("Ready. Game APIs are currently disconnected.");
        refreshScripts();
    }

    private void openImporter() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        String name = queryDisplayName(uri);
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".js")) {
            appendLog("Import failed: choose a .js file.");
            return;
        }
        try {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("Cannot open selected file");
                repository.importScript(name, input);
            }
            appendLog("Imported: " + name);
            refreshScripts();
        } catch (Exception error) {
            appendLog("Import error: " + error.getMessage());
        }
    }

    private String queryDisplayName(Uri uri) {
        android.database.Cursor cursor = getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                null, null, null);
        if (cursor == null) return null;
        try {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        } finally {
            cursor.close();
        }
    }

    private void refreshScripts() {
        scriptList.removeAllViews();
        List<ScriptDescriptor> scripts = repository.listScripts();
        if (scripts.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No scripts yet. Import a .js file to begin.");
            scriptList.addView(empty);
            return;
        }
        for (ScriptDescriptor script : scripts) addScriptRow(script);
    }

    private void addScriptRow(ScriptDescriptor script) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView name = new TextView(this);
        String sizeLabel = script.sizeBytes < 1024
                ? script.sizeBytes + " B"
                : String.format(Locale.ROOT, "%.1f KB", script.sizeBytes / 1024.0);
        name.setText(script.displayName + " · " + sizeLabel);
        name.setTextSize(16);
        row.addView(name);

        TextView status = new TextView(this);
        status.setText(script.enabled ? "Enabled" : "Disabled");
        status.setTextSize(12);
        row.addView(status);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button toggle = new Button(this);
        toggle.setText(script.enabled ? "Disable" : "Enable");
        toggle.setOnClickListener(v -> {
            try {
                boolean enabling = !script.enabled;
                if (!enabling) stopScript(script.id);
                repository.setEnabled(script.id, enabling);
                refreshScripts();
            } catch (IOException error) {
                appendLog("Toggle error: " + error.getMessage());
            }
        });
        actions.addView(toggle, new LinearLayout.LayoutParams(0, -2, 1));

        Button run = new Button(this);
        run.setText(activeSessions.containsKey(script.id) ? "Stop" : "Start");
        run.setEnabled(script.enabled);
        run.setOnClickListener(v -> runScript(script.id));
        actions.addView(run, new LinearLayout.LayoutParams(0, -2, 1));

        Button delete = new Button(this);
        delete.setText("Delete");
        delete.setOnClickListener(v -> {
            try {
                stopScript(script.id);
                repository.deleteScript(script.id);
                appendLog("Deleted: " + script.id);
                refreshScripts();
            } catch (IOException error) {
                appendLog("Delete error: " + error.getMessage());
            }
        });
        actions.addView(delete, new LinearLayout.LayoutParams(0, -2, 1));

        row.addView(actions);
        scriptList.addView(row);
    }

    private void runScript(String id) {
        if (activeSessions.containsKey(id)) {
            stopScript(id);
            refreshScripts();
            return;
        }
        ModPeScriptSession pendingSession = null;
        try {
            String source = repository.readSource(id);
            ModPeScriptSession session = new ModPeScriptSession(id, new ModPeApi.Host() {
                @Override public void clientMessage(String message) { runOnUiThread(() -> appendLog("[script] " + message)); }
                @Override public double getPlayerX() { return Double.NaN; }
                @Override public double getPlayerY() { return Double.NaN; }
                @Override public double getPlayerZ() { return Double.NaN; }
                @Override public int getTile(int x, int y, int z) { return 0; }
                @Override public boolean setTile(int x, int y, int z, int blockId, int data) { return false; }
            });
            pendingSession = session;
            session.load(source);
            // Do not publish a session as running until its startup callback succeeds.
            session.dispatch("newLevel");
            activeSessions.put(id, session);
            appendLog("Started " + id + " · game APIs remain disconnected.");
            refreshScripts();
        } catch (Throwable error) {
            // A failed load/start must not leave an unreachable Rhino scope behind.
            if (pendingSession != null) pendingSession.close();
            appendLog("ERROR " + id + ": " + error.getClass().getSimpleName()
                    + " — " + error.getMessage());
            refreshScripts();
        }
    }

    private void stopScript(String id) {
        ModPeScriptSession session = activeSessions.remove(id);
        if (session == null) return;
        try {
            session.dispatch("leaveGame");
        } catch (Throwable error) {
            appendLog("leaveGame error: " + error.getMessage());
        } finally {
            session.close();
        }
        appendLog("Stopped " + id);
    }

    @Override
    protected void onPause() {
        for (String id : new java.util.ArrayList<>(activeSessions.keySet())) {
            stopScript(id);
        }
        super.onPause();
    }

    private void appendLog(String message) {
        if (logView == null) return;
        String timestamp = new SimpleDateFormat("HH:mm:ss", Locale.ROOT)
                .format(new Date());
        logBuffer.append('[').append(timestamp).append("] ")
                .append(message == null ? "(no details)" : message).append('\n');
        if (logBuffer.length() > MAX_LOG_CHARS) {
            logBuffer.delete(0, logBuffer.length() - MAX_LOG_CHARS);
            int nextLine = logBuffer.indexOf("\n");
            if (nextLine >= 0) logBuffer.delete(0, nextLine + 1);
        }
        logView.setText(logBuffer.toString());
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
