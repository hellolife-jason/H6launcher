package com.example.h6launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.app.ActivityManager.RecentTaskInfo;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class AppUtils {
    private static final String TAG = "AppUtils";

    public static List<AppInfo> getInstalledApps(Context context) {
        List<AppInfo> apps = new ArrayList<>();
        PackageManager pm = context.getPackageManager();

        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> resolveInfos = pm.queryIntentActivities(mainIntent, 0);

        for (ResolveInfo info : resolveInfos) {
            try {
                String packageName = info.activityInfo.packageName;
                String className = info.activityInfo.name;
                String label = info.loadLabel(pm).toString();

                if (label == null || label.isEmpty()) {
                    label = packageName;
                }

                AppInfo appInfo = new AppInfo();
                appInfo.setPackageName(packageName);
                appInfo.setClassName(className);
                appInfo.setLabel(label);
                appInfo.setIcon(info.loadIcon(pm));

                apps.add(appInfo);
            } catch (Exception e) {
                Log.e(TAG, "Error loading app info", e);
            }
        }

        return apps;
    }

    public static void launchApp(Context context, String packageName, String className) {
        try {
            Intent intent = new Intent();
            intent.setClassName(packageName, className);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch app: " + packageName, e);
        }
    }

    // WINDOWING_MODE_FREEFORM = 5 (from android.app.WindowConfiguration, hidden API)
    private static final int WINDOWING_MODE_FREEFORM = 5;

    public static boolean launchAppWithBounds(Context context, String packageName, String className, Rect bounds) {
        Log.d(TAG, "launchAppWithBounds: " + packageName + " bounds=" + bounds);
        try {
            if (!isFreeformWindowEnabled(context)) {
                Log.w(TAG, "Freeform window mode is NOT enabled, bounds will be ignored");
                return false;
            }

            Intent intent = new Intent();
            intent.setClassName(packageName, className);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                ActivityOptions options = ActivityOptions.makeBasic();

                // Force the activity into freeform windowing mode (hidden API, use reflection)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        Method method = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
                        method.invoke(options, WINDOWING_MODE_FREEFORM);
                    } catch (Exception e) {
                        Log.w(TAG, "setLaunchWindowingMode reflection failed: " + e.getMessage());
                    }
                }

                options.setLaunchBounds(bounds);
                context.startActivity(intent, options.toBundle());
                Log.d(TAG, "Launched " + packageName + " with bounds: " + bounds + " windowingMode=FREEFORM");
                return true;
            } else {
                context.startActivity(intent);
                return false;
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch app with bounds: " + packageName, e);
            launchApp(context, packageName, className);
            return false;
        }
    }

    public static boolean isFreeformWindowEnabled(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return false;
        }
        try {
            int freeform = Settings.Global.getInt(context.getContentResolver(), "enable_freeform_support", 0);
            int forceResize = Settings.Global.getInt(context.getContentResolver(), "force_resizable_activities", 0);
            return freeform == 1 && forceResize == 1;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean enableFreeformMode(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return false;
        }
        try {
            Settings.Global.putInt(context.getContentResolver(), "enable_freeform_support", 1);
            Settings.Global.putInt(context.getContentResolver(), "force_resizable_activities", 1);
            Log.d(TAG, "Freeform window mode enabled successfully");
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "No WRITE_SECURE_SETTINGS permission. Cannot enable freeform.");
            Log.w(TAG, "Please run: adb shell settings put global enable_freeform_support 1");
            return false;
        } catch (Exception e) {
            Log.w(TAG, "Cannot enable freeform: " + e.getMessage());
            return false;
        }
    }

    /**
     * Find the task ID for a running package using AppTask list.
     */
    public static int findTaskId(Context context, String packageName) {
        if (packageName == null) return -1;
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return -1;
        try {
            List<ActivityManager.AppTask> tasks = am.getAppTasks();
            for (ActivityManager.AppTask task : tasks) {
                RecentTaskInfo info = task.getTaskInfo();
                if (info.baseIntent != null && info.baseIntent.getComponent() != null) {
                    if (packageName.equals(info.baseIntent.getComponent().getPackageName())) {
                        return info.id;
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "findTaskId failed: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Resize a running task using hidden API ActivityManager.resizeTask(int, Rect, int).
     * resizeMode: 3 = RESIZE_MODE_USER_FORCED (most aggressive, forces the resize)
     */
    public static boolean resizeTask(Context context, int taskId, Rect bounds) {
        if (taskId < 0 || bounds == null) return false;
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            Method method = ActivityManager.class.getMethod("resizeTask", int.class, Rect.class, int.class);
            method.invoke(am, taskId, bounds, 3); // RESIZE_MODE_USER_FORCED = 3
            Log.d(TAG, "resizeTask: taskId=" + taskId + " bounds=" + bounds);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "resizeTask failed: " + e.getMessage());
            return false;
        }
    }

    /**
     * Move task to background using hidden API.
     */
    public static boolean moveTaskToBack(Context context, int taskId) {
        if (taskId < 0) return false;
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            Method method = ActivityManager.class.getMethod("moveTaskToBack", int.class);
            method.invoke(am, taskId);
            Log.d(TAG, "moveTaskToBack: taskId=" + taskId);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "moveTaskToBack failed: " + e.getMessage());
            return false;
        }
    }

    /**
     * Move task to front.
     */
    public static boolean moveTaskToFront(Context context, int taskId) {
        if (taskId < 0) return false;
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            // moveTaskToFront(int taskId, int flags) - flags: 0 = no animation
            Method method = ActivityManager.class.getMethod("moveTaskToFront", int.class, int.class);
            method.invoke(am, taskId, 0);
            Log.d(TAG, "moveTaskToFront: taskId=" + taskId);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "moveTaskToFront failed: " + e.getMessage());
            return false;
        }
    }

    /**
     * Check if a task is still running.
     */
    public static boolean isTaskRunning(Context context, int taskId) {
        if (taskId < 0) return false;
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        try {
            List<ActivityManager.AppTask> tasks = am.getAppTasks();
            for (ActivityManager.AppTask task : tasks) {
                if (task.getTaskInfo().id == taskId) {
                    return true;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "isTaskRunning failed: " + e.getMessage());
        }
        return false;
    }

    public static boolean isSystemApp(ResolveInfo info) {
        return (info.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
    }
}