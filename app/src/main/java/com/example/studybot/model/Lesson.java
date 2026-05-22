package com.example.studybot.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;

import java.util.ArrayList;
import java.util.List;

public class Lesson implements java.io.Serializable {

    @DocumentId
    private String       id;
    private int          dayNumber;
    private String       title;
    private String       theoryContent;
    private String       codeExample;
    private List<String> exercises;
    private boolean      completed;
    private transient Timestamp completedAt;

    /** Firestore requires no-arg constructor. */
    public Lesson() {}

    public Lesson(int dayNumber, String title, String theoryContent) {
        this.dayNumber     = dayNumber;
        this.title         = title;
        this.theoryContent = theoryContent;
        this.codeExample   = "";
        this.exercises     = new ArrayList<>();
        this.completed     = false;
    }

    public Lesson(int dayNumber, String title, String theoryContent,
                  String codeExample, List<String> exercises) {
        this.dayNumber     = dayNumber;
        this.title         = title;
        this.theoryContent = theoryContent;
        this.codeExample   = codeExample != null ? codeExample : "";
        this.exercises     = exercises != null ? exercises : new ArrayList<>();
        this.completed     = false;
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    public String       getId()            { return id; }
    public int          getDayNumber()     { return dayNumber; }
    public String       getTitle()         { return title != null ? title : ""; }
    public String       getTheoryContent() { return theoryContent != null ? theoryContent : ""; }
    public String       getCodeExample()   { return codeExample != null ? codeExample : ""; }
    public List<String> getExercises()     { return exercises != null ? exercises : new ArrayList<>(); }
    public boolean      isCompleted()      { return completed; }
    public Timestamp    getCompletedAt()   { return completedAt; }

    // ── Setters ──────────────────────────────────────────────────────────────

    public void setId(String id)                       { this.id = id; }
    public void setDayNumber(int dayNumber)            { this.dayNumber = dayNumber; }
    public void setTitle(String title)                 { this.title = title; }
    public void setTheoryContent(String s)             { this.theoryContent = s; }
    public void setCodeExample(String s)               { this.codeExample = s; }
    public void setExercises(List<String> exercises)   { this.exercises = exercises; }
    public void setCompleted(boolean completed)        { this.completed = completed; }
    public void setCompletedAt(Timestamp completedAt)  { this.completedAt = completedAt; }
}
