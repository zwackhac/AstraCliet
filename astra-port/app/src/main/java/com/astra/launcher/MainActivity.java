package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";
    private TextView status;
    private Button launchButton;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.TOP);
        int padding = dp(20);
        root.setPadding(padding, dp(16), padding, dp(24));
        scroll.addView(root);

        Button homeButton = addButton(root, "← HOME / RESET STATUS", view -> {
            refreshInstallState();
            scroll.smoothScrollTo(0, 0);
        });

        TextView title = new TextView(this);
        title.setText("ASTRA");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(8);
        root.addView(title, titleParams);

        TextView subtitle = new TextView(this);
        subtitle.setText("Minecraft Bedrock launcher · ARMv7");
        subtitle.setTextSize(14);
        subtitle.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(4);
        root.addView(subtitle, subtitleParams);

        TextView section = new TextView(this);
        section.setText("GAME STATUS");
        section.setTextSize(12);
        section.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams sectionParams = matchWrap();
        sectionParams.topMargin = dp(16);
        root.addView(section, sectionParams);

        status = new TextView(this);
        status.setTextSize(14);
        status.setGravity(Gravity.START);
        status.setTextIsSelectable(true);
        status.setMaxLines(8);
        status.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(0xFFF0F2F5);
        panel.setCornerRadius(dp(12));
        status.setBackground(panel);
        LinearLayout.LayoutParams statusParams = matchWrap();
        statusParams.topMargin = dp(8);
        root.addView(status, statusParams);

        launchButton = addButton(root, "PLAY MINECRAFT", view -> launchMinecraft());
        addButton(root, "MODPE SCRIPT MANAGER", view ->
                startActivity(new Intent(this, ScriptManagerActivity.class)));
        addButton(root, "RESOURCE / BEHAVIOR PACKS", view ->
                startActivity(new Intent(this, PackManagerActivity.class)));

        TextView tools = new TextView(this);
        tools.setText("DIAGNOSTICS & TOOLS");
        tools.setTextSize(12);
        tools.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams toolsParams = matchWrap();
        toolsParams.topMargin = dp(18);
        root.addView(tools, toolsParams);

        addButton(root, "Analyze installed MCBE", view -> inspectInstalledMinecraft());
        addButton(root, "Inspect libminecraftpe.so", view -> chooseNativeLibraryForInspection());
        addButton(root, "Inspect MCPE APK (offline)", view -> chooseApkForInspection());

        setContentView(scroll);
        NativeEngineBridge.initialize();
        refreshInstallState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshInstallState();
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private Button addButton(LinearLayout parent, String label,
                             android.view.View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(8);
        parent.addView(button, params);
        return button;
    }

    private void showStatus(String value) {
        status.setText(value);
    }

    private void refreshInstallState() {
        boolean installed = getPackageManager()
                .getLaunchIntentForPackage(MINECRAFT_PACKAGE) != null;
        String gameStatus = installed ? "Minecraft Bedrock detected."
                : "Minecraft Bedrock is not installed or has no launch activity.";
        showStatus(gameStatus + "\n\n" + GameTargetInspector.inspect(this)
                + "\n\n" + NativePortBridge.getBuildInfo()
                + "\n\n" + NativeEngineBridge.getStatus());
        launchButton.setEnabled(installed);
    }

    private void inspectInstalledMinecraft() {
        showStatus("Reading installed Minecraft package and inspecting native library…");
        new Thread(() -> {
            String report = ApkPatchInspector.inspectInstalled(this, MINECRAFT_PACKAGE);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) showStatus(report);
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
            showStatus(nativeLibrary
                    ? "Inspecting native library offline…"
                    : "Inspecting APK offline…");
            android.net.Uri selectedUri = data.getData();
            new Thread(() -> {
                String report = nativeLibrary
                        ? ApkPatchInspector.inspectNativeLibrary(this, selectedUri)
                        : ApkPatchInspector.inspect(this, selectedUri);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) showStatus(report);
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
