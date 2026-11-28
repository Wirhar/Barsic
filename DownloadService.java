package com.my.rnbarsic;

import android.app.IntentService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

public class DownloadService extends IntentService {
	private static final String TAG = "DownloadService";
	private static final String CHANNEL_ID = "download_channel";
	private static final int NOTIFICATION_ID = 1;
	
	public static final String ACTION_DOWNLOAD = "download";
	public static final String EXTRA_URL = "url";
	public static final String EXTRA_FILENAME = "filename";
	public static final String EXTRA_MIME_TYPE = "mime_type";
	public static final String EXTRA_USER_AGENT = "user_agent";
	
	private ParserLogger logger;
	private boolean isForegroundStarted = false;
	
	public DownloadService() {
		super("DownloadService");
	}
	
	@Override
	public void onCreate() {
		super.onCreate();
		logger = new ParserLogger(getApplicationContext(), TAG);
		logger.log("=== DownloadService onCreate ===");
		logger.log("  Package: " + getPackageName());
		createNotificationChannel();
	}
	
	@Override
	protected void onHandleIntent(Intent intent) {
		logger.log("=== onHandleIntent START ===");
		if (intent == null) {
			logger.log("Intent is NULL!");
			return;
		}
		logger.log("Action: " + intent.getAction());
		
		if (!ACTION_DOWNLOAD.equals(intent.getAction())) {
			logger.log("Invalid intent or action");
			return;
		}
		
		String url = intent.getStringExtra(EXTRA_URL);
		String fileName = intent.getStringExtra(EXTRA_FILENAME);
		String mimeType = intent.getStringExtra(EXTRA_MIME_TYPE);
		String userAgent = intent.getStringExtra(EXTRA_USER_AGENT);
		
		logger.log("Download started - URL: " + url);
		logger.log("  fileName: " + fileName);
		logger.log("  mimeType: " + mimeType);
		
		if (url == null || url.isEmpty()) {
			logger.logError("URL is null or empty", null);
			return;
		}
		
		if (fileName == null || fileName.isEmpty()) {
			fileName = "download_" + System.currentTimeMillis();
			logger.log("Generated fallback fileName: " + fileName);
		}
		
		DownloadManager.Request request = null;
		try {
			request = new DownloadManager.Request(Uri.parse(url));
			request.setTitle(fileName);
			request.setDescription("Загрузка файла...");
			request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
			request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
			request.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI | DownloadManager.Request.NETWORK_MOBILE);
			
			if (mimeType != null && !mimeType.isEmpty()) {
				request.setMimeType(mimeType);
				logger.log("MIME type set: " + mimeType);
			}
			
			if (userAgent != null && !userAgent.isEmpty()) {
				request.addRequestHeader("User-Agent", userAgent);
				logger.log("User-Agent set: " + userAgent);
			}
			
			startForeground(NOTIFICATION_ID, createNotification(fileName));
			isForegroundStarted = true;
			logger.log("Foreground service started with notification");
			
			DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
			if (dm != null) {
				long downloadId = dm.enqueue(request);
				logger.log("Download enqueued with ID: " + downloadId);
				} else {
				logger.logError("DownloadManager is null", null);
			}
			
			} catch (Exception e) {
			logger.logException("Error in download service", e);
			} finally {
			if (isForegroundStarted) {
				stopForeground(true);
				logger.log("Foreground service stopped");
			}
		}
	}
	
	private void createNotificationChannel() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			NotificationChannel channel = new NotificationChannel(
			CHANNEL_ID,
			"Загрузка файлов",
			NotificationManager.IMPORTANCE_LOW
			);
			channel.setDescription("Уведомления о загрузке файлов");
			
			NotificationManager notificationManager = getSystemService(NotificationManager.class);
			if (notificationManager != null) {
				notificationManager.createNotificationChannel(channel);
				if (logger != null) logger.log("Notification channel created");
			}
		}
	}
	
	private Notification createNotification(String fileName) {
		Notification.Builder builder;
		
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
			builder = new Notification.Builder(this, CHANNEL_ID);
			} else {
			builder = new Notification.Builder(this);
		}
		
		builder.setContentTitle("Загрузка файла")
		.setContentText("Идёт загрузка: " + fileName)
		.setSmallIcon(android.R.drawable.stat_sys_download)
		.setProgress(0, 0, true)
		.setOngoing(true);
		
		return builder.build();
	}
	
	@Override
	public void onDestroy() {
		if (logger != null) {
			logger.log("DownloadService onDestroy");
			logger.close();
		}
		super.onDestroy();
	}
}