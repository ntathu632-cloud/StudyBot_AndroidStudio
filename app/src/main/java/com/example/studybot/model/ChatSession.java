package com.example.studybot.model;

/**
 * Đại diện cho một phiên chat hoàn chỉnh.
 * Mỗi session có ID riêng, tiêu đề tự động sinh, và danh sách tin nhắn.
 */
public class ChatSession {
    private String id;
    private String title;
    private long createdAt;
    private long updatedAt;
    private String preview; // tin nhắn cuối để hiển thị preview

    public ChatSession(String id, String title, long createdAt) {
        this.id        = id;
        this.title     = title;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.preview   = "";
    }

    public String getId()                  { return id; }
    public String getTitle()               { return title; }
    public void   setTitle(String title)   { this.title = title; }
    public long   getCreatedAt()           { return createdAt; }
    public long   getUpdatedAt()           { return updatedAt; }
    public void   setUpdatedAt(long ts)    { this.updatedAt = ts; }
    public String getPreview()             { return preview; }
    public void   setPreview(String p)     { this.preview = p; }
}