package com.my.rnbarsic;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class NotificationHelper {

    private static final String VISUAL_CHANNEL_ID = "calendar_visual_channel";
    private static final String VISUAL_CHANNEL_NAME = "Визуальные напоминания";
    private static final int LOCKSCREEN_NOTIFICATION_ID = 999;

    /**
     * Обновляет уведомление на экране блокировки
     */
    public static void updateLockScreenNotification(Context context) {
        try {
            // Загружаем события из календаря
            CalendarStorageManager storageManager = new CalendarStorageManager(context);
            long today = getStartOfDay(System.currentTimeMillis());
            List<CalendarEvent> todayEvents = storageManager.getEventsForDate(today);

            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;

            // Проверяем и создаём канал для визуальных уведомлений
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = manager.getNotificationChannel(VISUAL_CHANNEL_ID);
                if (channel == null) {
                    NotificationChannel visualChannel = new NotificationChannel(
                            VISUAL_CHANNEL_ID,
                            VISUAL_CHANNEL_NAME,
                            NotificationManager.IMPORTANCE_HIGH
                    );
                    visualChannel.setDescription("Визуальные напоминания на экране блокировки");
                    visualChannel.enableVibration(false);
                    visualChannel.setSound(null, null);
                    visualChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                    manager.createNotificationChannel(visualChannel);
                }
            }

            List<CalendarEvent> visualEvents = new ArrayList<>();
            long currentTime = System.currentTimeMillis();

            for (CalendarEvent event : todayEvents) {
                if (event.isHasVisualReminder()) {
                    long eventTime = getEventTimestamp(event);
                    if (eventTime > currentTime) {
                        visualEvents.add(event);
                    }
                }
            }

            if (visualEvents.isEmpty()) {
                manager.cancel(LOCKSCREEN_NOTIFICATION_ID);
                return;
            }

            StringBuilder content = new StringBuilder();
            int eventCount = 0;

            for (CalendarEvent event : visualEvents) {
                if (eventCount > 0) content.append("\n");
                content.append(event.getDisplayTime())
                        .append(" - ")
                        .append(event.getTitle());
                eventCount++;
            }

            // Определяем, куда переходить при нажатии
            Class<?> targetActivity = CalendarActivity.class;
            for (CalendarEvent event : visualEvents) {
                if ("diary".equals(event.getSource())) {
                    targetActivity = DiaryActivity.class;
                    break;
                }
            }

            Intent intent = new Intent(context, targetActivity);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            PendingIntent pendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, VISUAL_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_menu_today)
                    .setContentTitle("📅 Сегодня " + eventCount + " событие" + (eventCount > 1 ? "й" : ""))
                    .setContentText(content.toString())
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(content.toString()))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_EVENT)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setContentIntent(pendingIntent)
                    .setSound(null)
                    .setVibrate(null)
                    .setDefaults(0);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setLights(0xFF34A853, 1000, 1000);
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAllowSystemGeneratedContextualActions(true);
            }

            manager.notify(LOCKSCREEN_NOTIFICATION_ID, builder.build());

        } catch (Exception e) {
            // Логируем ошибку если есть логгер
            try {
                ParserLogger logger = new ParserLogger(context, "NotificationHelper");
                logger.logError("Error updating lock screen notification", e);
                logger.close();
            } catch (Exception ignored) {}
        }
    }

    private static long getStartOfDay(long timestamp) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestamp);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private static long getEventTimestamp(CalendarEvent event) {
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
}