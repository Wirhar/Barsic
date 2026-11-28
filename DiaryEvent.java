package com.my.rnbarsic;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class DiaryEvent implements Serializable {
  private static final long serialVersionUID = 1L;
  private ParserLogger logger;

  private String id;
  private long date;
  private String time;
  private String title;
  private String description;

  // Напоминания
  private boolean hasSoundReminder;
  private long soundReminderTime;
  private String soundReminderSound;

  private boolean hasVisualReminder;

  // Важность
  private boolean important;

  // Автоперезапись
  private String repeatType; // "none", "daily", "weekly", "monthly", "yearly", "workdays", "quarter", "halfyear"
  private long repeatEndDate; // 0 = бесконечно
  private long lastOccurrenceDate; // дата последнего выполнения
  private int occurrenceCount; // количество выполнений

  private long createdAt;
  private long updatedAt;

  // Статус: активное, выполнено, отменено
  private String status; // "active", "completed", "cancelled"

  public DiaryEvent() {
    this.id = String.valueOf(System.currentTimeMillis());
    this.createdAt = System.currentTimeMillis();
    this.updatedAt = System.currentTimeMillis();
    this.time = "00:00";
    this.hasSoundReminder = false;
    this.hasVisualReminder = false;
    this.important = false;
    this.repeatType = "none";
    this.repeatEndDate = 0;
    this.lastOccurrenceDate = 0;
    this.occurrenceCount = 0;
    this.status = "active";
  }

  public DiaryEvent(long date, String time, String title, String description) {
    this();
    this.date = date;
    this.time = time;
    this.title = title;
    this.description = description;
  }

  // ==================== ГЕТТЕРЫ И СЕТТЕРЫ ====================

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public long getDate() {
    return date;
  }

  public void setDate(long date) {
    this.date = date;
  }

  public String getTime() {
    return time;
  }

  public void setTime(String time) {
    this.time = time;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public boolean isHasSoundReminder() {
    return hasSoundReminder;
  }

  public void setHasSoundReminder(boolean hasSoundReminder) {
    this.hasSoundReminder = hasSoundReminder;
  }

  public long getSoundReminderTime() {
    return soundReminderTime;
  }

  public void setSoundReminderTime(long soundReminderTime) {
    this.soundReminderTime = soundReminderTime;
  }

  public String getSoundReminderSound() {
    return soundReminderSound;
  }

  public void setSoundReminderSound(String soundReminderSound) {
    this.soundReminderSound = soundReminderSound;
  }

  public boolean isHasVisualReminder() {
    return hasVisualReminder;
  }

  public void setHasVisualReminder(boolean hasVisualReminder) {
    this.hasVisualReminder = hasVisualReminder;
  }

  public boolean isImportant() {
    return important;
  }

  public void setImportant(boolean important) {
    this.important = important;
  }

  public String getRepeatType() {
    return repeatType;
  }

  public void setRepeatType(String repeatType) {
    this.repeatType = repeatType;
  }

  public long getRepeatEndDate() {
    return repeatEndDate;
  }

  public void setRepeatEndDate(long repeatEndDate) {
    this.repeatEndDate = repeatEndDate;
  }

  public long getLastOccurrenceDate() {
    return lastOccurrenceDate;
  }

  public void setLastOccurrenceDate(long lastOccurrenceDate) {
    this.lastOccurrenceDate = lastOccurrenceDate;
  }

  public int getOccurrenceCount() {
    return occurrenceCount;
  }

  public void setOccurrenceCount(int occurrenceCount) {
    this.occurrenceCount = occurrenceCount;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public long getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(long createdAt) {
    this.createdAt = createdAt;
  }

  public long getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(long updatedAt) {
    this.updatedAt = updatedAt;
  }

  // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

  public String getDisplayDate() {
    SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
    return sdf.format(new Date(date));
  }

  public String getDisplayTime() {
    return time != null ? time : "00:00";
  }

  public String getFullDisplay() {
    return getDisplayDate() + " " + getDisplayTime() + " - " + title;
  }

  public String getRepeatDisplay() {
    switch (repeatType) {
      case "daily":
        return "Ежедневно";
      case "weekly":
        return "Еженедельно";
      case "monthly":
        return "Ежемесячно";
      case "yearly":
        return "Ежегодно";
      case "workdays":
        return "Рабочие дни (Пн-Пт)";
      case "quarter":
        return "Квартал (3 месяца)";
      case "halfyear":
        return "Полугодие (6 месяцев)";
      default:
        return "Нет";
    }
  }

  /**
   * Проверяет, является ли событие повторяющимся
   */
  public boolean isRepeating() {
    return !"none".equals(repeatType);
  }

  /**
   * Проверяет, активно ли событие (не выполнено и не отменено)
   */
  public boolean isActive() {
    return "active".equals(status);
  }

  /**
   * Проверяет, выполнено ли событие
   */
  public boolean isCompleted() {
    return "completed".equals(status);
  }

  /**
   * Проверяет, отменено ли событие
   */
  public boolean isCancelled() {
    return "cancelled".equals(status);
  }

  /**
   * Вычисляет следующую дату события на основе типа повторения
   */
  public long getNextOccurrenceDate() {
    if (!isRepeating()) {
      return -1;
    }

    Calendar cal = Calendar.getInstance();
    if (lastOccurrenceDate > 0) {
      cal.setTimeInMillis(lastOccurrenceDate);
    } else {
      cal.setTimeInMillis(this.date);
    }
    // СОХРАНЯЕМ ВРЕМЯ из исходного события
    String[] timeParts = this.time.split(":");
    if (timeParts.length == 2) {
      cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(timeParts[0]));
      cal.set(Calendar.MINUTE, Integer.parseInt(timeParts[1]));
    }
    cal.set(Calendar.SECOND, 0);
    cal.set(Calendar.MILLISECOND, 0);

    // ЛОГИРУЕМ
    if (logger != null) {
      SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
      logger.log("getNextOccurrenceDate: base date = " + sdf.format(cal.getTime()) + ", type = "
          + repeatType);
    }

    switch (repeatType) {
      case "daily":
        cal.add(Calendar.DAY_OF_MONTH, 1);
        break;
      case "weekly":
        cal.add(Calendar.WEEK_OF_YEAR, 1);
        break;
      case "monthly":
        cal.add(Calendar.MONTH, 1);
        break;
      case "yearly":
        cal.add(Calendar.YEAR, 1);
        break;
      case "workdays":
        cal.add(Calendar.DAY_OF_MONTH, 1);
        while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
            || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
          cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        break;
      case "quarter":
        cal.add(Calendar.MONTH, 3);
        break;
      case "halfyear":
        cal.add(Calendar.MONTH, 6);
        break;
      default:
        return -1;
    }

    long nextDate = cal.getTimeInMillis();

    if (logger != null) {
      SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
      logger.log("getNextOccurrenceDate: next date = " + sdf.format(new Date(nextDate)));
    }

    if (repeatEndDate > 0 && nextDate > repeatEndDate) {
      return -1;
    }

    return nextDate;
  }

  /**
   * Создаёт новое событие для следующего повторения
   */
  public DiaryEvent createNextOccurrence() {
    if (!isRepeating() || !isActive()) {
      return null;
    }

    long nextDate = getNextOccurrenceDate();
    if (nextDate <= 0) {
      return null; // повторения закончились
    }

    DiaryEvent newEvent = new DiaryEvent();
    newEvent.setDate(nextDate);
    newEvent.setTime(this.time);
    newEvent.setTitle(this.title);
    newEvent.setDescription(this.description);
    newEvent.setHasSoundReminder(this.hasSoundReminder);
    newEvent.setSoundReminderTime(this.soundReminderTime);
    newEvent.setSoundReminderSound(this.soundReminderSound);
    newEvent.setHasVisualReminder(this.hasVisualReminder);
    newEvent.setImportant(this.important);
    newEvent.setRepeatType(this.repeatType);
    newEvent.setRepeatEndDate(this.repeatEndDate);
    newEvent.setLastOccurrenceDate(0);
    newEvent.setOccurrenceCount(0); // Сбрасываем счётчик для нового события
    newEvent.setStatus("active");
    newEvent.setCreatedAt(System.currentTimeMillis());

    // Логируем создание
    if (logger != null) {
      SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
      logger
          .log("Created next occurrence: " + this.title + " on " + sdf.format(new Date(nextDate)));
    }

    return newEvent;
  }

  /**
   * Помечает событие как выполненное и создаёт следующее повторение
   */
  public DiaryEvent completeAndCreateNext() {
    if (!isRepeating() || !isActive()) {
      return null;
    }

    // Обновляем текущее событие
    this.status = "completed";
    this.lastOccurrenceDate = this.date;
    this.updatedAt = System.currentTimeMillis();

    // Создаём следующее повторение
    return createNextOccurrence();
  }

  /**
   * Отменяет событие (без создания следующего повторения)
   */
  public DiaryEvent cancel() {
    this.status = "cancelled";
    this.updatedAt = System.currentTimeMillis();
    return this;
  }

  /**
   * Восстанавливает отменённое событие
   */
  public DiaryEvent restore() {
    this.status = "active";
    this.updatedAt = System.currentTimeMillis();
    return this;
  }

  public String getStatusDisplay() {
    switch (status) {
      case "active":
        return "Активно";
      case "completed":
        return "Выполнено ✓";
      case "cancelled":
        return "Отменено ✗";
      default:
        return "Неизвестно";
    }
  }

  /**
   * Проверяет, является ли событие просроченным
   */
  public boolean isOverdue() {
    if (!isActive())
      return false;
    return getDate() < System.currentTimeMillis();
  }

  /**
   * Возвращает количество дней до события
   */
  public long getDaysUntil() {
    long diff = getDate() - System.currentTimeMillis();
    return diff / (24 * 60 * 60 * 1000);
  }

  @Override
  public String toString() {
    return getFullDisplay();
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj)
      return true;
    if (obj == null || getClass() != obj.getClass())
      return false;
    DiaryEvent that = (DiaryEvent) obj;
    return id != null && id.equals(that.id);
  }

  @Override
  public int hashCode() {
    return id != null ? id.hashCode() : 0;
  }
}