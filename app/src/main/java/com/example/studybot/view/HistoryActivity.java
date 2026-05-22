package com.example.studybot.view;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.studybot.R;
import com.example.studybot.model.ChatSession;
import com.example.studybot.repository.SessionManager;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class HistoryActivity extends AppCompatActivity {

    private RecyclerView      recycler;
    private SessionAdapter    adapter;
    private SessionManager    sessionManager;
    private List<ChatSession> sessions;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SessionManager sm = new SessionManager(this);
        AppCompatDelegate.setDefaultNightMode(sm.isDarkMode()
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO);
        setContentView(R.layout.activity_history);

        sessionManager = new SessionManager(this);
        sessions       = sessionManager.getAllSessions();

        recycler = findViewById(R.id.recyclerSessions);
        recycler.setLayoutManager(new LinearLayoutManager(this));

        adapter = new SessionAdapter(sessions,
                // onSelect
                session -> {
                    sessionManager.setActiveSessionId(session.getId());
                    openChat(false);
                },
                // onRename
                session -> showRenameDialog(session),
                // onDelete
                session -> showDeleteDialog(session)
        );
        recycler.setAdapter(adapter);

        // Back button
        ImageButton btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        // New chat button
        View btnNew = findViewById(R.id.btnNewChat);
        if (btnNew != null) {
            btnNew.setOnClickListener(v -> openChat(true));
        }

        // Empty state
        View emptyState = findViewById(R.id.emptyState);
        if (emptyState != null)
            emptyState.setVisibility(sessions.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openChat(boolean newSession) {
        Intent intent = new Intent(this, MainActivity.class);
        if (newSession) intent.putExtra("new_session", true);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private void showRenameDialog(ChatSession session) {
        TextInputEditText input = new TextInputEditText(this);
        input.setText(session.getTitle());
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
                        session.setTitle(name);
                        sessionManager.renameSession(session.getId(), name);
                        adapter.notifyDataSetChanged();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showDeleteDialog(ChatSession session) {
        new AlertDialog.Builder(this)
                .setTitle("Xóa cuộc trò chuyện")
                .setMessage("Xóa \"" + session.getTitle() + "\"?")
                .setPositiveButton("Xóa", (d, w) -> {
                    sessionManager.deleteSession(session.getId());
                    sessions.remove(session);
                    adapter.notifyDataSetChanged();
                    View emptyState = findViewById(R.id.emptyState);
                    if (emptyState != null)
                        emptyState.setVisibility(sessions.isEmpty() ? View.VISIBLE : View.GONE);
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    // ── Inner Adapter ──────────────────────────────
    static class SessionAdapter extends RecyclerView.Adapter<SessionAdapter.VH> {

        interface OnSelect { void onSelect(ChatSession s); }
        interface OnRename { void onRename(ChatSession s); }
        interface OnDelete { void onDelete(ChatSession s); }

        private final List<ChatSession> list;
        private final OnSelect onSelect;
        private final OnRename onRename;
        private final OnDelete onDelete;

        SessionAdapter(List<ChatSession> list,
                       OnSelect onSelect, OnRename onRename, OnDelete onDelete) {
            this.list     = list;
            this.onSelect = onSelect;
            this.onRename = onRename;
            this.onDelete = onDelete;
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_session, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            ChatSession s = list.get(pos);
            h.tvTitle.setText(s.getTitle());

            String preview = s.getPreview();
            if (preview != null && !preview.isEmpty()) {
                h.tvPreview.setVisibility(View.VISIBLE);
                // Strip markdown symbols for clean preview
                h.tvPreview.setText(preview
                        .replaceAll("\\*\\*(.+?)\\*\\*", "$1")
                        .replaceAll("`(.+?)`", "$1")
                        .replaceAll("#+ ", "")
                        .replaceAll("\\$\\$?.+?\\$\\$?", "[công thức]")
                        .trim());
            } else {
                h.tvPreview.setVisibility(View.GONE);
            }

            h.tvDate.setText(new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                    .format(new Date(s.getUpdatedAt())));

            h.itemView.setOnClickListener(v -> onSelect.onSelect(s));
            h.btnRename.setOnClickListener(v -> onRename.onRename(s));
            h.btnDelete.setOnClickListener(v -> onDelete.onDelete(s));
        }

        @Override public int getItemCount() { return list.size(); }

        static class VH extends RecyclerView.ViewHolder {
            TextView  tvTitle, tvPreview, tvDate;
            ImageButton btnRename, btnDelete;
            VH(View v) {
                super(v);
                tvTitle   = v.findViewById(R.id.tvSessionTitle);
                tvPreview = v.findViewById(R.id.tvSessionPreview);
                tvDate    = v.findViewById(R.id.tvSessionDate);
                btnRename = v.findViewById(R.id.btnRename);
                btnDelete = v.findViewById(R.id.btnDelete);
            }
        }
    }
}