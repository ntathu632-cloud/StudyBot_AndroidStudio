package com.example.studybot.utils;

public class AppError {

    public enum Type {
        RATE_LIMIT,  // 429 – quota vượt giới hạn
        AUTH,        // 401/403 – vấn đề xác thực
        SERVER,      // 5xx – lỗi phía máy chủ
        NETWORK,     // timeout / không có mạng
        PARSE,       // JSON response không hợp lệ
        UNKNOWN      // các lỗi khác
    }

    public final Type   type;
    public final String userMessage;     // hiển thị cho người dùng
    public final String technicalDetail; // ghi vào Logcat, không lộ ra UI

    public AppError(Type type, String userMessage, String technicalDetail) {
        this.type            = type;
        this.userMessage     = userMessage;
        this.technicalDetail = technicalDetail;
    }
}
