package com.my.rnbarsic;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
* Централизованный логгер для парсеров
*/
public class ParserLogger {
	
	private static final String LOG_BASE_DIR = "parsers_logs";
	private static final ConcurrentHashMap<String, FileWriter> writerCache = new ConcurrentHashMap<>();
	
	private final Context context;
	private final String tag;
	private FileWriter writer;
	private File logFile;
	
	public ParserLogger(Context context, String tag) {
		this.context = context.getApplicationContext();
		this.tag = tag;
		initLogFile();
	}
	
	private void initLogFile() {
		try {
			File logDir = new File(context.getFilesDir(), LOG_BASE_DIR);
			if (!logDir.exists()) {
				logDir.mkdirs();
			}
			
			String fileName = tag.toLowerCase() + "_log.txt";
			logFile = new File(logDir, fileName);
			
			if (!logFile.exists()) {
				logFile.createNewFile();
			}
			
			writer = new FileWriter(logFile, true);
			writeHeader();
			
			} catch (IOException e) {
			Log.e("ParserLogger", "Failed to create log file for " + tag, e);
		}
	}
	
	private void writeHeader() {
		try {
			String header = "=== " + tag + " - " +
			new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()) +
			" ===\n";
			writer.write(header);
			writer.flush();
			} catch (IOException e) {
			Log.e("ParserLogger", "Failed to write header", e);
		}
	}
	
	public void log(String message) {
		try {
			if (writer == null) return;
			String timestamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(new Date());
			writer.write(timestamp + " | " + message + "\n");
			writer.flush();
			} catch (IOException e) {
			Log.e("ParserLogger", "Failed to write log", e);
		}
		Log.d(tag, message);
	}
	
	
	public void logError(String message, Throwable e) {
		String errorMsg = "ERROR: " + message + (e != null ? " - " + e.getMessage() : "");
		log(errorMsg);
		Log.e(tag, message, e);
		if (e != null && writer != null) {
			try {
				StringWriter sw = new StringWriter();
				PrintWriter pw = new PrintWriter(sw);
				e.printStackTrace(pw);
				writer.write("Stack trace:\n" + sw.toString() + "\n");
				writer.flush();
			} catch (IOException ignored) {}
		}
	}
	
	public void logInterceptedUrl(String url, String source) {
		log("INTERCEPTED [" + source + "]: " + url);
	}
	
	public void logFoundVideo(String url, String source) {
		log("✅ FOUND VIDEO [" + source + "]: " + url);
	}
	
	public void close() {
		try {
			if (writer != null) {
				writer.write("=== End of log ===\n\n");
				writer.flush();
				writer.close();
				writer = null;
			}
			} catch (IOException e) {
			Log.e("ParserLogger", "Failed to close log", e);
		}
	}
	
	public static void closeAll() {
		for (FileWriter w : writerCache.values()) {
			try {
				w.close();
			} catch (IOException ignored) {}
		}
		writerCache.clear();
	}
	
	public String getLogFilePath() {
		return logFile != null ? logFile.getAbsolutePath() : null;
	}
	
	public void logException(String message, Throwable e) {
		StringWriter sw = new StringWriter();
		PrintWriter pw = new PrintWriter(sw);
		e.printStackTrace(pw);
		log("EXCEPTION: " + message + "\n" + sw.toString());
	}
}