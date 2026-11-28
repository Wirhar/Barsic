package com.my.rnbarsic;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class CalendarStorageManager {
    private static final String TAG = "CalendarStorageManager";
    private static final String CALENDAR_FOLDER = "calendar";
    private static final String EVENTS_FILE = "events.json";

    private final Context context;
    private final File calendarDir;
    private final File eventsFile;
    private final Gson gson;
    private ParserLogger logger;

    public CalendarStorageManager(Context context) {
        this.context = context.getApplicationContext();
        this.calendarDir = new File(context.getFilesDir(), CALENDAR_FOLDER);
        this.eventsFile = new File(calendarDir, EVENTS_FILE);
        this.gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

        try {
            this.logger = new ParserLogger(context, TAG);
            this.logger.log("CalendarStorageManager initialized");
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (!calendarDir.exists()) {
            calendarDir.mkdirs();
            if (logger != null)
                logger.log("Created calendar directory: " + calendarDir.getAbsolutePath());
        }
    }

    public boolean saveEvent(CalendarEvent event) {
        if (event == null) {
            if (logger != null)
                logger.log("Invalid event data");
            return false;
        }

        try {
            List<CalendarEvent> events = loadEvents();
            boolean found = false;
            for (int i = 0; i < events.size(); i++) {
                if (events.get(i).getId().equals(event.getId())) {
                    events.set(i, event);
                    found = true;
                    break;
                }
            }
            if (!found) {
                events.add(event);
            }
            saveEvents(events);
            if (logger != null)
                logger.log("Event saved: " + event.getTitle() + ", visual: " + event.isHasVisualReminder() + ", source: " + event.getSource());
            return true;
        } catch (Exception e) {
            if (logger != null)
                logger.logError("Error saving event", e);
            return false;
        }
    }

    public List<CalendarEvent> loadEvents() {
        if (!eventsFile.exists()) {
            return new ArrayList<>();
        }

        try (FileReader reader = new FileReader(eventsFile)) {
            Type listType = new TypeToken<List<CalendarEvent>>() {}.getType();
            List<CalendarEvent> events = gson.fromJson(reader, listType);
            if (events == null) {
                return new ArrayList<>();
            }
            if (logger != null) {
                logger.log("Loaded " + events.size() + " events from file");
                for (CalendarEvent event : events) {
                    logger.log("  - " + event.getTitle() + ", visual: " + event.isHasVisualReminder() + ", source: " + event.getSource());
                }
            }
            return events;
        } catch (Exception e) {
            if (logger != null)
                logger.logError("Error loading events", e);
            return new ArrayList<>();
        }
    }

    public List<CalendarEvent> getEventsForDate(long date) {
        List<CalendarEvent> allEvents = loadEvents();
        List<CalendarEvent> result = new ArrayList<>();

        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(date);
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long startOfDay = cal.getTimeInMillis();

        cal.set(java.util.Calendar.HOUR_OF_DAY, 23);
        cal.set(java.util.Calendar.MINUTE, 59);
        cal.set(java.util.Calendar.SECOND, 59);
        cal.set(java.util.Calendar.MILLISECOND, 999);
        long endOfDay = cal.getTimeInMillis();

        for (CalendarEvent event : allEvents) {
            if (event.getDate() >= startOfDay && event.getDate() <= endOfDay) {
                result.add(event);
            }
        }

        result.sort((e1, e2) -> e1.getTime().compareTo(e2.getTime()));

        if (logger != null) {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault());
            logger.log("Events for date " + sdf.format(new java.util.Date(date)) + ": " + result.size() + " events");
            for (CalendarEvent event : result) {
                logger.log("  - " + event.getTitle() + ", visual: " + event.isHasVisualReminder() + ", source: " + event.getSource());
            }
        }

        return result;
    }

    public CalendarEvent getEventById(String id) {
        if (id == null) return null;
        List<CalendarEvent> events = loadEvents();
        for (CalendarEvent event : events) {
            if (event.getId().equals(id)) {
                return event;
            }
        }
        return null;
    }

    public boolean deleteEvent(String id) {
        if (id == null) return false;

        List<CalendarEvent> events = loadEvents();
        boolean removed = events.removeIf(event -> event.getId().equals(id));
        if (removed) {
            saveEvents(events);
            if (logger != null)
                logger.log("Event deleted: " + id);
        }
        return removed;
    }

    public boolean deleteEventsForDate(long date) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(date);
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long startOfDay = cal.getTimeInMillis();

        cal.set(java.util.Calendar.HOUR_OF_DAY, 23);
        cal.set(java.util.Calendar.MINUTE, 59);
        cal.set(java.util.Calendar.SECOND, 59);
        cal.set(java.util.Calendar.MILLISECOND, 999);
        long endOfDay = cal.getTimeInMillis();

        List<CalendarEvent> events = loadEvents();
        boolean removed = events.removeIf(event -> event.getDate() >= startOfDay && event.getDate() <= endOfDay);
        if (removed) {
            saveEvents(events);
            if (logger != null)
                logger.log("Events deleted for date: " + date);
        }
        return removed;
    }

    private void saveEvents(List<CalendarEvent> events) {
        try (FileWriter writer = new FileWriter(eventsFile)) {
            gson.toJson(events, writer);
            if (logger != null)
                logger.log("Saved " + events.size() + " events");
        } catch (IOException e) {
            if (logger != null)
                logger.logError("Error saving events", e);
        }
    }

    public boolean hasEventsForDate(long date) {
        return !getEventsForDate(date).isEmpty();
    }

    public int getEventCountForDate(long date) {
        return getEventsForDate(date).size();
    }

    public void clearAll() {
        saveEvents(new ArrayList<>());
        if (logger != null)
            logger.log("All events cleared");
    }

    public File getCalendarDir() {
        return calendarDir;
    }

    public void close() {
        if (logger != null) {
            logger.close();
            logger = null;
        }
    }
}