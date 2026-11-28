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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DiaryStorageManager {

  private static final String TAG = "DiaryStorageManager";
  private static final String DIARY_FOLDER = "diary";
  private static final String DATA_FILE = "diary_events.json";
  private static final String NOTES_FILE = "diary_notes.json";
  private static final String BACKUP_FOLDER = "backups";

  private final Context context;
  private final File diaryDir;
  private final File dataFile;
  private final File notesFile;
  private final File backupDir;
  private final Gson gson;
  private ParserLogger logger;

  public DiaryStorageManager(Context context) {
    this.context = context.getApplicationContext();
    this.diaryDir = new File(context.getFilesDir(), DIARY_FOLDER);
    this.dataFile = new File(diaryDir, DATA_FILE);
    this.notesFile = new File(diaryDir, NOTES_FILE);
    this.backupDir = new File(diaryDir, BACKUP_FOLDER);
    this.gson = new GsonBuilder().setPrettyPrinting().create();

    try {
      this.logger = new ParserLogger(context, TAG);
      this.logger.log("DiaryStorageManager initialized");
    } catch (Exception e) {
      e.printStackTrace();
    }

    if (!diaryDir.exists()) {
      diaryDir.mkdirs();
      if (logger != null)
        logger.log("Created diary directory: " + diaryDir.getAbsolutePath());
    }
    if (!backupDir.exists()) {
      backupDir.mkdirs();
      if (logger != null)
        logger.log("Created backup directory: " + backupDir.getAbsolutePath());
    }
  }

  // ==================== РАБОТА С СОБЫТИЯМИ ====================

  public boolean saveEvent(DiaryEvent event) {
    if (event == null) {
      if (logger != null)
        logger.log("Invalid event data");
      return false;
    }

    try {
      List<DiaryEvent> events = loadEvents();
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
        logger.log("Event saved: " + event.getTitle());
      return true;
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error saving event", e);
      return false;
    }
  }

  public List<DiaryEvent> loadEvents() {
    if (!dataFile.exists()) {
      return new ArrayList<>();
    }

    try (FileReader reader = new FileReader(dataFile)) {
      Type listType = new TypeToken<List<DiaryEvent>>() {
      }.getType();
      List<DiaryEvent> events = gson.fromJson(reader, listType);
      return events != null ? events : new ArrayList<>();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error loading events", e);
      return new ArrayList<>();
    }
  }

  private void saveEvents(List<DiaryEvent> events) {
    try (FileWriter writer = new FileWriter(dataFile)) {
      gson.toJson(events, writer);
      if (logger != null)
        logger.log("Saved " + events.size() + " events");
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error saving events", e);
    }
  }

  public List<DiaryEvent> getEventsForDate(long date) {
    List<DiaryEvent> allEvents = loadEvents();
    List<DiaryEvent> result = new ArrayList<>();

    long startOfDay = getStartOfDay(date);
    long endOfDay = startOfDay + 24 * 60 * 60 * 1000 - 1;

    for (DiaryEvent event : allEvents) {
      if (event.isActive() && event.getDate() >= startOfDay && event.getDate() <= endOfDay) {
        result.add(event);
      }
    }

    result.sort((e1, e2) -> e1.getTime().compareTo(e2.getTime()));
    return result;
  }

  public List<DiaryEvent> getAllActiveEvents() {
    List<DiaryEvent> allEvents = loadEvents();
    List<DiaryEvent> result = new ArrayList<>();
    for (DiaryEvent event : allEvents) {
      if (event.isActive()) {
        result.add(event);
      }
    }
    return result;
  }

  public List<DiaryEvent> getEventsForMonth(int year, int month) {
    List<DiaryEvent> allEvents = loadEvents();
    List<DiaryEvent> result = new ArrayList<>();

    Calendar cal = Calendar.getInstance();
    cal.set(year, month, 1, 0, 0, 0);
    cal.set(Calendar.MILLISECOND, 0);
    long startOfMonth = cal.getTimeInMillis();

    cal.set(year, month, cal.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59);
    cal.set(Calendar.MILLISECOND, 999);
    long endOfMonth = cal.getTimeInMillis();

    for (DiaryEvent event : allEvents) {
      if (event.isActive() && event.getDate() >= startOfMonth && event.getDate() <= endOfMonth) {
        result.add(event);
      }
    }
    return result;
  }

  public int getEventCountForDate(long date) {
    return getEventsForDate(date).size();
  }

  public int getImportantCountForDate(long date) {
    int count = 0;
    for (DiaryEvent event : getEventsForDate(date)) {
      if (event.isImportant())
        count++;
    }
    return count;
  }

  public int getEventCountForMonth(int year, int month) {
    return getEventsForMonth(year, month).size();
  }

  public int getImportantCountForMonth(int year, int month) {
    int count = 0;
    for (DiaryEvent event : getEventsForMonth(year, month)) {
      if (event.isImportant())
        count++;
    }
    return count;
  }

  public DiaryEvent getEventById(String id) {
    if (id == null)
      return null;
    List<DiaryEvent> events = loadEvents();
    for (DiaryEvent event : events) {
      if (event.getId().equals(id)) {
        return event;
      }
    }
    return null;
  }

  public boolean deleteEvent(String id) {
    if (id == null)
      return false;

    List<DiaryEvent> events = loadEvents();
    boolean removed = events.removeIf(event -> event.getId().equals(id));
    if (removed) {
      saveEvents(events);
      if (logger != null)
        logger.log("Event deleted: " + id);
    }
    return removed;
  }

  public boolean deleteEventsForDate(long date) {
    long startOfDay = getStartOfDay(date);
    long endOfDay = startOfDay + 24 * 60 * 60 * 1000 - 1;

    List<DiaryEvent> events = loadEvents();
    boolean removed = events
        .removeIf(event -> event.getDate() >= startOfDay && event.getDate() <= endOfDay);
    if (removed) {
      saveEvents(events);
      if (logger != null)
        logger.log("Events deleted for date: " + date);
    }
    return removed;
  }

  public boolean toggleImportant(String id) {
    List<DiaryEvent> events = loadEvents();
    for (DiaryEvent event : events) {
      if (event.getId().equals(id)) {
        event.setImportant(!event.isImportant());
        saveEvents(events);
        if (logger != null)
          logger.log("Toggled important for event: " + id);
        return true;
      }
    }
    return false;
  }

  public boolean hasEventsForDate(long date) {
    return !getEventsForDate(date).isEmpty();
  }

  public DiaryEvent completeEvent(String eventId) {
    if (eventId == null) {
      if (logger != null)
        logger.log("completeEvent: eventId is null");
      return null;
    }

    if (logger != null) {
      logger.log("=== completeEvent START ===");
      logger.log("Event ID: " + eventId);
    }

    List<DiaryEvent> events = loadEvents();
    DiaryEvent targetEvent = null;
    int index = -1;

    for (int i = 0; i < events.size(); i++) {
      if (events.get(i).getId().equals(eventId)) {
        targetEvent = events.get(i);
        index = i;
        break;
      }
    }

    if (targetEvent == null) {
      if (logger != null)
        logger.log("Event not found for ID: " + eventId);
      return null;
    }

    if (!targetEvent.isActive()) {
      if (logger != null)
        logger.log("Event is not active: " + targetEvent.getTitle());
      return null;
    }

    if (logger != null) {
      logger.log("Target event: " + targetEvent.getTitle());
      logger.log("Repeat type: " + targetEvent.getRepeatType());
      logger.log("Is repeating: " + targetEvent.isRepeating());
      logger.log("Occurrence count: " + targetEvent.getOccurrenceCount());
    }

    DiaryEvent nextEvent = null;

    if (targetEvent.isRepeating()) {
      // Обновляем lastOccurrenceDate
      targetEvent.setLastOccurrenceDate(targetEvent.getDate());
      targetEvent.setOccurrenceCount(targetEvent.getOccurrenceCount() + 1);
      targetEvent.setUpdatedAt(System.currentTimeMillis());

      // СОХРАНЯЕМ ОРИГИНАЛЬНОЕ ВРЕМЯ ДЛЯ СЛЕДУЮЩЕГО СОБЫТИЯ
      String originalTime = targetEvent.getTime();

      if (logger != null) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
        logger.log("Updated lastOccurrenceDate: "
            + sdf.format(new Date(targetEvent.getLastOccurrenceDate())));
      }

      // Вычисляем следующую дату
      long nextDate = targetEvent.getNextOccurrenceDate();

      if (logger != null) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        logger.log(
            "Next date calculated: " + (nextDate > 0 ? sdf.format(new Date(nextDate)) : "none"));
      }

      if (nextDate > 0) {
        // Создаём новое событие с сохранением времени
        nextEvent = new DiaryEvent();
        nextEvent.setDate(nextDate);
        nextEvent.setTime(originalTime); // Сохраняем исходное время
        nextEvent.setTitle(targetEvent.getTitle());
        nextEvent.setDescription(targetEvent.getDescription());
        nextEvent.setHasSoundReminder(targetEvent.isHasSoundReminder());
        nextEvent.setSoundReminderTime(targetEvent.getSoundReminderTime());
        nextEvent.setSoundReminderSound(targetEvent.getSoundReminderSound());
        nextEvent.setHasVisualReminder(targetEvent.isHasVisualReminder());
        nextEvent.setImportant(targetEvent.isImportant());
        nextEvent.setRepeatType(targetEvent.getRepeatType());
        nextEvent.setRepeatEndDate(targetEvent.getRepeatEndDate());
        nextEvent.setLastOccurrenceDate(0);
        nextEvent.setOccurrenceCount(0);
        nextEvent.setStatus("active");
        nextEvent.setCreatedAt(System.currentTimeMillis());

        // Добавляем новое событие в список
        events.add(nextEvent);
        if (logger != null) {
          logger.log("Created next occurrence: " + nextEvent.getTitle() + " on "
              + nextEvent.getDisplayDate() + " at " + nextEvent.getTime());
        }
      } else {
        if (logger != null)
          logger.log("No more occurrences for: " + targetEvent.getTitle());
      }

      // Помечаем текущее событие как выполненное
      targetEvent.setStatus("completed");
      targetEvent.setUpdatedAt(System.currentTimeMillis());
      events.set(index, targetEvent);

      saveEvents(events);
      if (logger != null)
        logger.log("Event completed: " + targetEvent.getTitle());

      return nextEvent;
    } else {
      // Неповторяющееся событие
      targetEvent.setStatus("completed");
      targetEvent.setLastOccurrenceDate(targetEvent.getDate());
      targetEvent.setUpdatedAt(System.currentTimeMillis());
      events.set(index, targetEvent);
      saveEvents(events);
      if (logger != null)
        logger.log("Non-repeating event completed: " + targetEvent.getTitle());
      return null;
    }
  }

  /**
   * Проверяет и обрабатывает просроченные повторяющиеся события Создаёт новые экземпляры для пропущенных повторений
   */
  public void processPendingRepeatingEvents() {
    List<DiaryEvent> events = loadEvents();
    List<DiaryEvent> newEvents = new ArrayList<>();
    List<DiaryEvent> eventsToUpdate = new ArrayList<>();
    boolean modified = false;

    long today = getStartOfDay(System.currentTimeMillis());

    for (DiaryEvent event : events) {
      if (!event.isRepeating() || !event.isActive()) {
        continue;
      }

      // Если дата события в прошлом и оно повторяющееся
      if (event.getDate() < today) {
        DiaryEvent currentEvent = event;
        DiaryEvent nextEvent = null;

        // Создаём повторения, пока не дойдём до сегодня или будущей даты
        while (currentEvent.getDate() < today) {
          // Обновляем дату последнего выполнения
          currentEvent.setLastOccurrenceDate(currentEvent.getDate());
          currentEvent.setOccurrenceCount(currentEvent.getOccurrenceCount() + 1);

          // Создаём следующее повторение
          nextEvent = currentEvent.createNextOccurrence();
          if (nextEvent == null) {
            // Повторения закончились
            if (logger != null) {
              logger.log("Repeating events ended for: " + currentEvent.getTitle());
            }
            break;
          }

          // Помечаем текущее как выполненное
          currentEvent.setStatus("completed");
          currentEvent.setUpdatedAt(System.currentTimeMillis());
          eventsToUpdate.add(currentEvent);
          modified = true;

          // Переходим к следующему
          currentEvent = nextEvent;

          // Если следующее событие уже активно и его дата >= сегодня, добавляем его
          if (currentEvent != null && currentEvent.isActive() && currentEvent.getDate() >= today) {
            // Проверяем, не существует ли уже такое событие
            boolean exists = false;
            for (DiaryEvent e : events) {
              if (e.getId().equals(currentEvent.getId())) {
                exists = true;
                break;
              }
            }
            if (!exists) {
              newEvents.add(currentEvent);
              modified = true;
              if (logger != null) {
                logger.log("Created missed occurrence for: " + currentEvent.getTitle() + " on "
                    + currentEvent.getDisplayDate());
              }
            }
            break;
          }
        }
      }
    }

    if (modified) {
      // Обновляем выполненные события
      for (DiaryEvent event : eventsToUpdate) {
        for (int i = 0; i < events.size(); i++) {
          if (events.get(i).getId().equals(event.getId())) {
            events.set(i, event);
            break;
          }
        }
      }

      // Добавляем новые события
      events.addAll(newEvents);
      saveEvents(events);

      if (logger != null) {
        logger.log("Processed " + newEvents.size() + " pending repeating events");
      }
    }
  }

  // ==================== РАБОТА С ЗАМЕТКАМИ ====================

  public boolean saveNote(DiaryNote note) {
    if (note == null) {
      if (logger != null)
        logger.log("Invalid note data");
      return false;
    }

    try {
      List<DiaryNote> notes = loadNotes();
      boolean found = false;
      for (int i = 0; i < notes.size(); i++) {
        if (notes.get(i).getFileName().equals(note.getFileName())) {
          notes.set(i, note);
          found = true;
          break;
        }
      }
      if (!found) {
        notes.add(note);
      }
      saveNotes(notes);

      // Создаём физический файл
      try {
        File notesDir = new File(context.getFilesDir(), "diary_notes");
        if (!notesDir.exists()) {
          notesDir.mkdirs();
        }
        File noteFile = new File(notesDir, note.getFileName());
        if (!noteFile.exists()) {
          boolean created = noteFile.createNewFile();
          if (logger != null)
            logger.log("Physical note file created: " + created);
        }
        if (note.getContent() != null && !note.getContent().isEmpty()) {
          try (java.io.FileWriter writer = new java.io.FileWriter(noteFile)) {
            writer.write(note.getContent());
          }
        }
      } catch (IOException e) {
        if (logger != null)
          logger.logError("Failed to create physical note file", e);
      }

      if (logger != null)
        logger.log("Note saved: " + note.getTitle());
      return true;
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error saving note", e);
      return false;
    }
  }

  public List<DiaryNote> loadNotes() {
    if (!notesFile.exists()) {
      return new ArrayList<>();
    }

    try (FileReader reader = new FileReader(notesFile)) {
      Type listType = new TypeToken<List<DiaryNote>>() {
      }.getType();
      List<DiaryNote> notes = gson.fromJson(reader, listType);
      return notes != null ? notes : new ArrayList<>();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error loading notes", e);
      return new ArrayList<>();
    }
  }

  private void saveNotes(List<DiaryNote> notes) {
    try (FileWriter writer = new FileWriter(notesFile)) {
      gson.toJson(notes, writer);
      if (logger != null)
        logger.log("Saved " + notes.size() + " notes");
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error saving notes", e);
    }
  }

  public List<DiaryNote> getNotes(String key) {
    if (key == null)
      return new ArrayList<>();

    List<DiaryNote> allNotes = loadNotes();
    List<DiaryNote> result = new ArrayList<>();
    for (DiaryNote note : allNotes) {
      if (key.equals(note.getKey())) {
        result.add(note);
      }
    }
    result.sort((n1, n2) -> Long.compare(n2.getCreatedAt(), n1.getCreatedAt()));
    return result;
  }

  public DiaryNote getNoteByFileName(String fileName) {
    if (fileName == null)
      return null;

    List<DiaryNote> allNotes = loadNotes();
    for (DiaryNote note : allNotes) {
      if (fileName.equals(note.getFileName())) {
        return note;
      }
    }
    return null;
  }

  public boolean deleteNote(String fileName) {
    if (fileName == null)
      return false;

    List<DiaryNote> notes = loadNotes();
    boolean removed = notes.removeIf(note -> note.getFileName().equals(fileName));
    if (removed) {
      saveNotes(notes);
      // Удаляем физический файл
      try {
        File notesDir = new File(context.getFilesDir(), "diary_notes");
        File noteFile = new File(notesDir, fileName);
        if (noteFile.exists()) {
          boolean deleted = noteFile.delete();
          if (logger != null)
            logger.log("Physical note file deleted: " + deleted);
        }
      } catch (Exception e) {
        if (logger != null)
          logger.logError("Failed to delete physical note file", e);
      }
      if (logger != null)
        logger.log("Note deleted: " + fileName);
    }
    return removed;
  }

  public void clearAllEvents() {
    saveEvents(new ArrayList<>());
    if (logger != null)
      logger.log("All events cleared");
  }

  public void clearAllNotes() {
    saveNotes(new ArrayList<>());
    if (logger != null)
      logger.log("All notes cleared");
  }

  public void updateNotesList(List<DiaryNote> notes) {
    if (notes == null)
      return;
    try {
      // Сохраняем все заметки, перезаписывая существующие
      List<DiaryNote> existingNotes = loadNotes();
      for (DiaryNote newNote : notes) {
        boolean found = false;
        for (int i = 0; i < existingNotes.size(); i++) {
          if (existingNotes.get(i).getFileName().equals(newNote.getFileName())) {
            existingNotes.set(i, newNote);
            found = true;
            break;
          }
        }
        if (!found) {
          existingNotes.add(newNote);
        }
      }
      saveNotes(existingNotes);
      if (logger != null)
        logger.log("Updated " + notes.size() + " notes");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error updating notes list", e);
    }
  }

  // ==================== БЕКАП ====================

  public boolean createBackup() {
    try {
      if (dataFile.exists()) {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
            .format(new Date());
        String backupName = "diary_backup_" + timestamp + ".json";
        File backupFile = new File(backupDir, backupName);

        try (FileReader reader = new FileReader(dataFile);
            FileWriter writer = new FileWriter(backupFile)) {
          char[] buffer = new char[8192];
          int read;
          while ((read = reader.read(buffer)) != -1) {
            writer.write(buffer, 0, read);
          }
          writer.flush();
        }
        if (logger != null)
          logger.log("Backup created: " + backupName);
        return true;
      } else {
        if (logger != null)
          logger.log("No data to backup");
        return false;
      }
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error creating backup", e);
      return false;
    }
  }

  public String getLatestBackup() {
    File[] backups = backupDir.listFiles();
    if (backups == null || backups.length == 0) {
      return null;
    }

    File latest = null;
    for (File file : backups) {
      if (file.isFile() && file.getName().startsWith("diary_backup_")
          && file.getName().endsWith(".json")) {
        if (latest == null || file.lastModified() > latest.lastModified()) {
          latest = file;
        }
      }
    }
    return latest != null ? latest.getAbsolutePath() : null;
  }

  public List<String> getAllBackups() {
    List<String> result = new ArrayList<>();
    File[] backups = backupDir.listFiles();
    if (backups != null) {
      for (File file : backups) {
        if (file.isFile() && file.getName().startsWith("diary_backup_")
            && file.getName().endsWith(".json")) {
          result.add(file.getAbsolutePath());
        }
      }
      result.sort((a, b) -> {
        File fa = new File(a);
        File fb = new File(b);
        return Long.compare(fb.lastModified(), fa.lastModified());
      });
    }
    return result;
  }

  public boolean restoreFromBackup(String backupPath) {
    if (backupPath == null)
      return false;

    File backupFile = new File(backupPath);
    if (!backupFile.exists()) {
      if (logger != null)
        logger.log("Backup file not found: " + backupPath);
      return false;
    }

    try {
      createBackup();

      try (FileReader reader = new FileReader(backupFile);
          FileWriter writer = new FileWriter(dataFile)) {
        char[] buffer = new char[8192];
        int read;
        while ((read = reader.read(buffer)) != -1) {
          writer.write(buffer, 0, read);
        }
        writer.flush();
      }

      if (logger != null)
        logger.log("Restored from backup: " + backupPath);
      return true;
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error restoring from backup", e);
      return false;
    }
  }

  // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

  private long getStartOfDay(long timestamp) {
    Calendar cal = Calendar.getInstance();
    cal.setTimeInMillis(timestamp);
    cal.set(Calendar.HOUR_OF_DAY, 0);
    cal.set(Calendar.MINUTE, 0);
    cal.set(Calendar.SECOND, 0);
    cal.set(Calendar.MILLISECOND, 0);
    return cal.getTimeInMillis();
  }

  public File getDiaryDir() {
    return diaryDir;
  }

  public void close() {
    if (logger != null) {
      logger.close();
      logger = null;
    }
  }
}