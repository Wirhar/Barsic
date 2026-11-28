package com.my.rnbarsic;

import android.app.AlarmManager;
import android.app.DatePickerDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DiaryAddEventActivity extends AppCompatActivity {

  private static final String TAG = "DiaryAddEventActivity";

  private ParserLogger logger;
  private DiaryStorageManager storageManager;

  private EditText titleInput;
  private EditText hourInput;
  private EditText minuteInput;
  private EditText descriptionInput;

  private CheckBox soundReminderCheckBox;
  private View soundReminderOptions;
  private EditText soundReminderTimeInput;
  private Spinner soundReminderSpinner;

  private CheckBox visualReminderCheckBox;
  private CheckBox importantCheckBox;

  private Spinner repeatSpinner;

  private TextView dateDisplayText;
  private Button prevDateButton;
  private Button nextDateButton;

  private long selectedDate;
  private String editingEventId;

  private Calendar currentCalendar;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    try {
      setContentView(R.layout.activity_diary_add_event);
    } catch (Exception e) {
      e.printStackTrace();
      Toast.makeText(this, "Ошибка загрузки разметки: " + e.getMessage(), Toast.LENGTH_LONG).show();
      finish();
      return;
    }

    initLogger();
    initStorage();

    Toolbar toolbar = findViewById(R.id.diary_add_toolbar);
    if (toolbar != null) {
      toolbar.setTitle("✏️ Новая запись");
      toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
      toolbar.setNavigationOnClickListener(v -> {
        if (hasUnsavedChanges()) {
          showUnsavedChangesDialog();
        } else {
          finish();
        }
      });
    }

    selectedDate = getIntent().getLongExtra("date", System.currentTimeMillis());
    editingEventId = getIntent().getStringExtra("event_id");

    currentCalendar = Calendar.getInstance();
    currentCalendar.setTimeInMillis(selectedDate);

    initViews();
    setupInputFilters();

    if (editingEventId != null) {
      loadEventForEditing(editingEventId);
      if (toolbar != null) {
        toolbar.setTitle("✏️ Редактирование");
      }
    }

    updateDateDisplay();
    setupDateNavigation();
    setupDateClickListener();
  }

  private void initLogger() {
    try {
      logger = new ParserLogger(this, TAG);
      logger.log("DiaryAddEventActivity created");
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void initStorage() {
    try {
      storageManager = new DiaryStorageManager(this);
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void initViews() {
    titleInput = findViewById(R.id.diary_add_title);
    hourInput = findViewById(R.id.diary_add_hour);
    minuteInput = findViewById(R.id.diary_add_minute);
    descriptionInput = findViewById(R.id.diary_add_description);

    soundReminderCheckBox = findViewById(R.id.diary_add_sound_reminder);
    soundReminderOptions = findViewById(R.id.diary_add_sound_options);
    soundReminderTimeInput = findViewById(R.id.diary_add_sound_time);
    soundReminderSpinner = findViewById(R.id.diary_add_sound_spinner);

    visualReminderCheckBox = findViewById(R.id.diary_add_visual_reminder);
    importantCheckBox = findViewById(R.id.diary_add_important);

    repeatSpinner = findViewById(R.id.diary_add_repeat);

    dateDisplayText = findViewById(R.id.diary_add_date_display);
    prevDateButton = findViewById(R.id.diary_add_prev_date);
    nextDateButton = findViewById(R.id.diary_add_next_date);

    // Настройка спиннера повтора
    if (repeatSpinner != null) {
      String[] repeatOptions = { "Нет", "Ежедневно", "Еженедельно", "Ежемесячно", "Ежегодно",
          "Рабочие дни (Пн-Пт)", "Квартал (3 месяца)", "Полугодие (6 месяцев)" };
      android.widget.ArrayAdapter<String> repeatAdapter = new android.widget.ArrayAdapter<>(this,
          android.R.layout.simple_spinner_item, repeatOptions);
      repeatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
      repeatSpinner.setAdapter(repeatAdapter);
    }

    // Настройка спиннера звуков
    if (soundReminderSpinner != null) {
      String[] sounds = { "По умолчанию", "Мелодия 1", "Мелодия 2", "Мелодия 3", "Без звука" };
      android.widget.ArrayAdapter<String> soundAdapter = new android.widget.ArrayAdapter<>(this,
          android.R.layout.simple_spinner_item, sounds);
      soundAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
      soundReminderSpinner.setAdapter(soundAdapter);
    }

    if (soundReminderCheckBox != null) {
      soundReminderCheckBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
        if (soundReminderOptions != null) {
          soundReminderOptions.setVisibility(isChecked ? View.VISIBLE : View.GONE);
        }
      });
    }

    // Установка текущего времени
    Calendar now = Calendar.getInstance();
    if (hourInput != null)
      hourInput.setText(String.format("%02d", now.get(Calendar.HOUR_OF_DAY)));
    if (minuteInput != null)
      minuteInput.setText(String.format("%02d", now.get(Calendar.MINUTE)));
    if (soundReminderTimeInput != null)
      soundReminderTimeInput.setText("15");
    if (soundReminderOptions != null)
      soundReminderOptions.setVisibility(View.GONE);

    // Кнопка сохранения
    View saveButton = findViewById(R.id.diary_add_save);
    if (saveButton != null) {
      saveButton.setOnClickListener(v -> saveEvent());
    }
  }

  private void setupDateNavigation() {
    if (prevDateButton != null) {
      prevDateButton.setOnClickListener(v -> {
        currentCalendar.add(Calendar.DAY_OF_MONTH, -1);
        updateDateDisplay();
      });
    }

    if (nextDateButton != null) {
      nextDateButton.setOnClickListener(v -> {
        currentCalendar.add(Calendar.DAY_OF_MONTH, 1);
        updateDateDisplay();
      });
    }
  }

  private void setupDateClickListener() {
    if (dateDisplayText != null) {
      dateDisplayText.setOnClickListener(v -> showDatePickerDialog());
    }
  }

  private void showDatePickerDialog() {
    int year = currentCalendar.get(Calendar.YEAR);
    int month = currentCalendar.get(Calendar.MONTH);
    int day = currentCalendar.get(Calendar.DAY_OF_MONTH);

    DatePickerDialog datePickerDialog = new DatePickerDialog(this,
        (view, selectedYear, selectedMonth, selectedDay) -> {
          currentCalendar.set(selectedYear, selectedMonth, selectedDay);
          updateDateDisplay();
        }, year, month, day);
    datePickerDialog.show();
  }

  private void updateDateDisplay() {
    if (dateDisplayText == null)
      return;

    SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy (EEEE)", Locale.getDefault());
    String dateStr = sdf.format(currentCalendar.getTime());

    // Делаем дату кликабельной и выделенной
    dateDisplayText.setText("📅 " + dateStr + " ▼");
    dateDisplayText.setTextColor(getColor(android.R.color.holo_blue_light));
    dateDisplayText.setClickable(true);
    dateDisplayText.setFocusable(true);
  }

  private void setupInputFilters() {
    // Ограничения для часов (0-23)
    if (hourInput != null) {
      hourInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(2) });
      hourInput.addTextChangedListener(new TextWatcher() {
        private boolean isUpdating = false;

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(android.text.Editable s) {
          if (isUpdating)
            return;
          String text = s.toString();
          if (text.isEmpty())
            return;
          try {
            int value = Integer.parseInt(text);
            if (value > 23) {
              isUpdating = true;
              s.replace(0, s.length(), "23");
              isUpdating = false;
              if (hourInput != null)
                hourInput.setSelection(2);
            }
          } catch (NumberFormatException e) {
            s.clear();
          }
        }
      });
    }

    // Ограничения для минут (0-59)
    if (minuteInput != null) {
      minuteInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(2) });
      minuteInput.addTextChangedListener(new TextWatcher() {
        private boolean isUpdating = false;

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(android.text.Editable s) {
          if (isUpdating)
            return;
          String text = s.toString();
          if (text.isEmpty())
            return;
          try {
            int value = Integer.parseInt(text);
            if (value > 59) {
              isUpdating = true;
              s.replace(0, s.length(), "59");
              isUpdating = false;
              if (minuteInput != null)
                minuteInput.setSelection(2);
            }
          } catch (NumberFormatException e) {
            s.clear();
          }
        }
      });
    }

    // Ограничения для минут звукового напоминания (1-60)
    if (soundReminderTimeInput != null) {
      soundReminderTimeInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(2) });
      soundReminderTimeInput.addTextChangedListener(new TextWatcher() {
        private boolean isUpdating = false;

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(android.text.Editable s) {
          if (isUpdating)
            return;
          String text = s.toString();
          if (text.isEmpty())
            return;
          try {
            int value = Integer.parseInt(text);
            if (value < 1) {
              isUpdating = true;
              s.replace(0, s.length(), "1");
              isUpdating = false;
              if (soundReminderTimeInput != null)
                soundReminderTimeInput.setSelection(1);
            } else if (value > 60) {
              isUpdating = true;
              s.replace(0, s.length(), "60");
              isUpdating = false;
              if (soundReminderTimeInput != null)
                soundReminderTimeInput.setSelection(2);
            }
          } catch (NumberFormatException e) {
            s.clear();
          }
        }
      });
    }
  }

  private void loadEventForEditing(String eventId) {
    if (storageManager == null)
      return;

    DiaryEvent event = null;
    List<DiaryEvent> allEvents = storageManager.loadEvents();
    for (DiaryEvent e : allEvents) {
      if (e.getId().equals(eventId)) {
        event = e;
        break;
      }
    }

    if (event == null) {
      Toast.makeText(this, "Событие не найдено", Toast.LENGTH_SHORT).show();
      finish();
      return;
    }

    // Устанавливаем дату из события
    currentCalendar.setTimeInMillis(event.getDate());
    updateDateDisplay();

    if (titleInput != null)
      titleInput.setText(event.getTitle());

    String[] timeParts = event.getTime().split(":");
    if (timeParts.length == 2) {
      if (hourInput != null)
        hourInput.setText(timeParts[0]);
      if (minuteInput != null)
        minuteInput.setText(timeParts[1]);
    }

    if (descriptionInput != null)
      descriptionInput.setText(event.getDescription());

    if (soundReminderCheckBox != null)
      soundReminderCheckBox.setChecked(event.isHasSoundReminder());
    if (visualReminderCheckBox != null)
      visualReminderCheckBox.setChecked(event.isHasVisualReminder());
    if (importantCheckBox != null)
      importantCheckBox.setChecked(event.isImportant());

    if (event.isHasSoundReminder() && soundReminderOptions != null) {
      soundReminderOptions.setVisibility(View.VISIBLE);
      long diff = event.getDate() - event.getSoundReminderTime();
      int minutes = (int) (diff / (60 * 1000));
      if (minutes > 0 && minutes <= 60) {
        if (soundReminderTimeInput != null)
          soundReminderTimeInput.setText(String.valueOf(minutes));
      } else {
        if (soundReminderTimeInput != null)
          soundReminderTimeInput.setText("15");
      }
    }

    if (repeatSpinner != null) {
      String[] repeatTypes = { "none", "daily", "weekly", "monthly", "yearly", "workdays",
          "quarter", "halfyear" };
      for (int i = 0; i < repeatTypes.length; i++) {
        if (repeatTypes[i].equals(event.getRepeatType())) {
          repeatSpinner.setSelection(i);
          break;
        }
      }
    }
  }

  private boolean hasUnsavedChanges() {
    if (titleInput == null)
      return false;

    String currentTitle = titleInput.getText().toString().trim();
    String currentHours = hourInput != null ? hourInput.getText().toString().trim() : "00";
    String currentMinutes = minuteInput != null ? minuteInput.getText().toString().trim() : "00";
    String currentDescription = descriptionInput != null
        ? descriptionInput.getText().toString().trim()
        : "";

    if (editingEventId != null) {
      return !currentTitle.isEmpty() || !currentDescription.isEmpty();
    }

    return !currentTitle.isEmpty() || !currentDescription.isEmpty() || !currentHours.equals("00")
        || !currentMinutes.equals("00");
  }

  private void showUnsavedChangesDialog() {
    new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Несохранённые изменения")
        .setMessage("Сохранить изменения перед выходом?")
        .setPositiveButton("Сохранить", (dialog, which) -> {
          saveEvent();
        }).setNegativeButton("Не сохранять", (dialog, which) -> {
          finish();
        }).setNeutralButton("Отмена", null).show();
  }

  private void saveEvent() {
    if (titleInput == null) {
      Toast.makeText(this, "Ошибка инициализации", Toast.LENGTH_SHORT).show();
      return;
    }

    String title = titleInput.getText().toString().trim();
    if (title.isEmpty()) {
      Toast.makeText(this, "Введите заголовок", Toast.LENGTH_SHORT).show();
      return;
    }

    String hours = hourInput != null ? hourInput.getText().toString().trim() : "00";
    String minutes = minuteInput != null ? minuteInput.getText().toString().trim() : "00";

    if (hours.isEmpty() || minutes.isEmpty()) {
      Toast.makeText(this, "Введите время", Toast.LENGTH_SHORT).show();
      return;
    }

    int hour = Integer.parseInt(hours);
    int minute = Integer.parseInt(minutes);

    if (hour > 23)
      hour = 23;
    if (minute > 59)
      minute = 59;

    String time = String.format(Locale.getDefault(), "%02d:%02d", hour, minute);
    String description = descriptionInput != null ? descriptionInput.getText().toString().trim()
        : "";

    DiaryEvent event;
    if (editingEventId != null) {
      if (storageManager == null) {
        Toast.makeText(this, "Ошибка хранилища", Toast.LENGTH_SHORT).show();
        return;
      }
      List<DiaryEvent> allEvents = storageManager.loadEvents();
      event = null;
      for (DiaryEvent e : allEvents) {
        if (e.getId().equals(editingEventId)) {
          event = e;
          break;
        }
      }
      if (event == null) {
        Toast.makeText(this, "Ошибка загрузки события", Toast.LENGTH_SHORT).show();
        return;
      }
    } else {
      event = new DiaryEvent();
    }

    event.setDate(currentCalendar.getTimeInMillis());
    event.setTitle(title);
    event.setTime(time);
    event.setDescription(description);

    if (importantCheckBox != null) {
      event.setImportant(importantCheckBox.isChecked());
    }

    if (soundReminderCheckBox != null && soundReminderCheckBox.isChecked()) {
      event.setHasSoundReminder(true);
      int minutesReminder = 15;
      if (soundReminderTimeInput != null) {
        try {
          minutesReminder = Integer.parseInt(soundReminderTimeInput.getText().toString());
          if (minutesReminder < 1)
            minutesReminder = 1;
          if (minutesReminder > 60)
            minutesReminder = 60;
        } catch (NumberFormatException e) {
          minutesReminder = 15;
        }
      }

      Calendar eventCal = Calendar.getInstance();
      eventCal.setTimeInMillis(event.getDate());
      eventCal.set(Calendar.HOUR_OF_DAY, hour);
      eventCal.set(Calendar.MINUTE, minute);
      eventCal.set(Calendar.SECOND, 0);
      eventCal.set(Calendar.MILLISECOND, 0);
      long eventTime = eventCal.getTimeInMillis();
      event.setSoundReminderTime(eventTime - (minutesReminder * 60 * 1000));

      if (soundReminderSpinner != null) {
        event.setSoundReminderSound(soundReminderSpinner.getSelectedItem().toString());
      }
    } else {
      event.setHasSoundReminder(false);
    }

    if (visualReminderCheckBox != null) {
      event.setHasVisualReminder(visualReminderCheckBox.isChecked());
      if (logger != null)
        logger.log("Visual reminder set to: " + event.isHasVisualReminder());
    }

    if (repeatSpinner != null) {
      String[] repeatTypes = { "none", "daily", "weekly", "monthly", "yearly", "workdays",
          "quarter", "halfyear" };
      event.setRepeatType(repeatTypes[repeatSpinner.getSelectedItemPosition()]);
    }

    if (editingEventId != null) {
      event.setUpdatedAt(System.currentTimeMillis());
    }

    if (storageManager != null && storageManager.saveEvent(event)) {
      Toast.makeText(this, "✅ Запись сохранена", Toast.LENGTH_SHORT).show();
      if (logger != null)
        logger.log("Event saved: " + event.getTitle() + " on " + event.getDisplayDate());

      if (event.isHasSoundReminder()) {
        scheduleSoundReminder(event);
      }

      // Обновляем календарь
      updateCalendarEvent(event);
      syncAllEventsWithCalendar();

      // ========== ОБНОВЛЯЕМ УВЕДОМЛЕНИЯ НА ЭКРАНЕ БЛОКИРОВКИ ==========
      NotificationHelper.updateLockScreenNotification(this);

      Intent resultIntent = new Intent();
      resultIntent.putExtra("event_id", event.getId());
      setResult(RESULT_OK, resultIntent);
      finish();
    } else {
      Toast.makeText(this, "❌ Ошибка сохранения", Toast.LENGTH_SHORT).show();
    }
  }

  // Добавить метод для отправки Broadcast обновления уведомлений
  private void sendNotificationUpdateBroadcast() {
    try {
      Intent intent = new Intent("com.my.rnbarsic.UPDATE_NOTIFICATIONS");
      intent.putExtra("action", "update");
      sendBroadcast(intent);
      if (logger != null)
        logger.log("Notification update broadcast sent");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error sending notification update broadcast", e);
    }
  }

  // Добавить метод синхронизации всех событий
  private void syncAllEventsWithCalendar() {
    try {
      CalendarStorageManager calendarStorage = new CalendarStorageManager(this);
      List<DiaryEvent> diaryEvents = storageManager.getAllActiveEvents();
      for (DiaryEvent event : diaryEvents) {
        CalendarEvent existingEvent = calendarStorage.getEventById(event.getId());
        if (existingEvent == null) {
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
      }
      calendarStorage.close();
      if (logger != null)
        logger.log("All events synced with calendar");

      // Обновляем уведомления после синхронизации
      NotificationHelper.updateLockScreenNotification(this);

    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error syncing events with calendar", e);
    }
  }

  private void updateCalendarEvent(DiaryEvent event) {
    try {
      CalendarStorageManager calendarStorage = new CalendarStorageManager(this);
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
      calendarStorage.close();
      if (logger != null)
        logger.log("Calendar event updated: " + event.getTitle());
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error updating calendar", e);
    }
  }

  private void scheduleSoundReminder(DiaryEvent event) {
    try {
      AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
      Intent intent = new Intent(this, CalendarReminderReceiver.class);
      intent.putExtra("event_title", event.getTitle());
      intent.putExtra("event_description", event.getDescription());
      intent.putExtra("event_time", event.getDisplayTime());
      intent.putExtra("event_id", event.getId());
      intent.putExtra("reminder_sound", event.getSoundReminderSound());
      intent.putExtra("has_sound_reminder", true);
      intent.putExtra("source", "diary");

      PendingIntent pendingIntent = PendingIntent.getBroadcast(this, event.getId().hashCode(),
          intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

      if (alarmManager != null) {
        long reminderTime = event.getSoundReminderTime();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime,
              pendingIntent);
        } else {
          alarmManager.setExact(AlarmManager.RTC_WAKEUP, reminderTime, pendingIntent);
        }
        if (logger != null)
          logger.log("Sound reminder scheduled for: " + new Date(reminderTime));
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Failed to schedule sound reminder", e);
    }
  }

  @Override
  public void onBackPressed() {
    if (hasUnsavedChanges()) {
      showUnsavedChangesDialog();
    } else {
      super.onBackPressed();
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