package com.my.rnbarsic;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;
import java.util.Date;

public class CalendarEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    @SerializedName("id")
    private String id;
    
    @SerializedName("date")
    private long date;
    
    @SerializedName("time")
    private String time;
    
    @SerializedName("title")
    private String title;
    
    @SerializedName("description")
    private String description;
    
    @SerializedName("hasSoundReminder")
    private boolean hasSoundReminder;
    
    @SerializedName("soundReminderTime")
    private long soundReminderTime;
    
    @SerializedName("soundReminderSound")
    private String soundReminderSound;
    
    @SerializedName("hasVisualReminder")
    private boolean hasVisualReminder;
    
    @SerializedName("createdAt")
    private long createdAt;
    
    @SerializedName("source")
    private String source; // "calendar" или "diary"

    public CalendarEvent() {
        this.id = String.valueOf(System.currentTimeMillis());
        this.createdAt = System.currentTimeMillis();
        this.time = "00:00";
        this.hasSoundReminder = false;
        this.hasVisualReminder = false;
        this.source = "calendar";
    }

    public CalendarEvent(long date, String time, String title, String description) {
        this();
        this.date = date;
        this.time = time;
        this.title = title;
        this.description = description;
    }

    // Геттеры и сеттеры
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public long getDate() { return date; }
    public void setDate(long date) { this.date = date; }

    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public boolean isHasSoundReminder() { return hasSoundReminder; }
    public void setHasSoundReminder(boolean hasSoundReminder) { this.hasSoundReminder = hasSoundReminder; }

    public long getSoundReminderTime() { return soundReminderTime; }
    public void setSoundReminderTime(long soundReminderTime) { this.soundReminderTime = soundReminderTime; }

    public String getSoundReminderSound() { return soundReminderSound; }
    public void setSoundReminderSound(String soundReminderSound) { this.soundReminderSound = soundReminderSound; }

    public boolean isHasVisualReminder() { return hasVisualReminder; }
    public void setHasVisualReminder(boolean hasVisualReminder) { this.hasVisualReminder = hasVisualReminder; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getDisplayDate() {
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault());
        return sdf.format(new Date(date));
    }

    public String getDisplayTime() {
        return time != null ? time : "00:00";
    }

    public String getFullDisplay() {
        return getDisplayDate() + " " + getDisplayTime() + " - " + title;
    }
}