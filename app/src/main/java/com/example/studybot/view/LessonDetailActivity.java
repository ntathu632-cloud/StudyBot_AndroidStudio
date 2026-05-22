package com.example.studybot.view;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.example.studybot.R;
import com.example.studybot.api.GeminiApi;
import com.example.studybot.model.ChatSession;
import com.example.studybot.model.Lesson;
import com.example.studybot.repository.FirestoreManager;
import com.example.studybot.repository.SessionManager;
import com.example.studybot.utils.ErrorHandler;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class LessonDetailActivity extends AppCompatActivity {

    private FirestoreManager fsManager;
    private Lesson           lesson;
    private String           roadmapId;
    private String           roadmapTitle;
    private String           topic;
    private String           level;

    private WebView      webView;
    private LinearLayout layoutLoading;
    private TextView     tvLoadingHint;
    private ImageButton  btnToggleComplete;
    private boolean      isDark;

    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager sm = new SessionManager(this);
        isDark = sm.isDarkMode();
        AppCompatDelegate.setDefaultNightMode(isDark
                ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        setContentView(R.layout.activity_lesson_detail);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        fsManager = new FirestoreManager(user.getUid());

        roadmapId    = getIntent().getStringExtra("roadmap_id");
        String lessonId = getIntent().getStringExtra("lesson_id");
        roadmapTitle = getIntent().getStringExtra("roadmap_title");
        topic        = getIntent().getStringExtra("topic");
        level        = getIntent().getStringExtra("level");

        if (roadmapId == null || lessonId == null) { finish(); return; }

        webView           = findViewById(R.id.webViewLesson);
        layoutLoading     = findViewById(R.id.layoutLoading);
        tvLoadingHint     = findViewById(R.id.tvLoadingHint);
        btnToggleComplete = findViewById(R.id.btnToggleComplete);

        TextView tvDayLabel = findViewById(R.id.tvLessonDayLabel);
        TextView tvTitle    = findViewById(R.id.tvLessonDetailTitle);

        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        MaterialButton btnAskAI = findViewById(R.id.btnAskAI);
        btnAskAI.setOnClickListener(v -> openAIChat());

        Lesson passedLesson = (Lesson) getIntent().getSerializableExtra("lesson");
        if (passedLesson != null) {
            lesson = passedLesson;
            tvDayLabel.setText("Ngày " + lesson.getDayNumber());
            tvTitle.setText(lesson.getTitle());
            updateCompletionButton();
            btnToggleComplete.setOnClickListener(v -> toggleComplete());
            if (lesson.getTheoryContent().isEmpty()) {
                generateAndDisplayContent();
            } else {
                displayContent();
            }
        } else {
            showLoading("Đang tải bài học...");
            fsManager.getLesson(roadmapId, lessonId, new FirestoreManager.Callback<Lesson>() {
                @Override
                public void onSuccess(Lesson result) {
                    lesson = result;
                    ui.post(() -> {
                        tvDayLabel.setText("Ngày " + lesson.getDayNumber());
                        tvTitle.setText(lesson.getTitle());
                        updateCompletionButton();
                        btnToggleComplete.setOnClickListener(v -> toggleComplete());

                        if (lesson.getTheoryContent().isEmpty()) {
                            generateAndDisplayContent();
                        } else {
                            displayContent();
                        }
                    });
                }

                @Override
                public void onError(String message) {
                    ui.post(() -> tvLoadingHint.setText("Không thể tải bài học. Vui lòng thử lại."));
                }
            });
        }
    }

    private void generateAndDisplayContent() {
        if (!ErrorHandler.isNetworkAvailable(this)) {
            tvLoadingHint.setText("Không có kết nối mạng. Vui lòng kiểm tra lại.");
            return;
        }

        tvLoadingHint.setText("AI đang soạn bài học...");
        showLoading(null);

        GeminiApi.generateLessonContent(
                roadmapTitle != null ? roadmapTitle : topic,
                topic != null ? topic : "",
                level != null ? level : "Cơ bản",
                lesson.getDayNumber(),
                lesson.getTitle(),
                new GeminiApi.SimpleCallback() {
                    @Override
                    public void onResult(String jsonResult) {
                        parseLessonContent(jsonResult);
                    }

                    @Override
                    public void onError(String error) {
                        ui.post(() -> tvLoadingHint.setText("Không thể tải nội dung AI. Vui lòng thử lại."));
                    }
                });
    }

    private void parseLessonContent(String raw) {
        try {
            String json = raw.trim();
            if (json.startsWith("```json")) json = json.substring(7);
            else if (json.startsWith("```")) json = json.substring(3);
            if (json.endsWith("```")) json = json.substring(0, json.length() - 3);
            json = json.trim();

            JSONObject obj     = new JSONObject(json);
            String theory      = obj.optString("theory", "");
            String code        = obj.optString("codeExample", "");
            String lang        = obj.optString("codeLanguage", "");
            JSONArray exArr    = obj.optJSONArray("exercises");
            List<String> exList = new ArrayList<>();
            if (exArr != null) {
                for (int i = 0; i < exArr.length(); i++) {
                    exList.add(exArr.getString(i));
                }
            }

            lesson.setTheoryContent(theory);
            lesson.setCodeExample(code);
            lesson.setExercises(exList);

            fsManager.updateLesson(roadmapId, lesson, new FirestoreManager.Callback<Void>() {
                @Override public void onSuccess(Void r) {}
                @Override public void onError(String msg) {}
            });

            ui.post(this::displayContent);

        } catch (Exception e) {
            ui.post(() -> tvLoadingHint.setText("Lỗi phân tích dữ liệu AI. Vui lòng thử lại."));
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void displayContent() {
        layoutLoading.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);
        webView.setBackgroundColor(Color.TRANSPARENT);

        webView.setWebViewClient(new WebViewClient());

        webView.loadDataWithBaseURL(
                "https://cdn.jsdelivr.net",
                buildHtml(),
                "text/html",
                "UTF-8",
                null);
    }

    private String buildHtml() {
        String fg         = isDark ? "#F5F1F1" : "#1E1E1E";
        String bg         = isDark ? "#121010" : "#FFFFFF";
        String accentC    = isDark ? "#D96C47" : "#D96C47";
        String borderC    = isDark ? "#3A3030" : "#E8DADA";
        String inlineBg   = isDark ? "#2B2525" : "#F5EAEA";
        String inlineFg   = isDark ? "#D96C47" : "#6E0B05";
        String preBg      = isDark ? "#181515" : "#F8F8F8";
        String preFg      = isDark ? "#F5F1F1" : "#1E1E1E";
        String preBorderC = isDark ? "#3A3030" : "#EEEEEE";
        String thBg       = isDark ? "#231F1F" : "#F5EAEA";
        String strongC    = isDark ? "#F5D5D5" : "#4A0000";

        // Build content string for marked.js
        StringBuilder content = new StringBuilder();
        content.append(lesson.getTheoryContent());

        String code = lesson.getCodeExample();
        if (code != null && !code.trim().isEmpty()) {
            content.append("\n\n## Ví dụ code\n\n```\n").append(code).append("\n```");
        }

        List<String> exercises = lesson.getExercises();
        if (exercises != null && !exercises.isEmpty()) {
            content.append("\n\n## Bài tập thực hành\n\n");
            for (int i = 0; i < exercises.size(); i++) {
                content.append(i + 1).append(". ").append(exercises.get(i)).append("\n");
            }
        }

        String escaped = content.toString()
                .replace("\\", "\\\\")
                .replace("`", "\\`")
                .replace("$", "\\$")
                .replace("</", "<\\/");

        return "<!DOCTYPE html><html><head>" +
                "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no'>" +
                "<link rel='stylesheet' href='https://cdn.jsdelivr.net/npm/katex@0.16.9/dist/katex.min.css'>" +
                "<script src='https://cdn.jsdelivr.net/npm/katex@0.16.9/dist/katex.min.js'></script>" +
                "<script src='https://cdn.jsdelivr.net/npm/katex@0.16.9/dist/contrib/auto-render.min.js'></script>" +
                "<script src='https://cdn.jsdelivr.net/npm/marked@9.1.6/marked.min.js'></script>" +
                "<style>" +
                "*{margin:0;padding:0;box-sizing:border-box}" +
                "html{width:100%;overflow-x:hidden;background:" + bg + "}" +
                "body{width:100%;max-width:100%;background:" + bg + ";color:" + fg + ";" +
                "font-family:'Roboto','Noto Sans','Inter',system-ui,sans-serif;" +
                "font-size:16px;line-height:1.8;padding:16px 16px 32px 16px;" +
                "word-wrap:break-word;overflow-wrap:break-word;word-break:break-word}" +
                "strong{font-weight:700;color:" + strongC + "}" +
                "h1,h2,h3{color:" + accentC + ";font-weight:700;line-height:1.35}" +
                "h1{font-size:1.2em;margin:16px 0 8px}" +
                "h2{font-size:1.1em;margin:14px 0 6px;padding-bottom:4px;border-bottom:1px solid " + borderC + "}" +
                "h3{font-size:1.02em;margin:10px 0 4px}" +
                "p{margin:0 0 12px}" +
                "blockquote{border-left:3px solid " + accentC + ";padding:4px 0 4px 12px;margin:8px 0 12px;opacity:0.85}" +
                "code{background:" + inlineBg + ";color:" + inlineFg + ";padding:2px 6px;" +
                "border-radius:5px;font-family:'Courier New',Consolas,monospace;font-size:0.86em;font-weight:500}" +
                "pre{background:" + preBg + ";border-radius:12px;padding:14px;margin:12px 0;" +
                "overflow-x:auto;max-width:100%;border:1px solid " + preBorderC + "}" +
                "pre code{background:transparent;padding:0;color:" + preFg + ";font-size:0.88em;" +
                "white-space:pre;line-height:1.6;font-weight:400;word-break:normal;overflow-wrap:normal}" +
                "ol,ul{padding-left:24px;margin:6px 0 12px}" +
                "li{margin:6px 0;line-height:1.7}" +
                "table{border-collapse:collapse;width:100%;margin:12px 0;font-size:0.9em}" +
                "th,td{border:1px solid " + borderC + ";padding:8px 12px;text-align:left}" +
                "th{background:" + thBg + ";font-weight:600;color:" + accentC + "}" +
                "</style></head><body>" +
                "<div id='content'></div>" +
                "<script>" +
                "var raw = `" + escaped + "`;" +
                "document.getElementById('content').innerHTML = marked.parse(raw, { html: false });" +
                "renderMathInElement(document.body,{delimiters:[" +
                "{left:'$$',right:'$$',display:true}," +
                "{left:'$',right:'$',display:false}" +
                "],throwOnError:false});" +
                "</script>" +
                "</body></html>";
    }

    private void toggleComplete() {
        if (lesson == null) return;
        boolean newState = !lesson.isCompleted();
        lesson.setCompleted(newState);
        updateCompletionButton();

        fsManager.setLessonCompleted(roadmapId, lesson.getId(), newState,
                new FirestoreManager.Callback<Void>() {
                    @Override public void onSuccess(Void r) {
                        ui.post(() -> Toast.makeText(LessonDetailActivity.this,
                                newState ? "Đã hoàn thành bài học!" : "Đã bỏ đánh dấu",
                                Toast.LENGTH_SHORT).show());
                    }
                    @Override public void onError(String msg) {
                        lesson.setCompleted(!newState);
                        ui.post(() -> updateCompletionButton());
                    }
                });
    }

    private void updateCompletionButton() {
        if (lesson == null) return;
        btnToggleComplete.setImageResource(
                lesson.isCompleted() ? R.drawable.ic_check_circle : R.drawable.ic_circle);
    }

    private void openAIChat() {
        String contextMsg = "Tôi đang học bài " + lesson.getDayNumber()
                + ": \"" + lesson.getTitle() + "\"";
        if (topic != null && !topic.isEmpty()) contextMsg += " trong lộ trình " + topic;
        contextMsg += ". ";

        // Chỉ tạo session mới khi không có session hợp lệ đang active.
        // Tránh tình trạng mỗi lần bấm "Hỏi AI" lại sinh thêm một session rỗng.
        SessionManager sm = new SessionManager(this);
        String activeId = sm.getActiveSessionId();
        boolean hasValidSession = false;
        if (activeId != null) {
            for (ChatSession s : sm.getAllSessions()) {
                if (s.getId().equals(activeId)) { hasValidSession = true; break; }
            }
        }
        if (!hasValidSession) {
            ChatSession newSession = sm.createNewSession();
            String title = "Hỏi về: " + lesson.getTitle();
            if (title.length() > 42) title = title.substring(0, 42) + "…";
            newSession.setTitle(title);
            sm.renameSession(newSession.getId(), title);
        }

        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra("initial_message", contextMsg);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void showLoading(String hint) {
        layoutLoading.setVisibility(View.VISIBLE);
        webView.setVisibility(View.GONE);
        if (hint != null) tvLoadingHint.setText(hint);
    }
}
