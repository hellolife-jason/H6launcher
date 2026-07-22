package com.example.h6launcher;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    private ConfigManager configManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        configManager = H6LauncherApp.getInstance().getConfigManager();

        Button clearSettingsBtn = findViewById(R.id.btn_clear_settings);

        clearSettingsBtn.setOnClickListener(v -> {
            configManager.clearAll();
            Toast.makeText(this, "设置已清空", Toast.LENGTH_SHORT).show();
        });
    }

    public void onClose(View view) {
        finish();
    }
}