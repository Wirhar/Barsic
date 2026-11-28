package com.my.rnbarsic;

import android.provider.BaseColumns;

public final class MAS_DBContract {
	private MAS_DBContract() {}
	public static class Employer implements BaseColumns {
		public static final String TABLE_NAME = "History";
		public static final String HIST_ID = "_id";
		public static final String HIST_TITLE = "Title";
		public static final String HIST_URL = "Url";
		public static final String TIMESTAMP = "timestamp";
		public static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " (" +
		HIST_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
		HIST_TITLE + " TEXT, " +
		HIST_URL + " TEXT, " +
		TIMESTAMP + " INTEGER DEFAULT 0); ";
	}
}