package com.example.h6launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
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
    private static final int CAPTION_BAR_HEIGHT_DP = 32;
    private static final int FRAME_CORNER_RADIUS_DP = 10;
    private static final int FRAME_BORDER_WIDTH_DP = 2;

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

    // App list mode flag
    private boolean showingAppList = false;

    // Position check
    private Runnable positionCheckRunnable;

    // WindowManager
    private WindowManager windowManager;

    // Frame overlays (氢桌面悬浮容器: visual frame with rounded corners)
    private View leftFrameOverlay;
    private View rightFrameOverlay;
    private WindowManager.LayoutParams leftFrameParams;
    private WindowManager.LayoutParams rightFrameParams;

    // Caption bar overlays (prevent dragging)
    private View leftCaptionOverlay;
    private View rightCaptionOverlay;
    private WindowManager.LayoutParams leftCaptionParams;
    private WindowManager.LayoutParams rightCaptionParams;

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
        if (showingAppList) {
            showingAppList = false;
            return;
        }
        if (Intent.ACTION_MAIN.equals(intent.getAction())) {
            showDesktop();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (splitAppsLaunched && dockView.isHomeMode()) {
            refreshTaskIds();
            resizeRunningTasks();
            startPositionCheck();
            addAllOverlays();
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
        stopPositionCheck();
        removeAllOverlays();
    }

    private void ensureFreeform() {
        if (!AppUtils.isFreeformWindowEnabled(this)) {
            boolean ok = AppUtils.enableFreeformMode(this);
            if (ok) {
                freeformEnabled = true;
                Log.d(TAG, "Freeform mode enabled by app");
            } else {
                freeformEnabled = false;
                Log.w(TAG, "Freeform mode NOT available.");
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
            Log.d(TAG, "Freeform mode already enabled");
        }
    }

    private void initDock() {
        dockView.setApps(getDefaultDockApps());
    }

    private void initSplitScreen() {
        splitScreenLayout.setOnRatioChangeListener(ratio -> {
            resizeRunningTasks();
            updateAllOverlays();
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
                handler.postDelayed(() -> {
                    refreshTaskIds();
                    splitAppsLaunched = true;
                    startPositionCheck();
                    addAllOverlays();
                }, 800);
            } else {
                splitAppsLaunched = true;
                startPositionCheck();
                addAllOverlays();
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
                AppUtils.resizeTask(this, leftTaskId, splitScreenLayout.getLeftWindowBounds());
            }
            if (rightTaskId >= 0) {
                AppUtils.resizeTask(this, rightTaskId, splitScreenLayout.getRightWindowBounds());
            }
        }, 100);
    }

    // ==================== Position Check (100ms aggressive) ====================

    private void startPositionCheck() {
        stopPositionCheck();
        positionCheckRunnable = new Runnable() {
            @Override
            public void run() {
                if (splitScreenLayout.getVisibility() != View.VISIBLE) return;
                if (leftTaskId >= 0) {
                    AppUtils.resizeTask(MainActivity.this, leftTaskId,
                            splitScreenLayout.getLeftWindowBounds());
                }
                if (rightTaskId >= 0) {
                    AppUtils.resizeTask(MainActivity.this, rightTaskId,
                            splitScreenLayout.getRightWindowBounds());
                }
                handler.postDelayed(this, 100);
            }
        };
        handler.postDelayed(positionCheckRunnable, 100);
    }

    private void stopPositionCheck() {
        if (positionCheckRunnable != null) {
            handler.removeCallbacks(positionCheckRunnable);
            positionCheckRunnable = null;
        }
    }

    // ==================== Frame Overlays (氢桌面悬浮容器) ====================

    private void addFrameOverlays() {
        if (leftFrameOverlay != null || rightFrameOverlay != null) return;
        if (splitScreenLayout.getVisibility() != View.VISIBLE) return;

        splitScreenLayout.post(() -> {
            int cornerRadius = dpToPx(FRAME_CORNER_RADIUS_DP);
            int borderWidth = dpToPx(FRAME_BORDER_WIDTH_DP);

            // Left frame overlay
            Rect leftBounds = splitScreenLayout.getLeftWindowBounds();
            if (leftBounds.width() > 0) {
                leftFrameOverlay = new View(this);
                GradientDrawable leftBg = new GradientDrawable();
                leftBg.setShape(GradientDrawable.RECTANGLE);
                leftBg.setCornerRadius(cornerRadius);
                leftBg.setStroke(borderWidth, 0x33FFFFFF);
                leftBg.setColor(Color.TRANSPARENT);
                leftFrameOverlay.setBackground(leftBg);

                leftFrameParams = new WindowManager.LayoutParams(
                        leftBounds.width(),
                        leftBounds.height(),
                        leftBounds.left,
                        leftBounds.top,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                );
                leftFrameParams.gravity = Gravity.TOP | Gravity.LEFT;
                try {
                    windowManager.addView(leftFrameOverlay, leftFrameParams);
                    Log.d(TAG, "Left frame overlay added");
                } catch (Exception e) {
                    Log.w(TAG, "Left frame overlay failed: " + e.getMessage());
                    leftFrameOverlay = null;
                }
            }

            // Right frame overlay
            Rect rightBounds = splitScreenLayout.getRightWindowBounds();
            if (rightBounds.width() > 0) {
                rightFrameOverlay = new View(this);
                GradientDrawable rightBg = new GradientDrawable();
                rightBg.setShape(GradientDrawable.RECTANGLE);
                rightBg.setCornerRadius(cornerRadius);
                rightBg.setStroke(borderWidth, 0x33FFFFFF);
                rightBg.setColor(Color.TRANSPARENT);
                rightFrameOverlay.setBackground(rightBg);

                rightFrameParams = new WindowManager.LayoutParams(
                        rightBounds.width(),
                        rightBounds.height(),
                        rightBounds.left,
                        rightBounds.top,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                );
                rightFrameParams.gravity = Gravity.TOP | Gravity.LEFT;
                try {
                    windowManager.addView(rightFrameOverlay, rightFrameParams);
                    Log.d(TAG, "Right frame overlay added");
                } catch (Exception e) {
                    Log.w(TAG, "Right frame overlay failed: " + e.getMessage());
                    rightFrameOverlay = null;
                }
            }
        });
    }

    private void updateFrameOverlays() {
        if (leftFrameOverlay == null && rightFrameOverlay == null) return;

        if (leftFrameOverlay != null && leftFrameParams != null) {
            Rect leftBounds = splitScreenLayout.getLeftWindowBounds();
            leftFrameParams.x = leftBounds.left;
            leftFrameParams.y = leftBounds.top;
            leftFrameParams.width = leftBounds.width();
            leftFrameParams.height = leftBounds.height();
            try {
                windowManager.updateViewLayout(leftFrameOverlay, leftFrameParams);
            } catch (Exception e) {
                Log.w(TAG, "Update left frame overlay failed: " + e.getMessage());
            }
        }

        if (rightFrameOverlay != null && rightFrameParams != null) {
            Rect rightBounds = splitScreenLayout.getRightWindowBounds();
            rightFrameParams.x = rightBounds.left;
            rightFrameParams.y = rightBounds.top;
            rightFrameParams.width = rightBounds.width();
            rightFrameParams.height = rightBounds.height();
            try {
                windowManager.updateViewLayout(rightFrameOverlay, rightFrameParams);
            } catch (Exception e) {
                Log.w(TAG, "Update right frame overlay failed: " + e.getMessage());
            }
        }
    }

    private void removeFrameOverlays() {
        if (leftFrameOverlay != null) {
            try { windowManager.removeView(leftFrameOverlay); } catch (Exception e) {}
            leftFrameOverlay = null;
            leftFrameParams = null;
        }
        if (rightFrameOverlay != null) {
            try { windowManager.removeView(rightFrameOverlay); } catch (Exception e) {}
            rightFrameOverlay = null;
            rightFrameParams = null;
        }
    }

    // ==================== Caption Bar Overlays (anti-drag) ====================

    private void addCaptionOverlays() {
        if (leftCaptionOverlay != null || rightCaptionOverlay != null) return;
        if (splitScreenLayout.getVisibility() != View.VISIBLE) return;

        splitScreenLayout.post(() -> {
            int captionH = dpToPx(CAPTION_BAR_HEIGHT_DP);

            Rect leftBounds = splitScreenLayout.getLeftWindowBounds();
            if (leftBounds.width() > 0) {
                leftCaptionOverlay = new View(this);
                leftCaptionOverlay.setBackgroundColor(0x00000000);
                leftCaptionParams = new WindowManager.LayoutParams(
                        leftBounds.width(), captionH, leftBounds.left, leftBounds.top,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                );
                leftCaptionParams.gravity = Gravity.TOP | Gravity.LEFT;
                try {
                    windowManager.addView(leftCaptionOverlay, leftCaptionParams);
                    Log.d(TAG, "Left caption overlay added");
                } catch (Exception e) {
                    Log.w(TAG, "Left caption overlay failed: " + e.getMessage());
                    leftCaptionOverlay = null;
                }
            }

            Rect rightBounds = splitScreenLayout.getRightWindowBounds();
            if (rightBounds.width() > 0) {
                rightCaptionOverlay = new View(this);
                rightCaptionOverlay.setBackgroundColor(0x00000000);
                rightCaptionParams = new WindowManager.LayoutParams(
                        rightBounds.width(), captionH, rightBounds.left, rightBounds.top,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                );
                rightCaptionParams.gravity = Gravity.TOP | Gravity.LEFT;
                try {
                    windowManager.addView(rightCaptionOverlay, rightCaptionParams);
                    Log.d(TAG, "Right caption overlay added");
                } catch (Exception e) {
                    Log.w(TAG, "Right caption overlay failed: " + e.getMessage());
                    rightCaptionOverlay = null;
                }
            }
        });
    }

    private void updateCaptionOverlays() {
        if (leftCaptionOverlay == null && rightCaptionOverlay == null) return;

        if (leftCaptionOverlay != null && leftCaptionParams != null) {
            Rect leftBounds = splitScreenLayout.getLeftWindowBounds();
            leftCaptionParams.x = leftBounds.left;
            leftCaptionParams.y = leftBounds.top;
            leftCaptionParams.width = leftBounds.width();
            try {
                windowManager.updateViewLayout(leftCaptionOverlay, leftCaptionParams);
            } catch (Exception e) { /* ignore */ }
        }

        if (rightCaptionOverlay != null && rightCaptionParams != null) {
            Rect rightBounds = splitScreenLayout.getRightWindowBounds();
            rightCaptionParams.x = rightBounds.left;
            rightCaptionParams.y = rightBounds.top;
            rightCaptionParams.width = rightBounds.width();
            try {
                windowManager.updateViewLayout(rightCaptionOverlay, rightCaptionParams);
            } catch (Exception e) { /* ignore */ }
        }
    }

    private void removeCaptionOverlays() {
        if (leftCaptionOverlay != null) {
            try { windowManager.removeView(leftCaptionOverlay); } catch (Exception e) {}
            leftCaptionOverlay = null;
            leftCaptionParams = null;
        }
        if (rightCaptionOverlay != null) {
            try { windowManager.removeView(rightCaptionOverlay); } catch (Exception e) {}
            rightCaptionOverlay = null;
            rightCaptionParams = null;
        }
    }

    // ==================== Unified Overlay Management ====================

    private void addAllOverlays() {
        addFrameOverlays();
        addCaptionOverlays();
    }

    private void updateAllOverlays() {
        updateFrameOverlays();
        updateCaptionOverlays();
    }

    private void removeAllOverlays() {
        removeFrameOverlays();
        removeCaptionOverlays();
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
            "com.android.settings", "com.android.contacts",
            "com.android.dialer", "com.android.music", "com.android.camera"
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

        if (!freeformEnabled || !splitAppsLaunched) {
            launchSplitApps();
            return;
        }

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
            removeAllOverlays();
            launchSplitApps();
        } else {
            resizeRunningTasks();
            startPositionCheck();
            addAllOverlays();
        }
    }

    private void showAppList() {
        splitScreenLayout.setVisibility(View.GONE);
        stopPositionCheck();
        removeAllOverlays();

        if (appListView.getParent() == null) {
            contentContainer.addView(appListView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ));
        }
        dockView.setHomeMode(false);

        showingAppList = true;
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(intent);
    }

    private int dpToPx(int dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp,
                getResources().getDisplayMetrics());
    }

    private class AppListAdapter extends BaseAdapter {
        @Override
        public int getCount() { return allApps.size(); }

        @Override
        public Object getItem(int position) { return allApps.get(position); }

        @Override
        public long getItemId(int position) { return position; }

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