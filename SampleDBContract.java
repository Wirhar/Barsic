package com.my.rnbarsic;

import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteQueryBuilder;
import android.database.Cursor;
import android.database.sqlite.SQLiteQueryBuilder;
import android.provider.BaseColumns;

public final class SampleDBContract {
	private SampleDBContract() {
	}
	public static class Employer implements BaseColumns {
		public static final String TABLE_NAME = "Habi_info";
		public static final String APARCODE = "Apar_code";
		public static final String APARTYPE = "Apar_type";
		public static final String APARPAYMENT = "Apar_payment";
		public static final String APARFLOOR = "Apar_floor";
		public static final String APARYESNO = "Apar_yesno";
		public static final String APARTIME = "Apar_time";
		public static final String SQL_CREATE= "CREATE TABlE " + TABLE_NAME + " (" +
		"Apar_code" + " ТЕХТ, " +
		"Apar_type" + " ТЕХТ, " +
		"Apar_payment" + " ТЕХТ, " +
		"Apar_floor" + " ТЕХТ, " +
		"Apar_yesno" + " ТЕХТ, " +
		"Apar_time" + " ТЕХТ);";
	}
}