package com.example.studybot.view;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.example.studybot.R;
import com.example.studybot.model.ChatSession;
import com.example.studybot.repository.AuthManager;
import com.example.studybot.repository.SessionManager;
import com.google.android.material.materialswitch.MaterialSwitch;

public class SettingsActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private AuthManager    authManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        authManager    = new AuthManager(sessionManager);

        AppCompatDelegate.setDefaultNightMode(sessionManager.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO);

        setContentView(R.layout.activity_settings);

        ImageButton  btnBack         = findViewById(R.id.btnBack);
        TextView     tvAccountType   = findViewById(R.id.tvAccountType);
        TextView     tvAccountEmail  = findViewById(R.id.tvAccountEmail);
        TextView     tvAppVersion    = findViewById(R.id.tvAppVersion);
        LinearLayout rowLogout       = findViewById(R.id.rowLogout);
        LinearLayout rowClearHistory = findViewById(R.id.rowClearHistory);
        MaterialSwitch switchDark    = findViewById(R.id.switchDarkMode);

        // Back
        btnBack.setOnClickListener(v -> finish());

        // Account info
        boolean isGuest = sessionManager.isGuestMode();
        String email    = authManager.getCurrentEmail();
        if (isGuest) {
            tvAccountType.setText("Chế độ khách");
            tvAccountEmail.setText("Chưa đăng nhập");
            rowLogout.setEnabled(false);
            rowLogout.setAlpha(0.4f);
        } else {
            tvAccountType.setText("Đã đăng nhập");
            tvAccountEmail.setText(email != null ? email : "—");
        }

        // App version
        try {
            String version = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            tvAppVersion.setText(version);
        } catch (Exception ignored) {}

        // Dark mode switch — set initial state without triggering listener
        switchDark.setChecked(sessionManager.isDarkMode());
        switchDark.setOnCheckedChangeListener((btn, isChecked) -> {
            sessionManager.setDarkMode(isChecked);
            AppCompatDelegate.setDefaultNightMode(
                    isChecked ? AppCompatDelegate.MODE_NIGHT_YES
                              : AppCompatDelegate.MODE_NIGHT_NO);
            recreate();
        });

        // Logout
        rowLogout.setOnClickListener(v -> {
            if (isGuest) return;
            new AlertDialog.Builder(this)
                    .setTitle("Đăng xuất")
                    .setMessage("Bạn có chắc muốn đăng xuất? Lịch sử chat vẫn được giữ lại.")
                    .setPositiveButton("Đăng xuất", (d, w) -> {
                        authManager.logout();
                        goToLogin();
                    })
                    .setNegativeButton("Hủy", null)
                    .show();
        });

        // Clear all history
        rowClearHistory.setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("Xóa toàn bộ lịch sử")
                        .setMessage("Tất cả cuộc trò chuyện sẽ bị xóa vĩnh viễn. Tiếp tục?")
                        .setPositiveButton("Xóa tất cả", (d, w) -> clearAllHistory())
                        .setNegativeButton("Hủy", null)
                        .show());
    }

    private void clearAllHistory() {
        for (ChatSession s : sessionManager.getAllSessions()) {
            sessionManager.deleteSession(s.getId());
        }
        sessionManager.setActiveSessionId(null);
        android.widget.Toast.makeText(this, "Đã xóa toàn bộ lịch sử", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void goToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
