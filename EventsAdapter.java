package com.my.rnbarsic;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EventsAdapter extends RecyclerView.Adapter<EventsAdapter.EventViewHolder> {
    private List<CalendarEvent> events;
    private final OnEventClickListener clickListener;
    private final OnEventDeleteListener deleteListener;

    public interface OnEventClickListener {
        void onEventClick(int position);
    }

    public interface OnEventDeleteListener {
        void onEventDelete(int position);
    }

    public EventsAdapter(List<CalendarEvent> events, OnEventClickListener clickListener, 
                         OnEventDeleteListener deleteListener) {
        this.events = events != null ? events : new ArrayList<>();
        this.clickListener = clickListener;
        this.deleteListener = deleteListener;
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_calendar_event, parent, false);
        return new EventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EventViewHolder holder, int position) {
        CalendarEvent event = events.get(position);
        
        holder.titleText.setText(event.getTitle());
        holder.timeText.setText(event.getDisplayTime());
        
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        holder.dateText.setText(sdf.format(new Date(event.getDate())));
        
        if (event.getDescription() != null && !event.getDescription().isEmpty()) {
            holder.descriptionText.setText(event.getDescription());
            holder.descriptionText.setVisibility(View.VISIBLE);
        } else {
            holder.descriptionText.setVisibility(View.GONE);
        }
        
        // Проверяем наличие звукового напоминания
        if (event.isHasSoundReminder()) {
            holder.soundIcon.setVisibility(View.VISIBLE);
        } else {
            holder.soundIcon.setVisibility(View.GONE);
        }
        
        // Проверяем наличие визуального напоминания
        if (event.isHasVisualReminder()) {
            holder.visualIcon.setVisibility(View.VISIBLE);
        } else {
            holder.visualIcon.setVisibility(View.GONE);
        }
        
        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) clickListener.onEventClick(position);
        });
        
        holder.deleteButton.setOnClickListener(v -> {
            if (deleteListener != null) deleteListener.onEventDelete(position);
        });
    }

    @Override
    public int getItemCount() {
        return events != null ? events.size() : 0;
    }

    public void updateData(List<CalendarEvent> newEvents) {
        this.events = newEvents != null ? newEvents : new ArrayList<>();
        notifyDataSetChanged();
    }

    public List<CalendarEvent> getEvents() {
        return events;
    }

    static class EventViewHolder extends RecyclerView.ViewHolder {
        TextView titleText, timeText, dateText, descriptionText;
        ImageView deleteButton, soundIcon, visualIcon;

        EventViewHolder(@NonNull View itemView) {
            super(itemView);
            titleText = itemView.findViewById(R.id.eventTitleText);
            timeText = itemView.findViewById(R.id.eventTimeText);
            dateText = itemView.findViewById(R.id.eventDateText);
            descriptionText = itemView.findViewById(R.id.eventDescriptionText);
            deleteButton = itemView.findViewById(R.id.eventDeleteButton);
            soundIcon = itemView.findViewById(R.id.soundIcon);
            visualIcon = itemView.findViewById(R.id.visualIcon);
        }
    }
}