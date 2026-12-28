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
import com.astra.launcher.compat.legacy.script.ModPeRuntimeController;
import com.astra.launcher.compat.legacy.script.ModPeRuntimeEventBridge;
import com.astra.launcher.compat.legacy.script.ScriptDescriptor;
import com.astra.launcher.compat.legacy.script.ScriptRepository;

import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Local ModPE script manager. The controller runs scripts in the launcher
 * process; game APIs remain inert until a separately verified game adapter
 * is available.
 */
public final class ScriptManagerActivity extends Activity {
    private static final int REQUEST_IMPORT = 4102;
    private ScriptRepository repository;
    private LinearLayout scriptList;
    private TextView logView;
    private ScrollView logScroll;
    private Button startEnabledButton;
    private Button stopAllButton;
    private final StringBuilder logBuffer = new StringBuilder();
    private static final int MAX_LOG_CHARS = 16 * 1024;
    private ModPeRuntimeEventBridge runtimeBridge;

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

        LinearLayout runtimeActions = new LinearLayout(this);
        runtimeActions.setOrientation(LinearLayout.HORIZONTAL);
        startEnabledButton = new Button(this);
        startEnabledButton.setText("Start enabled");
        startEnabledButton.setOnClickListener(v -> startEnabledScripts());
        runtimeActions.addView(startEnabledButton,
                new LinearLayout.LayoutParams(0, -2, 1));

        stopAllButton = new Button(this);
        stopAllButton.setText("Stop all");
        stopAllButton.setEnabled(false);
        stopAllButton.setOnClickListener(v -> stopRuntime());
        runtimeActions.addView(stopAllButton,
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(runtimeActions);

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
        status.setText(script.enabled ? "Enabled · starts with Start enabled"
                : "Disabled");
        status.setTextSize(12);
        row.addView(status);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button toggle = new Button(this);
        toggle.setText(script.enabled ? "Disable" : "Enable");
        toggle.setOnClickListener(v -> {
            try {
                if (runtimeBridge != null) {
                    appendLog("Stop the runtime before changing enabled scripts.");
                    return;
                }
                repository.setEnabled(script.id, !script.enabled);
                refreshScripts();
            } catch (IOException error) {
                appendLog("Toggle error: " + error.getMessage());
            }
        });
        actions.addView(toggle, new LinearLayout.LayoutParams(0, -2, 1));

        Button delete = new Button(this);
        delete.setText("Delete");
        delete.setOnClickListener(v -> {
            try {
                if (runtimeBridge != null) {
                    appendLog("Stop the runtime before deleting scripts.");
                    return;
                }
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

    private void startEnabledScripts() {
        if (runtimeBridge != null) {
            appendLog("Runtime is already active.");
            return;
        }
        ModPeApi.Host disconnectedHost = new ModPeApi.Host() {
            @Override public void clientMessage(String message) {
                runOnUiThread(() -> appendLog("[script] " + message));
            }
            @Override public double getPlayerX() { return Double.NaN; }
            @Override public double getPlayerY() { return Double.NaN; }
            @Override public double getPlayerZ() { return Double.NaN; }
            @Override public int getTile(int x, int y, int z) { return 0; }
            @Override public boolean setTile(int x, int y, int z, int blockId, int data) {
                return false;
            }
        };
        ModPeRuntimeController candidate = new ModPeRuntimeController(
                repository, disconnectedHost);
        ModPeRuntimeEventBridge candidateBridge = new ModPeRuntimeEventBridge(candidate);
        try {
            ModPeRuntimeController.StartReport report = candidateBridge.start();
            runtimeBridge = candidateBridge;
            startEnabledButton.setEnabled(false);
            stopAllButton.setEnabled(true);
            appendLog("Runtime started · loaded " + report.loaded
                    + " script(s), newLevel callbacks " + report.newLevelCallbacks + ".");
            for (String error : report.errors) appendLog("ERROR " + error);
            appendLog("Game APIs remain disconnected; scripts cannot read or change the world.");
        } catch (Throwable error) {
            candidate.stop();
            appendLog("Runtime start failed: " + error.getClass().getSimpleName()
                    + " — " + error.getMessage());
        }
    }

    private void stopRuntime() {
        ModPeRuntimeEventBridge current = runtimeBridge;
        if (current == null) return;
        runtimeBridge = null;
        try {
            com.astra.launcher.compat.legacy.script.ModPeScriptManager.DispatchReport report =
                    current.stop();
            appendLog("Runtime stopped; leaveGame callbacks invoked: "
                    + report.invoked + ", failed: " + report.failed + ".");
            for (String error : report.errors) appendLog("STOP ERROR " + error);
        } catch (Throwable error) {
            appendLog("Runtime stop error: " + error.getMessage());
        } finally {
            startEnabledButton.setEnabled(true);
            stopAllButton.setEnabled(false);
        }
    }

    @Override
    protected void onPause() {
        stopRuntime();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopRuntime();
        super.onDestroy();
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
