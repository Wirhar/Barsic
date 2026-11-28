package com.my.rnbarsic;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import android.widget.Toast;
import java.io.File;

public class MonthView extends LinearLayout {

  private Context context;
  private Calendar calendar;
  private DiaryStorageManager storageManager;
  private ParserLogger logger;

  private TextView monthYearText;
  private GridLayout dayGrid;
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

  public MonthView(Context context, Calendar calendar, DiaryStorageManager storageManager,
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
      updateMonthView();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("MonthView constructor error", e);
      TextView errorText = new TextView(context);
      errorText.setText("❌ Ошибка загрузки месяца");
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

      // Заголовок с навигацией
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
        calendar.add(Calendar.MONTH, -1);
        updateMonthView();
      });

      monthYearText = new TextView(context);
      monthYearText.setTextColor(context.getColor(android.R.color.white));
      monthYearText.setTextSize(20);
      monthYearText.setGravity(Gravity.CENTER);
      monthYearText.setLayoutParams(
          new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

      Button nextButton = new Button(context);
      nextButton.setText("▶");
      nextButton.setTextColor(context.getColor(android.R.color.white));
      nextButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
      nextButton.setOnClickListener(v -> {
        calendar.add(Calendar.MONTH, 1);
        updateMonthView();
      });

      headerLayout.addView(prevButton);
      headerLayout.addView(monthYearText);
      headerLayout.addView(nextButton);
      contentLayout.addView(headerLayout);

      // Сетка дней
      dayGrid = new GridLayout(context);
      dayGrid.setColumnCount(7);
      dayGrid.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
      contentLayout.addView(dayGrid);

      // Заголовки дней недели
      String[] dayNames = { "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс" };
      for (String name : dayNames) {
        TextView dayName = new TextView(context);
        dayName.setText(name);
        dayName.setTextColor(context.getColor(android.R.color.holo_blue_light));
        dayName.setTextSize(12);
        dayName.setGravity(Gravity.CENTER);
        dayName.setPadding(4, 4, 4, 4);

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = 48;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        dayName.setLayoutParams(params);
        dayGrid.addView(dayName);
      }

      // Контейнер для заметок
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

  private void updateMonthView() {
    try {
      int month = calendar.get(Calendar.MONTH);
      int year = calendar.get(Calendar.YEAR);
      monthYearText.setText(MONTHS_NOMINATIVE[month] + " " + year);

      if (logger != null)
        logger.log("MonthView updated: " + MONTHS_NOMINATIVE[month] + " " + year);

      // Удаляем старые дни, сохраняя заголовки недель (первые 7 элементов)
      int childCount = dayGrid.getChildCount();
      for (int i = childCount - 1; i >= 7; i--) {
        dayGrid.removeViewAt(i);
      }

      Calendar cal = (Calendar) calendar.clone();
      cal.set(Calendar.DAY_OF_MONTH, 1);
      int firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK);

      int offset = firstDayOfWeek - Calendar.MONDAY;
      if (offset < 0)
        offset += 7;

      int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
      int today = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
      int currentMonth = Calendar.getInstance().get(Calendar.MONTH);
      int currentYear = Calendar.getInstance().get(Calendar.YEAR);

      // Базовая высота ячейки
      int baseHeight = 150;
      int extraPerLine = 30;

      // Сначала проходим по всем дням и считаем максимальное количество строк
      int maxLines = 1;
      for (int day = 1; day <= daysInMonth; day++) {
        Calendar dateCal = (Calendar) calendar.clone();
        dateCal.set(Calendar.DAY_OF_MONTH, day);
        long dayStart = getStartOfDay(dateCal.getTimeInMillis());

        int eventCount = 0;
        int importantCount = 0;
        try {
          if (storageManager != null) {
            eventCount = storageManager.getEventCountForDate(dayStart);
            importantCount = storageManager.getImportantCountForDate(dayStart);
          }
        } catch (Exception e) {
          if (logger != null)
            logger.logError("Error getting event counts", e);
        }

        int lines = 1;
        if (eventCount > 0)
          lines++;
        if (importantCount > 0)
          lines++;
        if (lines > maxLines)
          maxLines = lines;
      }

      int cellHeight = baseHeight + (maxLines - 1) * extraPerLine;
      cellHeight = Math.min(cellHeight, 200);
      cellHeight = Math.max(cellHeight, 80);

      if (logger != null)
        logger.log("Cell height: " + cellHeight + ", max lines: " + maxLines);

      // Используем currentYear и currentMonthVal для кликов
      final int selectedYear = currentYear;
      final int selectedMonthVal = currentMonth;

      for (int i = 0; i < offset + daysInMonth; i++) {
        final int dayNumber;
        if (i < offset) {
          dayNumber = 0;
        } else {
          dayNumber = i - offset + 1;
        }

        LinearLayout dayCard = new LinearLayout(context);
        dayCard.setOrientation(VERTICAL);
        dayCard.setGravity(Gravity.CENTER);
        dayCard.setPadding(4, 4, 4, 4);

        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setCornerRadius(8);

        if (dayNumber > 0) {
          drawable.setColor(context.getColor(android.R.color.darker_gray));

          if (dayNumber == today && calendar.get(Calendar.MONTH) == currentMonth
              && calendar.get(Calendar.YEAR) == currentYear) {
            drawable.setStroke(2, context.getColor(android.R.color.holo_blue_light));
          }
          dayCard.setClickable(true);
          dayCard.setFocusable(true);
        } else {
          drawable.setColor(context.getColor(android.R.color.transparent));
          dayCard.setClickable(false);
          dayCard.setFocusable(false);
        }
        dayCard.setBackground(drawable);

        // Цифра дня
        TextView dayText = new TextView(context);
        dayText.setText(dayNumber > 0 ? String.valueOf(dayNumber) : "");
        dayText.setTextColor(
            context.getColor(dayNumber > 0 ? android.R.color.white : android.R.color.transparent));
        dayText.setTextSize(16);
        dayText.setGravity(Gravity.CENTER);
        dayText.setPadding(0, 4, 0, 4);
        dayCard.addView(dayText);

        if (dayNumber > 0) {
          Calendar dateCal = (Calendar) calendar.clone();
          dateCal.set(Calendar.DAY_OF_MONTH, dayNumber);
          long dayStart = getStartOfDay(dateCal.getTimeInMillis());

          int eventCount = 0;
          int importantCount = 0;
          try {
            if (storageManager != null) {
              eventCount = storageManager.getEventCountForDate(dayStart);
              importantCount = storageManager.getImportantCountForDate(dayStart);
            }
          } catch (Exception e) {
            if (logger != null)
              logger.logError("Error getting event counts", e);
          }

          if (eventCount > 0) {
            TextView countText = new TextView(context);
            countText.setText("📌 " + eventCount);
            countText.setTextColor(context.getColor(android.R.color.holo_green_light));
            countText.setTextSize(12);
            countText.setGravity(Gravity.CENTER);
            countText.setPadding(0, 2, 0, 2);
            dayCard.addView(countText);
          }

          if (importantCount > 0) {
            TextView importantText = new TextView(context);
            importantText.setText("⭐ " + importantCount);
            importantText.setTextColor(context.getColor(android.R.color.holo_orange_light));
            importantText.setTextSize(12);
            importantText.setGravity(Gravity.CENTER);
            importantText.setPadding(0, 2, 0, 2);
            dayCard.addView(importantText);
          }

          final int selectedDay = dayNumber;
          dayCard.setOnClickListener(v -> {
            if (dayClickListener != null) {
              dayClickListener.onDayClick(selectedYear, selectedMonthVal, selectedDay);
            }
          });
        }

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = cellHeight;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.setMargins(2, 2, 2, 2);
        dayCard.setLayoutParams(params);
        dayGrid.addView(dayCard);
      }

      updateNotes();

      if (scrollView != null) {
        scrollView.post(() -> scrollView.scrollTo(0, 0));
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error in updateMonthView", e);
    }
  }

  private void updateNotes() {
    try {
      notesContainer.removeAllViews();

      String noteKey = "month_" + calendar.get(Calendar.YEAR) + "_" + calendar.get(Calendar.MONTH);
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

  public void setOnDayClickListener(OnDayClickListener listener) {
    this.dayClickListener = listener;
  }

  public void setOnNoteClickListener(OnNoteClickListener listener) {
    this.noteClickListener = listener;
  }

  public void setOnNoteItemClickListener(OnNoteItemClickListener listener) {
    this.noteItemClickListener = listener;
  }

  private void showRenameNoteDialog(DiaryNote note) {
    AlertDialog.Builder builder = new AlertDialog.Builder(context);
    builder.setTitle("Переименовать заметку");

    final EditText input = new EditText(context);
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

}