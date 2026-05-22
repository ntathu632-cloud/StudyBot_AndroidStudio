package com.example.studybot.view;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.example.studybot.R;
import com.example.studybot.model.UserProfile;
import com.example.studybot.repository.FirestoreManager;
import com.example.studybot.repository.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class ProfileActivity extends AppCompatActivity {

    private static final String PREFS_PROFILE  = "studybot_profile";
    private static final String KEY_NAME       = "display_name";
    private static final String KEY_BIRTHDATE  = "birthdate";
    private static final String KEY_GOAL       = "learning_goal";

    private SharedPreferences  prefs;
    private TextInputEditText  etDisplayName, etBirthdate, etLearningGoal;
    private TextView           tvAvatarName, tvProfileEmail;
    private MaterialButton     btnSave, btnLogout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager sm = new SessionManager(this);
        AppCompatDelegate.setDefaultNightMode(sm.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        setContentView(R.layout.activity_profile);

        prefs = getSharedPreferences(PREFS_PROFILE, MODE_PRIVATE);

        ImageButton btnBack = findViewById(R.id.btnBack);
        tvAvatarName        = findViewById(R.id.tvAvatarName);
        tvProfileEmail      = findViewById(R.id.tvProfileEmail);
        etDisplayName       = findViewById(R.id.etDisplayName);
        etBirthdate         = findViewById(R.id.etBirthdate);
        etLearningGoal      = findViewById(R.id.etLearningGoal);
        btnSave             = findViewById(R.id.btnSave);
        btnLogout           = findViewById(R.id.btnLogout);

        btnBack.setOnClickListener(v -> finish());
        btnSave.setOnClickListener(v -> saveProfile());
        btnLogout.setOnClickListener(v -> logout());

        loadProfile();
    }

    private void loadProfile() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        String email = user != null ? user.getEmail() : null;
        if (email != null) tvProfileEmail.setText(email);

        String savedName = prefs.getString(KEY_NAME, "");
        String displayedName = !savedName.isEmpty() ? savedName
                : (email != null && email.contains("@")
                        ? capitalize(email.substring(0, email.indexOf('@')))
                        : "Người dùng");

        tvAvatarName.setText(displayedName);
        etDisplayName.setText(savedName);
        etBirthdate.setText(prefs.getString(KEY_BIRTHDATE, ""));
        etLearningGoal.setText(prefs.getString(KEY_GOAL, ""));
    }

    private void saveProfile() {
        String name  = text(etDisplayName);
        String bdate = text(etBirthdate);
        String goal  = text(etLearningGoal);

        // Lưu local trước — luôn thành công, không cần mạng
        prefs.edit()
                .putString(KEY_NAME, name)
                .putString(KEY_BIRTHDATE, bdate)
                .putString(KEY_GOAL, goal)
                .apply();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String email = user != null ? user.getEmail() : null;

        // Đồng bộ lên Firestore nếu đang đăng nhập (guest không có uid)
        if (user != null) {
            UserProfile profile = new UserProfile(user.getUid(), email != null ? email : "");
            profile.setDisplayName(name);
            profile.setBirthdate(bdate);
            profile.setLearningGoal(goal);

            new FirestoreManager(user.getUid()).saveProfile(profile,
                    new FirestoreManager.Callback<Void>() {
                        @Override public void onSuccess(Void r) {}
                        @Override public void onError(String msg) {
                            android.util.Log.e("StudyBot", "Firestore profile save error: " + msg);
                        }
                    });
        }

        String displayedName = !name.isEmpty() ? name
                : (email != null && email.contains("@")
                        ? capitalize(email.substring(0, email.indexOf('@')))
                        : "Người dùng");
        tvAvatarName.setText(displayedName);

        Toast.makeText(this, "Đã lưu hồ sơ", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void logout() {
        FirebaseAuth.getInstance().signOut();
        new SessionManager(this).clearSession();

        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private String text(TextInputEditText et) {
        return et.getText() != null ? et.getText().toString().trim() : "";
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ─── Static helper for other activities to read saved display name ───────

    public static String getSavedDisplayName(android.content.Context ctx) {
        return ctx.getSharedPreferences(PREFS_PROFILE, MODE_PRIVATE)
                  .getString(KEY_NAME, "");
    }
}
