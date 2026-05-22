package com.example.studybot.repository;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.activity.result.ActivityResultLauncher;

import com.example.studybot.R;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

/**
 * Wrapper Firebase Authentication.
 *
 * Quy tắc:
 *  - Không lộ FirebaseAuth ra ngoài class này.
 *  - Lỗi kỹ thuật → Log.e; lỗi user-friendly → AuthCallback.onError(message).
 *  - Sau login/register thành công: tự cập nhật SessionManager.
 *  - Sau logout: tự xóa session.
 */
public class AuthManager {

    public interface AuthCallback {
        void onSuccess();
        void onError(String friendlyMessage);
    }

    private static final String TAG = "StudyBot.Auth";

    private final FirebaseAuth    auth;
    private final SessionManager  sessionManager;

    public AuthManager(SessionManager sessionManager) {
        this.auth           = FirebaseAuth.getInstance();
        this.sessionManager = sessionManager;
    }

    // ─────────────────────────────────────────────
    //  Register
    // ─────────────────────────────────────────────

    public void register(String email, String password, AuthCallback cb) {
        auth.createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    Log.d(TAG, "Register OK: " + email);
                    sessionManager.setAuthActive(true);
                    sessionManager.setGuestMode(false);
                    cb.onSuccess();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Register FAIL [" + e.getClass().getSimpleName() + "]", e);
                    cb.onError(mapError(e));
                });
    }

    // ─────────────────────────────────────────────
    //  Login
    // ─────────────────────────────────────────────

    public void login(String email, String password, AuthCallback cb) {
        auth.signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    Log.d(TAG, "Login OK: " + email);
                    sessionManager.setAuthActive(true);
                    sessionManager.setGuestMode(false);
                    cb.onSuccess();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Login FAIL [" + e.getClass().getSimpleName() + "]", e);
                    cb.onError(mapError(e));
                });
    }

    // ─────────────────────────────────────────────
    //  Logout
    // ─────────────────────────────────────────────

    public void logout() {
        auth.signOut();
        sessionManager.clearSession();
        Log.d(TAG, "Logged out");
    }

    // ─────────────────────────────────────────────
    //  Password reset
    // ─────────────────────────────────────────────

    public void sendPasswordReset(String email, AuthCallback cb) {
        auth.sendPasswordResetEmail(email.trim())
                .addOnSuccessListener(unused -> cb.onSuccess())
                .addOnFailureListener(e -> {
                    Log.e(TAG, "PasswordReset FAIL [" + e.getClass().getSimpleName() + "]", e);
                    cb.onError(mapError(e));
                });
    }

    // ─────────────────────────────────────────────
    //  State helpers
    // ─────────────────────────────────────────────

    /** True nếu Firebase hiện có user đang đăng nhập. */
    public boolean isLoggedIn() {
        return auth.getCurrentUser() != null;
    }

    /** Trả về email của user hiện tại, hoặc null nếu chưa đăng nhập. */
    public String getCurrentEmail() {
        FirebaseUser user = auth.getCurrentUser();
        return user != null ? user.getEmail() : null;
    }

    /**
     * Đồng bộ trạng thái Firebase → SessionManager khi app khởi động.
     * Gọi ở WelcomeActivity.onCreate() trước khi check isSessionActive().
     */
    public void syncSessionState() {
        if (isLoggedIn()) {
            sessionManager.setAuthActive(true);
            sessionManager.setGuestMode(false);
        }
    }

    // ─────────────────────────────────────────────
    //  Google Sign-In
    // ─────────────────────────────────────────────

    public void initiateGoogleSignIn(Context context,
                                     ActivityResultLauncher<Intent> launcher) {
        GoogleSignInOptions gso = new GoogleSignInOptions
                .Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(context.getString(R.string.default_web_client_id))
                .requestEmail()
                .build();
        GoogleSignInClient client = GoogleSignIn.getClient(context, gso);
        client.signOut().addOnCompleteListener(task -> launcher.launch(client.getSignInIntent()));
    }

    public void handleGoogleSignInResult(Intent data, AuthCallback cb) {
        try {
            Task<GoogleSignInAccount> task =
                    GoogleSignIn.getSignedInAccountFromIntent(data);
            GoogleSignInAccount account = task.getResult(ApiException.class);
            AuthCredential credential  =
                    GoogleAuthProvider.getCredential(account.getIdToken(), null);
            auth.signInWithCredential(credential)
                    .addOnSuccessListener(result -> {
                        Log.d(TAG, "Google Sign-In OK");
                        sessionManager.setAuthActive(true);
                        sessionManager.setGuestMode(false);
                        cb.onSuccess();
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Google Sign-In FAIL [" + e.getClass().getSimpleName() + "]", e);
                        cb.onError(mapError(e));
                    });
        } catch (ApiException e) {
            Log.e(TAG, "Google Sign-In ApiException: " + e.getStatusCode());
            cb.onError("Đăng nhập Google thất bại (" + e.getStatusCode() + ")");
        }
    }

    // ─────────────────────────────────────────────
    //  Error mapping
    // ─────────────────────────────────────────────

    private static String mapError(Exception e) {
        if (e instanceof FirebaseNetworkException) {
            return "Không thể kết nối tới máy chủ. Vui lòng kiểm tra mạng và thử lại.";
        }
        if (e instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) e).getErrorCode();
            switch (code) {
                case "ERROR_EMAIL_ALREADY_IN_USE":
                    return "Email này đã được đăng ký. Vui lòng đăng nhập.";
                case "ERROR_WRONG_PASSWORD":
                case "ERROR_INVALID_CREDENTIAL":
                case "INVALID_LOGIN_CREDENTIALS":
                    return "Email hoặc mật khẩu không đúng.";
                case "ERROR_USER_NOT_FOUND":
                    return "Không tìm thấy tài khoản với email này.";
                case "ERROR_INVALID_EMAIL":
                    return "Định dạng email không hợp lệ.";
                case "ERROR_WEAK_PASSWORD":
                    return "Mật khẩu quá yếu. Hãy dùng ít nhất 6 ký tự.";
                case "ERROR_USER_DISABLED":
                    return "Tài khoản đã bị vô hiệu hóa.";
                case "ERROR_TOO_MANY_REQUESTS":
                    return "Quá nhiều lần thử. Vui lòng đợi vài phút rồi thử lại.";
                case "ERROR_NETWORK_REQUEST_FAILED":
                    return "Không thể kết nối tới máy chủ. Vui lòng kiểm tra mạng và thử lại.";
                default:
                    Log.w(TAG, "Unmapped error code: " + code);
                    return "Đã xảy ra lỗi xác thực. Vui lòng thử lại.";
            }
        }
        // Lỗi nội bộ không xác định — log đầy đủ vào Logcat, chỉ show thông báo chung trên UI
        Log.e(TAG, "Unexpected exception type: " + e.getClass().getName() + " — " + e.getMessage());
        return "Đã xảy ra lỗi. Vui lòng thử lại.";
    }
}
