package com.example.studybot.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.studybot.R;
import com.example.studybot.model.Roadmap;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.List;

public class RoadmapAdapter extends RecyclerView.Adapter<RoadmapAdapter.VH> {

    public interface OnClickListener  { void onClick(Roadmap roadmap); }
    public interface OnDeleteListener { void onDelete(Roadmap roadmap); }

    private final List<Roadmap>    list;
    private final OnClickListener  onClick;
    private final OnDeleteListener onDelete;

    public RoadmapAdapter(List<Roadmap> list,
                          OnClickListener onClick, OnDeleteListener onDelete) {
        this.list     = list;
        this.onClick  = onClick;
        this.onDelete = onDelete;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_roadmap, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Roadmap r = list.get(pos);

        h.tvTitle.setText(r.getTitle());
        h.tvMeta.setText(r.getTopic() + " · " + r.getLevel() + " · " + r.getTotalDays() + " ngày");

        int pct = r.progressPct();
        h.progress.setProgress(pct);
        h.tvProgress.setText(r.getCompletedLessons() + "/" + r.getTotalLessons());

        h.itemView.setOnClickListener(v -> onClick.onClick(r));
        h.btnDelete.setOnClickListener(v -> onDelete.onDelete(r));
    }

    @Override public int getItemCount() { return list.size(); }

    public void addRoadmap(Roadmap roadmap) {
        list.add(0, roadmap);
        notifyItemInserted(0);
    }

    public void removeRoadmap(Roadmap roadmap) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId() != null && list.get(i).getId().equals(roadmap.getId())) {
                list.remove(i);
                notifyItemRemoved(i);
                return;
            }
        }
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView                tvTitle, tvMeta, tvProgress;
        LinearProgressIndicator progress;
        ImageButton             btnDelete;

        VH(View v) {
            super(v);
            tvTitle   = v.findViewById(R.id.tvRoadmapTitle);
            tvMeta    = v.findViewById(R.id.tvRoadmapMeta);
            tvProgress = v.findViewById(R.id.tvRoadmapProgress);
            progress  = v.findViewById(R.id.progressRoadmap);
            btnDelete = v.findViewById(R.id.btnDeleteRoadmap);
        }
    }
}
