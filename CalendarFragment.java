package com.my.rnbarsic;

import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CalendarFragment extends Fragment {
  private static final String TAG = "CalendarFragment";

  private static final String SOUND_CHANNEL_ID = "calendar_sound_channel";
  private static final String VISUAL_CHANNEL_ID = "calendar_visual_channel";
  private static final String SOUND_CHANNEL_NAME = "Звуковые напоминания";
  private static final String VISUAL_CHANNEL_NAME = "Визуальные напоминания";
  private static final int LOCKSCREEN_NOTIFICATION_ID = 999;

  private TextView monthYearText;
  private GridView calendarGrid;
  private RecyclerView eventsRecyclerView;
  private TextView noEventsText;

  private Calendar currentCalendar;
  private CalendarStorageManager storageManager;
  private ParserLogger logger;
  private CalendarAdapter calendarAdapter;
  private EventsAdapter eventsAdapter;
  private BroadcastReceiver notificationUpdateReceiver;

  private long selectedDate;

  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    try {
      logger = new ParserLogger(requireContext(), TAG);
      logger.log("CalendarFragment created");
    } catch (Exception e) {
      e.printStackTrace();
    }

    storageManager = new CalendarStorageManager(requireContext());
    currentCalendar = Calendar.getInstance();
    selectedDate = getStartOfDay(currentCalendar.getTimeInMillis());

    createNotificationChannels();
    scheduleAllSoundReminders();

    // Регистрируем BroadcastReceiver для обновления уведомлений
    registerNotificationUpdateReceiver();
  }

  private void registerNotificationUpdateReceiver() {
    notificationUpdateReceiver = new BroadcastReceiver() {
      @Override
      public void onReceive(Context context, Intent intent) {
        if (intent != null && "com.my.rnbarsic.UPDATE_NOTIFICATIONS".equals(intent.getAction())) {
          if (logger != null)
            logger.log("Received notification update broadcast");
          // Обновляем уведомления на экране блокировки
          updateLockScreenNotification();
          // Обновляем события на текущую дату
          updateEventsForDate();
          // Обновляем адаптер календаря
          if (calendarAdapter != null) {
            calendarAdapter.notifyDataSetChanged();
          }
        }
      }
    };

    try {
      IntentFilter filter = new IntentFilter("com.my.rnbarsic.UPDATE_NOTIFICATIONS");
      if (getContext() != null) {
        getContext().registerReceiver(notificationUpdateReceiver, filter);
        if (logger != null)
          logger.log("Notification update receiver registered");
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error registering notification receiver", e);
    }
  }

  @Override
  public void onDestroyView() {
    super.onDestroyView();
    // Отменяем регистрацию BroadcastReceiver
    try {
      if (getContext() != null && notificationUpdateReceiver != null) {
        getContext().unregisterReceiver(notificationUpdateReceiver);
        notificationUpdateReceiver = null;
        if (logger != null)
          logger.log("Notification update receiver unregistered");
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error unregistering notification receiver", e);
    }

    if (storageManager != null) {
      storageManager.close();
      storageManager = null;
    }
    if (logger != null) {
      logger.close();
      logger = null;
    }
  }

  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
      Bundle savedInstanceState) {
    View view = inflater.inflate(R.layout.fragment_calendar, container, false);

    monthYearText = view.findViewById(R.id.calendarMonthYear);
    calendarGrid = view.findViewById(R.id.calendarGrid);
    eventsRecyclerView = view.findViewById(R.id.eventsRecyclerView);
    noEventsText = view.findViewById(R.id.noEventsText);

    eventsRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
    eventsAdapter = new EventsAdapter(new ArrayList<>(), this::onEventClick, this::onEventDelete);
    eventsRecyclerView.setAdapter(eventsAdapter);

    setupCalendar();
    setupNavigationButtons(view);

    updateLockScreenNotification();

    return view;
  }

  private void setupCalendar() {
    calendarAdapter = new CalendarAdapter(getContext(), currentCalendar, selectedDate, date -> {
      selectedDate = date;
      updateEventsForDate();
      calendarAdapter.setSelectedDate(date);
      calendarAdapter.notifyDataSetChanged();
      updateLockScreenNotification();
    }, date -> showAddEventDialog(date));
    calendarGrid.setAdapter(calendarAdapter);
    updateMonthYear();
    updateEventsForDate();
  }

  private void setupNavigationButtons(View view) {
    view.findViewById(R.id.prevMonthButton).setOnClickListener(v -> {
      currentCalendar.add(Calendar.MONTH, -1);
      updateCalendar();
    });

    view.findViewById(R.id.nextMonthButton).setOnClickListener(v -> {
      currentCalendar.add(Calendar.MONTH, 1);
      updateCalendar();
    });

    view.findViewById(R.id.todayButton).setOnClickListener(v -> {
      currentCalendar = Calendar.getInstance();
      selectedDate = getStartOfDay(currentCalendar.getTimeInMillis());
      updateCalendar();
      updateLockScreenNotification();
    });

    view.findViewById(R.id.addEventButton).setOnClickListener(v -> {
      showAddEventDialog(selectedDate);
    });
  }

  private void updateCalendar() {
    calendarAdapter.setCalendar(currentCalendar);
    calendarAdapter.setSelectedDate(selectedDate);
    calendarAdapter.notifyDataSetChanged();
    updateMonthYear();
    updateEventsForDate();
    updateLockScreenNotification();
  }

  private void updateMonthYear() {
    SimpleDateFormat sdf = new SimpleDateFormat("MMMM yyyy", Locale.getDefault());
    monthYearText.setText(sdf.format(currentCalendar.getTime()));
  }

  private void updateEventsForDate() {
    List<CalendarEvent> events = storageManager.getEventsForDate(selectedDate);
    eventsAdapter.updateData(events);
    noEventsText.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
    eventsRecyclerView.setVisibility(events.isEmpty() ? View.GONE : View.VISIBLE);

    if (logger != null)
      logger.log("Events for date: " + new Date(selectedDate) + " - " + events.size() + " events");
  }

  // ==================== ДИАЛОГ ДОБАВЛЕНИЯ ====================

  private void showAddEventDialog(final long date) {
    View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_event, null);

    final EditText titleInput = dialogView.findViewById(R.id.eventTitleInput);
    final EditText hourInput = dialogView.findViewById(R.id.eventHourInput);
    final EditText minuteInput = dialogView.findViewById(R.id.eventMinuteInput);
    final EditText descriptionInput = dialogView.findViewById(R.id.eventDescriptionInput);

    final CheckBox soundReminderCheckBox = dialogView.findViewById(R.id.soundReminderCheckBox);
    final View soundReminderOptions = dialogView.findViewById(R.id.soundReminderOptions);
    final EditText soundReminderTimeInput = dialogView.findViewById(R.id.soundReminderTimeInput);
    final Spinner soundReminderSpinner = dialogView.findViewById(R.id.soundReminderSpinner);

    final CheckBox visualReminderCheckBox = dialogView.findViewById(R.id.visualReminderCheckBox);

    // Ограничения для часов (0-23)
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
            hourInput.setSelection(2);
          }
        } catch (NumberFormatException e) {
          s.clear();
        }
      }
    });

    // Ограничения для минут (0-59)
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
            minuteInput.setSelection(2);
          }
        } catch (NumberFormatException e) {
          s.clear();
        }
      }
    });

    // Ограничения для минут звукового напоминания (1-60)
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
            soundReminderTimeInput.setSelection(1);
          } else if (value > 60) {
            isUpdating = true;
            s.replace(0, s.length(), "60");
            isUpdating = false;
            soundReminderTimeInput.setSelection(2);
          }
        } catch (NumberFormatException e) {
          s.clear();
        }
      }
    });

    soundReminderCheckBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
      soundReminderOptions.setVisibility(isChecked ? View.VISIBLE : View.GONE);
    });

    String[] sounds = { "По умолчанию", "Мелодия 1", "Мелодия 2", "Мелодия 3", "Без звука" };
    android.widget.ArrayAdapter<String> soundAdapter = new android.widget.ArrayAdapter<>(
        getContext(), android.R.layout.simple_spinner_item, sounds);
    soundAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    soundReminderSpinner.setAdapter(soundAdapter);

    Calendar now = Calendar.getInstance();
    hourInput.setText(String.format("%02d", now.get(Calendar.HOUR_OF_DAY)));
    minuteInput.setText(String.format("%02d", now.get(Calendar.MINUTE)));
    soundReminderTimeInput.setText("15");
    soundReminderOptions.setVisibility(View.GONE);

    new AlertDialog.Builder(getContext())
        .setTitle("Добавить событие\n"
            + new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(date)))
        .setView(dialogView).setPositiveButton("Сохранить", (dialog, which) -> {
          String title = titleInput.getText().toString().trim();
          if (title.isEmpty()) {
            Toast.makeText(getContext(), "Введите заголовок", Toast.LENGTH_SHORT).show();
            return;
          }

          String hours = hourInput.getText().toString().trim();
          String minutes = minuteInput.getText().toString().trim();

          if (hours.isEmpty() || minutes.isEmpty()) {
            Toast.makeText(getContext(), "Введите время", Toast.LENGTH_SHORT).show();
            return;
          }

          int hour = Integer.parseInt(hours);
          int minute = Integer.parseInt(minutes);

          if (hour > 23)
            hour = 23;
          if (minute > 59)
            minute = 59;

          String time = String.format(Locale.getDefault(), "%02d:%02d", hour, minute);

          String description = descriptionInput.getText().toString().trim();

          CalendarEvent event = new CalendarEvent(date, time, title, description);
          event.setSource("calendar"); // ЯВНО УСТАНАВЛИВАЕМ source

          if (logger != null) {
            logger.log("=== Creating new event ===");
            logger.log("Title: " + event.getTitle());
            logger.log("Visual reminder: " + event.isHasVisualReminder());
            logger.log("Sound reminder: " + event.isHasSoundReminder());
            logger.log("Source: " + event.getSource());
          }

          if (soundReminderCheckBox.isChecked()) {
            event.setHasSoundReminder(true);
            int minutesReminder;
            try {
              minutesReminder = Integer.parseInt(soundReminderTimeInput.getText().toString());
              if (minutesReminder < 1)
                minutesReminder = 1;
              if (minutesReminder > 60)
                minutesReminder = 60;
            } catch (NumberFormatException e) {
              minutesReminder = 15;
            }

            Calendar eventCal = Calendar.getInstance();
            eventCal.setTimeInMillis(date);
            eventCal.set(Calendar.HOUR_OF_DAY, hour);
            eventCal.set(Calendar.MINUTE, minute);
            eventCal.set(Calendar.SECOND, 0);
            eventCal.set(Calendar.MILLISECOND, 0);
            long eventTime = eventCal.getTimeInMillis();
            event.setSoundReminderTime(eventTime - (minutesReminder * 60 * 1000));

            String sound = soundReminderSpinner.getSelectedItem().toString();
            event.setSoundReminderSound(sound);
          }

          if (visualReminderCheckBox.isChecked()) {
            event.setHasVisualReminder(true);
          }

          if (storageManager.saveEvent(event)) {
            if (logger != null)
              logger.log("Event saved successfully");

            Toast.makeText(getContext(), "✅ Событие добавлено", Toast.LENGTH_SHORT).show();
            updateEventsForDate();
            calendarAdapter.notifyDataSetChanged();
            if (logger != null)
              logger.log("Event added: " + title);
            updateLockScreenNotification();
            // Отправляем Broadcast для обновления уведомлений
            sendNotificationUpdateBroadcast();

            if (event.isHasSoundReminder()) {
              scheduleSoundReminder(event);
            }
          } else {
            Toast.makeText(getContext(), "❌ Ошибка сохранения", Toast.LENGTH_SHORT).show();
          }
        }).setNegativeButton("Отмена", null).show();

  }

  // ==================== ПРОСМОТР И РЕДАКТИРОВАНИЕ ====================

  private void onEventClick(int position) {
    List<CalendarEvent> events = eventsAdapter.getEvents();
    if (position < events.size()) {
      CalendarEvent event = events.get(position);
      if (logger != null) {
        logger.log("=== Event clicked ===");
        logger.log("Title: " + event.getTitle());
        logger.log("Has visual reminder: " + event.isHasVisualReminder());
        logger.log("Has sound reminder: " + event.isHasSoundReminder());
        logger.log("Source: " + event.getSource());
      }
      showEventDetailsDialog(event);
    }
  }

  private void onEventDelete(int position) {
    List<CalendarEvent> events = eventsAdapter.getEvents();
    if (position < events.size()) {
      CalendarEvent event = events.get(position);
      new AlertDialog.Builder(getContext()).setTitle("Удаление")
          .setMessage("Удалить событие \"" + event.getTitle() + "\"?")
          .setPositiveButton("Удалить", (dialog, which) -> {
            if (storageManager.deleteEvent(event.getId())) {
              Toast.makeText(getContext(), "✅ Событие удалено", Toast.LENGTH_SHORT).show();
              updateEventsForDate();
              calendarAdapter.notifyDataSetChanged();
              if (logger != null)
                logger.log("Event deleted: " + event.getTitle());
              updateLockScreenNotification();
              cancelSoundReminder(event);
            }
          }).setNegativeButton("Отмена", null).show();
    }
  }

  private void showEventDetailsDialog(CalendarEvent event) {
    String details = "📅 Дата: " + event.getDisplayDate() + "\n" + "⏰ Время: "
        + event.getDisplayTime() + "\n" + "📝 Заголовок: " + event.getTitle() + "\n"
        + "📄 Описание: " + (event.getDescription().isEmpty() ? "—" : event.getDescription()) + "\n"
        + "🔊 Звуковое напоминание: " + (event.isHasSoundReminder() ? "Включено" : "Выключено")
        + "\n" + "👁️ Визуальное напоминание: "
        + (event.isHasVisualReminder() ? "Включено" : "Выключено");

    if (event.isHasSoundReminder()) {
      details += "\n🔊 Мелодия: "
          + (event.getSoundReminderSound() != null ? event.getSoundReminderSound()
              : "По умолчанию");
      SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());
      details += "\n⏰ Звук в: " + sdf.format(new Date(event.getSoundReminderTime()));
    }

    new AlertDialog.Builder(getContext()).setTitle("📋 Детали события").setMessage(details)
        .setPositiveButton("✏️ Редактировать", (dialog, which) -> {
          showEditEventDialog(event);
        }).setNeutralButton("🗑️ Удалить", (dialog, which) -> {
          new AlertDialog.Builder(getContext()).setTitle("Удаление")
              .setMessage("Удалить событие \"" + event.getTitle() + "\"?")
              .setPositiveButton("Удалить", (d, w) -> {
                if (storageManager.deleteEvent(event.getId())) {
                  Toast.makeText(getContext(), "✅ Событие удалено", Toast.LENGTH_SHORT).show();
                  updateEventsForDate();
                  calendarAdapter.notifyDataSetChanged();
                  if (logger != null)
                    logger.log("Event deleted: " + event.getTitle());
                  updateLockScreenNotification();
                  cancelSoundReminder(event);
                }
              }).setNegativeButton("Отмена", null).show();
        }).setNegativeButton("Закрыть", null).show();
  }

  private void showEditEventDialog(CalendarEvent event) {
    View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_event, null);

    final EditText titleInput = dialogView.findViewById(R.id.eventTitleInput);
    final EditText hourInput = dialogView.findViewById(R.id.eventHourInput);
    final EditText minuteInput = dialogView.findViewById(R.id.eventMinuteInput);
    final EditText descriptionInput = dialogView.findViewById(R.id.eventDescriptionInput);

    final CheckBox soundReminderCheckBox = dialogView.findViewById(R.id.soundReminderCheckBox);
    final View soundReminderOptions = dialogView.findViewById(R.id.soundReminderOptions);
    final EditText soundReminderTimeInput = dialogView.findViewById(R.id.soundReminderTimeInput);
    final Spinner soundReminderSpinner = dialogView.findViewById(R.id.soundReminderSpinner);

    final CheckBox visualReminderCheckBox = dialogView.findViewById(R.id.visualReminderCheckBox);

    // Ограничения для часов (0-23)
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
            hourInput.setSelection(2);
          }
        } catch (NumberFormatException e) {
          s.clear();
        }
      }
    });

    // Ограничения для минут (0-59)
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
            minuteInput.setSelection(2);
          }
        } catch (NumberFormatException e) {
          s.clear();
        }
      }
    });

    // Ограничения для минут звукового напоминания (1-60)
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
            soundReminderTimeInput.setSelection(1);
          } else if (value > 60) {
            isUpdating = true;
            s.replace(0, s.length(), "60");
            isUpdating = false;
            soundReminderTimeInput.setSelection(2);
          }
        } catch (NumberFormatException e) {
          s.clear();
        }
      }
    });

    soundReminderCheckBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
      soundReminderOptions.setVisibility(isChecked ? View.VISIBLE : View.GONE);
    });

    String[] sounds = { "По умолчанию", "Мелодия 1", "Мелодия 2", "Мелодия 3", "Без звука" };
    android.widget.ArrayAdapter<String> soundAdapter = new android.widget.ArrayAdapter<>(
        getContext(), android.R.layout.simple_spinner_item, sounds);
    soundAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    soundReminderSpinner.setAdapter(soundAdapter);

    titleInput.setText(event.getTitle());

    String[] timeParts = event.getTime().split(":");
    if (timeParts.length == 2) {
      hourInput.setText(timeParts[0]);
      minuteInput.setText(timeParts[1]);
    }

    descriptionInput.setText(event.getDescription());
    soundReminderCheckBox.setChecked(event.isHasSoundReminder());
    visualReminderCheckBox.setChecked(event.isHasVisualReminder());

    if (event.getSoundReminderSound() != null) {
      for (int i = 0; i < sounds.length; i++) {
        if (sounds[i].equals(event.getSoundReminderSound())) {
          soundReminderSpinner.setSelection(i);
          break;
        }
      }
    }

    if (event.isHasSoundReminder()) {
      long diff = event.getDate() - event.getSoundReminderTime();
      int minutes = (int) (diff / (60 * 1000));
      if (minutes > 0 && minutes <= 60) {
        soundReminderTimeInput.setText(String.valueOf(minutes));
      } else {
        soundReminderTimeInput.setText("15");
      }
      soundReminderOptions.setVisibility(View.VISIBLE);
    } else {
      soundReminderOptions.setVisibility(View.GONE);
    }

    new AlertDialog.Builder(getContext()).setTitle("Редактировать событие").setView(dialogView)
        .setPositiveButton("Сохранить", (dialog, which) -> {
          String title = titleInput.getText().toString().trim();
          if (title.isEmpty()) {
            Toast.makeText(getContext(), "Введите заголовок", Toast.LENGTH_SHORT).show();
            return;
          }

          String hours = hourInput.getText().toString().trim();
          String minutes = minuteInput.getText().toString().trim();

          if (hours.isEmpty() || minutes.isEmpty()) {
            Toast.makeText(getContext(), "Введите время", Toast.LENGTH_SHORT).show();
            return;
          }

          int hour = Integer.parseInt(hours);
          int minute = Integer.parseInt(minutes);

          if (hour > 23)
            hour = 23;
          if (minute > 59)
            minute = 59;

          String time = String.format(Locale.getDefault(), "%02d:%02d", hour, minute);

          event.setTitle(title);
          event.setTime(time);
          event.setDescription(descriptionInput.getText().toString().trim());
          event.setSource("calendar");

          if (soundReminderCheckBox.isChecked()) {
            event.setHasSoundReminder(true);
            int minutesReminder;
            try {
              minutesReminder = Integer.parseInt(soundReminderTimeInput.getText().toString());
              if (minutesReminder < 1)
                minutesReminder = 1;
              if (minutesReminder > 60)
                minutesReminder = 60;
            } catch (NumberFormatException e) {
              minutesReminder = 15;
            }

            Calendar eventCal = Calendar.getInstance();
            eventCal.setTimeInMillis(event.getDate());
            eventCal.set(Calendar.HOUR_OF_DAY, hour);
            eventCal.set(Calendar.MINUTE, minute);
            eventCal.set(Calendar.SECOND, 0);
            eventCal.set(Calendar.MILLISECOND, 0);
            long eventTime = eventCal.getTimeInMillis();
            event.setSoundReminderTime(eventTime - (minutesReminder * 60 * 1000));
            event.setSoundReminderSound(soundReminderSpinner.getSelectedItem().toString());
          } else {
            event.setHasSoundReminder(false);
          }

          event.setHasVisualReminder(visualReminderCheckBox.isChecked());

          if (storageManager.saveEvent(event)) {
            Toast.makeText(getContext(), "✅ Событие обновлено", Toast.LENGTH_SHORT).show();
            updateEventsForDate();
            calendarAdapter.notifyDataSetChanged();
            if (logger != null)
              logger.log("Event updated: " + event.getTitle());
            updateLockScreenNotification();

            // Отправляем Broadcast для обновления уведомлений
            sendNotificationUpdateBroadcast();

            cancelSoundReminder(event);
            if (event.isHasSoundReminder()) {
              scheduleSoundReminder(event);
            }
          } else {
            Toast.makeText(getContext(), "❌ Ошибка сохранения", Toast.LENGTH_SHORT).show();
          }
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== ПЛАНИРОВАНИЕ ЗВУКОВЫХ НАПОМИНАНИЙ ====================

  private void scheduleAllSoundReminders() {
    long today = getStartOfDay(System.currentTimeMillis());
    List<CalendarEvent> allEvents = storageManager.loadEvents();

    int scheduled = 0;
    for (CalendarEvent event : allEvents) {
      if (event.isHasSoundReminder() && event.getDate() >= today) {
        scheduleSoundReminder(event);
        scheduled++;
      }
    }

    if (logger != null)
      logger.log("Scheduled " + scheduled + " sound reminders");
  }

  private void scheduleSoundReminder(CalendarEvent event) {
    if (!event.isHasSoundReminder()) {
      if (logger != null)
        logger.log("Sound reminder disabled for: " + event.getTitle());
      return;
    }

    long reminderTime = event.getSoundReminderTime();
    long currentTime = System.currentTimeMillis();

    if (reminderTime <= currentTime) {
      if (logger != null)
        logger.log("Sound reminder time already passed for: " + event.getTitle());
      return;
    }

    try {
      android.app.AlarmManager alarmManager = (android.app.AlarmManager) getContext()
          .getSystemService(Context.ALARM_SERVICE);
      Intent intent = new Intent(getContext(), CalendarReminderReceiver.class);
      intent.putExtra("event_title", event.getTitle());
      intent.putExtra("event_description", event.getDescription());
      intent.putExtra("event_time", event.getDisplayTime());
      intent.putExtra("event_id", event.getId());
      intent.putExtra("reminder_sound", event.getSoundReminderSound());
      intent.putExtra("has_sound_reminder", true);
      intent.putExtra("source", event.getSource()); // ДОБАВИТЬ

      PendingIntent pendingIntent = PendingIntent.getBroadcast(getContext(),
          event.getId().hashCode(), intent,
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

      if (alarmManager != null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          alarmManager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, reminderTime,
              pendingIntent);
        } else {
          alarmManager.setExact(android.app.AlarmManager.RTC_WAKEUP, reminderTime, pendingIntent);
        }
        if (logger != null)
          logger.log(
              "Sound reminder scheduled for: " + new Date(reminderTime) + " - " + event.getTitle());
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Failed to schedule sound reminder for: " + event.getTitle(), e);
    }
  }

  private void cancelSoundReminder(CalendarEvent event) {
    try {
      android.app.AlarmManager alarmManager = (android.app.AlarmManager) getContext()
          .getSystemService(Context.ALARM_SERVICE);
      Intent intent = new Intent(getContext(), CalendarReminderReceiver.class);
      PendingIntent pendingIntent = PendingIntent.getBroadcast(getContext(),
          event.getId().hashCode(), intent,
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

      if (alarmManager != null && pendingIntent != null) {
        alarmManager.cancel(pendingIntent);
        if (logger != null)
          logger.log("Sound reminder cancelled for: " + event.getTitle());
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Failed to cancel sound reminder for: " + event.getTitle(), e);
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

  // ==================== СОЗДАНИЕ КАНАЛОВ УВЕДОМЛЕНИЙ ====================

  private void createNotificationChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      NotificationManager manager = (NotificationManager) getContext()
          .getSystemService(Context.NOTIFICATION_SERVICE);
      if (manager == null)
        return;

      // Удаляем старые каналы, чтобы пересоздать с новыми настройками
      try {
        manager.deleteNotificationChannel("calendar_reminder_channel");
        manager.deleteNotificationChannel("visual_reminder_channel");
      } catch (Exception e) {
        // Игнорируем, если каналов нет
      }

      // КАНАЛ ДЛЯ ЗВУКОВЫХ НАПОМИНАНИЙ (СО ЗВУКОМ)
      NotificationChannel soundChannel = new NotificationChannel(SOUND_CHANNEL_ID,
          SOUND_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
      soundChannel.setDescription("Звуковые напоминания о событиях календаря");
      soundChannel.enableVibration(true);
      soundChannel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null);
      soundChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
      manager.createNotificationChannel(soundChannel);

      // КАНАЛ ДЛЯ ВИЗУАЛЬНЫХ НАПОМИНАНИЙ (БЕЗ ЗВУКА) - ВЫСОКИЙ ПРИОРИТЕТ
      NotificationChannel visualChannel = new NotificationChannel(VISUAL_CHANNEL_ID,
          VISUAL_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH // ВЫСОКИЙ ПРИОРИТЕТ
      );
      visualChannel.setDescription("Визуальные напоминания на экране блокировки");
      visualChannel.enableVibration(false);
      visualChannel.setSound(null, null);
      visualChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
      manager.createNotificationChannel(visualChannel);

      if (logger != null)
        logger.log("Notification channels created: SOUND=" + SOUND_CHANNEL_ID + ", VISUAL="
            + VISUAL_CHANNEL_ID);
    }
  }

  // ==================== ВИЗУАЛЬНОЕ НАПОМИНАНИЕ (ЭКРАН БЛОКИРОВКИ - БЕЗ ЗВУКА) ====================

  private void updateLockScreenNotification() {
    if (getContext() != null) {
      NotificationHelper.updateLockScreenNotification(getContext());
    }
  }

  private long getEventTimestamp(CalendarEvent event) {
    try {
      Calendar cal = Calendar.getInstance();
      cal.setTimeInMillis(event.getDate());
      String[] timeParts = event.getTime().split(":");
      if (timeParts.length == 2) {
        cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(timeParts[0]));
        cal.set(Calendar.MINUTE, Integer.parseInt(timeParts[1]));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
      }
      return cal.getTimeInMillis();
    } catch (Exception e) {
      return event.getDate();
    }
  }

  @Override
  public void onResume() {
    super.onResume();
    // Синхронизируем события из дневника
    syncDiaryEvents();
    updateEventsForDate();
    updateLockScreenNotification();
  }

  private void syncDiaryEvents() {
    try {
      DiaryStorageManager diaryManager = new DiaryStorageManager(requireContext());
      List<DiaryEvent> diaryEvents = diaryManager.getAllActiveEvents();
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
        storageManager.saveEvent(calendarEvent);
      }
      diaryManager.close();
      if (logger != null)
        logger.log("Synced diary events to calendar");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error syncing diary events", e);
    }
  }

  @Override
  public void onPause() {
    super.onPause();
    updateLockScreenNotification();
  }

  private void sendNotificationUpdateBroadcast() {
    try {
      // Просто обновляем уведомление напрямую
      if (getContext() != null) {
        NotificationHelper.updateLockScreenNotification(getContext());
      }
      if (logger != null)
        logger.log("Lock screen notification updated");
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error updating lock screen notification", e);
    }
  }
}