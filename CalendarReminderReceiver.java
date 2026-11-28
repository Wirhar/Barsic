package com.my.rnbarsic;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import java.util.List;

public class CalendarReminderReceiver extends BroadcastReceiver {
  private static final String SOUND_CHANNEL_ID = "calendar_sound_channel";

  @Override
  public void onReceive(Context context, Intent intent) {
    String title = intent.getStringExtra("event_title");
    String description = intent.getStringExtra("event_description");
    String time = intent.getStringExtra("event_time");
    String eventId = intent.getStringExtra("event_id");
    String reminderSound = intent.getStringExtra("reminder_sound");
    boolean hasSoundReminder = intent.getBooleanExtra("has_sound_reminder", false);
    String source = intent.getStringExtra("source");

    if (!hasSoundReminder) {
      return;
    }

    if (title == null) {
      title = "📅 Напоминание";
    }

    String content = "⏰ " + title + " в " + (time != null ? time : "");
    if (description != null && !description.isEmpty()) {
      content += "\n📝 " + description;
    }

    // Обрабатываем автоперезапись при получении уведомления
    try {
      DiaryStorageManager diaryManager = new DiaryStorageManager(context);
      List<DiaryEvent> allEvents = diaryManager.loadEvents();
      for (DiaryEvent event : allEvents) {
        if (event.getId().equals(eventId) && event.isRepeating() && event.isActive()) {
          diaryManager.completeEvent(eventId);
          // Обновляем уведомления на экране блокировки
          NotificationHelper.updateLockScreenNotification(context);
          diaryManager.close();
          break;
        }
      }
      diaryManager.close();
    } catch (Exception e) {
      // Игнорируем ошибки при авто-перезаписи
    }

    showSoundNotification(context, title, content, eventId, reminderSound, source);
  }

  private void showSoundNotification(Context context, String title, String content, String eventId,
      String reminderSound, String source) {
    NotificationManager manager = (NotificationManager) context
        .getSystemService(Context.NOTIFICATION_SERVICE);
    if (manager == null)
      return;

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      NotificationChannel channel = new NotificationChannel(SOUND_CHANNEL_ID,
          "Звуковые напоминания", NotificationManager.IMPORTANCE_HIGH);
      channel.setDescription("Звуковые напоминания о событиях календаря");
      channel.enableVibration(true);
      channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null);
      manager.createNotificationChannel(channel);
    }

    Class<?> targetActivity = CalendarActivity.class;
    if ("diary".equals(source)) {
      targetActivity = DiaryActivity.class;
    }

    Intent intent = new Intent(context, targetActivity);
    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    PendingIntent pendingIntent = PendingIntent.getActivity(context,
        eventId != null ? eventId.hashCode() : 0, intent,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    NotificationCompat.Builder builder = new NotificationCompat.Builder(context, SOUND_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_today).setContentTitle("🔔 " + title)
        .setContentText(content).setStyle(new NotificationCompat.BigTextStyle().bigText(content))
        .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .setDefaults(Notification.DEFAULT_VIBRATE | Notification.DEFAULT_LIGHTS);

    // Звук
    if (reminderSound != null && reminderSound.equals("Без звука")) {
      builder.setSound(null);
    } else {
      Uri soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
      builder.setSound(soundUri);
    }

    int notificationId = eventId != null ? eventId.hashCode() : (int) System.currentTimeMillis();
    manager.notify(notificationId, builder.build());
  }
}