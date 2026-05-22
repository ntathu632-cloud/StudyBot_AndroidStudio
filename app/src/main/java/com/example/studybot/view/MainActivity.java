package com.example.studybot.view;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.snackbar.Snackbar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.studybot.R;
import com.example.studybot.adapter.MathChatAdapter;
import com.example.studybot.api.GeminiApi;
import com.example.studybot.api.PromptManager;
import com.example.studybot.model.ChatMessage;
import com.example.studybot.model.ChatSession;
import com.example.studybot.repository.SessionManager;
import com.example.studybot.utils.ErrorHandler;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    // UI
    private RecyclerView      recycler;
    private MathChatAdapter   adapter;
    private TextInputEditText etInput;
    private FloatingActionButton btnSend;
    private FloatingActionButton fabScrollDown;
    private ImageButton       btnDark, btnHistory, btnNewChat;
    private TextView          tvSessionTitle;

    // Image attach UI
    private ImageButton btnAttachImage;
    private ImageView   ivImagePreview;
    private View        layoutImagePreview;
    private ImageButton btnRemoveImage;

    // Image state (cleared after each send)
    private String  pendingImageBase64  = null;
    private Bitmap  pendingImageBitmap  = null;

    // Image picker launcher
    private ActivityResultLauncher<Intent> imagePickerLauncher;

    // Data
    private List<ChatMessage> messages;
    private SessionManager    sessionManager;
    private ChatSession       currentSession;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private boolean isStreaming      = false;
    private int     streamingBotIdx  = -1;
    private boolean titleGenerated   = false;
    private long    lastStreamRender = 0;
    private static final long STREAM_THROTTLE_MS = 80;

    public static final int REQ_HISTORY = 1001;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);
        applyDarkMode(sessionManager.isDarkMode());

        // Register image picker before setContentView
        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) processSelectedImage(uri);
                    }
                });

        setContentView(R.layout.activity_main);

        // Views
        recycler       = findViewById(R.id.recyclerView);
        etInput        = findViewById(R.id.etInput);
        btnSend        = findViewById(R.id.btnSend);
        fabScrollDown  = findViewById(R.id.fabScrollDown);
        btnDark        = findViewById(R.id.btnDarkMode);
        btnHistory     = findViewById(R.id.btnHistory);
        btnNewChat     = findViewById(R.id.btnNewChat);
        tvSessionTitle = findViewById(R.id.tvSessionTitle);

        // Image attach views
        btnAttachImage    = findViewById(R.id.btnAttachImage);
        ivImagePreview    = findViewById(R.id.ivImagePreview);
        layoutImagePreview = findViewById(R.id.layoutImagePreview);
        btnRemoveImage    = findViewById(R.id.btnRemoveImage);

        btnAttachImage.setOnClickListener(v -> pickImage());
        btnRemoveImage.setOnClickListener(v -> clearPendingImage());

        // Khôi phục hoặc tạo session
        loadOrCreateSession();

        // RecyclerView
        boolean dark = sessionManager.isDarkMode();
        adapter = new MathChatAdapter(this, messages, dark);
        adapter.setOnRegenerateListener(idx -> {
            if (!isStreaming) regenerateAt(idx);
        });
        adapter.setOnReplyListener(text -> {
            etInput.setText(text);
            etInput.setSelection(text.length());
            etInput.requestFocus();
        });
        LinearLayoutManager llm = new LinearLayoutManager(this);
        recycler.setLayoutManager(llm);
        recycler.setAdapter(adapter);
        if (savedInstanceState != null) {
            int pos    = savedInstanceState.getInt("rv_pos", -1);
            int offset = savedInstanceState.getInt("rv_offset", 0);
            if (pos >= 0) {
                recycler.post(() -> {
                    LinearLayoutManager lm2 = (LinearLayoutManager) recycler.getLayoutManager();
                    if (lm2 != null) lm2.scrollToPositionWithOffset(pos, offset);
                });
            } else {
                scrollToBottom(true);
            }
        } else {
            scrollToBottom(true);
        }
        recycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm == null) return;
                int last  = lm.findLastVisibleItemPosition();
                int total = adapter.getItemCount() - 1;
                // Hiện FAB khi user đã cuộn lên xa (last < total - 1),
                // ẩn khi đang ở gần cuối (thấy tin cuối hoặc gần cuối)
                fabScrollDown.setVisibility(last < total - 1 ? View.VISIBLE : View.GONE);
            }
        });

        fabScrollDown.setOnClickListener(v -> {
            int last = adapter.getItemCount() - 1;
            if (last >= 0) recycler.smoothScrollToPosition(last);
        });

        // Pre-fill input if launched from LessonDetailActivity
        String initialMsg = getIntent().getStringExtra("initial_message");
        if (initialMsg != null && !initialMsg.isEmpty()) {
            etInput.setText(initialMsg);
            etInput.setSelection(initialMsg.length());
        }

        // ── Send ──
        btnSend.setOnClickListener(v -> handleSend());
        etInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) { handleSend(); return true; }
            return false;
        });

        // ── Dark mode ──
        btnDark.setOnClickListener(v -> {
            boolean nowDark = (getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            // Lưu session hiện tại và đảm bảo nó được restore sau recreate
            saveCurrentSession();
            sessionManager.setActiveSessionId(currentSession.getId());
            getIntent().removeExtra("new_session"); // xóa flag để loadOrCreateSession không tạo session mới
            sessionManager.setDarkMode(!nowDark);
            applyDarkMode(!nowDark);
            recreate();
        });

        // ── Về trang chủ ──
        btnHistory.setOnClickListener(v -> {
            saveCurrentSession();
            finish();
            overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
        });

        // ── Chat mới ──
        btnNewChat.setOnClickListener(v -> startNewChat());

        // ── Nhấn vào title để đổi tên ──
        tvSessionTitle.setOnClickListener(v -> showRenameDialog());
    }

    // ─────────────────────────────────────────────
    //  Session management
    // ─────────────────────────────────────────────

    private void regenerateAt(int botIndex) {
        while (messages.size() > botIndex) {
            messages.remove(messages.size() - 1);
            adapter.notifyItemRemoved(messages.size());
        }

        String lastUserText = null;
        for (int i = botIndex - 1; i >= 0; i--) {
            if (messages.get(i).getType() == ChatMessage.TYPE_USER) {
                lastUserText = messages.get(i).getText();
                break;
            }
        }

        if (lastUserText == null) return;

        addTypingIndicator();
        isStreaming = true;
        btnSend.setEnabled(false);

        GeminiApi.streamMessage(messages, new GeminiApi.StreamCallback() {
            final StringBuilder full = new StringBuilder();
            boolean firstChunk = true;

            @Override public void onChunk(String chunk) {
                full.append(chunk);
                uiHandler.post(() -> {
                    if (firstChunk) {
                        removeTypingIndicator();
                        streamingBotIdx = addBotMessage(full.toString());
                        lastStreamRender = System.currentTimeMillis();
                        firstChunk = false;
                    } else if (streamingBotIdx >= 0 && streamingBotIdx < messages.size()) {
                        long now = System.currentTimeMillis();
                        if (now - lastStreamRender >= STREAM_THROTTLE_MS) {
                            lastStreamRender = now;
                            adapter.updateStreamingMessage(streamingBotIdx, full.toString());
                        }
                    }
                });
            }

            @Override public void onComplete() {
                uiHandler.post(() -> {
                    isStreaming = false;
                    btnSend.setEnabled(true);
                    int finalIdx = streamingBotIdx;
                    streamingBotIdx = -1;
                    adapter.finalizeStreamingMessage(finalIdx, full.toString());
                    saveCurrentSession();
                });
            }

            @Override public void onError(String error) {
                uiHandler.post(() -> {
                    isStreaming = false;
                    btnSend.setEnabled(true);
                    if (streamingBotIdx >= 0 && full.length() > 0) {
                        int finalIdx = streamingBotIdx;
                        streamingBotIdx = -1;
                        adapter.finalizeStreamingMessage(finalIdx, full.toString());
                        Snackbar.make(recycler,
                                "Kết nối bị gián đoạn. Phản hồi có thể chưa đầy đủ.",
                                Snackbar.LENGTH_LONG).show();
                    } else {
                        removeTypingIndicator();
                        streamingBotIdx = -1;
                        addBotMessage("Không thể kết nối tới máy chủ. Vui lòng thử lại.");
                    }
                    saveCurrentSession();
                });
            }
        });
    }
    private void loadOrCreateSession() {
        boolean forceNew = getIntent().getBooleanExtra("new_session", false);
        if (forceNew) {
            currentSession = sessionManager.createNewSession();
        } else {
            String activeId = sessionManager.getActiveSessionId();
            if (activeId != null) {
                List<ChatSession> all = sessionManager.getAllSessions();
                for (ChatSession s : all) {
                    if (s.getId().equals(activeId)) {
                        currentSession = s;
                        break;
                    }
                }
            }
            if (currentSession == null) {
                currentSession = sessionManager.createNewSession();
            }
        }

        messages = sessionManager.loadMessages(currentSession.getId());
        titleGenerated = !currentSession.getTitle().equals("Cuộc trò chuyện mới");

        // Nếu session trống, thêm welcome message
        if (messages.isEmpty()) {
            messages.add(new ChatMessage(PromptManager.getWelcomeMessage(), ChatMessage.TYPE_BOT));
        }

        updateTitleDisplay();
    }

    private void saveCurrentSession() {
        if (currentSession == null) return;
        // Không lưu session rỗng vào lịch sử (chưa có tin nhắn thật từ user)
        boolean hasUserMessage = false;
        for (ChatMessage m : messages) {
            if (m.getType() == ChatMessage.TYPE_USER) { hasUserMessage = true; break; }
        }
        if (!hasUserMessage) {
            sessionManager.deleteSession(currentSession.getId());
            return;
        }
        sessionManager.saveMessages(currentSession.getId(), messages);
        // Cập nhật preview từ tin nhắn cuối
        for (int i = messages.size() - 1; i >= 0; i--) {
            ChatMessage m = messages.get(i);
            if (m.getType() != ChatMessage.TYPE_TYPING) {
                sessionManager.updateSessionPreview(currentSession.getId(), m.getText());
                break;
            }
        }
    }

    private void startNewChat() {
        saveCurrentSession();
        clearPendingImage();
        currentSession = sessionManager.createNewSession();
        messages = sessionManager.loadMessages(currentSession.getId());
        titleGenerated = false;

        adapter = new MathChatAdapter(this, messages, sessionManager.isDarkMode());
        adapter.setOnRegenerateListener(idx -> {
            if (!isStreaming) regenerateAt(idx);
        });
        adapter.setOnReplyListener(text -> {
            etInput.setText(text);
            etInput.setSelection(text.length());
            etInput.requestFocus();
        });
        recycler.setAdapter(adapter);

        addBotMessage(PromptManager.getNewChatMessage());
        updateTitleDisplay();
        sessionManager.saveMessages(currentSession.getId(), messages);
    }

    private void updateTitleDisplay() {
        if (tvSessionTitle != null && currentSession != null) {
            tvSessionTitle.setText(currentSession.getTitle());
        }
    }

    // ─────────────────────────────────────────────
    //  Image picker helpers
    // ─────────────────────────────────────────────

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        imagePickerLauncher.launch(intent);
    }

    private void processSelectedImage(Uri uri) {
        new Thread(() -> {
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                Bitmap original = BitmapFactory.decodeStream(is);
                if (original == null) {
                    uiHandler.post(() ->
                            Toast.makeText(this, "Không thể đọc ảnh này", Toast.LENGTH_SHORT).show());
                    return;
                }

                // Scale for API (max 768px on longest side)
                Bitmap scaled = scaleBitmap(original, 768);
                if (scaled != original) original.recycle();

                // Encode to JPEG base64 for Gemini API
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos);
                pendingImageBase64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);

                // Smaller thumbnail for chat display
                pendingImageBitmap = scaleBitmap(scaled, 400);
                if (pendingImageBitmap != scaled) scaled.recycle();

                uiHandler.post(() -> {
                    ivImagePreview.setImageBitmap(pendingImageBitmap);
                    layoutImagePreview.setVisibility(View.VISIBLE);
                });
            } catch (Exception e) {
                uiHandler.post(() ->
                        Toast.makeText(this, "Không thể tải ảnh", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private Bitmap scaleBitmap(Bitmap src, int maxSize) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= maxSize && h <= maxSize) return src;
        float ratio = Math.min((float) maxSize / w, (float) maxSize / h);
        return Bitmap.createScaledBitmap(src, (int) (w * ratio), (int) (h * ratio), true);
    }

    private void clearPendingImage() {
        pendingImageBase64 = null;
        pendingImageBitmap = null;
        layoutImagePreview.setVisibility(View.GONE);
        ivImagePreview.setImageBitmap(null);
    }

    // ─────────────────────────────────────────────
    //  Handle send
    // ─────────────────────────────────────────────

    private void handleSend() {
        if (isStreaming) return;
        String text = etInput.getText() != null
                ? etInput.getText().toString().trim() : "";

        boolean hasText  = !text.isEmpty();
        boolean hasImage = pendingImageBase64 != null;
        if (!hasText && !hasImage) return;

        if (!ErrorHandler.isNetworkAvailable(this)) {
            Snackbar.make(recycler, "Không có kết nối mạng. Vui lòng kiểm tra lại.",
                    Snackbar.LENGTH_SHORT).show();
            return;
        }

        // Capture and clear pending image before async work
        final String imageBase64   = pendingImageBase64;
        final Bitmap imageBitmap   = pendingImageBitmap;
        clearPendingImage();

        etInput.setText("");
        if (!titleGenerated) setTitleFromMessage(hasText ? text : "Phân tích ảnh");
        addUserMessage(text, imageBitmap);
        addTypingIndicator();
        isStreaming = true;
        btnSend.setEnabled(false);

        GeminiApi.StreamCallback callback = new GeminiApi.StreamCallback() {
            final StringBuilder full = new StringBuilder();
            boolean firstChunk = true;

            @Override public void onChunk(String chunk) {
                full.append(chunk);
                uiHandler.post(() -> {
                    if (firstChunk) {
                        removeTypingIndicator();
                        streamingBotIdx = addBotMessage(full.toString());
                        lastStreamRender = System.currentTimeMillis();
                        firstChunk = false;
                    } else if (streamingBotIdx >= 0 && streamingBotIdx < messages.size()) {
                        long now = System.currentTimeMillis();
                        if (now - lastStreamRender >= STREAM_THROTTLE_MS) {
                            lastStreamRender = now;
                            adapter.updateStreamingMessage(streamingBotIdx, full.toString());
                        }
                    }
                });
            }

            @Override public void onComplete() {
                uiHandler.post(() -> {
                    isStreaming = false;
                    btnSend.setEnabled(true);
                    int finalIdx = streamingBotIdx;
                    streamingBotIdx = -1;
                    adapter.finalizeStreamingMessage(finalIdx, full.toString());
                    saveCurrentSession();
                });
            }

            @Override public void onError(String error) {
                uiHandler.post(() -> {
                    isStreaming = false;
                    btnSend.setEnabled(true);
                    if (streamingBotIdx >= 0 && full.length() > 0) {
                        int finalIdx = streamingBotIdx;
                        streamingBotIdx = -1;
                        adapter.finalizeStreamingMessage(finalIdx, full.toString());
                        Snackbar.make(recycler,
                                "Kết nối bị gián đoạn. Phản hồi có thể chưa đầy đủ.",
                                Snackbar.LENGTH_LONG).show();
                    } else {
                        removeTypingIndicator();
                        streamingBotIdx = -1;
                        addBotMessage("Không thể kết nối tới máy chủ. Vui lòng thử lại.");
                    }
                    saveCurrentSession();
                });
            }
        };

        if (hasImage) {
            GeminiApi.streamMessageWithImage(messages, imageBase64, "image/jpeg", callback);
        } else {
            GeminiApi.streamMessage(messages, callback);
        }
    }

    // ─────────────────────────────────────────────
    //  Auto title từ tin nhắn đầu của user
    // ─────────────────────────────────────────────

    private void setTitleFromMessage(String text) {
        titleGenerated = true;
        // Chuẩn hoá: bỏ newline, thu gọn khoảng trắng
        String title = text.trim().replaceAll("\\s+", " ");
        if (title.length() > 42) {
            // Cắt tại khoảng trắng gần nhất trước 42 ký tự
            int cut = title.lastIndexOf(' ', 42);
            title = (cut > 8 ? title.substring(0, cut) : title.substring(0, 42)) + "…";
        }
        currentSession.setTitle(title);
        sessionManager.renameSession(currentSession.getId(), title);
        updateTitleDisplay();
    }

    // ─────────────────────────────────────────────
    //  Rename dialog
    // ─────────────────────────────────────────────

    private void showRenameDialog() {
        TextInputEditText input = new TextInputEditText(this);
        input.setText(currentSession.getTitle());
        input.selectAll();
        int pad = (int)(16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Đổi tên cuộc trò chuyện")
                .setView(input)
                .setPositiveButton("Lưu", (d, w) -> {
                    String name = input.getText() != null
                            ? input.getText().toString().trim() : "";
                    if (!name.isEmpty()) {
                        currentSession.setTitle(name);
                        sessionManager.renameSession(currentSession.getId(), name);
                        updateTitleDisplay();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    // ─────────────────────────────────────────────
    //  Activity result (chọn session từ HistoryActivity)
    // ─────────────────────────────────────────────

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_HISTORY && resultCode == RESULT_OK && data != null) {
            String sessionId = data.getStringExtra("session_id");
            if (sessionId != null) {
                switchToSession(sessionId);
            }
        }
    }

    private void switchToSession(String sessionId) {
        saveCurrentSession();
        List<ChatSession> all = sessionManager.getAllSessions();
        for (ChatSession s : all) {
            if (s.getId().equals(sessionId)) {
                currentSession = s;
                break;
            }
        }
        sessionManager.setActiveSessionId(sessionId);
        messages = sessionManager.loadMessages(sessionId);
        titleGenerated = !currentSession.getTitle().equals("Cuộc trò chuyện mới");

        adapter = new MathChatAdapter(this, messages, sessionManager.isDarkMode());
        adapter.setOnRegenerateListener(idx -> {
            if (!isStreaming) regenerateAt(idx);
        });
        adapter.setOnReplyListener(text -> {
            etInput.setText(text);
            etInput.setSelection(text.length());
            etInput.requestFocus();
        });
        recycler.setAdapter(adapter);
        updateTitleDisplay();
        scrollToBottom(true);
    }

    // ─────────────────────────────────────────────
    //  Message helpers
    // ─────────────────────────────────────────────

    private void addUserMessage(String text, Bitmap imageBitmap) {
        ChatMessage msg = new ChatMessage(text, ChatMessage.TYPE_USER);
        if (imageBitmap != null) msg.setImageBitmap(imageBitmap);
        messages.add(msg);
        int pos = messages.size() - 1;
        adapter.notifyItemInserted(pos);
        scrollUserMessageToTop(pos);
    }

    // Đặt tin nhắn user vừa gửi gần đầu màn hình (ChatGPT-style).
    // Bot response sẽ xuất hiện bên dưới, user tự kéo xuống đọc.
    private void scrollUserMessageToTop(int pos) {
        if (pos < 0) return;
        recycler.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                recycler.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                LinearLayoutManager lm = (LinearLayoutManager) recycler.getLayoutManager();
                if (lm != null && pos < adapter.getItemCount()) {
                    lm.scrollToPositionWithOffset(pos, 0);
                }
            }
        });
    }

    private int addBotMessage(String text) {
        messages.add(new ChatMessage(text, ChatMessage.TYPE_BOT));
        int idx = messages.size() - 1;
        adapter.notifyItemInserted(idx);
        return idx;
    }

    private void addTypingIndicator() {
        messages.add(new ChatMessage("", ChatMessage.TYPE_TYPING));
        adapter.notifyItemInserted(messages.size() - 1);
    }

    private void removeTypingIndicator() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).getType() == ChatMessage.TYPE_TYPING) {
                messages.remove(i);
                adapter.notifyItemRemoved(i);
                break;
            }
        }
    }

    /**
     * Force scroll xuống cuối — bỏ qua userIsAtBottom flag.
     * smooth=false: instant snap (user vừa gửi tin nhắn).
     * smooth=true : animated (fab button, load session mới).
     */
    private void scrollToBottom(boolean smooth) {
        if (messages.isEmpty()) return;
        int pos = messages.size() - 1;
        uiHandler.postDelayed(() -> {
            if (pos < adapter.getItemCount()) {
                if (smooth) {
                    recycler.smoothScrollToPosition(pos);
                } else {
                    recycler.scrollToPosition(pos);
                }
            }
        }, smooth ? 80 : 30);
    }

    private void applyDarkMode(boolean dark) {
        AppCompatDelegate.setDefaultNightMode(dark
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO);
    }

    @Override protected void onPause() {
        super.onPause();
        saveCurrentSession();
    }
}