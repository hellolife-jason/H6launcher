package com.example.h6launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final String TAG = "MainActivity";
    private static final String SETTINGS_PACKAGE_NAME = "com.example.h6launcher.settings";

    private DockView dockView;
    private SplitScreenLayout splitScreenLayout;
    private FrameLayout contentContainer;
    private View appListView;
    private GridView appGrid;
    private List<AppInfo> allApps;
    private ConfigManager configManager;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean freeformEnabled = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        configManager = H6LauncherApp.getInstance().getConfigManager();

        dockView = findViewById(R.id.dock_view);
        splitScreenLayout = findViewById(R.id.split_screen_layout);
        contentContainer = findViewById(R.id.content_container);

        initDock();
        initAppListView();
        initSplitScreen();

        dockView.setOnHomeToggleListener(this::onHomeToggle);

        ensureFreeform();
    }

    private void ensureFreeform() {
        if (!AppUtils.isFreeformWindowEnabled(this)) {
            boolean ok = AppUtils.enableFreeformMode(this);
            if (ok) {
                freeformEnabled = true;
                Log.d(TAG, "Freeform mode enabled by app");
            } else {
                freeformEnabled = false;
                Log.w(TAG, "Freeform mode NOT available. Apps will launch full-screen.");
                handler.postDelayed(() -> {
                    Toast.makeText(this,
                        "需要开启自由窗口模式，请执行：\n"
                        + "adb shell settings put global enable_freeform_support 1\n"
                        + "adb shell settings put global force_resizable_activities 1",
                        Toast.LENGTH_LONG).show();
                }, 1000);
            }
        } else {
            freeformEnabled = true;
            Log.d(TAG, "Freeform mode already enabled (both support + force_resize)");
        }
    }

    private void initDock() {
        dockView.setApps(getDefaultDockApps());
    }

    private void initSplitScreen() {
        splitScreenLayout.setOnRatioChangeListener(ratio -> {
            launchSplitApps();
        });

        // Wait for layout to complete before launching apps
        splitScreenLayout.getViewTreeObserver().addOnGlobalLayoutListener(
            new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    splitScreenLayout.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    Log.d(TAG, "SplitScreenLayout layout ready, launching apps");
                    launchSplitApps();
                }
            });
    }

    private void launchSplitApps() {
        if (splitScreenLayout.getVisibility() != View.VISIBLE) {
            return;
        }
        if (splitScreenLayout.getWidth() <= 0 || splitScreenLayout.getHeight() <= 0) {
            return;
        }

        handler.postDelayed(() -> {
            if (configManager.hasLeftApp()) {
                Rect bounds = splitScreenLayout.getLeftWindowBounds();
                Log.d(TAG, "Left window bounds: " + bounds + " freeform=" + freeformEnabled);
                if (bounds.width() > 0 && bounds.height() > 0) {
                    if (freeformEnabled) {
                        AppUtils.launchAppWithBounds(this,
                                configManager.getLeftAppPackage(),
                                configManager.getLeftAppClass(),
                                bounds);
                    } else {
                        AppUtils.launchApp(this,
                                configManager.getLeftAppPackage(),
                                configManager.getLeftAppClass());
                    }
                }
            }
            if (configManager.hasRightApp()) {
                Rect bounds = splitScreenLayout.getRightWindowBounds();
                Log.d(TAG, "Right window bounds: " + bounds + " freeform=" + freeformEnabled);
                if (bounds.width() > 0 && bounds.height() > 0) {
                    if (freeformEnabled) {
                        AppUtils.launchAppWithBounds(this,
                                configManager.getRightAppPackage(),
                                configManager.getRightAppClass(),
                                bounds);
                    } else {
                        AppUtils.launchApp(this,
                                configManager.getRightAppPackage(),
                                configManager.getRightAppClass());
                    }
                }
            }
        }, 300);
    }

    private void initAppListView() {
        appListView = getLayoutInflater().inflate(R.layout.app_list_content, null);
        appGrid = appListView.findViewById(R.id.app_grid);

        allApps = AppUtils.getInstalledApps(this);

        AppInfo settingsApp = new AppInfo();
        settingsApp.setPackageName(SETTINGS_PACKAGE_NAME);
        settingsApp.setClassName(SettingsActivity.class.getName());
        settingsApp.setLabel("桌面设置");
        settingsApp.setIcon(getResources().getDrawable(R.drawable.ic_settings));
        allApps.add(0, settingsApp);

        AppListAdapter adapter = new AppListAdapter();
        appGrid.setAdapter(adapter);

        appGrid.setOnItemClickListener((parent, view, position, id) -> {
            AppInfo app = allApps.get(position);
            if (SETTINGS_PACKAGE_NAME.equals(app.getPackageName())) {
                Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
                startActivity(intent);
            } else {
                launchApp(app);
            }
        });
    }

    private void launchApp(AppInfo app) {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(app.getPackageName());
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(intent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch app: " + app.getPackageName(), e);
        }
    }

    @Override
    public void onBackPressed() {
        if (appListView.getParent() != null) {
            showDesktop();
        } else {
            super.onBackPressed();
        }
    }

    private List<AppInfo> getDefaultDockApps() {
        List<AppInfo> apps = AppUtils.getInstalledApps(this);
        List<AppInfo> dockApps = new ArrayList<>();

        String[] defaultPackages = {
            "com.android.settings",
            "com.android.contacts",
            "com.android.dialer",
            "com.android.music",
            "com.android.camera"
        };

        for (String pkg : defaultPackages) {
            for (AppInfo app : apps) {
                if (app.getPackageName().equals(pkg)) {
                    dockApps.add(app);
                    break;
                }
            }
        }

        if (dockApps.isEmpty()) {
            dockApps.addAll(apps.subList(0, Math.min(5, apps.size())));
        }

        return dockApps;
    }

    private void onHomeToggle(boolean isHomeMode) {
        if (isHomeMode) {
            showDesktop();
        } else {
            showAppList();
        }
    }

    private void showDesktop() {
        if (appListView.getParent() != null) {
            ((ViewGroup) appListView.getParent()).removeView(appListView);
        }
        splitScreenLayout.setVisibility(View.VISIBLE);
        dockView.setHomeMode(true);
        launchSplitApps();
    }

    private void showAppList() {
        splitScreenLayout.setVisibility(View.GONE);
        if (appListView.getParent() == null) {
            contentContainer.addView(appListView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ));
        }
        dockView.setHomeMode(false);
    }

    private class AppListAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return allApps.size();
        }

        @Override
        public Object getItem(int position) {
            return allApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = getLayoutInflater().inflate(R.layout.app_item, parent, false);
            }

            ImageView iconView = view.findViewById(R.id.app_icon);
            TextView labelView = view.findViewById(R.id.app_label);

            AppInfo app = allApps.get(position);
            iconView.setImageDrawable(app.getIcon());
            labelView.setText(app.getLabel());

            return view;
        }
    }
}