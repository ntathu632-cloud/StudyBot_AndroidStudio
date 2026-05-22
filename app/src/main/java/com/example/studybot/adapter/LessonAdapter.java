package com.example.studybot.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.studybot.R;
import com.example.studybot.model.Lesson;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class LessonAdapter extends RecyclerView.Adapter<LessonAdapter.VH> {

    public interface OnClickListener  { void onClick(Lesson lesson); }
    public interface OnToggleListener { void onToggle(Lesson lesson); }

    private final List<Lesson>    list;
    private final OnClickListener  onClick;
    private final OnToggleListener onToggle;
    private final Set<String>      pendingIds = new HashSet<>();

    public LessonAdapter(List<Lesson> list, OnClickListener onClick, OnToggleListener onToggle) {
        this.list     = list;
        this.onClick  = onClick;
        this.onToggle = onToggle;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_lesson, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Lesson l = list.get(pos);

        h.tvDay.setText(String.valueOf(l.getDayNumber()));
        h.tvTitle.setText(l.getTitle());

        h.ivDone.setImageResource(l.isCompleted()
                ? R.drawable.ic_check_circle : R.drawable.ic_circle);

        boolean pending = l.getId() != null && pendingIds.contains(l.getId());
        h.ivDone.setEnabled(!pending);
        h.ivDone.setAlpha(pending ? 0.4f : 1.0f);

        h.ivDone.setOnClickListener(v -> {
            String id = l.getId();
            if (onToggle == null || id == null || pendingIds.contains(id)) return;
            pendingIds.add(id);
            h.ivDone.setEnabled(false);
            h.ivDone.setAlpha(0.4f);
            onToggle.onToggle(l);
        });

        h.itemView.setOnClickListener(v -> onClick.onClick(l));
    }

    @Override public int getItemCount() { return list.size(); }

    public void updateLesson(Lesson lesson) {
        if (lesson.getId() == null) return;
        pendingIds.remove(lesson.getId());
        for (int i = 0; i < list.size(); i++) {
            if (lesson.getId().equals(list.get(i).getId())) {
                list.set(i, lesson);
                notifyItemChanged(i);
                return;
            }
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView  tvDay, tvTitle;
        ImageView ivDone;

        VH(View v) {
            super(v);
            tvDay   = v.findViewById(R.id.tvLessonDay);
            tvTitle = v.findViewById(R.id.tvLessonTitle);
            ivDone  = v.findViewById(R.id.ivLessonDone);
        }
    }
}
