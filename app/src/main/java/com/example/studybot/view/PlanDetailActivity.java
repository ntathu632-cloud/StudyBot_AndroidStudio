package com.example.studybot.view;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.studybot.R;
import com.example.studybot.adapter.LessonAdapter;
import com.example.studybot.model.Lesson;
import com.example.studybot.repository.FirestoreManager;
import com.example.studybot.repository.SessionManager;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;
import java.util.List;

public class PlanDetailActivity extends AppCompatActivity {

    private FirestoreManager  fsManager;
    private LessonAdapter     adapter;
    private List<Lesson>      lessons;
    private String            roadmapId;
    private String            roadmapTitle;
    private String            topic;
    private String            level;
    private TextView          tvStats, tvPct;
    private LinearProgressIndicator progress;
    private final Handler     ui = new Handler(Looper.getMainLooper());
    private boolean           needsRefresh = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager sm = new SessionManager(this);
        AppCompatDelegate.setDefaultNightMode(sm.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        setContentView(R.layout.activity_plan_detail);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        fsManager = new FirestoreManager(user.getUid());

        roadmapId    = getIntent().getStringExtra("roadmap_id");
        roadmapTitle = getIntent().getStringExtra("roadmap_title");
        topic        = getIntent().getStringExtra("topic");
        level        = getIntent().getStringExtra("level");
        int totalDays = getIntent().getIntExtra("total_days", 0);

        if (roadmapId == null) { finish(); return; }

        ImageButton btnBack = findViewById(R.id.btnBack);
        TextView    tvTitle = findViewById(R.id.tvDetailTitle);
        TextView    tvMeta  = findViewById(R.id.tvDetailMeta);
        tvStats             = findViewById(R.id.tvDetailStats);
        tvPct               = findViewById(R.id.tvDetailPct);
        progress            = findViewById(R.id.progressDetail);
        RecyclerView recycler = findViewById(R.id.recyclerTasks);

        btnBack.setOnClickListener(v -> finish());
        tvTitle.setText(roadmapTitle != null ? roadmapTitle : "Lộ trình học");
        tvMeta.setText((topic != null ? topic : "") +
                " · " + (level != null ? level : "") +
                " · " + totalDays + " ngày");

        lessons = new ArrayList<>();
        adapter = new LessonAdapter(lessons, this::openLesson, this::toggleLessonCompleted);

        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        loadLessons();
    }

    private void loadLessons() {
        fsManager.getLessons(roadmapId, new FirestoreManager.Callback<List<Lesson>>() {
            @Override
            public void onSuccess(List<Lesson> result) {
                ui.post(() -> {
                    lessons.clear();
                    lessons.addAll(result);
                    adapter.notifyDataSetChanged();
                    refreshProgress();
                });
            }

            @Override
            public void onError(String message) {
                ui.post(() -> Toast.makeText(PlanDetailActivity.this,
                        "Lỗi: " + message, Toast.LENGTH_SHORT).show());
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (fsManager != null && needsRefresh) {
            needsRefresh = false;
            loadLessons();
        }
    }

    private void openLesson(Lesson lesson) {
        needsRefresh = true;  // user có thể toggle completion trong bài học
        Intent intent = new Intent(this, LessonDetailActivity.class);
        intent.putExtra("roadmap_id", roadmapId);
        intent.putExtra("lesson_id", lesson.getId());
        intent.putExtra("lesson", lesson);
        intent.putExtra("roadmap_title", roadmapTitle);
        intent.putExtra("topic", topic);
        intent.putExtra("level", level);
        startActivity(intent);
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }

    private void toggleLessonCompleted(Lesson lesson) {
        if (lesson == null || lesson.getId() == null) return;
        boolean newState = !lesson.isCompleted();
        lesson.setCompleted(newState);
        adapter.updateLesson(lesson);
        refreshProgress();

        fsManager.setLessonCompleted(roadmapId, lesson.getId(), newState,
                new FirestoreManager.Callback<Void>() {
                    @Override public void onSuccess(Void r) {
                        ui.post(() -> adapter.updateLesson(lesson));
                    }
                    @Override public void onError(String msg) {
                        lesson.setCompleted(!newState);
                        ui.post(() -> {
                            adapter.updateLesson(lesson);
                            refreshProgress();
                            Toast.makeText(PlanDetailActivity.this,
                                    "Lỗi cập nhật: " + msg, Toast.LENGTH_SHORT).show();
                        });
                    }
                });
    }

    private void refreshProgress() {
        int total     = lessons.size();
        int completed = 0;
        for (Lesson l : lessons) { if (l.isCompleted()) completed++; }
        int pct = total > 0 ? (int) (completed * 100f / total) : 0;

        tvStats.setText(completed + " / " + total + " hoàn thành");
        tvPct.setText(pct + "%");
        progress.setProgress(pct);
    }
}
