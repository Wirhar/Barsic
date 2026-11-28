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
import java.util.ArrayList;
import android.widget.Toast;

public class DayView extends LinearLayout {

    private Context context;
    private Calendar calendar;
    private DiaryStorageManager storageManager;
    private ParserLogger logger;

    private TextView dayInfoText;
    private LinearLayout eventsContainer;
    private Button addEventButton;
    private LinearLayout notesContainer;
    private ScrollView scrollView;

    private OnAddEventListener addEventListener;
    private OnNoteClickListener noteClickListener;
    private OnNoteItemClickListener noteItemClickListener;
    private OnEventEditListener eventEditListener;
    private OnEventDeleteListener eventDeleteListener;
    private OnEventCompleteListener eventCompleteListener;

    public interface OnAddEventListener {
        void onAddEvent();
    }

    public interface OnNoteClickListener {
        void onNoteClick();
    }

    public interface OnNoteItemClickListener {
        void onNoteItemClick(String noteFile);
    }

    public interface OnEventEditListener {
        void onEventEdit(DiaryEvent event);
    }

    public interface OnEventDeleteListener {
        void onEventDelete(DiaryEvent event);
    }

    public interface OnEventCompleteListener {
        void onEventComplete(DiaryEvent event);
    }

    public DayView(Context context, Calendar calendar, DiaryStorageManager storageManager, ParserLogger logger) {
        super(context);
        this.context = context;
        this.calendar = (Calendar) calendar.clone();
        this.storageManager = storageManager;
        this.logger = logger;

        try {
            setOrientation(VERTICAL);
            setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            initViews();
            updateDayView();
        } catch (Exception e) {
            if (logger != null) logger.logError("DayView constructor error", e);
            TextView errorText = new TextView(context);
            errorText.setText("❌ Ошибка загрузки дня");
            errorText.setTextColor(context.getColor(android.R.color.white));
            errorText.setGravity(Gravity.CENTER);
            addView(errorText);
        }
    }

    private void initViews() {
        try {
            scrollView = new ScrollView(context);
            scrollView.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            scrollView.setFillViewport(true);
            scrollView.setVerticalScrollBarEnabled(true);
            addView(scrollView);

            LinearLayout contentLayout = new LinearLayout(context);
            contentLayout.setOrientation(VERTICAL);
            contentLayout.setPadding(16, 16, 16, 16);
            contentLayout.setLayoutParams(new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            scrollView.addView(contentLayout);

            LinearLayout headerLayout = new LinearLayout(context);
            headerLayout.setOrientation(HORIZONTAL);
            headerLayout.setGravity(Gravity.CENTER);
            headerLayout.setPadding(0, 0, 0, 16);
            headerLayout.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

            Button prevButton = new Button(context);
            prevButton.setText("◀");
            prevButton.setTextColor(context.getColor(android.R.color.white));
            prevButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
            prevButton.setOnClickListener(v -> {
                calendar.add(Calendar.DAY_OF_MONTH, -1);
                updateDayView();
            });

            dayInfoText = new TextView(context);
            dayInfoText.setTextColor(context.getColor(android.R.color.white));
            dayInfoText.setTextSize(18);
            dayInfoText.setGravity(Gravity.CENTER);
            dayInfoText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            Button nextButton = new Button(context);
            nextButton.setText("▶");
            nextButton.setTextColor(context.getColor(android.R.color.white));
            nextButton.setBackgroundColor(context.getColor(android.R.color.darker_gray));
            nextButton.setOnClickListener(v -> {
                calendar.add(Calendar.DAY_OF_MONTH, 1);
                updateDayView();
            });

            headerLayout.addView(prevButton);
            headerLayout.addView(dayInfoText);
            headerLayout.addView(nextButton);
            contentLayout.addView(headerLayout);

            eventsContainer = new LinearLayout(context);
            eventsContainer.setOrientation(VERTICAL);
            eventsContainer.setPadding(0, 8, 0, 8);
            eventsContainer.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            contentLayout.addView(eventsContainer);

            addEventButton = new Button(context);
            addEventButton.setText("➕ Создать запись");
            addEventButton.setTextColor(context.getColor(android.R.color.white));
            addEventButton.setBackgroundColor(context.getColor(android.R.color.holo_blue_dark));
            addEventButton.setPadding(16, 12, 16, 12);
            addEventButton.setOnClickListener(v -> {
                if (addEventListener != null) {
                    addEventListener.onAddEvent();
                }
            });
            contentLayout.addView(addEventButton);

            notesContainer = new LinearLayout(context);
            notesContainer.setOrientation(VERTICAL);
            notesContainer.setPadding(0, 12, 0, 0);
            notesContainer.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            contentLayout.addView(notesContainer);

        } catch (Exception e) {
            if (logger != null) logger.logError("Error in initViews", e);
        }
    }

    private void updateDayView() {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("dd MMMM yyyy, EEEE", Locale.getDefault());
            dayInfoText.setText(sdf.format(calendar.getTime()));

            if (logger != null) logger.log("DayView updated: " + sdf.format(calendar.getTime()));

            updateEvents();
            updateNotes();

            if (scrollView != null) {
                scrollView.post(() -> scrollView.scrollTo(0, 0));
            }
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in updateDayView", e);
        }
    }

    private void updateEvents() {
        try {
            eventsContainer.removeAllViews();

            long dayStart = getStartOfDay(calendar.getTimeInMillis());
            List<DiaryEvent> events = null;
            try {
                if (storageManager != null) {
                    events = storageManager.getEventsForDate(dayStart);
                }
            } catch (Exception e) {
                if (logger != null) logger.logError("Error loading events for day", e);
            }

            if (events == null || events.isEmpty()) {
                TextView emptyText = new TextView(context);
                emptyText.setText("📭 Нет записей на этот день");
                emptyText.setTextColor(context.getColor(android.R.color.darker_gray));
                emptyText.setGravity(Gravity.CENTER);
                emptyText.setPadding(16, 32, 16, 32);
                eventsContainer.addView(emptyText);
                return;
            }

            // Разделяем активные и завершённые события
            List<DiaryEvent> activeEvents = new ArrayList<>();
            List<DiaryEvent> completedEvents = new ArrayList<>();

            for (DiaryEvent event : events) {
                if (event.isCompleted()) {
                    completedEvents.add(event);
                } else {
                    activeEvents.add(event);
                }
            }

            // Сначала активные
            for (DiaryEvent event : activeEvents) {
                LinearLayout eventCard = createEventCard(event);
                eventsContainer.addView(eventCard);
            }

            // Потом завершённые с разделителем
            if (!completedEvents.isEmpty()) {
                TextView divider = new TextView(context);
                divider.setText("--- Выполненные ---");
                divider.setTextColor(context.getColor(android.R.color.darker_gray));
                divider.setGravity(Gravity.CENTER);
                divider.setPadding(0, 16, 0, 8);
                eventsContainer.addView(divider);

                for (DiaryEvent event : completedEvents) {
                    LinearLayout eventCard = createEventCard(event);
                    eventsContainer.addView(eventCard);
                }
            }
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in updateEvents", e);
        }
    }

    private LinearLayout createEventCard(DiaryEvent event) {
        LinearLayout eventCard = new LinearLayout(context);
        eventCard.setOrientation(VERTICAL);
        eventCard.setPadding(12, 10, 12, 10);

        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setCornerRadius(8);
        drawable.setColor(context.getColor(android.R.color.darker_gray));

        if (event.isImportant()) {
            drawable.setStroke(2, context.getColor(android.R.color.holo_orange_light));
        }

        if (event.isCompleted()) {
            drawable.setColor(context.getColor(android.R.color.darker_gray));
            drawable.setStroke(1, context.getColor(android.R.color.holo_green_light));
        }
        eventCard.setBackground(drawable);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView timeText = new TextView(context);
        timeText.setText(event.getDisplayTime());
        timeText.setTextColor(context.getColor(android.R.color.holo_blue_light));
        timeText.setTextSize(14);
        timeText.setPadding(0, 0, 12, 0);
        topRow.addView(timeText);

        TextView titleText = new TextView(context);
        String title = event.getTitle();
        if (event.isImportant()) {
            title = "⭐ " + title;
        }
        if (event.isCompleted()) {
            title = "✓ " + title;
            titleText.setTextColor(context.getColor(android.R.color.holo_green_light));
        }
        titleText.setText(title);
        titleText.setTextColor(context.getColor(event.isCompleted() ? android.R.color.holo_green_light : android.R.color.white));
        titleText.setTextSize(15);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        topRow.addView(titleText);

        // Информация о повторении
        if (event.isRepeating() && event.isActive()) {
            String repeatText = "";
            switch (event.getRepeatType()) {
                case "daily": repeatText = "🔄 Д"; break;
                case "weekly": repeatText = "🔁 Н"; break;
                case "monthly": repeatText = "📅 М"; break;
                case "yearly": repeatText = "📆 Г"; break;
                case "workdays": repeatText = "📅 РД"; break;
                case "quarter": repeatText = "📊 Кв"; break;
                case "halfyear": repeatText = "📊 ПГ"; break;
            }
            if (event.getOccurrenceCount() > 0) {
                repeatText += " #" + (event.getOccurrenceCount() + 1);
            }
            TextView repeatInfo = new TextView(context);
            repeatInfo.setText(repeatText);
            repeatInfo.setTextColor(context.getColor(android.R.color.holo_orange_light));
            repeatInfo.setTextSize(12);
            repeatInfo.setPadding(0, 0, 8, 0);
            topRow.addView(repeatInfo);
        }

        // Кнопка выполнения (только для активных событий)
        if (event.isActive()) {
            TextView completeButton = new TextView(context);
            completeButton.setText("✅");
            completeButton.setTextColor(context.getColor(android.R.color.holo_green_light));
            completeButton.setTextSize(18);
            completeButton.setPadding(8, 0, 8, 0);
            completeButton.setClickable(true);
            completeButton.setFocusable(true);
            completeButton.setOnClickListener(v -> {
                if (eventCompleteListener != null) {
                    eventCompleteListener.onEventComplete(event);
                }
            });
            topRow.addView(completeButton);
        }

        // Кнопка редактирования
        TextView editButton = new TextView(context);
        editButton.setText("✏️");
        editButton.setTextColor(context.getColor(android.R.color.holo_blue_light));
        editButton.setTextSize(16);
        editButton.setPadding(8, 0, 8, 0);
        editButton.setClickable(true);
        editButton.setFocusable(true);
        editButton.setOnClickListener(v -> {
            if (eventEditListener != null) {
                eventEditListener.onEventEdit(event);
            }
        });
        topRow.addView(editButton);

        // Кнопка удаления (для всех событий)
        TextView deleteButton = new TextView(context);
        deleteButton.setText("🗑️");
        deleteButton.setTextColor(context.getColor(android.R.color.holo_red_dark));
        deleteButton.setTextSize(16);
        deleteButton.setPadding(8, 0, 0, 0);
        deleteButton.setClickable(true);
        deleteButton.setFocusable(true);
        deleteButton.setOnClickListener(v -> {
            if (eventDeleteListener != null) {
                eventDeleteListener.onEventDelete(event);
            }
        });
        topRow.addView(deleteButton);

        eventCard.addView(topRow);

        // Описание
        if (event.getDescription() != null && !event.getDescription().isEmpty()) {
            TextView descText = new TextView(context);
            descText.setText(event.getDescription());
            descText.setTextColor(context.getColor(android.R.color.darker_gray));
            descText.setTextSize(12);
            descText.setPadding(12, 4, 0, 0);
            eventCard.addView(descText);
        }

        // Иконки
        LinearLayout iconsRow = new LinearLayout(context);
        iconsRow.setOrientation(HORIZONTAL);
        iconsRow.setPadding(12, 4, 0, 0);

        if (event.isHasSoundReminder()) {
            TextView soundIcon = new TextView(context);
            soundIcon.setText("🔊");
            soundIcon.setTextSize(12);
            iconsRow.addView(soundIcon);
        }

        if (event.isHasVisualReminder()) {
            TextView visualIcon = new TextView(context);
            visualIcon.setText("👁️");
            visualIcon.setTextSize(12);
            iconsRow.addView(visualIcon);
        }

        if (event.isRepeating() && event.getRepeatEndDate() > 0) {
            TextView endDateText = new TextView(context);
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault());
            endDateText.setText("до " + sdf.format(new java.util.Date(event.getRepeatEndDate())));
            endDateText.setTextSize(10);
            endDateText.setTextColor(context.getColor(android.R.color.darker_gray));
            iconsRow.addView(endDateText);
        }

        if (event.isCompleted()) {
            TextView statusText = new TextView(context);
            statusText.setText(" ✓ Выполнено");
            statusText.setTextSize(12);
            statusText.setTextColor(context.getColor(android.R.color.holo_green_light));
            iconsRow.addView(statusText);
        }

        if (iconsRow.getChildCount() > 0) {
            eventCard.addView(iconsRow);
        }

        return eventCard;
    }

    private void updateNotes() {
        try {
            notesContainer.removeAllViews();

            String noteKey = "day_" + calendar.get(Calendar.YEAR) + "_" + calendar.get(Calendar.MONTH) + "_" + calendar.get(Calendar.DAY_OF_MONTH);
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
            if (logger != null) logger.logError("Error updating notes", e);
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

        // Кнопка переименования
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

        // Кнопка удаления заметки с подтверждением
        TextView deleteButton = new TextView(context);
        deleteButton.setText("🗑️");
        deleteButton.setTextColor(context.getColor(android.R.color.holo_red_dark));
        deleteButton.setTextSize(16);
        deleteButton.setPadding(8, 0, 8, 0);
        deleteButton.setClickable(true);
        deleteButton.setFocusable(true);
        deleteButton.setOnClickListener(v -> {
            new androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle("Удаление заметки")
                .setMessage("Удалить заметку \"" + note.getTitle() + "\"?")
                .setPositiveButton("Удалить", (dialog, which) -> {
                    if (storageManager != null && storageManager.deleteNote(note.getFileName())) {
                        Toast.makeText(context, "✅ Заметка удалена", Toast.LENGTH_SHORT).show();
                        updateNotes();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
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

        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault());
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

    // Метод для переименования заметки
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
                // Обновляем заголовок заметки
                note.setTitle(newTitle);
                // Сохраняем изменения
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

    private long getStartOfDay(long timestamp) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestamp);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    public void setOnAddEventListener(OnAddEventListener listener) {
        this.addEventListener = listener;
    }

    public void setOnNoteClickListener(OnNoteClickListener listener) {
        this.noteClickListener = listener;
    }

    public void setOnNoteItemClickListener(OnNoteItemClickListener listener) {
        this.noteItemClickListener = listener;
    }

    public void setOnEventEditListener(OnEventEditListener listener) {
        this.eventEditListener = listener;
    }

    public void setOnEventDeleteListener(OnEventDeleteListener listener) {
        this.eventDeleteListener = listener;
    }

    public void setOnEventCompleteListener(OnEventCompleteListener listener) {
        this.eventCompleteListener = listener;
    }
}