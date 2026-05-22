package com.example.studybot.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

/**
 * Facade xử lý lỗi toàn app.
 *
 * Quy tắc:
 *  - Log kỹ thuật → Logcat (tag "StudyBot")
 *  - Trả về message thân thiện → hiển thị cho user
 *  - Không bao giờ lộ raw exception/HTTP detail ra ngoài method này
 *
 * Cách dùng:
 *   GeminiApi  → ErrorHandler.handle(httpCode, rawBody)
 *              → ErrorHandler.handle(exception)
 *   MainActivity → chỉ nhận String đã xử lý, gọi addBotMessage(error)
 */
public class ErrorHandler {

    private static final String TAG = "StudyBot";

    // ── Entry points ──────────────────────────────────────────────────────────

    /** Dùng khi server trả HTTP code != 200. */
    public static String handle(int httpCode, String rawBody) {
        return logAndReturn(ApiErrorHandler.fromHttpCode(httpCode, rawBody));
    }

    /** Dùng trong catch (Exception e). */
    public static String handle(Exception e) {
        return logAndReturn(ApiErrorHandler.fromException(e));
    }

    /** Dùng khi đã có AppError (nếu cần xử lý riêng trước). */
    public static String handle(AppError error) {
        return logAndReturn(error);
    }

    // ── Network check ─────────────────────────────────────────────────────────

    public static boolean isNetworkAvailable(Context ctx) {
        ConnectivityManager cm =
                (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network net = cm.getActiveNetwork();
        if (net == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(net);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    // ── Internal ──────────────────────────────────────────────────────────────

    private static String logAndReturn(AppError err) {
        Log.e(TAG, "[" + err.type.name() + "] " + err.technicalDetail);
        return err.userMessage;
    }
}
