package com.shuttlestorm.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class RosterAdapter extends RecyclerView.Adapter<RosterAdapter.VH> {

    private final List<Booking> bookings;

    public RosterAdapter(List<Booking> bookings) {
        this.bookings = bookings;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_roster_row, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Booking b = bookings.get(position);
        h.num.setText(String.valueOf(position + 1));
        h.name.setText(b.name);
        h.phone.setText(b.phone == null || b.phone.isEmpty() ? "—" : b.phone);
        h.level.setText(b.level);
    }

    @Override
    public int getItemCount() {
        return bookings.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView num, name, phone, level;

        VH(@NonNull View itemView) {
            super(itemView);
            num = itemView.findViewById(R.id.r_num);
            name = itemView.findViewById(R.id.r_name);
            phone = itemView.findViewById(R.id.r_phone);
            level = itemView.findViewById(R.id.r_level);
        }
    }
}
