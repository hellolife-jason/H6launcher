package com.example.h6launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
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

    // Task tracking
    private int leftTaskId = -1;
    private int rightTaskId = -1;
    private boolean splitAppsLaunched = false;

    // Divider overlay
    private View dividerOverlay;
    private WindowManager windowManager;
    private WindowManager.LayoutParams overlayParams;
    private boolean isDraggingOverlay = false;
    private float dragStartRawX;
    private float dragStartRatio;

    // Periodic position check to prevent window dragging
    private Runnable positionCheckRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        configManager = H6LauncherApp.getInstance().getConfigManager();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        dockView = findViewById(R.id.dock_view);
        splitScreenLayout = findViewById(R.id.split_screen_layout);
        contentContainer = findViewById(R.id.content_container);

        initDock();
        initAppListView();
        initSplitScreen();

        dockView.setOnHomeToggleListener(this::onHomeToggle);

        ensureFreeform();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (Intent.ACTION_MAIN.equals(intent.getAction())) {
            showDesktop();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (splitAppsLaunched && dockView.isHomeMode()) {
            bringSplitAppsToFront();
            addDividerOverlay();
            startPositionCheck();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPositionCheck();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        removeDividerOverlay();
        stopPositionCheck();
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
            resizeRunningTasks();
        });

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

    // ==================== Split App Launch & Task Management ====================

    private void launchSplitApps() {
        if (splitScreenLayout.getVisibility() != View.VISIBLE) return;
        if (splitScreenLayout.getWidth() <= 0 || splitScreenLayout.getHeight() <= 0) return;

        if (!freeformEnabled) {
            handler.postDelayed(() -> {
                if (configManager.hasLeftApp()) {
                    AppUtils.launchApp(this, configManager.getLeftAppPackage(), configManager.getLeftAppClass());
                }
                if (configManager.hasRightApp()) {
                    AppUtils.launchApp(this, configManager.getRightAppPackage(), configManager.getRightAppClass());
                }
            }, 300);
            return;
        }

        handler.postDelayed(() -> {
            boolean launchedAny = false;

            if (configManager.hasLeftApp()) {
                String pkg = configManager.getLeftAppPackage();
                // Check if already running
                leftTaskId = AppUtils.findTaskId(this, pkg);
                if (leftTaskId < 0 || !AppUtils.isTaskRunning(this, leftTaskId)) {
                    Rect bounds = splitScreenLayout.getLeftWindowBounds();
                    Log.d(TAG, "Launching left app: " + pkg + " bounds=" + bounds);
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        AppUtils.launchAppWithBounds(this, pkg, configManager.getLeftAppClass(), bounds);
                        launchedAny = true;
                    }
                } else {
                    Log.d(TAG, "Left app already running, taskId=" + leftTaskId);
                    resizeTaskToBounds(leftTaskId, splitScreenLayout.getLeftWindowBounds());
                }
            }

            if (configManager.hasRightApp()) {
                String pkg = configManager.getRightAppPackage();
                rightTaskId = AppUtils.findTaskId(this, pkg);
                if (rightTaskId < 0 || !AppUtils.isTaskRunning(this, rightTaskId)) {
                    Rect bounds = splitScreenLayout.getRightWindowBounds();
                    Log.d(TAG, "Launching right app: " + pkg + " bounds=" + bounds);
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        AppUtils.launchAppWithBounds(this, pkg, configManager.getRightAppClass(), bounds);
                        launchedAny = true;
                    }
                } else {
                    Log.d(TAG, "Right app already running, taskId=" + rightTaskId);
                    resizeTaskToBounds(rightTaskId, splitScreenLayout.getRightWindowBounds());
                }
            }

            if (launchedAny) {
                // Give tasks time to start, then refresh task IDs
                handler.postDelayed(() -> {
                    refreshTaskIds();
                    splitAppsLaunched = true;
                    addDividerOverlay();
                    startPositionCheck();
                }, 800);
            } else {
                splitAppsLaunched = true;
                addDividerOverlay();
                startPositionCheck();
            }
        }, 300);
    }

    private void refreshTaskIds() {
        if (configManager.hasLeftApp()) {
            leftTaskId = AppUtils.findTaskId(this, configManager.getLeftAppPackage());
        }
        if (configManager.hasRightApp()) {
            rightTaskId = AppUtils.findTaskId(this, configManager.getRightAppPackage());
        }
        Log.d(TAG, "Task IDs refreshed: left=" + leftTaskId + " right=" + rightTaskId);
    }

    private void resizeTaskToBounds(int taskId, Rect bounds) {
        if (taskId < 0 || bounds == null) return;
        AppUtils.resizeTask(this, taskId, bounds);
    }

    private void resizeRunningTasks() {
        if (!splitAppsLaunched) return;
        handler.postDelayed(() -> {
            refreshTaskIds();
            if (leftTaskId >= 0) {
                Rect bounds = splitScreenLayout.getLeftWindowBounds();
                AppUtils.resizeTask(this, leftTaskId, bounds);
            }
            if (rightTaskId >= 0) {
                Rect bounds = splitScreenLayout.getRightWindowBounds();
                AppUtils.resizeTask(this, rightTaskId, bounds);
            }
            updateDividerOverlay();
        }, 100);
    }

    private void bringSplitAppsToFront() {
        if (!splitAppsLaunched) return;
        refreshTaskIds();

        // Move tasks to front and resize to current bounds
        if (leftTaskId >= 0) {
            AppUtils.moveTaskToFront(this, leftTaskId);
            Rect bounds = splitScreenLayout.getLeftWindowBounds();
            AppUtils.resizeTask(this, leftTaskId, bounds);
        }
        if (rightTaskId >= 0) {
            AppUtils.moveTaskToFront(this, rightTaskId);
            Rect bounds = splitScreenLayout.getRightWindowBounds();
            AppUtils.resizeTask(this, rightTaskId, bounds);
        }

        addDividerOverlay();
        startPositionCheck();
    }

    // ==================== Divider Overlay ====================

    private void addDividerOverlay() {
        if (dividerOverlay != null) return;
        if (splitScreenLayout.getVisibility() != View.VISIBLE) return;

        splitScreenLayout.post(() -> {
            Rect dividerRect = splitScreenLayout.getDividerScreenRect();
            if (dividerRect.width() <= 0 || dividerRect.height() <= 0) return;

            dividerOverlay = new View(this);
            dividerOverlay.setBackgroundColor(0x00000000); // fully transparent

            overlayParams = new WindowManager.LayoutParams(
                    dividerRect.width(),
                    dividerRect.height(),
                    dividerRect.left,
                    dividerRect.top,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            overlayParams.gravity = Gravity.TOP | Gravity.LEFT;

            dividerOverlay.setOnTouchListener((v, event) -> {
                return handleOverlayTouch(event);
            });

            try {
                windowManager.addView(dividerOverlay, overlayParams);
                Log.d(TAG, "Divider overlay added at " + dividerRect);
            } catch (Exception e) {
                Log.w(TAG, "Failed to add divider overlay: " + e.getMessage());
                dividerOverlay = null;
            }
        });
    }

    private void updateDividerOverlay() {
        if (dividerOverlay == null || overlayParams == null) return;
        splitScreenLayout.post(() -> {
            Rect dividerRect = splitScreenLayout.getDividerScreenRect();
            if (dividerRect.width() <= 0 || dividerRect.height() <= 0) return;
            overlayParams.x = dividerRect.left;
            overlayParams.y = dividerRect.top;
            overlayParams.width = dividerRect.width();
            overlayParams.height = dividerRect.height();
            try {
                windowManager.updateViewLayout(dividerOverlay, overlayParams);
            } catch (Exception e) {
                Log.w(TAG, "Failed to update divider overlay: " + e.getMessage());
            }
        });
    }

    private void removeDividerOverlay() {
        if (dividerOverlay != null) {
            try {
                windowManager.removeView(dividerOverlay);
            } catch (Exception e) {
                Log.w(TAG, "Failed to remove divider overlay: " + e.getMessage());
            }
            dividerOverlay = null;
            overlayParams = null;
        }
    }

    private boolean handleOverlayTouch(MotionEvent event) {
        float rawX = event.getRawX();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                isDraggingOverlay = true;
                dragStartRawX = rawX;
                dragStartRatio = splitScreenLayout.getRatio();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (isDraggingOverlay) {
                    float deltaX = rawX - dragStartRawX;
                    int gapPx = splitScreenLayout.getGapPx();
                    int marginPx = splitScreenLayout.getMarginPx();
                    int availableWidth = splitScreenLayout.getWidth() - marginPx * 2 - gapPx;
                    if (availableWidth > 0) {
                        float deltaRatio = deltaX / availableWidth;
                        float newRatio = dragStartRatio + deltaRatio;
                        newRatio = Math.max(0.2f, Math.min(0.8f, newRatio));
                        splitScreenLayout.setRatio(newRatio);
                        updateDividerOverlay();
                    }
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (isDraggingOverlay) {
                    isDraggingOverlay = false;
                    resizeRunningTasks();
                    return true;
                }
                break;
        }
        return false;
    }

    // ==================== Position Check (Prevent Window Dragging) ====================

    private void startPositionCheck() {
        stopPositionCheck();
        positionCheckRunnable = new Runnable() {
            @Override
            public void run() {
                if (splitScreenLayout.getVisibility() != View.VISIBLE) return;
                refreshTaskIds();
                if (leftTaskId >= 0) {
                    Rect bounds = splitScreenLayout.getLeftWindowBounds();
                    AppUtils.resizeTask(MainActivity.this, leftTaskId, bounds);
                }
                if (rightTaskId >= 0) {
                    Rect bounds = splitScreenLayout.getRightWindowBounds();
                    AppUtils.resizeTask(MainActivity.this, rightTaskId, bounds);
                }
                handler.postDelayed(this, 500);
            }
        };
        handler.postDelayed(positionCheckRunnable, 500);
    }

    private void stopPositionCheck() {
        if (positionCheckRunnable != null) {
            handler.removeCallbacks(positionCheckRunnable);
            positionCheckRunnable = null;
        }
    }

    // ==================== App List ====================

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

    // ==================== Home Toggle ====================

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

        // Always verify if apps are running and re-launch if needed
        if (!freeformEnabled || !splitAppsLaunched) {
            launchSplitApps();
            return;
        }

        // Check if previously launched apps are still running
        refreshTaskIds();
        boolean leftRunning = leftTaskId >= 0 && AppUtils.isTaskRunning(this, leftTaskId);
        boolean rightRunning = rightTaskId >= 0 && AppUtils.isTaskRunning(this, rightTaskId);

        boolean needReload = false;
        if (configManager.hasLeftApp() && !leftRunning) {
            Log.d(TAG, "Left app not running, will re-launch");
            needReload = true;
        }
        if (configManager.hasRightApp() && !rightRunning) {
            Log.d(TAG, "Right app not running, will re-launch");
            needReload = true;
        }

        if (needReload) {
            splitAppsLaunched = false;
            launchSplitApps();
        } else {
            bringSplitAppsToFront();
        }
    }

    private void showAppList() {
        splitScreenLayout.setVisibility(View.GONE);
        removeDividerOverlay();
        stopPositionCheck();

        // Move split apps to background so app list is visible
        if (splitAppsLaunched) {
            refreshTaskIds();
            if (leftTaskId >= 0) {
                AppUtils.moveTaskToBack(this, leftTaskId);
            }
            if (rightTaskId >= 0) {
                AppUtils.moveTaskToBack(this, rightTaskId);
            }
        }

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