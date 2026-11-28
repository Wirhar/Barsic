package com.my.rnbarsic;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class DiaryActivity extends AppCompatActivity {

  private static final String TAG = "DiaryActivity";
  private static final int REQUEST_ADD_EVENT = 1001;
  private static final int REQUEST_EDIT_NOTE = 1002;

  private ParserLogger logger;
  private DiaryStorageManager storageManager;

  private View btnYear, btnMonth, btnWeek, btnDay, btnMenu;
  private View selectedNavButton;

  private enum ViewMode {
    YEAR, MONTH, WEEK, DAY
  }

  private ViewMode currentMode = ViewMode.MONTH;

  private Calendar currentCalendar;
  private FrameLayout contentContainer;

  private YearView yearView;
  private MonthView monthView;
  private WeekView weekView;
  private DayView dayView;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    try {
      setContentView(R.layout.activity_diary);
    } catch (Exception e) {
      e.printStackTrace();
      Toast.makeText(this, "Ошибка загрузки разметки: " + e.getMessage(), Toast.LENGTH_LONG).show();
      finish();
      return;
    }

    initLogger();
    initStorage();
    initViews();

    if (storageManager != null) {
      storageManager.processPendingRepeatingEvents();
    }

    currentCalendar = Calendar.getInstance();
    currentCalendar.set(Calendar.HOUR_OF_DAY, 0);
    currentCalendar.set(Calendar.MINUTE, 0);
    currentCalendar.set(Calendar.SECOND, 0);
    currentCalendar.set(Calendar.MILLISECOND, 0);

    contentContainer.post(() -> {
      try {
        switchToMonthView();
        highlightNavButton(btnMonth);
      } catch (Exception e) {
        if (logger != null)
          logger.logError("Error during initial view setup", e);
      }
    });
  }

  private void initLogger() {
    try {
      logger = new ParserLogger(this, TAG);
      logger.log("DiaryActivity created");
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void initStorage() {
    try {
      storageManager = new DiaryStorageManager(this);
      if (logger != null)
        logger.log("DiaryStorageManager initialized");
    } catch (Exception e) {
      e.printStackTrace();
      if (logger != null)
        logger.logError("Failed to init storage", e);
    }
  }

  private void initViews() {
    try {
      Toolbar toolbar = findViewById(R.id.diary_toolbar);
      if (toolbar != null) {
        toolbar.setTitle("📔 Ежедневник");
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());
      }

      contentContainer = findViewById(R.id.diaryContentContainer);

      btnMenu = findViewById(R.id.navBtnMenu);
      btnYear = findViewById(R.id.navBtnYear);
      btnMonth = findViewById(R.id.navBtnMonth);
      btnWeek = findViewById(R.id.navBtnWeek);
      btnDay = findViewById(R.id.navBtnDay);

      View[] navButtons = { btnMenu, btnYear, btnMonth, btnWeek, btnDay };
      for (View btn : navButtons) {
        if (btn != null) {
          btn.setPadding(0, 0, 0, 0);
          btn.setMinimumWidth(0);
          btn.setMinimumHeight(0);
          btn.setBackground(null);
          if (btn instanceof VerticalButton) {
            ((VerticalButton) btn).setPadding(0, 0, 0, 0);
          }
        }
      }

      if (btnMenu != null) {
        btnMenu.setOnClickListener(v -> {
          showBackupMenu();
        });
      }

      if (btnYear != null) {
        btnYear.setOnClickListener(v -> {
          if (currentMode != ViewMode.YEAR) {
            switchToYearView();
            highlightNavButton(btnYear);
          }
        });
      }

      if (btnMonth != null) {
        btnMonth.setOnClickListener(v -> {
          if (currentMode != ViewMode.MONTH) {
            switchToMonthView();
            highlightNavButton(btnMonth);
          }
        });
      }

      if (btnWeek != null) {
        btnWeek.setOnClickListener(v -> {
          if (currentMode != ViewMode.WEEK) {
            switchToWeekView();
            highlightNavButton(btnWeek);
          }
        });
      }

      if (btnDay != null) {
        btnDay.setOnClickListener(v -> {
          if (currentMode != ViewMode.DAY) {
            switchToDayView();
            highlightNavButton(btnDay);
          }
        });
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error initializing views", e);
    }
  }

  // ==================== МЕТОДЫ БЕКАПА И ВОССТАНОВЛЕНИЯ (ТОЛЬКО ОДИН РАЗ) ====================

  private void showBackupMenu() {
    try {
      android.widget.PopupMenu popup = new android.widget.PopupMenu(this, btnMenu);
      popup.getMenu().add(1, 1, 1, "💾 Создать бекап");
      popup.getMenu().add(1, 2, 2, "📂 Восстановить из бекапа");
      popup.getMenu().add(1, 3, 3, "🗑️ Очистить всё");

      popup.setOnMenuItemClickListener(item -> {
        if (item.getItemId() == 1) {
          performBackup();
          return true;
        } else if (item.getItemId() == 2) {
          performRestore();
          return true;
        } else if (item.getItemId() == 3) {
          confirmClearAll();
          return true;
        }
        return false;
      });
      popup.show();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error showing backup menu", e);
      Toast.makeText(this, "Ошибка открытия меню", Toast.LENGTH_SHORT).show();
    }
  }

  private void performBackup() {
    if (storageManager == null) {
      Toast.makeText(this, "❌ Ошибка хранилища", Toast.LENGTH_SHORT).show();
      return;
    }
    try {
      boolean success = storageManager.createBackup();
      if (success) {
        Toast.makeText(this, "✅ Бекап создан", Toast.LENGTH_LONG).show();
        if (logger != null)
          logger.log("Backup created");
      } else {
        Toast.makeText(this, "❌ Ошибка создания бекапа", Toast.LENGTH_LONG).show();
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Backup error", e);
      Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  private void performRestore() {
    if (storageManager == null) {
      Toast.makeText(this, "❌ Ошибка хранилища", Toast.LENGTH_SHORT).show();
      return;
    }
    try {
      String backupFile = storageManager.getLatestBackup();
      if (backupFile == null) {
        Toast.makeText(this, "❌ Бекапы не найдены", Toast.LENGTH_LONG).show();
        return;
      }

      new androidx.appcompat.app.AlertDialog.Builder(this)
          .setTitle("Восстановление")
          .setMessage("Восстановить из бекапа? Текущие данные будут заменены.")
          .setPositiveButton("Восстановить", (dialog, which) -> {
            boolean success = storageManager.restoreFromBackup(backupFile);
            if (success) {
              Toast.makeText(this, "✅ Бекап восстановлен", Toast.LENGTH_LONG).show();
              refreshCurrentView();
              NotificationHelper.updateLockScreenNotification(this);
              if (logger != null)
                logger.log("Restored from backup: " + backupFile);
            } else {
              Toast.makeText(this, "❌ Ошибка восстановления", Toast.LENGTH_LONG).show();
            }
          })
          .setNegativeButton("Отмена", null)
          .show();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Restore error", e);
      Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  private void confirmClearAll() {
    new androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle("Очистка данных")
        .setMessage("Удалить все события и заметки? Данные будут потеряны безвозвратно.")
        .setPositiveButton("Удалить всё", (dialog, which) -> {
          if (storageManager != null) {
            storageManager.clearAllEvents();
            storageManager.clearAllNotes();
            refreshCurrentView();
            NotificationHelper.updateLockScreenNotification(this);
            Toast.makeText(this, "🗑️ Все данные удалены", Toast.LENGTH_LONG).show();
            if (logger != null)
              logger.log("All data cleared");
          }
        })
        .setNegativeButton("Отмена", null)
        .show();
  }

  // ==================== ОСТАЛЬНЫЕ МЕТОДЫ ====================

  private void highlightNavButton(View button) {
    try {
      if (selectedNavButton != null) {
        if (selectedNavButton instanceof Button) {
          ((Button) selectedNavButton).setTextColor(getColor(android.R.color.white));
        }
      }

      selectedNavButton = button;
      if (button != null) {
        if (button instanceof Button) {
          ((Button) button).setTextColor(getColor(android.R.color.holo_red_light));
        }
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error highlighting button", e);
    }
  }

  private void switchToYearView() {
    try {
      currentMode = ViewMode.YEAR;
      if (contentContainer == null)
        return;

      contentContainer.removeAllViews();

      yearView = new YearView(this, currentCalendar, storageManager, logger);
      yearView.setOnMonthClickListener((year, month) -> {
        currentCalendar.set(Calendar.YEAR, year);
        currentCalendar.set(Calendar.MONTH, month);
        switchToMonthView();
        highlightNavButton(btnMonth);
      });
      yearView.setOnNoteClickListener(() -> {
        openNoteEditor(null, getNoteKey("year"));
      });
      yearView.setOnNoteItemClickListener(noteFile -> {
        openNoteEditor(noteFile, getNoteKey("year"));
      });
      contentContainer.addView(yearView);
      if (logger != null)
        logger.log("Switched to YEAR view");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error switching to YEAR view", e);
      Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void switchToMonthView() {
    try {
      currentMode = ViewMode.MONTH;
      if (contentContainer == null)
        return;

      contentContainer.removeAllViews();

      monthView = new MonthView(this, currentCalendar, storageManager, logger);
      monthView.setOnDayClickListener((year, month, day) -> {
        currentCalendar.set(year, month, day);
        switchToDayView();
        highlightNavButton(btnDay);
      });
      monthView.setOnNoteClickListener(() -> {
        openNoteEditor(null, getNoteKey("month"));
      });
      monthView.setOnNoteItemClickListener(noteFile -> {
        openNoteEditor(noteFile, getNoteKey("month"));
      });
      contentContainer.addView(monthView);
      if (logger != null)
        logger.log("Switched to MONTH view");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error switching to MONTH view", e);
      Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void switchToWeekView() {
    try {
      currentMode = ViewMode.WEEK;
      if (contentContainer == null)
        return;

      contentContainer.removeAllViews();

      weekView = new WeekView(this, currentCalendar, storageManager, logger);
      weekView.setOnDayClickListener((year, month, day) -> {
        currentCalendar.set(year, month, day);
        switchToDayView();
        highlightNavButton(btnDay);
      });
      weekView.setOnNoteClickListener(() -> {
        openNoteEditor(null, getNoteKey("week"));
      });
      weekView.setOnNoteItemClickListener(noteFile -> {
        openNoteEditor(noteFile, getNoteKey("week"));
      });
      contentContainer.addView(weekView);
      if (logger != null)
        logger.log("Switched to WEEK view");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error switching to WEEK view", e);
      Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void switchToDayView() {
    try {
      currentMode = ViewMode.DAY;
      if (contentContainer == null)
        return;

      contentContainer.removeAllViews();

      dayView = new DayView(this, currentCalendar, storageManager, logger);
      dayView.setOnAddEventListener(() -> {
        long date = getStartOfDay(currentCalendar.getTimeInMillis());
        Intent intent = new Intent(this, DiaryAddEventActivity.class);
        intent.putExtra("date", date);
        startActivityForResult(intent, REQUEST_ADD_EVENT);
      });
      dayView.setOnNoteClickListener(() -> {
        openNoteEditor(null, getNoteKey("day"));
      });
      dayView.setOnNoteItemClickListener(noteFile -> {
        openNoteEditor(noteFile, getNoteKey("day"));
      });
      dayView.setOnEventEditListener(event -> {
        Intent intent = new Intent(this, DiaryAddEventActivity.class);
        intent.putExtra("event_id", event.getId());
        intent.putExtra("date", event.getDate());
        startActivityForResult(intent, REQUEST_ADD_EVENT);
      });
      dayView.setOnEventDeleteListener(event -> {
        deleteEvent(event);
      });
      dayView.setOnEventCompleteListener(event -> {
        completeEvent(event);
      });
      contentContainer.addView(dayView);
      if (logger != null)
        logger.log("Switched to DAY view");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error switching to DAY view", e);
      Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void deleteEvent(DiaryEvent event) {
    new androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle("Удаление")
        .setMessage("Удалить событие \"" + event.getTitle() + "\"?")
        .setPositiveButton("Удалить", (dialog, which) -> {
          if (storageManager != null && storageManager.deleteEvent(event.getId())) {
            Toast.makeText(this, "✅ Событие удалено", Toast.LENGTH_SHORT).show();
            updateCalendarEvent(event, true);
            refreshCurrentView();
          }
        })
        .setNegativeButton("Отмена", null)
        .show();
  }

  private void completeEvent(DiaryEvent event) {
    String repeatInfo = "";
    if (event.isRepeating()) {
      String repeatText = "";
      switch (event.getRepeatType()) {
        case "daily":
          repeatText = "Ежедневно";
          break;
        case "weekly":
          repeatText = "Еженедельно";
          break;
        case "monthly":
          repeatText = "Ежемесячно";
          break;
        case "yearly":
          repeatText = "Ежегодно";
          break;
        case "workdays":
          repeatText = "Рабочие дни";
          break;
        case "quarter":
          repeatText = "Квартал";
          break;
        case "halfyear":
          repeatText = "Полугодие";
          break;
      }
      repeatInfo = "\n\n🔄 " + repeatText + " (выполнено " + (event.getOccurrenceCount() + 1) + " раз)";
    }

    new androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle("Выполнение")
        .setMessage("Отметить событие \"" + event.getTitle() + "\" как выполненное?" + repeatInfo)
        .setPositiveButton("Выполнено", (dialog, which) -> {
          if (storageManager != null) {
            DiaryEvent nextEvent = storageManager.completeEvent(event.getId());

            updateCalendarEvent(event, true);

            if (nextEvent != null) {
              String nextDate = nextEvent.getDisplayDate();
              Toast.makeText(this, "✅ Событие выполнено. Следующее: " + nextDate, Toast.LENGTH_LONG).show();
              updateCalendarEvent(nextEvent, false);
            } else if (event.isRepeating()) {
              Toast.makeText(this, "✅ Событие выполнено. Повторения закончились.", Toast.LENGTH_LONG).show();
            } else {
              Toast.makeText(this, "✅ Событие выполнено", Toast.LENGTH_SHORT).show();
            }

            refreshCurrentView();
            updateCalendarFromDiary();
            NotificationHelper.updateLockScreenNotification(this);
          }
        })
        .setNegativeButton("Отмена", null)
        .show();
  }

  private void sendNotificationUpdateBroadcast() {
    try {
      Intent intent = new Intent("com.my.rnbarsic.UPDATE_NOTIFICATIONS");
      intent.putExtra("action", "update");
      sendBroadcast(intent);
      if (logger != null)
        logger.log("Notification update broadcast sent from DiaryActivity");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error sending notification update broadcast", e);
    }
  }

  private void updateCalendarFromDiary() {
    try {
      CalendarStorageManager calendarStorage = new CalendarStorageManager(this);
      List<DiaryEvent> diaryEvents = storageManager.getAllActiveEvents();
      for (DiaryEvent event : diaryEvents) {
        CalendarEvent calendarEvent = new CalendarEvent();
        calendarEvent.setId(event.getId());
        calendarEvent.setDate(event.getDate());
        calendarEvent.setTime(event.getTime());
        calendarEvent.setTitle(event.getTitle());
        calendarEvent.setDescription(event.getDescription());
        calendarEvent.setHasSoundReminder(event.isHasSoundReminder());
        calendarEvent.setSoundReminderTime(event.getSoundReminderTime());
        calendarEvent.setSoundReminderSound(event.getSoundReminderSound());
        calendarEvent.setHasVisualReminder(event.isHasVisualReminder());
        calendarEvent.setSource("diary");
        calendarStorage.saveEvent(calendarEvent);
      }
      calendarStorage.close();
      if (logger != null)
        logger.log("Calendar updated from diary");

      NotificationHelper.updateLockScreenNotification(this);

    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error updating calendar from diary", e);
    }
  }

  private String getNoteKey(String type) {
    int year = currentCalendar.get(Calendar.YEAR);
    int month = currentCalendar.get(Calendar.MONTH);
    int day = currentCalendar.get(Calendar.DAY_OF_MONTH);
    int week = currentCalendar.get(Calendar.WEEK_OF_YEAR);

    switch (type) {
      case "year":
        return "year_" + year;
      case "month":
        return "month_" + year + "_" + month;
      case "week":
        return "week_" + year + "_" + week;
      case "day":
        return "day_" + year + "_" + month + "_" + day;
      default:
        return "note_" + System.currentTimeMillis();
    }
  }

  private void openNoteEditor(String noteFile, String noteKey) {
    try {
      File notesDir = new File(getFilesDir(), "diary_notes");
      if (!notesDir.exists()) {
        notesDir.mkdirs();
      }

      File file;
      boolean isNewNote = (noteFile == null || noteFile.isEmpty());

      if (!isNewNote) {
        file = new File(notesDir, noteFile);
        if (!file.exists()) {
          String timestamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",
              java.util.Locale.getDefault()).format(new java.util.Date());
          String fileName = "note_" + timestamp + ".txt";
          file = new File(notesDir, fileName);
          DiaryNote note = new DiaryNote(fileName, "Заметка от " + timestamp, "", noteKey);
          if (storageManager != null) {
            storageManager.saveNote(note);
          }
          isNewNote = true;
        }
      } else {
        String timestamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",
            java.util.Locale.getDefault()).format(new java.util.Date());
        String fileName = "note_" + timestamp + ".txt";
        file = new File(notesDir, fileName);
        try {
          if (!file.exists()) {
            file.createNewFile();
          }
        } catch (IOException e) {
          if (logger != null)
            logger.logError("Failed to create file", e);
        }
        DiaryNote note = new DiaryNote(fileName,
            "Заметка от "
                + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
                    .format(new java.util.Date()),
            "", noteKey);
        if (storageManager != null) {
          storageManager.saveNote(note);
        }
        isNewNote = true;
      }

      if (!file.exists()) {
        Toast.makeText(this, "Ошибка создания файла заметки", Toast.LENGTH_SHORT).show();
        return;
      }

      Intent intent = new Intent(this, MAS_TextEditor.class);
      intent.putExtra("file_path", file.getAbsolutePath());
      intent.putExtra("read_only", false);
      intent.putExtra("new_document", false);
      startActivityForResult(intent, REQUEST_EDIT_NOTE);

    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error opening note editor", e);
      Toast.makeText(this, "Ошибка открытия редактора: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void updateCalendarEvent(DiaryEvent event, boolean delete) {
    try {
      CalendarStorageManager calendarStorage = new CalendarStorageManager(this);
      if (delete) {
        calendarStorage.deleteEvent(event.getId());
      } else {
        CalendarEvent calendarEvent = new CalendarEvent();
        calendarEvent.setId(event.getId());
        calendarEvent.setDate(event.getDate());
        calendarEvent.setTime(event.getTime());
        calendarEvent.setTitle(event.getTitle());
        calendarEvent.setDescription(event.getDescription());
        calendarEvent.setHasSoundReminder(event.isHasSoundReminder());
        calendarEvent.setSoundReminderTime(event.getSoundReminderTime());
        calendarEvent.setSoundReminderSound(event.getSoundReminderSound());
        calendarEvent.setHasVisualReminder(event.isHasVisualReminder());
        calendarEvent.setSource("diary");
        calendarStorage.saveEvent(calendarEvent);
      }
      calendarStorage.close();
      if (logger != null)
        logger.log("Calendar event updated: " + event.getTitle());
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error updating calendar", e);
    }
  }

  private long getStartOfDay(long timestamp) {
    Calendar cal = Calendar.getInstance();
    cal.setTimeInMillis(timestamp);
    cal.set(Calendar.HOUR_OF_DAY, 0);
    cal.set(Calendar.MINUTE, 0);
    cal.set(Calendar.SECOND, 0);
    cal.set(Calendar.MILLISECOND, 0);
    return cal.getTimeInMillis();
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == REQUEST_ADD_EVENT && resultCode == RESULT_OK) {
      String eventId = data != null ? data.getStringExtra("event_id") : null;
      if (eventId != null && storageManager != null) {
        List<DiaryEvent> events = storageManager.loadEvents();
        for (DiaryEvent event : events) {
          if (event.getId().equals(eventId)) {
            updateCalendarEvent(event, false);
            break;
          }
        }
      }
      refreshCurrentView();
      if (logger != null)
        logger.log("Event added/edited, refreshing view");
    }

    if (requestCode == REQUEST_EDIT_NOTE && resultCode == RESULT_OK) {
      if (storageManager != null) {
        List<DiaryNote> notes = storageManager.loadNotes();
        File notesDir = new File(getFilesDir(), "diary_notes");

        for (DiaryNote note : notes) {
          File noteFile = new File(notesDir, note.getFileName());
          if (noteFile.exists()) {
            try {
              BufferedReader reader = new BufferedReader(new FileReader(noteFile));
              String firstLine = reader.readLine();
              reader.close();
              if (firstLine != null && !firstLine.isEmpty()) {
                note.setTitle(firstLine);
              }
              StringBuilder content = new StringBuilder();
              reader = new BufferedReader(new FileReader(noteFile));
              String line;
              while ((line = reader.readLine()) != null) {
                content.append(line).append("\n");
              }
              reader.close();
              note.setContent(content.toString());
            } catch (IOException e) {
              if (logger != null)
                logger.logError("Error reading note file", e);
            }
          }
        }
        storageManager.updateNotesList(notes);
        refreshCurrentView();
        sendNotificationUpdateBroadcast();

        if (logger != null)
          logger.log("Note saved, refreshing view");
      }
    }
  }

  private void refreshCurrentView() {
    updateCalendarFromDiary();

    switch (currentMode) {
      case YEAR:
        switchToYearView();
        break;
      case MONTH:
        switchToMonthView();
        break;
      case WEEK:
        switchToWeekView();
        break;
      case DAY:
        switchToDayView();
        break;
    }
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    try {
      getMenuInflater().inflate(R.menu.diary_menu, menu);
      return true;
    } catch (Exception e) {
      e.printStackTrace();
      return super.onCreateOptionsMenu(menu);
    }
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == android.R.id.home) {
      finish();
      return true;
    } else if (id == R.id.diary_menu_backup) {
      performBackup();
      return true;
    } else if (id == R.id.diary_menu_restore) {
      performRestore();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void processRepeatingEvents() {
    if (storageManager != null) {
      storageManager.processPendingRepeatingEvents();
      refreshCurrentView();
      Toast.makeText(this, "🔄 Повторяющиеся события обработаны", Toast.LENGTH_SHORT).show();
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (storageManager != null) {
      storageManager.processPendingRepeatingEvents();
      refreshCurrentView();
    }
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (logger != null) {
      logger.close();
      logger = null;
    }
    if (storageManager != null) {
      storageManager.close();
      storageManager = null;
    }
  }
}