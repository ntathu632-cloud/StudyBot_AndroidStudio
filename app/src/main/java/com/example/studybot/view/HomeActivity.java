package com.example.studybot.view;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.cardview.widget.CardView;

import com.example.studybot.R;
import com.example.studybot.model.ChatSession;
import com.example.studybot.repository.AuthManager;
import com.example.studybot.repository.SessionManager;

import java.util.Calendar;
import java.util.List;

public class HomeActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private AuthManager    authManager;
    private LinearLayout   llRecentSessions;
    private CardView       cardNoRecentSessions;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        authManager    = new AuthManager(sessionManager);

        AppCompatDelegate.setDefaultNightMode(sessionManager.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO);

        setContentView(R.layout.activity_home);

        TextView tvGreeting  = findViewById(R.id.tvGreeting);
        TextView tvUserName  = findViewById(R.id.tvUserName);
        CardView cardAccount  = findViewById(R.id.cardAccount);
        CardView cardChat     = findViewById(R.id.cardChat);
        CardView cardPlan     = findViewById(R.id.cardPlan);
        CardView cardHistory  = findViewById(R.id.cardHistory);
        CardView cardSettings = findViewById(R.id.cardSettings);
        llRecentSessions     = findViewById(R.id.llRecentSessions);
        cardNoRecentSessions = findViewById(R.id.cardNoRecentSessions);

        tvGreeting.setText(getGreeting());
        bindUserName(tvUserName);
        refreshRecentSessions();

        cardChat.setOnClickListener(v -> openChat(true));

        cardPlan.setOnClickListener(v -> {
            startActivity(new Intent(this, StudyPlanActivity.class));
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        cardHistory.setOnClickListener(v -> {
            startActivity(new Intent(this, HistoryActivity.class));
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        cardSettings.setOnClickListener(v -> {
            startActivity(new Intent(this, SettingsActivity.class));
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        cardAccount.setOnClickListener(v -> {
            if (sessionManager.isGuestMode()) {
                goToLogin();
            } else {
                openProfile();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshRecentSessions();
        refreshUserName();
    }

    private void bindUserName(TextView tvUserName) {
        String savedName = ProfileActivity.getSavedDisplayName(this);
        if (!savedName.isEmpty()) {
            tvUserName.setText(savedName);
        } else {
            String email = authManager.getCurrentEmail();
            if (email != null && !email.isEmpty()) {
                String prefix = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
                tvUserName.setText(capitalize(prefix));
            } else {
                tvUserName.setText("Khách");
            }
        }
    }

    private void refreshUserName() {
        bindUserName(findViewById(R.id.tvUserName));
    }

    private void refreshRecentSessions() {
        List<ChatSession> sessions = sessionManager.getAllSessions();
        int count = Math.min(sessions.size(), 3);

        llRecentSessions.removeAllViews();

        if (count == 0) {
            llRecentSessions.setVisibility(View.GONE);
            cardNoRecentSessions.setVisibility(View.VISIBLE);
            return;
        }

        cardNoRecentSessions.setVisibility(View.GONE);
        llRecentSessions.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < count; i++) {
            ChatSession session = sessions.get(i);
            View item = inflater.inflate(R.layout.item_recent_session, llRecentSessions, false);

            TextView tvTitle   = item.findViewById(R.id.tvSessionTitle);
            TextView tvPreview = item.findViewById(R.id.tvSessionPreview);

            tvTitle.setText(session.getTitle());
            String preview = session.getPreview();
            tvPreview.setText(preview != null && !preview.isEmpty() ? preview : "Tiếp tục trò chuyện");

            final String sessionId = session.getId();
            item.setOnClickListener(v -> openSession(sessionId));
            llRecentSessions.addView(item);
        }
    }

    private void openSession(String sessionId) {
        sessionManager.setActiveSessionId(sessionId);
        startActivity(new Intent(this, MainActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void openChat(boolean newSession) {
        Intent intent = new Intent(this, MainActivity.class);
        if (newSession) intent.putExtra("new_session", true);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void openProfile() {
        startActivity(new Intent(this, ProfileActivity.class));
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }

    private void goToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private String getGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < 12) return "Chào buổi sáng! ☀️";
        if (hour < 18) return "Chào buổi chiều! 👋";
        return "Chào buổi tối! 🌙";
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
