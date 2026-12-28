package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";
    private TextView status;
    private Button launchButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        int padding = dp(24);
        root.setPadding(padding, padding, padding, padding);

        TextView title = new TextView(this);
        title.setText("ASTRA Launcher");
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setTextSize(15);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2);
        statusParams.topMargin = dp(16);
        root.addView(status, statusParams);

        launchButton = new Button(this);
        launchButton.setText("Launch Minecraft");
        launchButton.setOnClickListener(view -> launchMinecraft());
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, -2);
        buttonParams.topMargin = dp(16);
        root.addView(launchButton, buttonParams);

        Button scriptsButton = new Button(this);
        scriptsButton.setText("ModPE Script Manager");
        scriptsButton.setOnClickListener(view ->
                startActivity(new Intent(this, ScriptManagerActivity.class)));
        root.addView(scriptsButton, buttonParams);

        Button inspectInstalledButton = new Button(this);
        inspectInstalledButton.setText("Analyze Installed MCBE Binary");
        inspectInstalledButton.setOnClickListener(view -> inspectInstalledMinecraft());
        root.addView(inspectInstalledButton, buttonParams);

        Button inspectSoButton = new Button(this);
        inspectSoButton.setText("Inspect libminecraftpe.so");
        inspectSoButton.setOnClickListener(view -> chooseNativeLibraryForInspection());
        root.addView(inspectSoButton, buttonParams);

        Button inspectApkButton = new Button(this);
        inspectApkButton.setText("Inspect MCPE APK (offline)");
        inspectApkButton.setOnClickListener(view -> chooseApkForInspection());
        root.addView(inspectApkButton, buttonParams);

        Button packsButton = new Button(this);
        packsButton.setText("Resource / Behavior Packs");
        packsButton.setOnClickListener(view ->
                startActivity(new Intent(this, PackManagerActivity.class)));
        root.addView(packsButton, buttonParams);

        setContentView(root);
        NativeEngineBridge.initialize();
        refreshInstallState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshInstallState();
    }

    private void refreshInstallState() {
        boolean installed = getPackageManager().getLaunchIntentForPackage(MINECRAFT_PACKAGE) != null;
        String gameStatus = installed ? "Minecraft Bedrock detected."
                : "Minecraft Bedrock is not installed or has no launch activity.";
        status.setText(gameStatus + "\n\n" + GameTargetInspector.inspect(this)
                + "\n\n" + NativePortBridge.getBuildInfo()
                + "\n\n" + NativeEngineBridge.getStatus());
        launchButton.setEnabled(installed);
    }

    private void inspectInstalledMinecraft() {
        status.setText("Reading installed Minecraft package and inspecting native library…");
        new Thread(() -> {
            String report = ApkPatchInspector.inspectInstalled(this, MINECRAFT_PACKAGE);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) status.setText(report);
            });
        }, "astra-installed-mcbe-inspector").start();
    }

    private void chooseNativeLibraryForInspection() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, 7102);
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
        if ((requestCode == 7101 || requestCode == 7102)
                && resultCode == RESULT_OK && data != null && data.getData() != null) {
            boolean nativeLibrary = requestCode == 7102;
            status.setText(nativeLibrary ? "Inspecting native library offline…" : "Inspecting APK offline…");
            android.net.Uri selectedUri = data.getData();
            new Thread(() -> {
                String report = nativeLibrary
                        ? ApkPatchInspector.inspectNativeLibrary(this, selectedUri)
                        : ApkPatchInspector.inspect(this, selectedUri);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) status.setText(report);
                });
            }, "astra-apk-inspector").start();
        }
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
