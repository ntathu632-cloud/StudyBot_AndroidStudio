package com.example.studybot.view;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.example.studybot.R;
import com.example.studybot.repository.AuthManager;
import com.example.studybot.repository.SessionManager;
import com.google.android.material.button.MaterialButton;

public class WelcomeActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private AuthManager    authManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        authManager    = new AuthManager(sessionManager);

        // Đồng bộ trạng thái Firebase → SessionManager
        // (xử lý trường hợp user đã login từ lần trước, Firebase vẫn còn token)
        authManager.syncSessionState();

        // Áp dụng dark/light mode đã lưu
        AppCompatDelegate.setDefaultNightMode(sessionManager.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO);

        // Nếu đã có session (guest hoặc đã đăng nhập) → bỏ qua màn hình này
        if (sessionManager.isSessionActive()) {
            goToMain();
            return;
        }

        setContentView(R.layout.activity_welcome);

        ImageView  ivMascot        = findViewById(R.id.ivMascot);
        TextView   tvTitle         = findViewById(R.id.tvTitle);
        TextView   tvTagline       = findViewById(R.id.tvTagline);
        LinearLayout buttonContainer = findViewById(R.id.buttonContainer);
        MaterialButton btnLogin    = findViewById(R.id.btnLogin);
        MaterialButton btnRegister = findViewById(R.id.btnRegister);
        TextView   btnGuest        = findViewById(R.id.btnGuest);

        // ── Trạng thái ban đầu (ẩn, chuẩn bị animate) ──
        ivMascot.setAlpha(0f);
        ivMascot.setScaleX(0.75f);
        ivMascot.setScaleY(0.75f);
        tvTitle.setAlpha(0f);
        tvTitle.setTranslationY(20f);
        tvTagline.setAlpha(0f);
        buttonContainer.setAlpha(0f);
        buttonContainer.setTranslationY(40f);

        // ── Fade-in animations ──
        ivMascot.animate()
                .alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(550).setStartDelay(80)
                .setInterpolator(new android.view.animation.OvershootInterpolator(0.8f))
                .start();

        tvTitle.animate()
                .alpha(1f).translationY(0f)
                .setDuration(380).setStartDelay(320)
                .start();

        tvTagline.animate()
                .alpha(1f)
                .setDuration(380).setStartDelay(430)
                .start();

        buttonContainer.animate()
                .alpha(1f).translationY(0f)
                .setDuration(400).setStartDelay(540)
                .start();

        // ── Click handlers ──
        btnLogin.setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        btnRegister.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        btnGuest.setOnClickListener(v -> {
            sessionManager.setGuestMode(true);
            goToMain();
        });
    }

    private void goToMain() {
        Intent intent = new Intent(this, HomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
