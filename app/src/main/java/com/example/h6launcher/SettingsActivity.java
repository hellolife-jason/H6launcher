package com.example.h6launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    private static final int REQUEST_LEFT_APP = 2001;
    private static final int REQUEST_RIGHT_APP = 2002;

    private ConfigManager configManager;
    private FrameLayout tabContent;
    private Button tabSplitApps;
    private Button tabAppearance;
    private int currentTab = 0;

    // Split apps tab views
    private View splitAppsView;
    private ImageView leftAppIcon;
    private TextView leftAppLabel;
    private ImageView rightAppIcon;
    private TextView rightAppLabel;

    private String leftPkg, leftCls, leftLbl;
    private String rightPkg, rightCls, rightLbl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        configManager = H6LauncherApp.getInstance().getConfigManager();

        tabContent = findViewById(R.id.tab_content);
        tabSplitApps = findViewById(R.id.tab_split_apps);
        tabAppearance = findViewById(R.id.tab_appearance);

        // Load split apps config
        leftPkg = configManager.getLeftAppPackage();
        leftCls = configManager.getLeftAppClass();
        leftLbl = configManager.getLeftAppLabel();
        rightPkg = configManager.getRightAppPackage();
        rightCls = configManager.getRightAppClass();
        rightLbl = configManager.getRightAppLabel();

        // Inflate tab contents
        splitAppsView = getLayoutInflater().inflate(R.layout.settings_tab_split_apps, tabContent, false);
        tabContent.addView(splitAppsView);

        View appearanceView = getLayoutInflater().inflate(R.layout.settings_tab_appearance, tabContent, false);
        appearanceView.setVisibility(View.GONE);
        tabContent.addView(appearanceView);

        initSplitAppsTab();
        selectTab(0);
    }

    private void initSplitAppsTab() {
        leftAppIcon = splitAppsView.findViewById(R.id.left_app_icon);
        leftAppLabel = splitAppsView.findViewById(R.id.left_app_label);
        rightAppIcon = splitAppsView.findViewById(R.id.right_app_icon);
        rightAppLabel = splitAppsView.findViewById(R.id.right_app_label);

        Button btnSelectLeft = splitAppsView.findViewById(R.id.btn_select_left);
        Button btnSelectRight = splitAppsView.findViewById(R.id.btn_select_right);
        Button btnSave = splitAppsView.findViewById(R.id.btn_save);

        // Restore saved selections
        if (leftPkg != null) {
            leftAppLabel.setText(leftLbl != null ? leftLbl : leftPkg);
            try {
                Drawable icon = getPackageManager().getApplicationIcon(leftPkg);
                leftAppIcon.setImageDrawable(icon);
            } catch (Exception e) {
                leftAppIcon.setImageResource(R.drawable.ic_add);
            }
        }

        if (rightPkg != null) {
            rightAppLabel.setText(rightLbl != null ? rightLbl : rightPkg);
            try {
                Drawable icon = getPackageManager().getApplicationIcon(rightPkg);
                rightAppIcon.setImageDrawable(icon);
            } catch (Exception e) {
                rightAppIcon.setImageResource(R.drawable.ic_add);
            }
        }

        btnSelectLeft.setOnClickListener(v -> {
            Intent intent = new Intent(this, AppSelectorActivity.class);
            startActivityForResult(intent, REQUEST_LEFT_APP);
        });

        btnSelectRight.setOnClickListener(v -> {
            Intent intent = new Intent(this, AppSelectorActivity.class);
            startActivityForResult(intent, REQUEST_RIGHT_APP);
        });

        btnSave.setOnClickListener(v -> {
            if (leftPkg == null && rightPkg == null) {
                Toast.makeText(this, "请至少选择一个应用", Toast.LENGTH_SHORT).show();
                return;
            }
            if (leftPkg != null) {
                configManager.setLeftApp(leftPkg, leftCls, leftLbl);
            }
            if (rightPkg != null) {
                configManager.setRightApp(rightPkg, rightCls, rightLbl);
            }
            Toast.makeText(this, "配置已保存", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        String packageName = data.getStringExtra("packageName");
        String className = data.getStringExtra("className");
        String label = data.getStringExtra("label");

        if (requestCode == REQUEST_LEFT_APP) {
            leftPkg = packageName;
            leftCls = className;
            leftLbl = label;
            leftAppLabel.setText(label);
            try {
                Drawable icon = getPackageManager().getApplicationIcon(packageName);
                leftAppIcon.setImageDrawable(icon);
            } catch (Exception e) {
                leftAppIcon.setImageResource(R.drawable.ic_add);
            }
        } else if (requestCode == REQUEST_RIGHT_APP) {
            rightPkg = packageName;
            rightCls = className;
            rightLbl = label;
            rightAppLabel.setText(label);
            try {
                Drawable icon = getPackageManager().getApplicationIcon(packageName);
                rightAppIcon.setImageDrawable(icon);
            } catch (Exception e) {
                rightAppIcon.setImageResource(R.drawable.ic_add);
            }
        }
    }

    public void onTabClick(View view) {
        int id = view.getId();
        if (id == R.id.tab_split_apps) {
            selectTab(0);
        } else if (id == R.id.tab_appearance) {
            selectTab(1);
        }
    }

    private void selectTab(int index) {
        currentTab = index;
        updateTabStyles();
        updateTabContent();
    }

    private void updateTabStyles() {
        if (currentTab == 0) {
            tabSplitApps.setBackgroundColor(getResources().getColor(R.color.colorPrimary));
            tabSplitApps.setTextColor(getResources().getColor(R.color.colorText));
            tabAppearance.setBackgroundColor(getResources().getColor(R.color.colorSurfaceLight));
            tabAppearance.setTextColor(getResources().getColor(R.color.colorTextSecondary));
        } else {
            tabAppearance.setBackgroundColor(getResources().getColor(R.color.colorPrimary));
            tabAppearance.setTextColor(getResources().getColor(R.color.colorText));
            tabSplitApps.setBackgroundColor(getResources().getColor(R.color.colorSurfaceLight));
            tabSplitApps.setTextColor(getResources().getColor(R.color.colorTextSecondary));
        }
    }

    private void updateTabContent() {
        for (int i = 0; i < tabContent.getChildCount(); i++) {
            View child = tabContent.getChildAt(i);
            child.setVisibility(i == currentTab ? View.VISIBLE : View.GONE);
        }
    }

    public void onClose(View view) {
        finish();
    }
}