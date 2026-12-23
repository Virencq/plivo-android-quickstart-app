package com.plivo.plivosimplequickstart;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class RecentCallsAdapter extends RecyclerView.Adapter<RecentCallsAdapter.ViewHolder> {

    public interface OnItemClickListener {
        void onItemClick(CallItem item);
    }

    private List<CallItem> items;
    private OnItemClickListener listener;

    public RecentCallsAdapter(List<CallItem> items, OnItemClickListener listener) {
        this.items = items;
        this.listener = listener;
    }

    public void updateData(List<CallItem> newItems) {
        this.items = newItems;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recent_call, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CallItem item = items.get(position);
        holder.txtNumber.setText(item.getNumber());
        holder.txtTime.setText(item.getTimestamp());

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onItemClick(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items != null ? items.size() : 0;
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNumber;
        TextView txtTime;

        ViewHolder(View itemView) {
            super(itemView);
            txtNumber = itemView.findViewById(R.id.txt_recent_number);
            txtTime = itemView.findViewById(R.id.txt_recent_time);
        }
    }
}
