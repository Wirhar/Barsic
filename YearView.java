package com.my.rnbarsic;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;
import android.widget.Toast;
import java.io.File;

public class YearView extends LinearLayout {

  private Context context;
  private Calendar calendar;
  private DiaryStorageManager storageManager;
  private ParserLogger logger;

  private TextView yearText;
  private GridLayout monthGrid;
  private LinearLayout notesContainer;
  private ScrollView scrollView;

  private OnMonthClickListener monthClickListener;
  private OnNoteClickListener noteClickListener;
  private OnNoteItemClickListener noteItemClickListener;

  public interface OnMonthClickListener {
    void onMonthClick(int year, int month);
  }

  public interface OnNoteClickListener {
    void onNoteClick();
  }

  public interface OnNoteItemClickListener {
    void onNoteItemClick(String noteFile);
  }

  public YearView(Context context, Calendar calendar, DiaryStorageManager storageManager,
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
      updateYearView();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("YearView constructor error", e);
      TextView errorText = new TextView(context);
      errorText.setText("❌ Ошибка загрузки года");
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
      headerLayout.setPadding(0, 0, 0, 20);
      headerLayout.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

      Button prevButton = new Button(context);
      prevButton.setText("◀");
      prevButton.setTextColor(context.getColor(android.R.color.white));
      prevButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
      prevButton.setOnClickListener(v -> {
        calendar.add(Calendar.YEAR, -1);
        updateYearView();
      });

      yearText = new TextView(context);
      yearText.setTextColor(context.getColor(android.R.color.white));
      yearText.setTextSize(20);
      yearText.setGravity(Gravity.CENTER);
      yearText.setLayoutParams(
          new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

      Button nextButton = new Button(context);
      nextButton.setText("▶");
      nextButton.setTextColor(context.getColor(android.R.color.white));
      nextButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
      nextButton.setOnClickListener(v -> {
        calendar.add(Calendar.YEAR, 1);
        updateYearView();
      });

      // Кнопка бекапа (меню)
      Button backupButton = new Button(context);
      backupButton.setText("☰");
      backupButton.setTextColor(context.getColor(android.R.color.white));
      backupButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
      backupButton.setOnClickListener(v -> {
        showBackupMenu();
      });

      headerLayout.addView(prevButton);
      headerLayout.addView(yearText);
      headerLayout.addView(nextButton);
      contentLayout.addView(headerLayout);

      monthGrid = new GridLayout(context);
      monthGrid.setColumnCount(3);
      monthGrid.setRowCount(4);
      monthGrid.setLayoutParams(
          new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
      contentLayout.addView(monthGrid);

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

  private void updateYearView() {
    try {
      int year = calendar.get(Calendar.YEAR);
      yearText.setText(String.valueOf(year));

      if (logger != null)
        logger.log("YearView updated: " + year);

      monthGrid.removeAllViews();

      String[] shortMonths = { "Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт",
          "Ноя", "Дек" };

      for (int month = 0; month < 12; month++) {
        LinearLayout monthCard = createMonthCard(year, month, shortMonths[month]);
        monthGrid.addView(monthCard);
      }

      updateNotes();

      if (scrollView != null) {
        scrollView.post(() -> scrollView.scrollTo(0, 0));
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error in updateYearView", e);
    }
  }

  private LinearLayout createMonthCard(int year, int month, String monthName) {
    LinearLayout card = new LinearLayout(context);
    card.setOrientation(VERTICAL);
    card.setGravity(Gravity.CENTER);
    card.setPadding(12, 16, 12, 16);

    android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
    drawable.setColor(context.getColor(android.R.color.darker_gray));
    drawable.setCornerRadius(12);
    drawable.setStroke(1, context.getColor(android.R.color.holo_blue_dark));
    card.setBackground(drawable);
    card.setClickable(true);
    card.setFocusable(true);

    int eventCount = 0;
    int importantCount = 0;
    try {
      if (storageManager != null) {
        eventCount = storageManager.getEventCountForMonth(year, month);
        importantCount = storageManager.getImportantCountForMonth(year, month);
      }
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error getting month counts", e);
    }

    TextView monthText = new TextView(context);
    monthText.setText(monthName);
    monthText.setTextColor(context.getColor(android.R.color.white));
    monthText.setTextSize(16);
    monthText.setGravity(Gravity.CENTER);
    card.addView(monthText);

    TextView countText = new TextView(context);
    countText.setText("📌 " + eventCount);
    countText.setTextColor(context.getColor(android.R.color.white));
    countText.setTextSize(12);
    countText.setGravity(Gravity.CENTER);
    card.addView(countText);

    TextView importantText = new TextView(context);
    importantText.setText("⭐ " + importantCount);
    importantText.setTextColor(context.getColor(android.R.color.holo_orange_light));
    importantText.setTextSize(12);
    importantText.setGravity(Gravity.CENTER);
    card.addView(importantText);

    GridLayout.LayoutParams params = new GridLayout.LayoutParams();
    params.width = 0;
    params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
    params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
    params.setMargins(4, 4, 4, 4);
    card.setLayoutParams(params);

    final int selectedYear = year;
    final int selectedMonth = month;
    card.setOnClickListener(v -> {
      if (monthClickListener != null) {
        monthClickListener.onMonthClick(selectedYear, selectedMonth);
      }
    });

    return card;
  }

  private void updateNotes() {
    try {
      notesContainer.removeAllViews();

      String noteKey = "year_" + calendar.get(Calendar.YEAR);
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

  public void setOnMonthClickListener(OnMonthClickListener listener) {
    this.monthClickListener = listener;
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

  // В YearView добавляем метод:
  private void showBackupMenu() {
    PopupMenu popup = new PopupMenu(context, yearText);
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
  }

  private void performBackup() {
    if (storageManager != null) {
      boolean success = storageManager.createBackup();
      if (success) {
        Toast.makeText(context, "✅ Бекап создан", Toast.LENGTH_LONG).show();
      } else {
        Toast.makeText(context, "❌ Ошибка создания бекапа", Toast.LENGTH_LONG).show();
      }
    }
  }

  private void performRestore() {
    if (storageManager == null)
      return;
    String backupFile = storageManager.getLatestBackup();
    if (backupFile == null) {
      Toast.makeText(context, "❌ Бекапы не найдены", Toast.LENGTH_LONG).show();
      return;
    }
    new AlertDialog.Builder(context).setTitle("Восстановление")
        .setMessage("Восстановить из бекапа? Текущие данные будут заменены.")
        .setPositiveButton("Восстановить", (dialog, which) -> {
          boolean success = storageManager.restoreFromBackup(backupFile);
          if (success) {
            Toast.makeText(context, "✅ Бекап восстановлен", Toast.LENGTH_LONG).show();
            updateNotes();
            // Обновляем также календарь
            if (context instanceof Activity) {
              ((Activity) context)
                  .sendBroadcast(new Intent("com.my.rnbarsic.UPDATE_NOTIFICATIONS"));
            }
          } else {
            Toast.makeText(context, "❌ Ошибка восстановления", Toast.LENGTH_LONG).show();
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void confirmClearAll() {
    new AlertDialog.Builder(context).setTitle("Очистка данных")
        .setMessage("Удалить все события и заметки? Данные будут потеряны безвозвратно.")
        .setPositiveButton("Удалить всё", (dialog, which) -> {
          if (storageManager != null) {
            storageManager.clearAllEvents();
            storageManager.clearAllNotes();
            updateNotes();
            Toast.makeText(context, "🗑️ Все данные удалены", Toast.LENGTH_LONG).show();
          }
        }).setNegativeButton("Отмена", null).show();
  }

}