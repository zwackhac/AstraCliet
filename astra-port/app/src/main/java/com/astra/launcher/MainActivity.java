package com.astra.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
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
        LinearLayout.LayoutParams statusParams =
                new LinearLayout.LayoutParams(-1, -2);
        statusParams.topMargin = dp(20);
        root.addView(status, statusParams);

        launchButton = new Button(this);
        launchButton.setText("Launch Minecraft");
        launchButton.setOnClickListener(view -> launchMinecraft());
        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(-1, -2);
        buttonParams.topMargin = dp(24);
        root.addView(launchButton, buttonParams);

        setContentView(root);
        refreshInstallState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshInstallState();
    }

    private void refreshInstallState() {
        Intent launchIntent = getPackageManager()
                .getLaunchIntentForPackage(MINECRAFT_PACKAGE);
        boolean installed = launchIntent != null;
        status.setText(installed
                ? "Minecraft Bedrock detected."
                : "Minecraft Bedrock is not installed or has no launch activity.");
        launchButton.setEnabled(installed);
    }

    private void launchMinecraft() {
        Intent launchIntent = getPackageManager()
                .getLaunchIntentForPackage(MINECRAFT_PACKAGE);
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launchIntent);
        } else {
            refreshInstallState();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
