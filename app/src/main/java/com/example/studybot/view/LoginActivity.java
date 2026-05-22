package com.example.studybot.view;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import com.example.studybot.R;
import com.example.studybot.repository.AuthManager;
import com.example.studybot.repository.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etEmail, etPassword;
    private MaterialButton    btnLogin, btnGoogleSignIn;
    private TextView          tvError, tvForgotPassword, tvRegister;
    private CircularProgressIndicator progressBar;

    private AuthManager    authManager;
    private SessionManager sessionManager;

    private ActivityResultLauncher<Intent> googleSignInLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(this);
        authManager    = new AuthManager(sessionManager);

        googleSignInLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getData() != null) {
                        setLoading(true);

                        authManager.handleGoogleSignInResult(
                                result.getData(), new AuthManager.AuthCallback() {
                                    @Override public void onSuccess() { goToMain(); }
                                    @Override public void onError(String msg) {
                                        setLoading(false);
                                        showError(msg);
                                    }
                                });
                    }
                });

        AppCompatDelegate.setDefaultNightMode(sessionManager.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO);

        setContentView(R.layout.activity_login);

        etEmail          = findViewById(R.id.etEmail);
        etPassword       = findViewById(R.id.etPassword);
        btnLogin         = findViewById(R.id.btnLogin);
        btnGoogleSignIn  = findViewById(R.id.btnGoogleSignIn);
        tvError          = findViewById(R.id.tvError);
        tvForgotPassword = findViewById(R.id.tvForgotPassword);
        tvRegister       = findViewById(R.id.tvRegister);
        progressBar      = findViewById(R.id.progressBar);

        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        btnLogin.setOnClickListener(v -> attemptLogin());
        btnGoogleSignIn.setOnClickListener(v ->
                authManager.initiateGoogleSignIn(this, googleSignInLauncher));

        // Nhấn Done trên keyboard → submit
        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) { attemptLogin(); return true; }
            return false;
        });

        tvForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());

        tvRegister.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });
    }

    // ─────────────────────────────────────────────
    //  Login logic
    // ─────────────────────────────────────────────

    private void attemptLogin() {
        String email    = text(etEmail);
        String password = text(etPassword);

        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            showError("Email không hợp lệ");
            return;
        }
        if (password.isEmpty()) {
            showError("Vui lòng nhập mật khẩu");
            return;
        }

        setLoading(true);
        authManager.login(email, password, new AuthManager.AuthCallback() {
            @Override public void onSuccess() { goToMain(); }
            @Override public void onError(String msg) {
                setLoading(false);
                showError(msg);
            }
        });
    }

    // ─────────────────────────────────────────────
    //  Forgot password
    // ─────────────────────────────────────────────

    private void showForgotPasswordDialog() {
        TextInputEditText input = new TextInputEditText(this);
        input.setHint("Email đã đăng ký");
        input.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                | android.text.InputType.TYPE_CLASS_TEXT);
        int pad = (int)(16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Đặt lại mật khẩu")
                .setMessage("Nhập email và chúng tôi sẽ gửi link đặt lại mật khẩu.")
                .setView(input)
                .setPositiveButton("Gửi", (d, w) -> {
                    String email = input.getText() != null
                            ? input.getText().toString().trim() : "";
                    if (email.isEmpty()) return;
                    authManager.sendPasswordReset(email, new AuthManager.AuthCallback() {
                        @Override public void onSuccess() {
                            showError("✓ Đã gửi email đặt lại mật khẩu");
                            tvError.setTextColor(getColor(R.color.color_accent));
                        }
                        @Override public void onError(String msg) { showError(msg); }
                    });
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    // ─────────────────────────────────────────────
    //  Helpers
    // ─────────────────────────────────────────────

    private void setLoading(boolean loading) {
        btnLogin.setEnabled(!loading);
        btnLogin.setText(loading ? "" : "Đăng nhập");
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvError.setVisibility(View.GONE);
    }

    private void showError(String msg) {
        tvError.setText(msg);
        tvError.setVisibility(View.VISIBLE);
    }

    private String text(TextInputEditText et) {
        return et.getText() != null ? et.getText().toString().trim() : "";
    }

    private void goToMain() {
        Intent intent = new Intent(this, HomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
