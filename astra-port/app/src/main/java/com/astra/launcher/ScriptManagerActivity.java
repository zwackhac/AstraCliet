package com.astra.launcher;

import com.astra.launcher.events.AstraAppEventBus;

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

import com.astra.launcher.compat.legacy.script.EventCapabilityRegistry;
import com.astra.launcher.compat.legacy.script.ModPeRunner;
import com.astra.launcher.compat.legacy.script.ScriptDescriptor;
import com.astra.launcher.compat.legacy.script.ScriptRepository;

import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    private TextView runtimeStatus;
    private ExecutorService worker;
    private ModPeRunner runner;
    private AstraAppEventBus.Subscription appEventSubscription;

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
        startEnabledButton.setOnClickListener(v -> runner.start());
        runtimeActions.addView(startEnabledButton,
                new LinearLayout.LayoutParams(0, -2, 1));

        stopAllButton = new Button(this);
        stopAllButton.setText("Stop all");
        stopAllButton.setEnabled(false);
        stopAllButton.setOnClickListener(v -> runner.stop());
        runtimeActions.addView(stopAllButton,
                new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(runtimeActions);

        runtimeStatus = new TextView(this);
        runtimeStatus.setTextSize(12);
        root.addView(runtimeStatus, new LinearLayout.LayoutParams(-1, -2));

        TextView eventBoundary = new TextView(this);
        eventBoundary.setTextSize(11);
        eventBoundary.setText(EventCapabilityRegistry.launcherBoundarySummary());
        root.addView(eventBoundary, new LinearLayout.LayoutParams(-1, -2));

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
        appEventSubscription = AstraAppEventBus.getDefault().subscribe(event ->
                runOnUiThread(() -> {
                    if (!isFinishing() && logView != null) {
                        appendLog("ASTRA EVENT " + event.toString());
                    }
                }));
        worker = Executors.newSingleThreadExecutor();
        runner = new ModPeRunner(repository, worker, this::runOnUiThread, new ModPeRunner.Listener() {
            @Override public void onState(ModPeRunner.State state) { showState(state); }
            @Override public void onLog(String line) { appendLog(line); }
        });
        showState(runner.state());
        appendLog("Ready. Only newLevel and leaveGame run; scripts cannot read or change the game.");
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
            AstraAppEventBus.getDefault().publish(
                    AstraAppEventBus.Type.SCRIPT_IMPORTED, name);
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
                if (runner.state() != ModPeRunner.State.STOPPED) {
                    appendLog("Stop the runtime before changing enabled scripts.");
                    return;
                }
                repository.setEnabled(script.id, !script.enabled);
                AstraAppEventBus.getDefault().publish(
                        script.enabled ? AstraAppEventBus.Type.SCRIPT_DISABLED
                                : AstraAppEventBus.Type.SCRIPT_ENABLED,
                        script.id);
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
                if (runner.state() != ModPeRunner.State.STOPPED) {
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

    private void showState(ModPeRunner.State state) {
        startEnabledButton.setEnabled(state == ModPeRunner.State.STOPPED);
        stopAllButton.setEnabled(state == ModPeRunner.State.STARTING
                || state == ModPeRunner.State.RUNNING);
        runtimeStatus.setText("Runtime: " + state.name().toLowerCase(Locale.ROOT)
                + " · Game APIs: unavailable (no Minecraft adapter)");
    }

    @Override
    protected void onPause() {
        if (runner != null) runner.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        // Queued stop work still runs before the worker exits.
        if (appEventSubscription != null) appEventSubscription.unsubscribe();
        if (runner != null) runner.close();
        if (worker != null) worker.shutdown();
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
