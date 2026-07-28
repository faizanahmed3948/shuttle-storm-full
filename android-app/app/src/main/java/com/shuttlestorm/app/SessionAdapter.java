package com.shuttlestorm.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class SessionAdapter extends RecyclerView.Adapter<SessionAdapter.VH> {

    public interface OnSessionPicked {
        void onPicked(Session session);
    }

    private final List<Session> sessions;
    private final OnSessionPicked listener;
    private String selectedId = null;

    public SessionAdapter(List<Session> sessions, OnSessionPicked listener) {
        this.sessions = sessions;
        this.listener = listener;
    }

    public void setSelected(String id) {
        selectedId = id;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_session, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Session s = sessions.get(position);
        h.time.setText(s.time);
        h.meta.setText("Every " + s.day + " · 2 hours · 15 AED");
        h.progress.setMax(s.max);
        h.progress.setProgress(s.taken);
        h.spotsLeft.setText(s.isFull() ? "FULL" : String.valueOf(s.left));
        h.spotsLabel.setText(s.isFull() ? "" : "spots left");
        h.itemView.setSelected(s.id.equals(selectedId));
        h.itemView.setAlpha(s.isFull() ? 0.4f : 1f);
        h.itemView.setEnabled(!s.isFull());
        h.itemView.setOnClickListener(v -> {
            if (!s.isFull() && listener != null) listener.onPicked(s);
        });
    }

    @Override
    public int getItemCount() {
        return sessions.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView time, meta, spotsLeft, spotsLabel;
        ProgressBar progress;

        VH(@NonNull View itemView) {
            super(itemView);
            time = itemView.findViewById(R.id.s_time);
            meta = itemView.findViewById(R.id.s_meta);
            spotsLeft = itemView.findViewById(R.id.s_spots_left);
            spotsLabel = itemView.findViewById(R.id.s_spots_label);
            progress = itemView.findViewById(R.id.s_progress);
        }
    }
}
