package com.astra.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.content.pm.PackageManager;
import androidx.core.content.FileProvider;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.astra.launcher.packs.PackRepository;
import com.astra.launcher.packs.AddonTemplateBuilder;
import com.astra.launcher.packs.ScriptApiTestAddonBuilder;
import com.astra.launcher.packs.ScriptApiTestAddonBuilder;

import java.io.FileInputStream;
import java.io.InputStream;

/** Local Bedrock pack archive library and manifest inspector. */
public final class PackManagerActivity extends Activity {
    private static final int REQUEST_IMPORT = 5101;
    private static final int REQUEST_EXPORT = 5102;
    private static final int REQUEST_CREATE_ADDON = 5103;
    private static final int REQUEST_CREATE_SCRIPT_API_TEST = 5104;
    private static final int REQUEST_CREATE_SCRIPT_API_TEST = 5104;
    private PackRepository repository;
    private LinearLayout list;
    private TextView log;
    private String pendingExport;
    private String pendingAddonName;
    private boolean pendingScriptApiTest;
    private boolean pendingScriptApiTest;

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
        title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title);

        TextView compatibility = new TextView(this);
        compatibility.setText(ResourceCompatibilityReport.evaluate(
                detectMinecraftPresence()).toDisplayText());
        compatibility.setTextSize(12);
        compatibility.setPadding(0, dp(6), 0, dp(8));
        root.addView(compatibility);

        Button importButton = new Button(this);
        importButton.setText("Import .mcpack / .mcaddon");
        importButton.setOnClickListener(v -> importPack());
        root.addView(importButton);

        Button createAddonButton = new Button(this);
        createAddonButton.setText("Create starter .mcaddon");
        createAddonButton.setOnClickListener(v -> promptCreateAddon());
        root.addView(createAddonButton);

        Button createScriptApiTestButton = new Button(this);
        createScriptApiTestButton.setText("Create Script API event test");
        createScriptApiTestButton.setOnClickListener(v -> promptCreateScriptApiTest());
        root.addView(createScriptApiTestButton);

        TextView scriptApiNote = new TextView(this);
        scriptApiNote.setText("Runs inside Minecraft's add-on script runtime; it does not enable native ModPE hooks.");
        scriptApiNote.setTextSize(11);
        root.addView(scriptApiNote);

        Button createScriptApiTestButton = new Button(this);
        createScriptApiTestButton.setText("Create Script API event test");
        createScriptApiTestButton.setOnClickListener(v -> promptCreateScriptApiTest());
        root.addView(createScriptApiTestButton);

        TextView scriptApiNote = new TextView(this);
        scriptApiNote.setText("Test pack runs inside Minecraft's add-on script runtime; it does not enable native ModPE hooks.");
        scriptApiNote.setTextSize(11);
        root.addView(scriptApiNote);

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
        log.setText("Archives are stored privately; no Minecraft files are modified.");
        log.setTextIsSelectable(true);
        logScroll.addView(log);
        root.addView(logScroll, new LinearLayout.LayoutParams(-1, dp(88)));

        setContentView(root);
        refresh();
    }

    private ResourceCompatibilityReport.GamePresence detectMinecraftPresence() {
        try {
            getPackageManager().getPackageInfo(GameTargetInspector.MINECRAFT_PACKAGE, 0);
            return ResourceCompatibilityReport.GamePresence.INSTALLED;
        } catch (PackageManager.NameNotFoundException exception) {
            return ResourceCompatibilityReport.GamePresence.NOT_INSTALLED;
        } catch (RuntimeException exception) {
            return ResourceCompatibilityReport.GamePresence.UNKNOWN;
        }
    }

    private void importPack() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_IMPORT);
        } catch (ActivityNotFoundException error) {
            append("Import picker is unavailable on this device.");
        }
    }

    private void exportPack(String fileName) {
        pendingExport = fileName;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        try {
            startActivityForResult(intent, REQUEST_EXPORT);
        } catch (ActivityNotFoundException error) {
            pendingExport = null;
            append("Export destination picker is unavailable on this device.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQUEST_EXPORT) {
                pendingExport = null;
                append("Export cancelled.");
            } else if (requestCode == REQUEST_IMPORT) {
                append("Import cancelled.");
            } else if (requestCode == REQUEST_CREATE_ADDON
                    || requestCode == REQUEST_CREATE_SCRIPT_API_TEST) {
                pendingAddonName = null;
                pendingScriptApiTest = false;
                append("Add-on creation cancelled.");
            }
            return;
        }
        Uri uri = data.getData();
        try {
            if (requestCode == REQUEST_IMPORT) {
                String name = displayName(uri);
                if (!PackArchiveName.isSupported(name)) {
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
                     java.io.OutputStream output = getContentResolver().openOutputStream(uri)) {
                    if (output == null) throw new java.io.IOException("Cannot create destination");
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                }
                append("Exported: " + pendingExport);
            } else if ((requestCode == REQUEST_CREATE_ADDON
                    || requestCode == REQUEST_CREATE_SCRIPT_API_TEST)
                    && pendingAddonName != null) {
                java.io.OutputStream output = getContentResolver().openOutputStream(uri);
                if (output == null) throw new java.io.IOException("Cannot create destination");
                try (java.io.OutputStream destination = output) {
                    if (requestCode == REQUEST_CREATE_SCRIPT_API_TEST || pendingScriptApiTest) {
                        ScriptApiTestAddonBuilder.writeProbeAddon(pendingAddonName, destination);
                    } else {
                        AddonTemplateBuilder.writeStarterAddon(pendingAddonName, destination);
                    }
                }
                append("Created " + (pendingScriptApiTest ? "Script API event test" : "starter")
                        + " add-on: " + pendingAddonName + ".mcaddon");
            }
        } catch (Exception error) {
            append("ERROR: " + error.getMessage());
        } finally {
            pendingExport = null;
            pendingAddonName = null;
            pendingScriptApiTest = false;
        }
    }

    private void promptCreateScriptApiTest() {
        EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nameInput.setHint("Example: ASTRA Probe");
        new AlertDialog.Builder(this)
                .setTitle("Create Script API event test")
                .setMessage("Creates a Behavior Pack with @minecraft/server "
                        + ScriptApiTestAddonBuilder.SERVER_API_VERSION
                        + " candidate dependency and event checks.")
                .setView(nameInput)
                .setNegativeButton("Cancel", (dialog, which) -> { })
                .setPositiveButton("Save .mcaddon", (dialog, which) -> {
                    try {
                        pendingAddonName = AddonTemplateBuilder.normalizeDisplayName(
                                nameInput.getText().toString());
                        pendingScriptApiTest = true;
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_TITLE,
                                pendingAddonName + "-script-api-test.mcaddon");
                        startActivityForResult(intent, REQUEST_CREATE_SCRIPT_API_TEST);
                    } catch (java.io.IOException error) {
                        pendingAddonName = null;
                        pendingScriptApiTest = false;
                        append("Invalid add-on name: " + error.getMessage());
                    } catch (ActivityNotFoundException error) {
                        pendingAddonName = null;
                        pendingScriptApiTest = false;
                        append("Save picker is unavailable on this device.");
                    }
                })
                .show();
    }

    private void promptCreateAddon() {
        EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nameInput.setHint("Example: My Add-on");
        new AlertDialog.Builder(this)
                .setTitle("Create starter add-on")
                .setMessage("ASTRA will create a Behavior Pack and Resource Pack manifest scaffold.")
                .setView(nameInput)
                .setNegativeButton("Cancel", (dialog, which) -> { })
                .setPositiveButton("Continue", (dialog, which) -> {
                    try {
                        pendingAddonName = AddonTemplateBuilder.normalizeDisplayName(
                                nameInput.getText().toString());
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_TITLE, pendingAddonName + ".mcaddon");
                        startActivityForResult(intent, REQUEST_CREATE_ADDON);
                    } catch (java.io.IOException error) {
                        pendingAddonName = null;
                        append("Invalid add-on name: " + error.getMessage());
                    } catch (ActivityNotFoundException error) {
                        pendingAddonName = null;
                        append("Save picker is unavailable on this device.");
                    }
                })
                .show();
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
            details.setText(pack.name + "\n" + pack.type + " · " + pack.fileName
                    + "\nVersion: " + pack.version + " · " + pack.manifestCount + " manifest(s)\n" + pack.description);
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
            java.io.File archive = repository.getArchive(fileName);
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

    private void append(String message) { log.append("\n" + message); }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
