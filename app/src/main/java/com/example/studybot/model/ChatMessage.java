package com.example.studybot.model;

import android.graphics.Bitmap;

public class ChatMessage {
    public static final int TYPE_USER   = 0;
    public static final int TYPE_BOT    = 1;
    public static final int TYPE_TYPING = 2;

    private String text;
    private int    type;
    private long   timestamp;

    // Thumbnail bitmap for display; NOT persisted to SharedPreferences
    private Bitmap imageBitmap;

    public ChatMessage(String text, int type) {
        this.text      = text;
        this.type      = type;
        this.timestamp = System.currentTimeMillis();
    }

    public String getText()              { return text; }
    public void   setText(String t)      { this.text = t; }
    public int    getType()              { return type; }
    public long   getTimestamp()         { return timestamp; }
    public Bitmap getImageBitmap()       { return imageBitmap; }
    public void   setImageBitmap(Bitmap b) { this.imageBitmap = b; }
    public boolean hasImage()            { return imageBitmap != null; }
}