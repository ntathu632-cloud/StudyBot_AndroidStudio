package com.example.studybot.model;

public class UserProfile {

    private String uid;
    private String displayName;
    private String email;
    private String birthdate;
    private String learningGoal;
    private String photoUrl;

    /** Firestore requires no-arg constructor. */
    public UserProfile() {}

    public UserProfile(String uid, String email) {
        this.uid   = uid;
        this.email = email;
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    public String getUid()           { return uid != null ? uid : ""; }
    public String getDisplayName()   { return displayName != null ? displayName : ""; }
    public String getEmail()         { return email != null ? email : ""; }
    public String getBirthdate()     { return birthdate != null ? birthdate : ""; }
    public String getLearningGoal()  { return learningGoal != null ? learningGoal : ""; }
    public String getPhotoUrl()      { return photoUrl != null ? photoUrl : ""; }

    // ── Setters ──────────────────────────────────────────────────────────────

    public void setUid(String uid)                 { this.uid = uid; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setEmail(String email)             { this.email = email; }
    public void setBirthdate(String birthdate)     { this.birthdate = birthdate; }
    public void setLearningGoal(String goal)       { this.learningGoal = goal; }
    public void setPhotoUrl(String photoUrl)       { this.photoUrl = photoUrl; }

    /** Display name ưu tiên: displayName → phần trước @ của email → "Bạn". */
    public String bestName() {
        if (displayName != null && !displayName.trim().isEmpty()) return displayName.trim();
        if (email != null && email.contains("@")) return email.substring(0, email.indexOf('@'));
        return "Bạn";
    }
}
