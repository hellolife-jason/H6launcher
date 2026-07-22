package com.example.h6launcher;

import android.content.Context;
import android.content.SharedPreferences;

public class ConfigManager {
    private static final String PREF_NAME = "h6launcher_config";
    private static final String KEY_LEFT_APP_PACKAGE = "left_app_package";
    private static final String KEY_LEFT_APP_CLASS = "left_app_class";
    private static final String KEY_LEFT_APP_LABEL = "left_app_label";
    private static final String KEY_RIGHT_APP_PACKAGE = "right_app_package";
    private static final String KEY_RIGHT_APP_CLASS = "right_app_class";
    private static final String KEY_RIGHT_APP_LABEL = "right_app_label";

    private SharedPreferences preferences;

    public ConfigManager(Context context) {
        preferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void setLeftApp(String packageName, String className, String label) {
        preferences.edit()
                .putString(KEY_LEFT_APP_PACKAGE, packageName)
                .putString(KEY_LEFT_APP_CLASS, className)
                .putString(KEY_LEFT_APP_LABEL, label)
                .apply();
    }

    public String getLeftAppPackage() {
        return preferences.getString(KEY_LEFT_APP_PACKAGE, null);
    }

    public String getLeftAppClass() {
        return preferences.getString(KEY_LEFT_APP_CLASS, null);
    }

    public String getLeftAppLabel() {
        return preferences.getString(KEY_LEFT_APP_LABEL, null);
    }

    public boolean hasLeftApp() {
        return getLeftAppPackage() != null;
    }

    public void setRightApp(String packageName, String className, String label) {
        preferences.edit()
                .putString(KEY_RIGHT_APP_PACKAGE, packageName)
                .putString(KEY_RIGHT_APP_CLASS, className)
                .putString(KEY_RIGHT_APP_LABEL, label)
                .apply();
    }

    public String getRightAppPackage() {
        return preferences.getString(KEY_RIGHT_APP_PACKAGE, null);
    }

    public String getRightAppClass() {
        return preferences.getString(KEY_RIGHT_APP_CLASS, null);
    }

    public String getRightAppLabel() {
        return preferences.getString(KEY_RIGHT_APP_LABEL, null);
    }

    public boolean hasRightApp() {
        return getRightAppPackage() != null;
    }
}