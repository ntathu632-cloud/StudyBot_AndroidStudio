package com.example.studybot.repository;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.studybot.model.ChatMessage;
import com.example.studybot.model.ChatSession;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Quản lý toàn bộ lịch sử chat theo dạng session (giống ChatGPT/Claude).
 *
 * Storage layout (SharedPreferences):
 *  "sessions_index"  → JSONArray metadata (id, title, createdAt, updatedAt, preview)
 *  "session_{id}"    → JSONArray messages của session đó
 *  "active_session"  → id session đang mở
 *  "dark_mode"       → boolean
 */
public class SessionManager {

    private static final String PREFS      = "studybot_sessions";
    private static final String KEY_INDEX  = "sessions_index";
    private static final String KEY_ACTIVE = "active_session";
    private static final String KEY_DARK   = "dark_mode";
    private static final String KEY_GUEST  = "guest_mode";
    private static final String KEY_AUTH   = "auth_active";   // Firebase sẽ set ở Task 3
    private static final String MSG_PREFIX = "session_";
    private static final int    MAX_MSG    = 60;

    private final SharedPreferences prefs;

    public SessionManager(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ─────────────────────────────────────────────
    //  Session CRUD
    // ─────────────────────────────────────────────

    /** Tạo session mới, set làm active, trả về session */
    public ChatSession createNewSession() {
        String id  = UUID.randomUUID().toString();
        long   now = System.currentTimeMillis();
        ChatSession session = new ChatSession(id, "Cuộc trò chuyện mới", now);
        saveSessionMeta(session);
        setActiveSessionId(id);
        return session;
    }

    /** Lấy tất cả sessions, sắp xếp mới nhất lên đầu */
    public List<ChatSession> getAllSessions() {
        List<ChatSession> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_INDEX, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                ChatSession s = new ChatSession(
                        obj.getString("id"),
                        obj.getString("title"),
                        obj.getLong("createdAt"));
                s.setUpdatedAt(obj.optLong("updatedAt", s.getCreatedAt()));
                s.setPreview(obj.optString("preview", ""));
                list.add(s);
            }
        } catch (Exception e) { e.printStackTrace(); }

        // Sắp xếp theo updatedAt giảm dần
        Collections.sort(list, (a, b) -> Long.compare(b.getUpdatedAt(), a.getUpdatedAt()));
        return list;
    }

    /** Xóa 1 session (metadata + messages) */
    public void deleteSession(String id) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_INDEX, "[]"));
            JSONArray newArr = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                if (!arr.getJSONObject(i).getString("id").equals(id))
                    newArr.put(arr.getJSONObject(i));
            }
            prefs.edit()
                    .putString(KEY_INDEX, newArr.toString())
                    .remove(MSG_PREFIX + id)
                    .apply();
        } catch (Exception e) { e.printStackTrace(); }
    }

    /** Đổi tên session */
    public void renameSession(String id, String newTitle) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_INDEX, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                if (obj.getString("id").equals(id)) {
                    obj.put("title", newTitle);
                    arr.put(i, obj);
                    break;
                }
            }
            prefs.edit().putString(KEY_INDEX, arr.toString()).apply();
        } catch (Exception e) { e.printStackTrace(); }
    }

    // ─────────────────────────────────────────────
    //  Messages
    // ─────────────────────────────────────────────

    /** Lưu messages của 1 session */
    public void saveMessages(String sessionId, List<ChatMessage> messages) {
        try {
            JSONArray arr = new JSONArray();
            for (ChatMessage msg : messages) {
                if (msg.getType() == ChatMessage.TYPE_TYPING) continue;
                JSONObject obj = new JSONObject();
                obj.put("text", msg.getText());
                obj.put("type", msg.getType());
                obj.put("ts",   msg.getTimestamp());
                arr.put(obj);
            }
            // Giới hạn số lượng
            while (arr.length() > MAX_MSG) arr.remove(0);
            prefs.edit().putString(MSG_PREFIX + sessionId, arr.toString()).apply();
        } catch (Exception e) { e.printStackTrace(); }
    }

    /** Tải messages của 1 session */
    public List<ChatMessage> loadMessages(String sessionId) {
        List<ChatMessage> list = new ArrayList<>();
        try {
            String raw = prefs.getString(MSG_PREFIX + sessionId, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                ChatMessage msg = new ChatMessage(obj.getString("text"), obj.getInt("type"));
                list.add(msg);
            }
        } catch (Exception e) { e.printStackTrace(); }
        return list;
    }

    /** Cập nhật preview + updatedAt của session sau khi có tin nhắn mới */
    public void updateSessionPreview(String sessionId, String preview) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_INDEX, "[]"));
            long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                if (obj.getString("id").equals(sessionId)) {
                    obj.put("updatedAt", now);
                    // Trim preview
                    String trimmed = preview.length() > 80
                            ? preview.substring(0, 80) + "…" : preview;
                    obj.put("preview", trimmed);
                    arr.put(i, obj);
                    break;
                }
            }
            prefs.edit().putString(KEY_INDEX, arr.toString()).apply();
        } catch (Exception e) { e.printStackTrace(); }
    }

    // ─────────────────────────────────────────────
    //  Active session
    // ─────────────────────────────────────────────

    public void setActiveSessionId(String id) {
        prefs.edit().putString(KEY_ACTIVE, id).apply();
    }

    public String getActiveSessionId() {
        return prefs.getString(KEY_ACTIVE, null);
    }

    // ─────────────────────────────────────────────
    //  Dark mode
    // ─────────────────────────────────────────────

    public void setDarkMode(boolean dark) {
        prefs.edit().putBoolean(KEY_DARK, dark).apply();
    }

    public boolean isDarkMode() {
        return prefs.getBoolean(KEY_DARK, false);  // mặc định light mode
    }

    // ─────────────────────────────────────────────
    //  Auth / Guest session
    // ─────────────────────────────────────────────

    /** Đánh dấu user đang dùng guest mode (không cần tài khoản). */
    public void setGuestMode(boolean guest) {
        prefs.edit().putBoolean(KEY_GUEST, guest).apply();
    }

    public boolean isGuestMode() {
        return prefs.getBoolean(KEY_GUEST, false);
    }

    /**
     * Đánh dấu đã xác thực qua Firebase (Task 3 sẽ gọi hàm này).
     * WelcomeActivity dùng isSessionActive() để quyết định có skip màn hình login không.
     */
    public void setAuthActive(boolean active) {
        prefs.edit().putBoolean(KEY_AUTH, active).apply();
    }

    public boolean isAuthActive() {
        return prefs.getBoolean(KEY_AUTH, false);
    }

    /** True nếu user đã vào app (guest hoặc đăng nhập). */
    public boolean isSessionActive() {
        return isGuestMode() || isAuthActive();
    }

    /** Gọi khi logout — xóa toàn bộ auth state, giữ nguyên chat history. */
    public void clearSession() {
        prefs.edit()
                .remove(KEY_GUEST)
                .remove(KEY_AUTH)
                .remove(KEY_ACTIVE)
                .apply();
    }

    // ─────────────────────────────────────────────
    //  Private helpers
    // ─────────────────────────────────────────────

    private void saveSessionMeta(ChatSession session) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_INDEX, "[]"));
            JSONObject obj = new JSONObject();
            obj.put("id",        session.getId());
            obj.put("title",     session.getTitle());
            obj.put("createdAt", session.getCreatedAt());
            obj.put("updatedAt", session.getUpdatedAt());
            obj.put("preview",   session.getPreview());
            // Thêm vào đầu mảng
            JSONArray newArr = new JSONArray();
            newArr.put(obj);
            for (int i = 0; i < arr.length(); i++) newArr.put(arr.get(i));
            prefs.edit().putString(KEY_INDEX, newArr.toString()).apply();
        } catch (Exception e) { e.printStackTrace(); }
    }
}