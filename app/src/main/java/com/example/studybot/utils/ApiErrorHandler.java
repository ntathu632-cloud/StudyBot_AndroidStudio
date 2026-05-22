package com.example.studybot.utils;

import org.json.JSONException;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * Chuyển lỗi kỹ thuật thô (HTTP code, Exception) thành AppError có cấu trúc.
 * Chứa toàn bộ logic hiểu lỗi của Gemini API — không phụ thuộc Android UI.
 */
public class ApiErrorHandler {

    // ── HTTP error codes ──────────────────────────────────────────────────────

    public static AppError fromHttpCode(int code, String rawBody) {
        switch (code) {
            case 404:
                return new AppError(
                        AppError.Type.UNKNOWN,
                        "❌ Model AI không tìm thấy. Vui lòng cập nhật ứng dụng.",
                        "HTTP 404 Model Not Found | body=" + rawBody);

            case 429:
                return new AppError(
                        AppError.Type.RATE_LIMIT,
                        "⚠️ Đã đạt giới hạn quota API. Vui lòng đợi vài phút rồi thử lại.",
                        "HTTP 429 Too Many Requests | body=" + rawBody);

            case 401:
                return new AppError(
                        AppError.Type.AUTH,
                        "⚠️ API key không hợp lệ. Vui lòng kiểm tra lại cài đặt.",
                        "HTTP 401 Unauthorized | body=" + rawBody);

            case 403:
                return new AppError(
                        AppError.Type.AUTH,
                        "⚠️ Không có quyền truy cập API. Vui lòng kiểm tra API key.",
                        "HTTP 403 Forbidden | body=" + rawBody);

            case 500:
            case 502:
            case 503:
            case 504:
                return new AppError(
                        AppError.Type.SERVER,
                        "⚠️ Máy chủ Gemini đang gặp sự cố. Vui lòng thử lại sau.",
                        "HTTP " + code + " Server Error | body=" + rawBody);

            default:
                return new AppError(
                        AppError.Type.UNKNOWN,
                        "❌ Lỗi kết nối (mã " + code + "). Vui lòng thử lại.",
                        "HTTP " + code + " | body=" + rawBody);
        }
    }

    // ── Java exceptions ───────────────────────────────────────────────────────

    public static AppError fromException(Exception e) {
        if (e instanceof SocketTimeoutException) {
            return new AppError(
                    AppError.Type.NETWORK,
                    "⚠️ Kết nối quá hạn. Vui lòng kiểm tra mạng rồi thử lại.",
                    "SocketTimeoutException: " + e.getMessage());
        }
        if (e instanceof UnknownHostException) {
            return new AppError(
                    AppError.Type.NETWORK,
                    "⚠️ Không thể kết nối. Vui lòng kiểm tra Wi-Fi hoặc dữ liệu di động.",
                    "UnknownHostException: " + e.getMessage());
        }
        if (e instanceof JSONException) {
            return new AppError(
                    AppError.Type.PARSE,
                    "❌ Phản hồi từ máy chủ không hợp lệ. Vui lòng thử lại.",
                    "JSONException: " + e.getMessage());
        }
        return new AppError(
                AppError.Type.UNKNOWN,
                "❌ Đã xảy ra lỗi không mong muốn. Vui lòng thử lại.",
                e.getClass().getSimpleName() + ": " + e.getMessage());
    }
}
