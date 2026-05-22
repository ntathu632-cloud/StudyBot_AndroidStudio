package com.example.studybot.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.ServerTimestamp;

public class Roadmap {

    @DocumentId
    private String    id;
    private String    title;
    private String    topic;
    private String    level;
    private String    description;
    private int       totalDays;
    private int       totalLessons;
    private int       completedLessons;
    @ServerTimestamp
    private Timestamp createdAt;

    /** Firestore requires no-arg constructor. */
    public Roadmap() {}

    public Roadmap(String title, String topic, String level,
                   String description, int totalDays) {
        this.title       = title;
        this.topic       = topic;
        this.level       = level;
        this.description = description;
        this.totalDays   = totalDays;
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    public String    getId()               { return id; }
    public String    getTitle()            { return title; }
    public String    getTopic()            { return topic; }
    public String    getLevel()            { return level; }
    public String    getDescription()      { return description != null ? description : ""; }
    public int       getTotalDays()        { return totalDays; }
    public int       getTotalLessons()     { return totalLessons; }
    public int       getCompletedLessons() { return completedLessons; }
    public Timestamp getCreatedAt()        { return createdAt; }

    // ── Setters ──────────────────────────────────────────────────────────────

    public void setId(String id)                     { this.id = id; }
    public void setTitle(String title)               { this.title = title; }
    public void setTopic(String topic)               { this.topic = topic; }
    public void setLevel(String level)               { this.level = level; }
    public void setDescription(String description)   { this.description = description; }
    public void setTotalDays(int totalDays)          { this.totalDays = totalDays; }
    public void setTotalLessons(int n)               { this.totalLessons = n; }
    public void setCompletedLessons(int n)           { this.completedLessons = n; }
    public void setCreatedAt(Timestamp createdAt)    { this.createdAt = createdAt; }

    /** Progress percent 0-100. */
    public int progressPct() {
        return totalLessons > 0
                ? (int) (completedLessons * 100f / totalLessons)
                : 0;
    }
}
