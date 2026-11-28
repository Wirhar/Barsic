package com.my.rnbarsic;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import libcore.util.NonNull;
import javax.annotation.Nullable;

public class HistoryManager {
	private static final String TAG = "HistoryManager";
	private static final String HISTORY_DIR = "History";
	private static final String EXPORT_JSON = "history_export.json";
	private static final String EXPORT_HTML = "history_export.html";
	private static final int MAX_HISTORY_LIMIT = 2000;
	private static final int EXPORT_BATCH_SIZE = 1000;
	private static final int MAX_EXPORTED_FILES_KEEP = 10;
	
	private ParserLogger logger;
	private static volatile HistoryManager instance;
	private final Context context;
	private final MAS_DatabaseHelper dbHelper;
	private final ExecutorService executor;
	private final Handler mainHandler;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
	
	private HistoryManager(Context context) {
		this.context = context.getApplicationContext();
		this.dbHelper = MAS_DatabaseHelper.getInstance(this.context);
		this.executor = Executors.newSingleThreadExecutor();
		this.mainHandler = new Handler(Looper.getMainLooper());
		this.logger = new ParserLogger(this.context, TAG);
		logger.log("HistoryManager initialized");
	}
	
	public static HistoryManager getInstance(Context context) {
		if (instance == null) {
			synchronized (HistoryManager.class) {
				if (instance == null) {
					instance = new HistoryManager(context);
				}
			}
		}
		return instance;
	}
	
	// ==================== ОСНОВНЫЕ МЕТОДЫ ====================
	public void checkAndAddHistoryItem(String title, String url, HistorySaveCallback callback) {
		addHistoryItem(title, url, callback);
	}
	
	public void addHistoryItem(@NonNull String title, @NonNull String url, @Nullable HistorySaveCallback callback) {
		executor.execute(() -> {
			String normalized = UrlNormalizer.normalizeUrl(url);
			if (normalized == null || !UrlNormalizer.isValidForSaving(normalized)) {
				logger.log("Invalid URL: " + url);
				postError(callback, "Invalid URL");
				return;
			}
			
			SQLiteDatabase db = null;
			try {
				db = dbHelper.getWritableDatabase();
				db.beginTransaction();
				
				int deletedRows = db.delete(MAS_DBContract.Employer.TABLE_NAME,
				MAS_DBContract.Employer.HIST_URL + " = ?",
				new String[]{normalized});
				if (deletedRows > 0) {
					logger.log("Deleted " + deletedRows + " old record(s) for URL: " + normalized);
				}
				
				ContentValues cv = new ContentValues();
				cv.put(MAS_DBContract.Employer.HIST_TITLE, sanitizeTitle(title, normalized));
				cv.put(MAS_DBContract.Employer.HIST_URL, normalized);
				cv.put(MAS_DBContract.Employer.TIMESTAMP, System.currentTimeMillis());
				long id = db.insert(MAS_DBContract.Employer.TABLE_NAME, null, cv);
				
				db.setTransactionSuccessful();
				db.endTransaction();
				
				if (id != -1) {
					autoCleanupIfNeeded(callback);
					logger.log("Added/updated history: " + normalized);
					postResult(callback, 1, 0);
					} else {
					logger.log("Insert failed for: " + normalized);
					postError(callback, "Insert failed");
				}
				} catch (Exception e) {
				logger.logException("Error in addHistoryItem", e);
				if (db != null) {
					db.endTransaction();
				}
				postError(callback, "Database error: " + e.getMessage());
				} finally {
				if (db != null && db.isOpen()) {
					db.close();
				}
			}
		});
	}
	
	public void getHistoryAsync(@NonNull HistoryLoadCallback callback) {
		getHistoryPaginatedAsync(0, MAX_HISTORY_LIMIT, callback);
	}
	
	public void getHistoryPaginatedAsync(int offset, int limit, @NonNull HistoryLoadCallback callback) {
		executor.execute(() -> {
			List<HistoryItem> items = new ArrayList<>();
			SQLiteDatabase db = dbHelper.getReadableDatabase();
			String query = "SELECT * FROM " + MAS_DBContract.Employer.TABLE_NAME +
			" ORDER BY " + MAS_DBContract.Employer.TIMESTAMP + " DESC" +
			" LIMIT ? OFFSET ?";
			Cursor cursor = db.rawQuery(query, new String[]{String.valueOf(limit), String.valueOf(offset)});
			if (cursor != null) {
				while (cursor.moveToNext()) {
					items.add(cursorToHistoryItem(cursor));
				}
				cursor.close();
			}
			db.close();
			logger.log("Loaded " + items.size() + " history items (offset=" + offset + ")");
			postHistory(callback, items);
		});
	}
	
	public void searchHistoryAsync(@NonNull String query, @NonNull HistoryLoadCallback callback) {
		executor.execute(() -> {
			List<HistoryItem> items = new ArrayList<>();
			SQLiteDatabase db = dbHelper.getReadableDatabase();
			String like = "%" + query + "%";
			Cursor cursor = db.query(
			MAS_DBContract.Employer.TABLE_NAME,
			null,
			MAS_DBContract.Employer.HIST_TITLE + " LIKE ? OR " + MAS_DBContract.Employer.HIST_URL + " LIKE ?",
			new String[]{like, like},
			null, null,
			MAS_DBContract.Employer.TIMESTAMP + " DESC"
			);
			if (cursor != null) {
				while (cursor.moveToNext()) {
					items.add(cursorToHistoryItem(cursor));
				}
				cursor.close();
			}
			db.close();
			logger.log("Search for '" + query + "' returned " + items.size() + " items");
			postHistory(callback, items);
		});
	}
	
	public void deleteHistoryItem(long id, @NonNull DeleteCallback callback) {
		executor.execute(() -> {
			SQLiteDatabase db = dbHelper.getWritableDatabase();
			int deleted = db.delete(MAS_DBContract.Employer.TABLE_NAME,
			MAS_DBContract.Employer.HIST_ID + " = ?",
			new String[]{String.valueOf(id)});
			db.close();
			if (deleted > 0) {
				logger.log("Deleted history item ID=" + id);
				callback.onDeleted(true);
				} else {
				callback.onError("Not deleted");
			}
		});
	}
	
	public void deleteHistoryItems(List<Long> ids, @NonNull DeleteCallback callback) {
		if (ids == null || ids.isEmpty()) {
			callback.onDeleted(true);
			return;
		}
		executor.execute(() -> {
			SQLiteDatabase db = dbHelper.getWritableDatabase();
			int totalDeleted = 0;
			db.beginTransaction();
			try {
				for (long id : ids) {
					int deleted = db.delete(MAS_DBContract.Employer.TABLE_NAME,
					MAS_DBContract.Employer.HIST_ID + " = ?",
					new String[]{String.valueOf(id)});
					totalDeleted += deleted;
				}
				db.setTransactionSuccessful();
				logger.log("Deleted " + totalDeleted + " history items (batch)");
				callback.onDeleted(true);
				} catch (Exception e) {
				logger.logError("Batch delete error", e);
				callback.onError(e.getMessage());
				} finally {
				db.endTransaction();
				db.close();
			}
		});
	}
	
	public void clearAllHistory(@NonNull ClearCallback callback) {
		executor.execute(() -> {
			SQLiteDatabase db = dbHelper.getWritableDatabase();
			int deleted = db.delete(MAS_DBContract.Employer.TABLE_NAME, null, null);
			db.close();
			logger.log("Cleared all history, deleted " + deleted + " records");
			callback.onCleared(deleted);
		});
	}
	
	public void deleteOldHistory(int days, @NonNull ClearCallback callback) {
		executor.execute(() -> {
			long cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
			SQLiteDatabase db = dbHelper.getWritableDatabase();
			int deleted = db.delete(MAS_DBContract.Employer.TABLE_NAME,
			MAS_DBContract.Employer.TIMESTAMP + " < ?",
			new String[]{String.valueOf(cutoff)});
			db.close();
			logger.log("Deleted " + deleted + " records older than " + days + " days");
			callback.onCleared(deleted);
		});
	}
	
	public void updateHistoryItem(long id, String newTitle, String newUrl, @NonNull UpdateCallback callback) {
		executor.execute(() -> {
			SQLiteDatabase db = dbHelper.getWritableDatabase();
			ContentValues cv = new ContentValues();
			if (newTitle != null) cv.put(MAS_DBContract.Employer.HIST_TITLE, newTitle);
			if (newUrl != null) {
				String normalized = UrlNormalizer.normalizeUrl(newUrl);
				if (normalized != null && UrlNormalizer.isValidForSaving(normalized))
				cv.put(MAS_DBContract.Employer.HIST_URL, normalized);
			}
			if (cv.size() == 0) {
				callback.onError("No changes");
				db.close();
				return;
			}
			int rows = db.update(MAS_DBContract.Employer.TABLE_NAME, cv,
			MAS_DBContract.Employer.HIST_ID + " = ?", new String[]{String.valueOf(id)});
			db.close();
			if (rows > 0) {
				logger.log("Updated history item ID=" + id);
				callback.onUpdated(true);
				} else {
				callback.onError("No record found");
			}
		});
	}
	
	public void getHistoryCount(@NonNull CountCallback callback) {
		executor.execute(() -> {
			SQLiteDatabase db = dbHelper.getReadableDatabase();
			Cursor c = null;
			int count = 0;
			try {
				c = db.rawQuery("SELECT COUNT(*) FROM " + MAS_DBContract.Employer.TABLE_NAME, null);
				if (c != null && c.moveToFirst()) count = c.getInt(0);
				} catch (Exception e) {
				Log.e(TAG, "Error getting history count", e);
				} finally {
				if (c != null) c.close();
				db.close();
			}
			final int finalCount = count;
			mainHandler.post(() -> callback.onCount(finalCount));
		});
	}
	
	public void findHistoryItemByUrl(String url, @NonNull FindCallback callback) {
		executor.execute(() -> {
			SQLiteDatabase db = dbHelper.getReadableDatabase();
			Cursor c = db.query(MAS_DBContract.Employer.TABLE_NAME,
			new String[]{MAS_DBContract.Employer.HIST_ID},
			MAS_DBContract.Employer.HIST_URL + " = ?",
			new String[]{url}, null, null, null, "1");
			Long id = null;
			if (c != null && c.moveToFirst()) id = c.getLong(0);
			if (c != null) c.close();
			db.close();
			final Long foundId = id;
			mainHandler.post(() -> {
				if (foundId != null) callback.onFound(foundId);
				else callback.onNotFound();
			});
		});
	}
	
	// ==================== МЕТОД ОПТИМИЗАЦИИ ====================
	/**
	* Оптимизирует историю: нормализует URL и удаляет невалидные записи.
	* @param callback колбэк с результатами
	*/
	public void optimizeHistoryAsync(@NonNull OptimizeCallback callback) {
		executor.execute(() -> {
			SQLiteDatabase db = dbHelper.getWritableDatabase();
			Cursor cursor = null;
			try {
				cursor = db.query(MAS_DBContract.Employer.TABLE_NAME,
				new String[]{MAS_DBContract.Employer.HIST_ID, MAS_DBContract.Employer.HIST_URL},
				null, null, null, null, null);
				
				int optimized = 0;
				int deleted = 0;
				
				if (cursor != null && cursor.moveToFirst()) {
					int idIndex = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_ID);
					int urlIndex = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_URL);
					
					do {
						long id = cursor.getLong(idIndex);
						String oldUrl = cursor.getString(urlIndex);
						String newUrl = UrlNormalizer.normalizeUrl(oldUrl);
						
						// Проверяем валидность
						if (!UrlNormalizer.isValidForSaving(newUrl != null ? newUrl : oldUrl)) {
							int deletedRows = db.delete(MAS_DBContract.Employer.TABLE_NAME,
							MAS_DBContract.Employer.HIST_ID + " = ?",
							new String[]{String.valueOf(id)});
							if (deletedRows > 0) {
								deleted++;
								logger.log("Deleted invalid record ID=" + id + " URL=" + oldUrl);
							}
							} else if (newUrl != null && !newUrl.equals(oldUrl)) {
							ContentValues cv = new ContentValues();
							cv.put(MAS_DBContract.Employer.HIST_URL, newUrl);
							int updatedRows = db.update(MAS_DBContract.Employer.TABLE_NAME, cv,
							MAS_DBContract.Employer.HIST_ID + " = ?",
							new String[]{String.valueOf(id)});
							if (updatedRows > 0) {
								optimized++;
								logger.log("Normalized URL ID=" + id + " from " + oldUrl + " to " + newUrl);
							}
						}
					} while (cursor.moveToNext());
				}
				
				final int finalOptimized = optimized;
				final int finalDeleted = deleted;
				mainHandler.post(() -> callback.onOptimized(finalOptimized, finalDeleted));
				
				} catch (Exception e) {
				logger.logError("Error during optimizeHistory", e);
				mainHandler.post(() -> callback.onError(e.getMessage()));
				} finally {
				if (cursor != null) cursor.close();
				db.close();
			}
		});
	}
	
	// ==================== ЭКСПОРТ/ИМПОРТ И ПОДДЕРЖКА ====================
	public void exportToJson(@NonNull ExportCallback callback) {
		executor.execute(() -> {
			File dir = ensureHistoryDir();
			File file = new File(dir, EXPORT_JSON);
			getHistoryAsync(new HistoryLoadCallback() {
				@Override
				public void onHistoryLoaded(List<HistoryItem> items) {
					String json = gson.toJson(items);
					try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), "UTF-8")) {
						writer.write(json);
						logger.log("Exported to JSON: " + file.getAbsolutePath());
						postExport(callback, file.getAbsolutePath(), true);
						} catch (Exception e) {
						logger.logError("JSON export error", e);
						postExportError(callback, e.getMessage());
					}
				}
				
				@Override
				public void onError(String errorMessage) {
					postExportError(callback, errorMessage);
				}
			});
		});
	}
	
	public void exportToHtml(@NonNull ExportCallback callback) {
		executor.execute(() -> {
			File dir = ensureHistoryDir();
			File file = new File(dir, EXPORT_HTML);
			getHistoryAsync(new HistoryLoadCallback() {
				@Override
				public void onHistoryLoaded(List<HistoryItem> items) {
					StringBuilder html = new StringBuilder();
					html.append("<!DOCTYPE html><html><head><meta charset='UTF-8'>")
					.append("<title>История посещений</title><style>")
					.append("body{font-family:sans-serif;padding:20px}")
					.append("table{border-collapse:collapse;width:100%}")
					.append("th,td{border:1px solid #ddd;padding:8px;text-align:left}")
					.append("th{background:#eee}</style></head><body>")
					.append("<h1>История посещений</h1>")
					.append("<table><th>Дата</th><th>Заголовок</th><th>URL</th></tr>");
					SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
					for (HistoryItem item : items) {
						html.append("<tr>")
						.append("<td>").append(sdf.format(new Date(item.getTimestamp()))).append("</td>")
						.append("<td>").append(escapeHtml(item.getTitle())).append("</td>")
						.append("<td><a href='").append(escapeHtml(item.getUrl())).append("'>").append(escapeHtml(item.getUrl())).append("</a></td>")
						.append("</tr>");
					}
					html.append("</table></body></html>");
					try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), "UTF-8")) {
						writer.write(html.toString());
						logger.log("Exported to HTML: " + file.getAbsolutePath());
						postExport(callback, file.getAbsolutePath(), true);
						} catch (Exception e) {
						logger.logError("HTML export error", e);
						postExportError(callback, e.getMessage());
					}
				}
				
				@Override
				public void onError(String errorMessage) {
					postExportError(callback, errorMessage);
				}
			});
		});
	}
	
	public void importFromJson(@NonNull Uri uri, @NonNull Context context, @NonNull ImportCallback callback) {
		if (logger == null) logger = new ParserLogger(context, TAG);
		logger.log("importFromJson started, uri=" + uri);
		executor.execute(() -> {
			List<HistoryItem> imported = null;
			try (InputStream inputStream = context.getContentResolver().openInputStream(uri)) {
				if (inputStream == null) {
					postImportError(callback, "Не удалось открыть файл");
					return;
				}
				try (Reader reader = new InputStreamReader(inputStream, "UTF-8")) {
					TypeToken<List<HistoryItem>> typeToken = new TypeToken<List<HistoryItem>>() {};
					imported = gson.fromJson(reader, typeToken.getType());
				}
				} catch (Exception e) {
				Log.e(TAG, "Error reading JSON from Uri", e);
				postImportError(callback, "Ошибка чтения файла: " + e.getMessage());
				return;
			}
			
			if (imported == null || imported.isEmpty()) {
				postImportError(callback, "Файл не содержит данных истории");
				return;
			}
			
			int added = 0;
			SQLiteDatabase db = null;
			try {
				db = dbHelper.getWritableDatabase();
				db.beginTransaction();
				for (HistoryItem item : imported) {
					String url = item.getUrl();
					if (url == null || url.isEmpty()) continue;
					String normalized = UrlNormalizer.normalizeUrl(url);
					if (normalized == null || !UrlNormalizer.isValidForSaving(normalized)) continue;
					
					ContentValues cv = new ContentValues();
					cv.put(MAS_DBContract.Employer.HIST_TITLE,
					(item.getTitle() != null && !item.getTitle().isEmpty()) ? item.getTitle() : normalized);
					cv.put(MAS_DBContract.Employer.HIST_URL, normalized);
					cv.put(MAS_DBContract.Employer.TIMESTAMP, System.currentTimeMillis());
					
					long id = db.insertWithOnConflict(MAS_DBContract.Employer.TABLE_NAME,
					null, cv, SQLiteDatabase.CONFLICT_IGNORE);
					if (id != -1) added++;
				}
				db.setTransactionSuccessful();
				autoCleanupIfNeeded(null);
				logger.log("Imported " + added + " records from JSON");
				postImport(callback, added, imported.size() - added);
				} catch (Exception e) {
				logger.logError("Import error", e);
				postImportError(callback, e.getMessage());
				} finally {
				if (db != null && db.isOpen()) db.close();
			}
		});
	}
	
	public void importJsonAndReplaceAll(@NonNull Uri uri, @NonNull Context context,
	@NonNull ReplaceImportCallback callback) {
		executor.execute(() -> {
			List<HistoryItem> items = null;
			try {
				items = parseJsonFromUri(uri, context);
				} catch (Exception e) {
				logger.logError("Failed to parse JSON", e);
				mainHandler.post(() -> callback.onError("Ошибка чтения файла: " + e.getMessage()));
				return;
			}
			
			if (items == null || items.isEmpty()) {
				mainHandler.post(() -> callback.onError("Файл не содержит данных"));
				return;
			}
			
			List<ContentValues> validItems = new ArrayList<>();
			for (HistoryItem item : items) {
				String normalized = UrlNormalizer.normalizeUrl(item.getUrl());
				if (normalized != null && UrlNormalizer.isValidForSaving(normalized)) {
					ContentValues cv = new ContentValues();
					cv.put(MAS_DBContract.Employer.HIST_TITLE,
					(item.getTitle() != null && !item.getTitle().isEmpty()) ? item.getTitle() : normalized);
					cv.put(MAS_DBContract.Employer.HIST_URL, normalized);
					cv.put(MAS_DBContract.Employer.TIMESTAMP, System.currentTimeMillis());
					validItems.add(cv);
				}
			}
			
			if (validItems.isEmpty()) {
				mainHandler.post(() -> callback.onError("Нет корректных URL для импорта"));
				return;
			}
			
			SQLiteDatabase db = dbHelper.getWritableDatabase();
			db.beginTransaction();
			try {
				int deleted = db.delete(MAS_DBContract.Employer.TABLE_NAME, null, null);
				logger.log("Deleted " + deleted + " old records before import");
				
				int inserted = 0;
				for (ContentValues cv : validItems) {
					long id = db.insert(MAS_DBContract.Employer.TABLE_NAME, null, cv);
					if (id != -1) inserted++;
				}
				
				db.setTransactionSuccessful();
				logger.log("Imported " + inserted + " records from JSON (replaced all)");
				
				final int finalInserted = inserted;
				final int finalSkipped = validItems.size() - inserted;
				mainHandler.post(() -> callback.onSuccess(finalInserted, finalSkipped));
				} catch (Exception e) {
				logger.logError("Replace import failed", e);
				mainHandler.post(() -> callback.onError("Ошибка импорта: " + e.getMessage()));
				} finally {
				db.endTransaction();
				db.close();
			}
		});
	}
	
	public void loadJsonFileAsList(Uri uri, JsonLoadCallback callback) {
		executor.execute(() -> {
			try {
				List<HistoryItem> items = parseJsonFromUri(uri, context);
				if (items == null) items = new ArrayList<>();
				final List<HistoryItem> finalItems = items;
				mainHandler.post(() -> callback.onLoaded(finalItems));
				} catch (Exception e) {
				logger.logError("loadJsonFileAsList error", e);
				mainHandler.post(() -> callback.onError(e.getMessage()));
			}
		});
	}
	
	public interface JsonLoadCallback {
		void onLoaded(List<HistoryItem> list);
		void onError(String error);
	}
	
	// ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================
	private void autoCleanupIfNeeded(@Nullable HistorySaveCallback callback) {
		SQLiteDatabase db = dbHelper.getWritableDatabase();
		Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + MAS_DBContract.Employer.TABLE_NAME, null);
		int count = 0;
		if (cursor != null) {
			if (cursor.moveToFirst()) count = cursor.getInt(0);
			cursor.close();
		}
		
		logger.log("autoCleanupIfNeeded: current count = " + count);
		
		if (count > MAX_HISTORY_LIMIT) {
			int toExport = EXPORT_BATCH_SIZE;
			logger.log("History size exceeds limit: " + count + " > " + MAX_HISTORY_LIMIT);
			logger.log("Exporting and deleting " + toExport + " oldest records");
			if (callback != null) {
				mainHandler.post(() -> callback.onAutoCleanup(toExport));
				} else {
				mainHandler.post(() -> Toast.makeText(context,
				"История переполнена. Старые записи (" + toExport + ") выгружены в файл.",
				Toast.LENGTH_LONG).show());
			}
			exportOldestAndDelete(toExport);
			} else {
			logger.log("History size OK: " + count);
		}
		db.close();
	}
	
	private void exportOldestAndDelete(int count) {
		SQLiteDatabase db = null;
		try {
			db = dbHelper.getWritableDatabase();
			db.beginTransaction();
			
			List<HistoryItem> oldest = new ArrayList<>();
			String query = "SELECT * FROM " + MAS_DBContract.Employer.TABLE_NAME +
			" ORDER BY " + MAS_DBContract.Employer.TIMESTAMP + " ASC LIMIT ?";
			try (Cursor cursor = db.rawQuery(query, new String[]{String.valueOf(count)})) {
				if (cursor != null) {
					while (cursor.moveToNext()) {
						oldest.add(cursorToHistoryItem(cursor));
					}
				}
			}
			
			if (oldest.isEmpty()) {
				db.endTransaction();
				return;
			}
			
			File historyDir = ensureHistoryDir();
			if (historyDir == null || !historyDir.exists() || !historyDir.canWrite()) {
				logger.logError("History directory is not writable", null);
				db.endTransaction();
				return;
			}
			
			String fileName = generateHistoryFileName();
			File jsonFile = new File(historyDir, fileName);
			String json = gson.toJson(oldest);
			
			try (Writer writer = new OutputStreamWriter(new FileOutputStream(jsonFile), "UTF-8")) {
				writer.write(json);
				} catch (IOException e) {
				logger.logError("Failed to export oldest records to JSON", e);
				db.endTransaction();
				return;
			}
			
			logger.log("Exported " + oldest.size() + " oldest records to " + jsonFile.getAbsolutePath());
			
			StringBuilder idsBuilder = new StringBuilder();
			for (int i = 0; i < oldest.size(); i++) {
				if (i > 0) idsBuilder.append(",");
				idsBuilder.append(oldest.get(i).getId());
			}
			String whereClause = MAS_DBContract.Employer.HIST_ID + " IN (" + idsBuilder.toString() + ")";
			int deleted = db.delete(MAS_DBContract.Employer.TABLE_NAME, whereClause, null);
			logger.log("Deleted " + deleted + " records from database after export");
			
			db.setTransactionSuccessful();
			cleanOldExportedFiles(historyDir, MAX_EXPORTED_FILES_KEEP);
			
			} catch (Exception e) {
			logger.logError("Failed to export oldest records", e);
			} finally {
			if (db != null && db.isOpen()) {
				if (db.inTransaction()) db.endTransaction();
				db.close();
			}
		}
	}
	
	private void cleanOldExportedFiles(File historyDir, int maxFiles) {
		File[] files = historyDir.listFiles((dir, name) -> name.startsWith("history_") && name.endsWith(".json"));
		if (files == null || files.length <= maxFiles) return;
		Arrays.sort(files, Comparator.comparingLong(File::lastModified));
		int toDelete = files.length - maxFiles;
		for (int i = 0; i < toDelete; i++) {
			boolean deleted = files[i].delete();
			if (deleted) {
				logger.log("Deleted old exported file: " + files[i].getName());
				} else {
				logger.logError("Failed to delete old file: " + files[i].getName(), null);
			}
		}
	}
	
	private String generateHistoryFileName() {
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault());
		return "history_" + sdf.format(new Date()) + ".json";
	}
	
	private List<HistoryItem> parseJsonFromUri(Uri uri, Context context) throws Exception {
		try (InputStream inputStream = context.getContentResolver().openInputStream(uri)) {
			if (inputStream == null) throw new Exception("Не удалось открыть файл");
			try (Reader reader = new InputStreamReader(inputStream, "UTF-8")) {
				TypeToken<List<HistoryItem>> typeToken = new TypeToken<List<HistoryItem>>() {};
				return gson.fromJson(reader, typeToken.getType());
			}
		}
	}
	
	private HistoryItem cursorToHistoryItem(Cursor c) {
		HistoryItem item = new HistoryItem();
		int idIdx = c.getColumnIndex(MAS_DBContract.Employer.HIST_ID);
		int titleIdx = c.getColumnIndex(MAS_DBContract.Employer.HIST_TITLE);
		int urlIdx = c.getColumnIndex(MAS_DBContract.Employer.HIST_URL);
		int tsIdx = c.getColumnIndex(MAS_DBContract.Employer.TIMESTAMP);
		if (idIdx >= 0) item.setId(c.getLong(idIdx));
		if (titleIdx >= 0) item.setTitle(c.getString(titleIdx));
		if (urlIdx >= 0) item.setUrl(c.getString(urlIdx));
		if (tsIdx >= 0) item.setTimestamp(c.getLong(tsIdx));
		return item;
	}
	
	private String sanitizeTitle(String title, String fallback) {
		if (title == null || title.isEmpty()) return fallback;
		return title.length() > 200 ? title.substring(0, 197) + "..." : title;
	}
	
	private File ensureHistoryDir() {
		File dir = new File(context.getFilesDir(), HISTORY_DIR);
		if (!dir.exists()) {
			boolean created = dir.mkdirs();
			if (created) {
				logger.log("History directory created: " + dir.getAbsolutePath());
				} else {
				logger.logError("Failed to create history directory: " + dir.getAbsolutePath(), null);
				return null;
			}
		}
		if (!dir.canWrite()) {
			logger.logError("History directory is not writable: " + dir.getAbsolutePath(), null);
			return null;
		}
		return dir;
	}
	
	private String escapeHtml(String s) {
		if (s == null) return "";
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
	
	// ==================== POST-МЕТОДЫ ====================
	private void postResult(HistorySaveCallback cb, int saved, int skipped) {
		if (cb != null) mainHandler.post(() -> cb.onHistorySaved(saved, skipped));
	}
	private void postError(HistorySaveCallback cb, String err) {
		if (cb != null) mainHandler.post(() -> cb.onError(err));
	}
	private void postHistory(HistoryLoadCallback cb, List<HistoryItem> list) {
		if (cb != null) mainHandler.post(() -> cb.onHistoryLoaded(list));
	}
	private void postExport(ExportCallback cb, String path, boolean success) {
		if (cb != null) mainHandler.post(() -> cb.onExportResult(path, success));
	}
	private void postExportError(ExportCallback cb, String err) {
		if (cb != null) mainHandler.post(() -> cb.onError(err));
	}
	private void postImport(ImportCallback cb, int added, int skipped) {
		if (cb != null) mainHandler.post(() -> cb.onImportResult(added, skipped));
	}
	private void postImportError(ImportCallback cb, String err) {
		if (cb != null) mainHandler.post(() -> cb.onError(err));
	}
	
	// ==================== ИНТЕРФЕЙСЫ ====================
	public interface HistorySaveCallback {
		void onHistorySaved(int savedCount, int skippedCount);
		void onError(String errorMessage);
		default void onAutoCleanup(int exportedCount) {}
	}
	
	public interface HistoryLoadCallback {
		void onHistoryLoaded(List<HistoryItem> history);
		void onError(String errorMessage);
	}
	
	public interface GroupedCallback {
		void onGrouped(Map<String, List<HistoryItem>> grouped);
		void onError(String errorMessage);
	}
	
	public interface DeleteCallback {
		void onDeleted(boolean success);
		void onError(String errorMessage);
	}
	
	public interface ClearCallback {
		void onCleared(int deletedCount);
		void onError(String errorMessage);
	}
	
	public interface ExportCallback {
		void onExportResult(String filePath, boolean success);
		void onError(String errorMessage);
	}
	
	public interface ImportCallback {
		void onImportResult(int addedCount, int skippedCount);
		void onError(String errorMessage);
	}
	
	public interface UpdateCallback {
		void onUpdated(boolean success);
		void onError(String errorMessage);
	}
	
	public interface CountCallback {
		void onCount(int count);
	}
	
	public interface FindCallback {
		void onFound(long id);
		void onNotFound();
	}
	
	public interface OptimizeCallback {
		void onOptimized(int optimizedCount, int deletedCount);
		void onError(String errorMessage);
	}
	
	public interface ImportTempCallback {
		void onTempLoaded(int count);
		void onError(String error);
	}
	
	public interface CommitCallback {
		void onCommitResult(int imported, int duplicates);
		void onError(String errorMessage);
	}
	
	public interface ReplaceImportCallback {
		void onSuccess(int importedCount, int skippedCount);
		void onError(String errorMessage);
	}
}