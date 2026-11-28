package com.my.rnbarsic;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import android.widget.Toast;
import java.io.File;

public class WeekView extends LinearLayout {

  private Context context;
  private Calendar calendar;
  private DiaryStorageManager storageManager;
  private ParserLogger logger;

  private TextView weekInfoText;
  private LinearLayout daysContainer;
  private LinearLayout eventsContainer;
  private LinearLayout notesContainer;
  private ScrollView scrollView;

  private OnDayClickListener dayClickListener;
  private OnNoteClickListener noteClickListener;
  private OnNoteItemClickListener noteItemClickListener;

  private static final String[] MONTHS_NOMINATIVE = { "Январь", "Февраль", "Март", "Апрель", "Май",
      "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь" };

  public interface OnDayClickListener {
    void onDayClick(int year, int month, int day);
  }

  public interface OnNoteClickListener {
    void onNoteClick();
  }

  public interface OnNoteItemClickListener {
    void onNoteItemClick(String noteFile);
  }

  public WeekView(Context context, Calendar calendar, DiaryStorageManager storageManager,
      ParserLogger logger) {
    super(context);
    this.context = context;
    this.calendar = (Calendar) calendar.clone();
    this.storageManager = storageManager;
    this.logger = logger;

    try {
      setOrientation(VERTICAL);
      setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT));

      initViews();
      updateWeekView();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("WeekView constructor error", e);
      TextView errorText = new TextView(context);
      errorText.setText("❌ Ошибка загрузки недели");
      errorText.setTextColor(context.getColor(android.R.color.white));
      errorText.setGravity(Gravity.CENTER);
      addView(errorText);
    }
  }

  private void initViews() {
    try {
      scrollView = new ScrollView(context);
      scrollView.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
      scrollView.setFillViewport(true);
      scrollView.setVerticalScrollBarEnabled(true);
      addView(scrollView);

      LinearLayout contentLayout = new LinearLayout(context);
      contentLayout.setOrientation(VERTICAL);
      contentLayout.setPadding(16, 16, 16, 16);
      contentLayout.setLayoutParams(
          new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
      scrollView.addView(contentLayout);

      LinearLayout headerLayout = new LinearLayout(context);
      headerLayout.setOrientation(HORIZONTAL);
      headerLayout.setGravity(Gravity.CENTER);
      headerLayout.setPadding(0, 0, 0, 16);
      headerLayout.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

      Button prevButton = new Button(context);
      prevButton.setText("◀");
      prevButton.setTextColor(context.getColor(android.R.color.white));
      prevButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
      prevButton.setOnClickListener(v -> {
        calendar.add(Calendar.WEEK_OF_YEAR, -1);
        updateWeekView();
      });

      weekInfoText = new TextView(context);
      weekInfoText.setTextColor(context.getColor(android.R.color.white));
      weekInfoText.setTextSize(18);
      weekInfoText.setGravity(Gravity.CENTER);
      weekInfoText.setLayoutParams(
          new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

      Button nextButton = new Button(context);
      nextButton.setText("▶");
      nextButton.setTextColor(context.getColor(android.R.color.white));
      nextButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
      nextButton.setOnClickListener(v -> {
        calendar.add(Calendar.WEEK_OF_YEAR, 1);
        updateWeekView();
      });

      headerLayout.addView(prevButton);
      headerLayout.addView(weekInfoText);
      headerLayout.addView(nextButton);
      contentLayout.addView(headerLayout);

      daysContainer = new LinearLayout(context);
      daysContainer.setOrientation(HORIZONTAL);
      daysContainer.setWeightSum(7);
      daysContainer.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
      contentLayout.addView(daysContainer);

      View divider = new View(context);
      divider.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, 1));
      divider.setBackgroundColor(context.getColor(android.R.color.darker_gray));
      contentLayout.addView(divider);

      eventsContainer = new LinearLayout(context);
      eventsContainer.setOrientation(VERTICAL);
      eventsContainer.setPadding(0, 12, 0, 12);
      eventsContainer.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
      contentLayout.addView(eventsContainer);

      notesContainer = new LinearLayout(context);
      notesContainer.setOrientation(VERTICAL);
      notesContainer.setPadding(0, 12, 0, 0);
      notesContainer.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
      contentLayout.addView(notesContainer);

    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error in initViews", e);
    }
  }

  private void updateWeekView() {
    try {
      int month = calendar.get(Calendar.MONTH);
      int year = calendar.get(Calendar.YEAR);
      int weekNumber = calendar.get(Calendar.WEEK_OF_YEAR);
      weekInfoText.setText(MONTHS_NOMINATIVE[month] + ", неделя " + weekNumber);

      if (logger != null)
        logger.log("WeekView updated: " + MONTHS_NOMINATIVE[month] + ", неделя " + weekNumber);

      updateDays();
      updateEvents();
      updateNotes();

      if (scrollView != null) {
        scrollView.post(() -> scrollView.scrollTo(0, 0));
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error in updateWeekView", e);
    }
  }

  private void updateDays() {
    try {
      daysContainer.removeAllViews();

      Calendar cal = (Calendar) calendar.clone();
      cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);

      String[] dayNames = { "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс" };
      Calendar today = Calendar.getInstance();

      final int currentYear = cal.get(Calendar.YEAR);
      final int currentMonth = cal.get(Calendar.MONTH);

      for (int i = 0; i < 7; i++) {
        final int dayNumber = cal.get(Calendar.DAY_OF_MONTH);
        final int month = cal.get(Calendar.MONTH);
        final int year = cal.get(Calendar.YEAR);

        LinearLayout dayItem = new LinearLayout(context);
        dayItem.setOrientation(VERTICAL);
        dayItem.setGravity(Gravity.CENTER);
        dayItem.setPadding(4, 8, 4, 8);

        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setCornerRadius(8);
        drawable.setColor(context.getColor(android.R.color.darker_gray));

        if (dayNumber == today.get(Calendar.DAY_OF_MONTH) && month == today.get(Calendar.MONTH)
            && year == today.get(Calendar.YEAR)) {
          drawable.setStroke(2, context.getColor(android.R.color.holo_blue_light));
        }
        dayItem.setBackground(drawable);
        dayItem.setClickable(true);
        dayItem.setFocusable(true);

        TextView dayNameText = new TextView(context);
        dayNameText.setText(dayNames[i] + " " + dayNumber);
        dayNameText.setTextColor(context.getColor(android.R.color.white));
        dayNameText.setTextSize(12);
        dayNameText.setGravity(Gravity.CENTER);
        dayItem.addView(dayNameText);

        long dayStart = getStartOfDay(cal.getTimeInMillis());
        int eventCount = 0;
        int importantCount = 0;
        try {
          if (storageManager != null) {
            eventCount = storageManager.getEventCountForDate(dayStart);
            importantCount = storageManager.getImportantCountForDate(dayStart);
          }
        } catch (Exception e) {
          if (logger != null)
            logger.logError("Error getting day counts", e);
        }

        if (eventCount > 0) {
          TextView countText = new TextView(context);
          countText.setText("📌" + eventCount + (importantCount > 0 ? " ⭐" + importantCount : ""));
          countText.setTextColor(context.getColor(android.R.color.holo_green_light));
          countText.setTextSize(10);
          countText.setGravity(Gravity.CENTER);
          dayItem.addView(countText);
        }

        LayoutParams params = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        params.setMargins(2, 0, 2, 0);
        dayItem.setLayoutParams(params);

        final int selectedYear = year;
        final int selectedMonth = month;
        final int selectedDay = dayNumber;
        dayItem.setOnClickListener(v -> {
          if (dayClickListener != null) {
            dayClickListener.onDayClick(selectedYear, selectedMonth, selectedDay);
          }
        });

        daysContainer.addView(dayItem);
        cal.add(Calendar.DAY_OF_MONTH, 1);
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error in updateDays", e);
    }
  }

  private void updateEvents() {
    try {
      eventsContainer.removeAllViews();

      Calendar cal = (Calendar) calendar.clone();
      cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);

      boolean hasEvents = false;
      SimpleDateFormat sdf = new SimpleDateFormat("dd.MM", Locale.getDefault());

      for (int i = 0; i < 7; i++) {
        long dayStart = getStartOfDay(cal.getTimeInMillis());
        List<DiaryEvent> events = null;
        try {
          if (storageManager != null) {
            events = storageManager.getEventsForDate(dayStart);
          }
        } catch (Exception e) {
          if (logger != null)
            logger.logError("Error loading events", e);
        }

        if (events != null && !events.isEmpty()) {
          hasEvents = true;
          TextView dayHeader = new TextView(context);
          dayHeader.setText("📅 " + sdf.format(cal.getTime()));
          dayHeader.setTextColor(context.getColor(android.R.color.holo_blue_light));
          dayHeader.setTextSize(14);
          dayHeader.setPadding(0, 8, 0, 4);
          eventsContainer.addView(dayHeader);

          for (DiaryEvent event : events) {
            LinearLayout eventItem = createEventItem(event);
            eventsContainer.addView(eventItem);
          }
        }

        cal.add(Calendar.DAY_OF_MONTH, 1);
      }

      if (!hasEvents) {
        TextView emptyText = new TextView(context);
        emptyText.setText("📭 Нет событий на этой неделе");
        emptyText.setTextColor(context.getColor(android.R.color.darker_gray));
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(16, 16, 16, 16);
        eventsContainer.addView(emptyText);
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error in updateEvents", e);
    }
  }

  private LinearLayout createEventItem(DiaryEvent event) {
    LinearLayout eventItem = new LinearLayout(context);
    eventItem.setOrientation(HORIZONTAL);
    eventItem.setPadding(12, 6, 12, 6);
    eventItem.setGravity(Gravity.CENTER_VERTICAL);

    android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
    drawable.setCornerRadius(8);
    drawable.setColor(context.getColor(android.R.color.darker_gray));
    eventItem.setBackground(drawable);

    // Заголовок события
    TextView titleText = new TextView(context);
    String eventText = event.getDisplayTime() + " - " + event.getTitle();
    titleText.setText(eventText);
    titleText.setTextColor(context.getColor(android.R.color.white));
    titleText.setTextSize(13);
    titleText.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    eventItem.addView(titleText);

    // Иконки оповещений и важности
    LinearLayout iconsContainer = new LinearLayout(context);
    iconsContainer.setOrientation(HORIZONTAL);

    if (event.isImportant()) {
      TextView importantIcon = new TextView(context);
      importantIcon.setText("⭐");
      importantIcon.setTextSize(12);
      iconsContainer.addView(importantIcon);
    }

    if (event.isHasSoundReminder()) {
      TextView soundIcon = new TextView(context);
      soundIcon.setText("🔊");
      soundIcon.setTextSize(12);
      iconsContainer.addView(soundIcon);
    }

    if (event.isHasVisualReminder()) {
      TextView visualIcon = new TextView(context);
      visualIcon.setText("👁️");
      visualIcon.setTextSize(12);
      iconsContainer.addView(visualIcon);
    }

    if (iconsContainer.getChildCount() > 0) {
      eventItem.addView(iconsContainer);
    }

    return eventItem;
  }

  private void updateNotes() {
    try {
      notesContainer.removeAllViews();

      String noteKey = "week_" + calendar.get(Calendar.YEAR) + "_"
          + calendar.get(Calendar.WEEK_OF_YEAR);
      List<DiaryNote> notes = storageManager != null ? storageManager.getNotes(noteKey) : null;

      if (notes == null || notes.isEmpty()) {
        LinearLayout addNoteItem = createAddNoteItem();
        notesContainer.addView(addNoteItem);
      } else {
        TextView notesHeader = new TextView(context);
        notesHeader.setText("📝 Заметки:");
        notesHeader.setTextColor(context.getColor(android.R.color.holo_blue_light));
        notesHeader.setTextSize(14);
        notesHeader.setPadding(0, 8, 0, 4);
        notesContainer.addView(notesHeader);

        for (DiaryNote note : notes) {
          LinearLayout noteItem = createNoteItem(note);
          notesContainer.addView(noteItem);
        }
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error updating notes", e);
    }
  }

  private LinearLayout createAddNoteItem() {
    LinearLayout item = new LinearLayout(context);
    item.setOrientation(HORIZONTAL);
    item.setPadding(12, 10, 12, 10);
    item.setGravity(Gravity.CENTER_VERTICAL);

    android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
    drawable.setCornerRadius(8);
    drawable.setColor(context.getColor(android.R.color.darker_gray));
    drawable.setStroke(1, context.getColor(android.R.color.holo_blue_dark));
    item.setBackground(drawable);
    item.setClickable(true);
    item.setFocusable(true);

    TextView titleText = new TextView(context);
    titleText.setText("➕ Добавить заметку");
    titleText.setTextColor(context.getColor(android.R.color.white));
    titleText.setTextSize(14);
    titleText.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    item.addView(titleText);

    item.setOnClickListener(v -> {
      if (noteClickListener != null) {
        noteClickListener.onNoteClick();
      }
    });

    return item;
  }

  private LinearLayout createNoteItem(DiaryNote note) {
    LinearLayout item = new LinearLayout(context);
    item.setOrientation(HORIZONTAL);
    item.setPadding(12, 10, 12, 10);
    item.setGravity(Gravity.CENTER_VERTICAL);

    android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
    drawable.setCornerRadius(8);
    drawable.setColor(context.getColor(android.R.color.darker_gray));
    item.setBackground(drawable);
    item.setClickable(true);
    item.setFocusable(true);
    
    // В createNoteItem добавляем кнопку переименования:
    TextView renameButton = new TextView(context);
    renameButton.setText("✏️");
    renameButton.setTextColor(context.getColor(android.R.color.holo_blue_light));
    renameButton.setTextSize(16);
    renameButton.setPadding(8, 0, 8, 0);
    renameButton.setClickable(true);
    renameButton.setFocusable(true);
    renameButton.setOnClickListener(v -> {
      showRenameNoteDialog(note);
    });
    item.addView(renameButton);
    
    // Кнопка удаления заметки
    TextView deleteButton = new TextView(context);
    deleteButton.setText("🗑️");
    deleteButton.setTextColor(context.getColor(android.R.color.holo_red_dark));
    deleteButton.setTextSize(16);
    deleteButton.setPadding(8, 0, 8, 0);
    deleteButton.setClickable(true);
    deleteButton.setFocusable(true);
    deleteButton.setOnClickListener(v -> {
      new androidx.appcompat.app.AlertDialog.Builder(context).setTitle("Удаление заметки")
          .setMessage("Удалить заметку \"" + note.getTitle() + "\"?")
          .setPositiveButton("Удалить", (dialog, which) -> {
            if (storageManager != null && storageManager.deleteNote(note.getFileName())) {
              // Удаляем физический файл
              File notesDir = new File(context.getFilesDir(), "diary_notes");
              File noteFile = new File(notesDir, note.getFileName());
              if (noteFile.exists()) {
                noteFile.delete();
              }
              Toast.makeText(context, "✅ Заметка удалена", Toast.LENGTH_SHORT).show();
              updateNotes();
            }
          }).setNegativeButton("Отмена", null).show();
    });
    item.addView(deleteButton);

    LinearLayout textContainer = new LinearLayout(context);
    textContainer.setOrientation(VERTICAL);
    textContainer.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

    TextView titleText = new TextView(context);
    titleText.setText("📝 " + note.getTitle());
    titleText.setTextColor(context.getColor(android.R.color.white));
    titleText.setTextSize(14);
    textContainer.addView(titleText);

    String content = note.getContent();
    if (content != null && !content.isEmpty()) {
      TextView contentText = new TextView(context);
      contentText.setText(content.length() > 50 ? content.substring(0, 50) + "..." : content);
      contentText.setTextColor(context.getColor(android.R.color.darker_gray));
      contentText.setTextSize(12);
      textContainer.addView(contentText);
    }

    item.addView(textContainer);

    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd.MM.yyyy",
        java.util.Locale.getDefault());
    TextView dateText = new TextView(context);
    dateText.setText(sdf.format(new java.util.Date(note.getCreatedAt())));
    dateText.setTextColor(context.getColor(android.R.color.darker_gray));
    dateText.setTextSize(11);
    item.addView(dateText);

    final String noteFile = note.getFileName();
    item.setOnClickListener(v -> {
      if (noteItemClickListener != null) {
        noteItemClickListener.onNoteItemClick(noteFile);
      }
    });

    return item;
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

  private void showRenameNoteDialog(DiaryNote note) {
    android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(context);
    builder.setTitle("Переименовать заметку");

    final android.widget.EditText input = new android.widget.EditText(context);
    input.setText(note.getTitle());
    input.setSelection(0, note.getTitle().length());
    input.setTextColor(context.getColor(android.R.color.white));
    input.setHintTextColor(context.getColor(android.R.color.darker_gray));
    input.setHint("Введите новое название");

    builder.setView(input);
    builder.setPositiveButton("Переименовать", (dialog, which) -> {
      String newTitle = input.getText().toString().trim();
      if (!newTitle.isEmpty()) {
        note.setTitle(newTitle);
        if (storageManager != null) {
          storageManager.saveNote(note);
          updateNotes();
          Toast.makeText(context, "✅ Заметка переименована", Toast.LENGTH_SHORT).show();
        }
      } else {
        Toast.makeText(context, "Название не может быть пустым", Toast.LENGTH_SHORT).show();
      }
    });
    builder.setNegativeButton("Отмена", null);
    builder.show();
  }

  public void setOnDayClickListener(OnDayClickListener listener) {
    this.dayClickListener = listener;
  }

  public void setOnNoteClickListener(OnNoteClickListener listener) {
    this.noteClickListener = listener;
  }

  public void setOnNoteItemClickListener(OnNoteItemClickListener listener) {
    this.noteItemClickListener = listener;
  }
  
}