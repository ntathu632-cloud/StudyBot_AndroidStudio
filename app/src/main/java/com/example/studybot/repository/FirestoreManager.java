package com.example.studybot.repository;

import com.example.studybot.model.Lesson;
import com.example.studybot.model.Roadmap;
import com.example.studybot.model.UserProfile;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FirestoreManager {

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String message);
    }

    private static final String USERS    = "users";
    private static final String ROADMAPS = "roadmaps";
    private static final String LESSONS  = "lessons";

    private final FirebaseFirestore db;
    private final String            uid;

    public FirestoreManager(String uid) {
        this.db  = FirebaseFirestore.getInstance();
        this.uid = uid;
    }

    // ── Profile ───────────────────────────────────────────────────────────

    public void saveProfile(UserProfile profile, Callback<Void> cb) {
        db.collection(USERS).document(uid)
                .set(profile)
                .addOnSuccessListener(unused -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public void getProfile(Callback<UserProfile> cb) {
        db.collection(USERS).document(uid)
                .get()
                .addOnSuccessListener(snap -> {
                    if (snap.exists()) {
                        cb.onSuccess(snap.toObject(UserProfile.class));
                    } else {
                        cb.onSuccess(null);
                    }
                })
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    // ── Roadmap CRUD ──────────────────────────────────────────────────────

    public String generateRoadmapId() {
        return db.collection(USERS).document(uid).collection(ROADMAPS).document().getId();
    }

    public void createRoadmap(Roadmap roadmap, List<Lesson> lessons, Callback<String> cb) {
        roadmap.setTotalLessons(lessons.size());
        roadmap.setCompletedLessons(0);

        String existingId = roadmap.getId();
        DocumentReference roadmapRef = (existingId != null && !existingId.isEmpty())
                ? db.collection(USERS).document(uid).collection(ROADMAPS).document(existingId)
                : db.collection(USERS).document(uid).collection(ROADMAPS).document();

        WriteBatch batch = db.batch();
        batch.set(roadmapRef, roadmap);

        for (Lesson lesson : lessons) {
            DocumentReference lessonRef = roadmapRef.collection(LESSONS).document();
            lesson.setId(lessonRef.getId());
            batch.set(lessonRef, lesson);
        }

        batch.commit()
                .addOnSuccessListener(unused -> cb.onSuccess(roadmapRef.getId()))
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public void getRoadmaps(Callback<List<Roadmap>> cb) {
        Query query = db.collection(USERS).document(uid)
                .collection(ROADMAPS)
                .orderBy("createdAt", Query.Direction.DESCENDING);

        final boolean[] cacheServed = {false};

        // Cache trước — hiện ngay không cần chờ mạng
        query.get(Source.CACHE)
                .addOnSuccessListener(snaps -> {
                    if (!snaps.isEmpty()) {
                        cacheServed[0] = true;
                        List<Roadmap> list = new ArrayList<>();
                        for (QueryDocumentSnapshot doc : snaps) list.add(doc.toObject(Roadmap.class));
                        cb.onSuccess(list);
                    }
                })
                .addOnFailureListener(ignored -> {});

        // Server sau — cập nhật dữ liệu mới nhất
        query.get(Source.SERVER)
                .addOnSuccessListener(snaps -> {
                    List<Roadmap> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snaps) list.add(doc.toObject(Roadmap.class));
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> {
                    if (!cacheServed[0]) cb.onError(e.getMessage());
                });
    }

    public void deleteRoadmap(String roadmapId, Callback<Void> cb) {
        db.collection(USERS).document(uid)
                .collection(ROADMAPS).document(roadmapId)
                .collection(LESSONS)
                .get()
                .addOnSuccessListener(snaps -> {
                    WriteBatch batch = db.batch();
                    for (QueryDocumentSnapshot doc : snaps) {
                        batch.delete(doc.getReference());
                    }
                    batch.delete(db.collection(USERS).document(uid)
                            .collection(ROADMAPS).document(roadmapId));
                    batch.commit()
                            .addOnSuccessListener(unused -> cb.onSuccess(null))
                            .addOnFailureListener(e -> cb.onError(e.getMessage()));
                })
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    // ── Lesson CRUD ───────────────────────────────────────────────────────

    public void getLessons(String roadmapId, Callback<List<Lesson>> cb) {
        Query query = db.collection(USERS).document(uid)
                .collection(ROADMAPS).document(roadmapId)
                .collection(LESSONS)
                .orderBy("dayNumber");

        final boolean[] cacheServed = {false};

        // Cache trước — trả về ngay, luôn có theoryContent mới nhất (kể cả pending write)
        query.get(Source.CACHE)
                .addOnSuccessListener(snaps -> {
                    if (!snaps.isEmpty()) {
                        cacheServed[0] = true;
                        List<Lesson> list = new ArrayList<>();
                        for (QueryDocumentSnapshot doc : snaps) list.add(doc.toObject(Lesson.class));
                        cb.onSuccess(list);
                    }
                })
                .addOnFailureListener(ignored -> {});

        // Server sau — đồng bộ dữ liệu mới nhất
        query.get(Source.SERVER)
                .addOnSuccessListener(snaps -> {
                    List<Lesson> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snaps) list.add(doc.toObject(Lesson.class));
                    cb.onSuccess(list);
                })
                .addOnFailureListener(e -> {
                    if (!cacheServed[0]) cb.onError(e.getMessage());
                });
    }

    public void getLesson(String roadmapId, String lessonId, Callback<Lesson> cb) {
        db.collection(USERS).document(uid)
                .collection(ROADMAPS).document(roadmapId)
                .collection(LESSONS).document(lessonId)
                .get()
                .addOnSuccessListener(snap -> {
                    if (snap.exists()) {
                        cb.onSuccess(snap.toObject(Lesson.class));
                    } else {
                        cb.onError("Không tìm thấy bài học");
                    }
                })
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public void updateLesson(String roadmapId, Lesson lesson, Callback<Void> cb) {
        db.collection(USERS).document(uid)
                .collection(ROADMAPS).document(roadmapId)
                .collection(LESSONS).document(lesson.getId())
                .set(lesson)
                .addOnSuccessListener(unused -> cb.onSuccess(null))
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    public void setLessonCompleted(String roadmapId, String lessonId, boolean completed,
                                   Callback<Void> cb) {
        Map<String, Object> update = new HashMap<>();
        update.put("completed", completed);
        update.put("completedAt", completed ? Timestamp.now() : null);

        db.collection(USERS).document(uid)
                .collection(ROADMAPS).document(roadmapId)
                .collection(LESSONS).document(lessonId)
                .update(update)
                .addOnSuccessListener(unused ->
                        recalcProgress(roadmapId, new Callback<Void>() {
                            @Override public void onSuccess(Void r) { cb.onSuccess(null); }
                            @Override public void onError(String msg) { cb.onError(msg); }
                        }))
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }

    private void recalcProgress(String roadmapId, Callback<Void> cb) {
        db.collection(USERS).document(uid)
                .collection(ROADMAPS).document(roadmapId)
                .collection(LESSONS)
                .get()
                .addOnSuccessListener(snaps -> {
                    int total     = snaps.size();
                    int completed = 0;
                    for (QueryDocumentSnapshot doc : snaps) {
                        Boolean c = doc.getBoolean("completed");
                        if (c != null && c) completed++;
                    }
                    Map<String, Object> update = new HashMap<>();
                    update.put("totalLessons", total);
                    update.put("completedLessons", completed);
                    db.collection(USERS).document(uid)
                            .collection(ROADMAPS).document(roadmapId)
                            .update(update)
                            .addOnSuccessListener(unused -> cb.onSuccess(null))
                            .addOnFailureListener(e -> cb.onError(e.getMessage()));
                })
                .addOnFailureListener(e -> cb.onError(e.getMessage()));
    }
}
