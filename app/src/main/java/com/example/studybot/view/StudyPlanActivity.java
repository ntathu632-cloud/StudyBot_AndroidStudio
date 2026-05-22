package com.example.studybot.view;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.studybot.R;
import com.example.studybot.adapter.RoadmapAdapter;
import com.example.studybot.api.GeminiApi;
import com.example.studybot.model.Lesson;
import com.example.studybot.model.Roadmap;
import com.example.studybot.repository.FirestoreManager;
import com.example.studybot.repository.SessionManager;
import com.example.studybot.utils.ErrorHandler;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class StudyPlanActivity extends AppCompatActivity {

    private FirestoreManager fsManager;
    private RoadmapAdapter   adapter;
    private List<Roadmap>    roadmaps;
    private LinearLayout     emptyState;
    private RecyclerView     recycler;
    private final Handler    ui = new Handler(Looper.getMainLooper());
    private boolean          needsRefresh = false;
    private int              queryGen     = 0;
    private boolean          scrollToTop  = false;
    private Toast            loadingToast = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager sm = new SessionManager(this);
        AppCompatDelegate.setDefaultNightMode(sm.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        setContentView(R.layout.activity_study_plan);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            showSignInRequired();
            return;
        }

        fsManager  = new FirestoreManager(user.getUid());
        emptyState = findViewById(R.id.emptyState);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        roadmaps = new ArrayList<>();
        adapter  = new RoadmapAdapter(roadmaps,
                this::openDetail,
                this::confirmDelete);

        recycler = findViewById(R.id.recyclerPlans);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        FloatingActionButton fab = findViewById(R.id.fabNewPlan);
        fab.setOnClickListener(v -> showNewPlanDialog());

        loadRoadmaps();
    }

    // ─────────────────────────────────────────────
    //  Load
    // ─────────────────────────────────────────────

    private void loadRoadmaps() {
        final int gen = ++queryGen;
        fsManager.getRoadmaps(new FirestoreManager.Callback<List<Roadmap>>() {
            @Override
            public void onSuccess(List<Roadmap> result) {
                ui.post(() -> {
                    if (gen < queryGen) return; // stale callback từ lần load cũ, bỏ qua
                    roadmaps.clear();
                    roadmaps.addAll(result);
                    adapter.notifyDataSetChanged();
                    updateEmptyState();
                    if (scrollToTop) {
                        recycler.scrollToPosition(0);
                        scrollToTop = false;
                    }
                });
            }

            @Override
            public void onError(String message) {
                ui.post(() -> Toast.makeText(StudyPlanActivity.this,
                        "Không tải được dữ liệu. Kiểm tra kết nối mạng.", Toast.LENGTH_SHORT).show());
            }
        });
    }

    // ─────────────────────────────────────────────
    //  Create plan dialog
    // ─────────────────────────────────────────────

    private void showNewPlanDialog() {
        View dialogView = LayoutInflater.from(this)
                .inflate(R.layout.dialog_new_plan, null);

        com.google.android.material.textfield.TextInputEditText etTopic =
                dialogView.findViewById(R.id.etTopic);
        com.google.android.material.textfield.TextInputEditText etDays =
                dialogView.findViewById(R.id.etDays);
        MaterialButtonToggleGroup toggleLevel = dialogView.findViewById(R.id.toggleLevel);
        TextView tvError = dialogView.findViewById(R.id.tvDialogError);
        View layoutGenerating = dialogView.findViewById(R.id.layoutGenerating);

        toggleLevel.check(R.id.btnLevelBasic);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Tạo lộ trình học tập")
                .setView(dialogView)
                .setPositiveButton("Tạo kế hoạch", null)
                .setNegativeButton("Hủy", null)
                .create();

        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String topic   = etTopic.getText() != null ? etTopic.getText().toString().trim() : "";
            String daysStr = etDays.getText() != null ? etDays.getText().toString().trim() : "7";

            if (topic.isEmpty()) {
                tvError.setText("Vui lòng nhập chủ đề học");
                tvError.setVisibility(View.VISIBLE);
                return;
            }

            int days = 7;
            try { days = Integer.parseInt(daysStr); } catch (NumberFormatException ignored) {}
            if (days < 1) days = 1;
            if (days > 30) days = 30;

            String level = "Cơ bản";
            int checked = toggleLevel.getCheckedButtonId();
            if (checked == R.id.btnLevelMid) level = "Trung cấp";
            else if (checked == R.id.btnLevelAdv) level = "Nâng cao";

            startGeneration(dialog, layoutGenerating, tvError, topic, days, level);
        });
    }

    private void startGeneration(AlertDialog dialog, View layoutGenerating, TextView tvError,
                                  String topic, int days, String level) {
        if (!ErrorHandler.isNetworkAvailable(this)) {
            tvError.setText("Không có kết nối mạng. Vui lòng kiểm tra lại.");
            tvError.setTextColor(getColor(R.color.color_error));
            tvError.setVisibility(View.VISIBLE);
            return;
        }

        dialog.dismiss();

        // Toast tồn tại suốt quá trình: re-show mỗi 1.5s, cancel sau khi Firestore lưu xong
        loadingToast = Toast.makeText(this, "Đang tạo khoá học...", Toast.LENGTH_SHORT);
        loadingToast.show();
        final Runnable[] loop = {null};
        loop[0] = () -> { loadingToast.show(); ui.postDelayed(loop[0], 1500); };
        ui.postDelayed(loop[0], 1500);

        final String finalLevel = level;
        final int    finalDays  = days;

        GeminiApi.generateStudyPlan(topic, days + " ngày", level, new GeminiApi.SimpleCallback() {
            @Override
            public void onResult(String jsonResult) {
                ui.post(() -> {
                    ui.removeCallbacks(loop[0]);
                    parsePlanAndSave(jsonResult, topic, finalLevel, finalDays);
                });
            }

            @Override
            public void onError(String error) {
                ui.post(() -> {
                    ui.removeCallbacks(loop[0]);
                    loadingToast.cancel();
                    Toast.makeText(StudyPlanActivity.this,
                            "Tạo thất bại: " + error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void parsePlanAndSave(String raw, String topic, String level, int days) {
        try {
            String json = raw.trim();
            if (json.startsWith("```json")) json = json.substring(7);
            else if (json.startsWith("```"))  json = json.substring(3);
            if (json.endsWith("```")) json = json.substring(0, json.length() - 3);
            json = json.trim();

            JSONObject obj   = new JSONObject(json);
            String planTitle = obj.optString("title", topic + " " + days + " ngày");
            JSONArray tasks  = obj.getJSONArray("tasks");

            Roadmap roadmap = new Roadmap(planTitle, topic, level,
                    "Lộ trình " + topic + " " + days + " ngày", days);

            List<Lesson> lessons = new ArrayList<>();
            int lessonCount = Math.min(tasks.length(), days);
            for (int i = 0; i < lessonCount; i++) {
                JSONObject t = tasks.getJSONObject(i);
                int dayNum   = t.optInt("day", i + 1);
                String title = t.optString("title", "Bài " + dayNum);
                lessons.add(new Lesson(dayNum, title, ""));
            }

            // Pre-generate ID cục bộ (sync, không cần network)
            String roadmapId = fsManager.generateRoadmapId();
            roadmap.setId(roadmapId);
            roadmap.setTotalLessons(lessons.size());

            // Cập nhật UI ngay — không đợi Firebase
            if (loadingToast != null) loadingToast.cancel();
            Toast.makeText(this, "Tạo khoá học thành công!", Toast.LENGTH_SHORT).show();
            queryGen++;
            adapter.addRoadmap(roadmap);
            recycler.scrollToPosition(0);
            updateEmptyState();

            // Firebase lưu nền — fire and forget
            fsManager.createRoadmap(roadmap, lessons, new FirestoreManager.Callback<String>() {
                @Override public void onSuccess(String id) {}
                @Override public void onError(String message) {}
            });

            // AI load nội dung từng ngày — chạy song song, không chờ Firebase
            preGenerateLessonsInBackground(roadmapId, planTitle, topic, level, lessons);

        } catch (Exception e) {
            if (loadingToast != null) loadingToast.cancel();
            Toast.makeText(this, "Không thể phân tích kết quả AI. Thử lại nhé!", Toast.LENGTH_LONG).show();
        }
    }

    // ─────────────────────────────────────────────
    //  Delete
    // ─────────────────────────────────────────────

    private void confirmDelete(Roadmap roadmap) {
        new AlertDialog.Builder(this)
                .setTitle("Xóa lộ trình")
                .setMessage("Xóa \"" + roadmap.getTitle() + "\"?\nToàn bộ tiến độ sẽ bị mất.")
                .setPositiveButton("Xóa", (d, w) -> {
                    adapter.removeRoadmap(roadmap);
                    updateEmptyState();
                    fsManager.deleteRoadmap(roadmap.getId(), new FirestoreManager.Callback<Void>() {
                        @Override
                        public void onSuccess(Void result) {}
                        @Override
                        public void onError(String message) {
                            ui.post(() -> {
                                adapter.addRoadmap(roadmap);
                                updateEmptyState();
                                Toast.makeText(StudyPlanActivity.this,
                                        "Lỗi xóa: " + message, Toast.LENGTH_SHORT).show();
                            });
                        }
                    });
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    // ─────────────────────────────────────────────
    //  Navigation
    // ─────────────────────────────────────────────

    private void openDetail(Roadmap roadmap) {
        needsRefresh = true;
        Intent intent = new Intent(this, PlanDetailActivity.class);
        intent.putExtra("roadmap_id", roadmap.getId());
        intent.putExtra("roadmap_title", roadmap.getTitle());
        intent.putExtra("topic", roadmap.getTopic());
        intent.putExtra("level", roadmap.getLevel());
        intent.putExtra("total_days", roadmap.getTotalDays());
        startActivity(intent);
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (fsManager != null && needsRefresh) {
            needsRefresh = false;
            loadRoadmaps();
        }
    }

    private void updateEmptyState() {
        emptyState.setVisibility(roadmaps.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showSignInRequired() {
        new AlertDialog.Builder(this)
                .setTitle("Đăng nhập cần thiết")
                .setMessage("Tính năng lộ trình học tập yêu cầu đăng nhập để lưu dữ liệu trên cloud.")
                .setPositiveButton("OK", (d, w) -> finish())
                .show();
    }

    // ─────────────────────────────────────────────
    //  Pre-generate lesson content in background
    // ─────────────────────────────────────────────

    private void preGenerateLessonsInBackground(String roadmapId, String roadmapTitle,
                                                 String topic, String level, List<Lesson> lessons) {
        new Thread(() -> {
            for (Lesson lesson : lessons) {
                if (!lesson.getTheoryContent().isEmpty()) continue;
                CountDownLatch latch = new CountDownLatch(1);
                GeminiApi.generateLessonContent(
                        roadmapTitle, topic, level,
                        lesson.getDayNumber(), lesson.getTitle(),
                        new GeminiApi.SimpleCallback() {
                            @Override
                            public void onResult(String json) {
                                parseAndSaveLessonContent(roadmapId, lesson, json);
                                latch.countDown();
                            }
                            @Override
                            public void onError(String error) {
                                latch.countDown();
                            }
                        });
                try { latch.await(90, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            }
        }).start();
    }

    private void parseAndSaveLessonContent(String roadmapId, Lesson lesson, String raw) {
        try {
            String json = raw.trim();
            if (json.startsWith("```json")) json = json.substring(7);
            else if (json.startsWith("```"))  json = json.substring(3);
            if (json.endsWith("```")) json = json.substring(0, json.length() - 3);
            json = json.trim();

            JSONObject obj  = new JSONObject(json);
            String theory   = obj.optString("theory", "");
            String code     = obj.optString("codeExample", "");
            JSONArray exArr = obj.optJSONArray("exercises");
            List<String> exList = new ArrayList<>();
            if (exArr != null) {
                for (int i = 0; i < exArr.length(); i++) exList.add(exArr.getString(i));
            }
            lesson.setTheoryContent(theory);
            lesson.setCodeExample(code);
            lesson.setExercises(exList);

            fsManager.updateLesson(roadmapId, lesson, new FirestoreManager.Callback<Void>() {
                @Override public void onSuccess(Void r) {}
                @Override public void onError(String msg) {}
            });
        } catch (Exception ignored) {}
    }
}
