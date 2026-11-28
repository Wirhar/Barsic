package com.my.rnbarsic;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

public class MAS_DatabaseHelper extends SQLiteOpenHelper {
	private ParserLogger logger;
	private static MAS_DatabaseHelper instance;
	private static final String DATABASE_NAME = "userstore.db";
	private static final int DATABASE_VERSION = 2;
	private static final String TAG = MAS_DatabaseHelper.class.getName();
	private final Context context;
	
	public MAS_DatabaseHelper(Context context) {
		super(context, DATABASE_NAME, null, DATABASE_VERSION);
		this.context = context;
		this.logger = new ParserLogger(context, TAG);
		logger.log("DatabaseHelper constructor, version=" + DATABASE_VERSION);
	}
	
	@Override
	public void onOpen(SQLiteDatabase db) {
		super.onOpen(db);
		logger.log("onOpen called, database path: " + db.getPath());
		Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + MAS_DBContract.Employer.TABLE_NAME, null);
		if (c.moveToFirst()) logger.log("Current record count: " + c.getInt(0));
		c.close();
	}
	
	@Override
	public void onConfigure(SQLiteDatabase db) {
		super.onConfigure(db);
		try {
			db.setForeignKeyConstraintsEnabled(true);
			db.execSQL("PRAGMA busy_timeout = 30000");
			db.setMaximumSize(10 * 1024 * 1024);
		} catch (Exception e) { Log.e(TAG, "Error configuring database", e); }
	}
	
	@Override
	public SQLiteDatabase getWritableDatabase() {
		SQLiteDatabase db = super.getWritableDatabase();
		logger.log("getWritableDatabase called, db path: " + db.getPath());
		return db;
	}
	
	public static synchronized MAS_DatabaseHelper getInstance(Context context) {
		if (instance == null) instance = new MAS_DatabaseHelper(context.getApplicationContext());
		return instance;
	}
	
	public void closeDatabase() { if (instance != null) { instance.close(); instance = null; } }
	
	@Override
	public void onCreate(SQLiteDatabase db) {
		logger.log("=== onCreate called – recreating table! ===");
		try {
			db.execSQL(MAS_DBContract.Employer.SQL_CREATE);
			db.execSQL("CREATE INDEX IF NOT EXISTS idx_timestamp ON " + MAS_DBContract.Employer.TABLE_NAME + " (" + MAS_DBContract.Employer.TIMESTAMP + " DESC)");
			db.execSQL("CREATE INDEX IF NOT EXISTS idx_url ON " + MAS_DBContract.Employer.TABLE_NAME + " (" + MAS_DBContract.Employer.HIST_URL + ")");
			db.execSQL("CREATE INDEX IF NOT EXISTS idx_title ON " + MAS_DBContract.Employer.TABLE_NAME + " (" + MAS_DBContract.Employer.HIST_TITLE + ")");
			db.execSQL("CREATE INDEX IF NOT EXISTS idx_url_timestamp ON " + MAS_DBContract.Employer.TABLE_NAME + " (" + MAS_DBContract.Employer.HIST_URL + ", " + MAS_DBContract.Employer.TIMESTAMP + " DESC)");
			Log.d(TAG, "Database created successfully with all indexes");
		} catch (Exception e) { Log.e(TAG, "Error creating table or indexes", e); }
	}
	
	@Override
	public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
		Log.d(TAG, "Upgrading from " + oldVersion + " to " + newVersion);
		db.beginTransaction();
		try {
			int currentVersion = oldVersion;
			while (currentVersion < newVersion) {
				switch (currentVersion) {
					case 1: migrateFrom1To2(db); break;
					default: db.execSQL("DROP TABLE IF EXISTS " + MAS_DBContract.Employer.TABLE_NAME); onCreate(db); db.setTransactionSuccessful(); return;
				}
				currentVersion++;
			}
			verifyMigration(db, newVersion);
			db.setTransactionSuccessful();
		} catch (Exception e) { Log.e(TAG, "Migration failed", e); db.execSQL("DROP TABLE IF EXISTS " + MAS_DBContract.Employer.TABLE_NAME); onCreate(db); } finally { db.endTransaction(); }
	}
	
	private void migrateFrom1To2(SQLiteDatabase db) {
		if (!tableExists(db, MAS_DBContract.Employer.TABLE_NAME)) { onCreate(db); return; }
		if (!columnExists(db, MAS_DBContract.Employer.TABLE_NAME, MAS_DBContract.Employer.TIMESTAMP)) {
			db.execSQL("ALTER TABLE " + MAS_DBContract.Employer.TABLE_NAME + " ADD COLUMN " + MAS_DBContract.Employer.TIMESTAMP + " INTEGER DEFAULT 0");
		}
		ContentValues values = new ContentValues();
		values.put(MAS_DBContract.Employer.TIMESTAMP, System.currentTimeMillis());
		db.update(MAS_DBContract.Employer.TABLE_NAME, values, MAS_DBContract.Employer.TIMESTAMP + " = 0", null);
		createIndexIfNotExists(db, "idx_timestamp", MAS_DBContract.Employer.TIMESTAMP + " DESC");
		createIndexIfNotExists(db, "idx_url", MAS_DBContract.Employer.HIST_URL);
		createIndexIfNotExists(db, "idx_title", MAS_DBContract.Employer.HIST_TITLE);
		createIndexIfNotExists(db, "idx_url_timestamp", MAS_DBContract.Employer.HIST_URL + ", " + MAS_DBContract.Employer.TIMESTAMP + " DESC");
	}
	
	private boolean tableExists(SQLiteDatabase db, String tableName) {
		Cursor cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", new String[]{tableName});
		boolean exists = cursor.getCount() > 0;
		cursor.close();
		return exists;
	}
	private boolean columnExists(SQLiteDatabase db, String tableName, String columnName) {
		Cursor cursor = db.rawQuery("PRAGMA table_info(" + tableName + ")", null);
		while (cursor.moveToNext()) { if (columnName.equals(cursor.getString(1))) { cursor.close(); return true; } }
		cursor.close(); return false;
	}
	private void createIndexIfNotExists(SQLiteDatabase db, String indexName, String column) {
		try { db.execSQL("CREATE INDEX IF NOT EXISTS " + indexName + " ON " + MAS_DBContract.Employer.TABLE_NAME + " (" + column + ")"); }
		catch (SQLiteException e) { Log.e(TAG, "Failed to create index " + indexName, e); }
	}
	private void verifyMigration(SQLiteDatabase db, int version) { Log.d(TAG, "Verifying database version " + version); }
	@Override public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) { db.execSQL("DROP TABLE IF EXISTS " + MAS_DBContract.Employer.TABLE_NAME); onCreate(db); }
	
	public boolean insertEmployee(HistoryItem objEmp) {
		SQLiteDatabase db = null;
		try {
			db = getWritableDatabase();
			ContentValues cv = new ContentValues();
			cv.put(MAS_DBContract.Employer.HIST_TITLE, objEmp.getTitle());
			cv.put(MAS_DBContract.Employer.HIST_URL, objEmp.getUrl());
			cv.put(MAS_DBContract.Employer.TIMESTAMP, objEmp.getTimestamp());
			return db.insert(MAS_DBContract.Employer.TABLE_NAME, null, cv) != -1;
		} catch (SQLiteException ex) { Log.e(TAG, "Error inserting employee", ex); return false; } finally { if (db != null && db.isOpen()) db.close(); }
	}
	public List<HistoryItem> getAllHistory() {
		List<HistoryItem> historyList = new ArrayList<>();
		SQLiteDatabase db = null; Cursor cursor = null;
		try {
			db = getReadableDatabase();
			cursor = db.query(MAS_DBContract.Employer.TABLE_NAME, new String[]{MAS_DBContract.Employer.HIST_ID, MAS_DBContract.Employer.HIST_TITLE, MAS_DBContract.Employer.HIST_URL, MAS_DBContract.Employer.TIMESTAMP}, null, null, null, null, MAS_DBContract.Employer.TIMESTAMP + " DESC", "100");
			if (cursor != null && cursor.moveToFirst()) {
				do { HistoryItem item = new HistoryItem();
					int idIdx = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_ID);
					int titleIdx = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_TITLE);
					int urlIdx = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_URL);
					int tsIdx = cursor.getColumnIndex(MAS_DBContract.Employer.TIMESTAMP);
					if (idIdx >= 0) item.setId(cursor.getLong(idIdx));
					if (titleIdx >= 0) item.setTitle(cursor.getString(titleIdx));
					if (urlIdx >= 0) item.setUrl(cursor.getString(urlIdx));
					if (tsIdx >= 0) item.setTimestamp(cursor.getLong(tsIdx));
					historyList.add(item);
				} while (cursor.moveToNext());
			}
		} catch (SQLiteException e) { Log.e(TAG, "Error getting history", e); } finally { if (cursor != null) cursor.close(); if (db != null && db.isOpen()) db.close(); }
		return historyList;
	}
	public List<HistoryItem> getHistoryPaginated(int offset, int limit) {
		List<HistoryItem> historyList = new ArrayList<>();
		SQLiteDatabase db = null; Cursor cursor = null;
		try {
			db = getReadableDatabase();
			cursor = db.rawQuery("SELECT * FROM " + MAS_DBContract.Employer.TABLE_NAME + " ORDER BY " + MAS_DBContract.Employer.TIMESTAMP + " DESC LIMIT ? OFFSET ?", new String[]{String.valueOf(limit), String.valueOf(offset)});
			if (cursor != null && cursor.moveToFirst()) {
				do { HistoryItem item = new HistoryItem();
					int idIdx = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_ID);
					int titleIdx = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_TITLE);
					int urlIdx = cursor.getColumnIndex(MAS_DBContract.Employer.HIST_URL);
					int tsIdx = cursor.getColumnIndex(MAS_DBContract.Employer.TIMESTAMP);
					if (idIdx >= 0) item.setId(cursor.getLong(idIdx));
					if (titleIdx >= 0) item.setTitle(cursor.getString(titleIdx));
					if (urlIdx >= 0) item.setUrl(cursor.getString(urlIdx));
					if (tsIdx >= 0) item.setTimestamp(cursor.getLong(tsIdx));
					historyList.add(item);
				} while (cursor.moveToNext());
			}
		} catch (SQLiteException e) { Log.e(TAG, "Error getting paginated history", e); } finally { if (cursor != null) cursor.close(); if (db != null && db.isOpen()) db.close(); }
		return historyList;
	}
	public Integer deletehist(String id) {
		SQLiteDatabase db = null;
		try { db = getWritableDatabase(); return db.delete(MAS_DBContract.Employer.TABLE_NAME, MAS_DBContract.Employer.HIST_ID + " = ?", new String[]{id}); } catch (SQLiteException e) { Log.e(TAG, "Error deleting history item", e); return 0; } finally { if (db != null && db.isOpen()) db.close(); }
	}
	public int deleteMultipleHistory(List<String> ids) {
		if (ids == null || ids.isEmpty()) return 0;
		SQLiteDatabase db = null;
		try {
			db = getWritableDatabase(); db.beginTransaction();
			int totalDeleted = 0;
			for (String id : ids) totalDeleted += db.delete(MAS_DBContract.Employer.TABLE_NAME, MAS_DBContract.Employer.HIST_ID + " = ?", new String[]{id});
			db.setTransactionSuccessful(); return totalDeleted;
		} catch (SQLiteException e) { Log.e(TAG, "Error deleting multiple history items", e); return 0; } finally { if (db != null) { if (db.inTransaction()) db.endTransaction(); if (db.isOpen()) db.close(); } }
	}
	public void addHistoryItem(String title, String url) {
		SQLiteDatabase db = null;
		try {
			db = getWritableDatabase();
			ContentValues values = new ContentValues();
			values.put(MAS_DBContract.Employer.HIST_TITLE, title != null ? title : url);
			values.put(MAS_DBContract.Employer.HIST_URL, url);
			values.put(MAS_DBContract.Employer.TIMESTAMP, System.currentTimeMillis());
			db.insert(MAS_DBContract.Employer.TABLE_NAME, null, values);
		} catch (SQLiteException e) { Log.e(TAG, "Error adding history item", e); } finally { if (db != null && db.isOpen()) db.close(); }
	}
	public void checkIndexUsage() {
		SQLiteDatabase db = getReadableDatabase();
		Cursor cursor = null;
		try {
			cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='index' AND tbl_name='History'", null);
			Log.d(TAG, "=== ИНДЕКСЫ В ТАБЛИЦЕ History ===");
			while (cursor.moveToNext()) { String indexName = cursor.getString(0); Log.d(TAG, "Индекс: " + indexName);
				Cursor status = db.rawQuery("PRAGMA index_info(" + indexName + ")", null);
				while (status.moveToNext()) Log.d(TAG, "  - Колонка: " + status.getString(2) + " (позиция: " + status.getInt(1) + ")");
				status.close();
			}
			db.execSQL("ANALYZE");
		} catch (Exception e) { Log.e(TAG, "Error checking indexes", e); } finally { if (cursor != null) cursor.close(); db.close(); }
	}
	public int deleteOldHistory(int daysToKeep) {
		SQLiteDatabase db = null;
		try {
			db = getWritableDatabase();
			long cutoffTime = System.currentTimeMillis() - (daysToKeep * 24L * 60 * 60 * 1000);
			return db.delete(MAS_DBContract.Employer.TABLE_NAME, MAS_DBContract.Employer.TIMESTAMP + " < ?", new String[]{String.valueOf(cutoffTime)});
		} catch (SQLiteException e) { Log.e(TAG, "Error deleting old history", e); return 0; } finally { if (db != null && db.isOpen()) db.close(); }
	}
	public int getHistoryCount() {
		SQLiteDatabase db = null; Cursor cursor = null;
		try {
			db = getReadableDatabase();
			cursor = db.rawQuery("SELECT COUNT(*) FROM " + MAS_DBContract.Employer.TABLE_NAME, null);
			if (cursor != null && cursor.moveToFirst()) return cursor.getInt(0);
			return 0;
		} catch (SQLiteException e) { Log.e(TAG, "Error getting history count", e); return 0; } finally { if (cursor != null) cursor.close(); if (db != null && db.isOpen()) db.close(); }
	}
}