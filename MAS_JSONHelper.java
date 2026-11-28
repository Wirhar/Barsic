package com.my.rnbarsic;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.lang.reflect.Type;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Adler32;
import java.util.zip.CRC32;
import java.util.zip.Checksum;

public class MAS_JSONHelper {
	
	private static final String CHECKSUM_FILE_EXTENSION = ".adler32";
	private static final int DEFAULT_RETRY_COUNT = 3;
	private static final long DEFAULT_RETRY_DELAY_MS = 100;
	private static final int DEFAULT_MAX_FILE_SIZE_MB = 50;
	private static final int DEFAULT_BUFFER_SIZE = 8192;
	private static final int DEFAULT_THREAD_POOL_SIZE = 4;
	private static final String DEFAULT_CHARSET = "UTF-8";
	
	private static volatile LogLevel logLevel = LogLevel.INFO;
	private static volatile LogFormat logFormat = LogFormat.SIMPLE;
	private static Gson globalGson = createDefaultGson();
	
	private static final ThreadPoolExecutor ioExecutor = new ThreadPoolExecutor(
	DEFAULT_THREAD_POOL_SIZE,
	DEFAULT_THREAD_POOL_SIZE * 2,
	60L, TimeUnit.SECONDS,
	new LinkedBlockingQueue<>(100),
	new ThreadPoolExecutor.CallerRunsPolicy()
	);
	
	private static final AtomicLong totalOperations = new AtomicLong(0);
	private static final AtomicLong totalBytesProcessed = new AtomicLong(0);
	
	private static ParserLogger logger;
	private static Context appContext;
	
	public static void initLogger(Context context) {
		if (logger == null && context != null) {
			appContext = context.getApplicationContext();
			logger = new ParserLogger(appContext, "MAS_JSONHelper");
			logger.log("MAS_JSONHelper initialized");
		}
	}
	
	public enum LogLevel { NONE(0), ERROR(1), WARNING(2), INFO(3), DEBUG(4), VERBOSE(5);
		final int level;
		LogLevel(int level) { this.level = level; }
		boolean isLoggable(LogLevel required) { return this.level >= required.level; }
	}
	public enum LogFormat { SIMPLE, DETAILED, JSON }
	public enum ChecksumType { ADLER32, CRC32, MD5 }
	
	public static class JSONHelperConfig {
		private final Context context;
		private final String fileName;
		private final int maxFileSizeMB;
		private final int retryCount;
		private final long retryDelayMs;
		private final boolean enableChecksum;
		private final boolean enableCompression;
		private final int bufferSize;
		private final ChecksumType checksumType;
		private final String charset;
		private final Gson customGson;
		private final boolean prettyPrinting;
		private final boolean validateOnImport;
		private final boolean validateOnExport;
		
		private JSONHelperConfig(Builder builder) {
			this.context = builder.context;
			this.fileName = builder.fileName;
			this.maxFileSizeMB = builder.maxFileSizeMB;
			this.retryCount = builder.retryCount;
			this.retryDelayMs = builder.retryDelayMs;
			this.enableChecksum = builder.enableChecksum;
			this.enableCompression = builder.enableCompression;
			this.bufferSize = builder.bufferSize;
			this.checksumType = builder.checksumType;
			this.charset = builder.charset;
			this.customGson = builder.customGson;
			this.prettyPrinting = builder.prettyPrinting;
			this.validateOnImport = builder.validateOnImport;
			this.validateOnExport = builder.validateOnExport;
		}
		public static class Builder {
			private final Context context;
			private String fileName = "data.json";
			private int maxFileSizeMB = DEFAULT_MAX_FILE_SIZE_MB;
			private int retryCount = DEFAULT_RETRY_COUNT;
			private long retryDelayMs = DEFAULT_RETRY_DELAY_MS;
			private boolean enableChecksum = true;
			private boolean enableCompression = false;
			private int bufferSize = DEFAULT_BUFFER_SIZE;
			private ChecksumType checksumType = ChecksumType.ADLER32;
			private String charset = DEFAULT_CHARSET;
			private Gson customGson = null;
			private boolean prettyPrinting = true;
			private boolean validateOnImport = true;
			private boolean validateOnExport = true;
			public Builder(Context context) { this.context = context.getApplicationContext(); }
			public Builder setFileName(String fileName) { this.fileName = fileName; return this; }
			public Builder setMaxFileSizeMB(int maxFileSizeMB) { this.maxFileSizeMB = maxFileSizeMB; return this; }
			public Builder setRetryCount(int retryCount) { this.retryCount = retryCount; return this; }
			public Builder setRetryDelayMs(long delayMs) { this.retryDelayMs = delayMs; return this; }
			public Builder enableChecksum(boolean enable) { this.enableChecksum = enable; return this; }
			public Builder setChecksumType(ChecksumType type) { this.checksumType = type; return this; }
			public Builder setBufferSize(int bufferSize) { this.bufferSize = bufferSize; return this; }
			public Builder setCharset(String charset) { this.charset = charset; return this; }
			public Builder setCustomGson(Gson gson) { this.customGson = gson; return this; }
			public Builder setPrettyPrinting(boolean prettyPrinting) { this.prettyPrinting = prettyPrinting; return this; }
			public Builder enableValidation(boolean onImport, boolean onExport) { this.validateOnImport = onImport; this.validateOnExport = onExport; return this; }
			public JSONHelperConfig build() { return new JSONHelperConfig(this); }
		}
		public Context getContext() { return context; }
		public String getFileName() { return fileName; }
		public int getMaxFileSizeMB() { return maxFileSizeMB; }
		public int getRetryCount() { return retryCount; }
		public long getRetryDelayMs() { return retryDelayMs; }
		public boolean isChecksumEnabled() { return enableChecksum; }
		public boolean isCompressionEnabled() { return enableCompression; }
		public int getBufferSize() { return bufferSize; }
		public ChecksumType getChecksumType() { return checksumType; }
		public String getCharset() { return charset; }
		public Gson getCustomGson() { return customGson; }
		public boolean isPrettyPrinting() { return prettyPrinting; }
		public boolean shouldValidateOnImport() { return validateOnImport; }
		public boolean shouldValidateOnExport() { return validateOnExport; }
	}
	
	public static class OperationResult<T> {
		private final boolean success;
		private final T data;
		private final String errorMessage;
		private final Exception exception;
		private final long timestamp;
		private final long durationMs;
		private final long bytesProcessed;
		private OperationResult(boolean success, T data, String errorMessage, Exception exception, long durationMs, long bytesProcessed) {
			this.success = success; this.data = data; this.errorMessage = errorMessage; this.exception = exception;
			this.timestamp = System.currentTimeMillis(); this.durationMs = durationMs; this.bytesProcessed = bytesProcessed;
		}
		public static <T> OperationResult<T> success(T data, long durationMs, long bytesProcessed) {
			totalOperations.incrementAndGet(); totalBytesProcessed.addAndGet(bytesProcessed);
			return new OperationResult<>(true, data, null, null, durationMs, bytesProcessed);
		}
		public static <T> OperationResult<T> failure(String errorMessage, Exception exception, long durationMs) {
			totalOperations.incrementAndGet();
			return new OperationResult<>(false, null, errorMessage, exception, durationMs, 0);
		}
		public boolean isSuccess() { return success; }
		public T getData() { return data; }
		public String getErrorMessage() { return errorMessage; }
		public Exception getException() { return exception; }
		public long getTimestamp() { return timestamp; }
		public long getDurationMs() { return durationMs; }
		public long getBytesProcessed() { return bytesProcessed; }
		public String getSpeedFormatted() {
			if (durationMs == 0 || bytesProcessed == 0) return "N/A";
			double speedMBps = (bytesProcessed / 1024.0 / 1024.0) / (durationMs / 1000.0);
			return String.format(Locale.US, "%.2f MB/s", speedMBps);
		}
		@Override public String toString() { return String.format(Locale.US, "OperationResult{success=%s, duration=%dms, speed=%s, error='%s'}", success, durationMs, getSpeedFormatted(), errorMessage); }
	}
	
	public interface OperationCallback<T> { void onResult(OperationResult<T> result); }
	
	public static void setLogLevel(LogLevel level) { logLevel = level != null ? level : LogLevel.INFO; log(LogLevel.INFO, "Log level changed to: " + logLevel); }
	public static void setLogFormat(LogFormat format) { logFormat = format != null ? format : LogFormat.SIMPLE; }
	public static void setGlobalGson(Gson gson) { globalGson = gson != null ? gson : createDefaultGson(); }
	public static void shutdown() { ioExecutor.shutdown(); try { if (!ioExecutor.awaitTermination(5, TimeUnit.SECONDS)) ioExecutor.shutdownNow(); } catch (InterruptedException e) { ioExecutor.shutdownNow(); Thread.currentThread().interrupt(); } }
	public static PerformanceStats getPerformanceStats() { return new PerformanceStats(totalOperations.get(), totalBytesProcessed.get()); }
	
	public static class PerformanceStats {
		public final long totalOperations; public final long totalBytesProcessed; public final String totalDataProcessedFormatted;
		private PerformanceStats(long operations, long bytes) { this.totalOperations = operations; this.totalBytesProcessed = bytes; this.totalDataProcessedFormatted = formatBytes(bytes); }
		private String formatBytes(long bytes) {
			if (bytes < 1024) return bytes + " B";
			if (bytes < 1024 * 1024) return String.format(Locale.US, "%.2f KB", bytes / 1024.0);
			if (bytes < 1024 * 1024 * 1024) return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
			return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
		}
	}
	
	private static void log(LogLevel level, String message) { log(level, message, null); }
	private static void log(LogLevel level, String message, Throwable throwable) {
		if (!logLevel.isLoggable(level)) return;
		String formattedMessage = formatLogMessage(level, message);
		switch (level) {
			case ERROR: Log.e("MAS_JSONHelper", formattedMessage, throwable); break;
			case WARNING: Log.w("MAS_JSONHelper", formattedMessage, throwable); break;
			case INFO: Log.i("MAS_JSONHelper", formattedMessage, throwable); break;
			case DEBUG: Log.d("MAS_JSONHelper", formattedMessage, throwable); break;
			case VERBOSE: Log.v("MAS_JSONHelper", formattedMessage, throwable); break;
			default: Log.d("MAS_JSONHelper", formattedMessage, throwable);
		}
		if (logger != null) {
			if (level == LogLevel.ERROR) logger.logError(message, throwable);
			else logger.log(message);
		}
	}
	private static String formatLogMessage(LogLevel level, String message) {
		switch (logFormat) {
			case DETAILED: return String.format("[%s] [%d] %s", level.name(), System.currentTimeMillis(), message);
			case JSON: return String.format("{\"level\":\"%s\",\"timestamp\":%d,\"message\":\"%s\"}", level.name(), System.currentTimeMillis(), escapeJson(message));
			default: return String.format("[%s] %s", level.name(), message);
		}
	}
	private static String escapeJson(String s) { return s.replace("\"", "\\\"").replace("\n", "\\n"); }
	
	public static <T> OperationResult<Boolean> exportToJSON(JSONHelperConfig config, List<T> dataList) {
		long startTime = System.nanoTime(); long bytesWritten = 0;
		if (config == null) return OperationResult.failure("Config cannot be null", null, 0);
		if (dataList == null) return OperationResult.failure("Data list cannot be null", null, 0);
		try {
			Gson gson = getGson(config);
			File file = new File(config.getContext().getFilesDir(), config.getFileName());
			String jsonString = gson.toJson(dataList);
			bytesWritten = jsonString.getBytes(config.getCharset()).length;
			if (bytesWritten > config.getMaxFileSizeMB() * 1024L * 1024L)
			return OperationResult.failure(String.format(Locale.US, "Data too large: %d MB exceeds limit of %d MB", bytesWritten / (1024*1024), config.getMaxFileSizeMB()), null, (System.nanoTime() - startTime) / 1_000_000);
			if (config.shouldValidateOnExport() && !isValidJSON(jsonString))
			return OperationResult.failure("Generated JSON is invalid", null, (System.nanoTime() - startTime) / 1_000_000);
			writeFile(config, file, jsonString);
			if (config.isChecksumEnabled()) saveChecksumOptimized(config, jsonString);
			long durationMs = (System.nanoTime() - startTime) / 1_000_000;
			return OperationResult.success(true, durationMs, bytesWritten);
			} catch (IOException e) { return OperationResult.failure("IO error: " + e.getMessage(), e, (System.nanoTime() - startTime) / 1_000_000);
		} catch (Exception e) { return OperationResult.failure("Error: " + e.getMessage(), e, (System.nanoTime() - startTime) / 1_000_000); }
	}
	
	public static <T> OperationResult<List<T>> importFromJSON(JSONHelperConfig config, Class<T> dataClass) {
		long startTime = System.nanoTime();
		if (config == null) return OperationResult.failure("Config cannot be null", null, 0);
		try {
			File file = new File(config.getContext().getFilesDir(), config.getFileName());
			if (!file.exists()) return OperationResult.success(new ArrayList<>(), (System.nanoTime() - startTime) / 1_000_000, 0);
			long fileSize = file.length();
			if (fileSize > config.getMaxFileSizeMB() * 1024L * 1024L)
			return OperationResult.failure(String.format(Locale.US, "File too large: %d MB exceeds limit of %d MB", fileSize / (1024*1024), config.getMaxFileSizeMB()), null, (System.nanoTime() - startTime) / 1_000_000);
			String jsonString = readFileOptimized(config, file);
			long bytesRead = jsonString.getBytes(config.getCharset()).length;
			if (config.isChecksumEnabled() && !validateChecksumOptimized(config, jsonString))
			return OperationResult.failure("Checksum validation failed", null, (System.nanoTime() - startTime) / 1_000_000);
			if (config.shouldValidateOnImport() && !isValidJSON(jsonString))
			return OperationResult.failure("Invalid JSON structure", null, (System.nanoTime() - startTime) / 1_000_000);
			Gson gson = getGson(config);
			Type listType = TypeToken.getParameterized(List.class, dataClass).getType();
			List<T> dataList = gson.fromJson(jsonString, listType);
			if (dataList == null) dataList = new ArrayList<>();
			long durationMs = (System.nanoTime() - startTime) / 1_000_000;
			return OperationResult.success(dataList, durationMs, bytesRead);
			} catch (JsonSyntaxException e) { return OperationResult.failure("Invalid JSON syntax: " + e.getMessage(), e, (System.nanoTime() - startTime) / 1_000_000);
			} catch (IOException e) { return OperationResult.failure("IO error: " + e.getMessage(), e, (System.nanoTime() - startTime) / 1_000_000);
		} catch (Exception e) { return OperationResult.failure("Error: " + e.getMessage(), e, (System.nanoTime() - startTime) / 1_000_000); }
	}
	
	public static <T> void exportToJSONAsync(JSONHelperConfig config, List<T> dataList, OperationCallback<Boolean> callback) {
		ioExecutor.submit(() -> { OperationResult<Boolean> result = exportToJSON(config, dataList); if (callback != null) callback.onResult(result); });
	}
	public static <T> void importFromJSONAsync(JSONHelperConfig config, Class<T> dataClass, OperationCallback<List<T>> callback) {
		ioExecutor.submit(() -> { OperationResult<List<T>> result = importFromJSON(config, dataClass); if (callback != null) callback.onResult(result); });
	}
	
	private static Gson getGson(JSONHelperConfig config) { return config.getCustomGson() != null ? config.getCustomGson() : globalGson; }
	private static Gson createDefaultGson() { return new GsonBuilder().setPrettyPrinting().create(); }
	private static void writeFile(JSONHelperConfig config, File file, String content) throws IOException {
		try (FileOutputStream fos = new FileOutputStream(file); BufferedOutputStream bos = new BufferedOutputStream(fos, config.getBufferSize()); OutputStreamWriter osw = new OutputStreamWriter(bos, config.getCharset())) {
			osw.write(content); osw.flush();
		}
	}
	private static String readFileOptimized(JSONHelperConfig config, File file) throws IOException {
		StringBuilder sb = new StringBuilder((int) file.length());
		char[] buffer = new char[config.getBufferSize()];
		try (FileInputStream fis = new FileInputStream(file); BufferedInputStream bis = new BufferedInputStream(fis, config.getBufferSize()); InputStreamReader isr = new InputStreamReader(bis, config.getCharset())) {
			int charsRead; while ((charsRead = isr.read(buffer)) != -1) sb.append(buffer, 0, charsRead);
		}
		return sb.toString();
	}
	private static void saveChecksumOptimized(JSONHelperConfig config, String content) throws IOException {
		String checksum = calculateChecksum(content, config.getChecksumType());
		String checksumFileName = config.getFileName() + CHECKSUM_FILE_EXTENSION;
		File checksumFile = new File(config.getContext().getFilesDir(), checksumFileName);
		writeFile(config, checksumFile, checksum);
	}
	private static boolean validateChecksumOptimized(JSONHelperConfig config, String content) {
		try { String expectedChecksum = readChecksumOptimized(config); if (expectedChecksum == null) return true; String actualChecksum = calculateChecksum(content, config.getChecksumType()); return expectedChecksum.equals(actualChecksum); } catch (Exception e) { return true; }
	}
	private static String readChecksumOptimized(JSONHelperConfig config) throws IOException {
		String checksumFileName = config.getFileName() + CHECKSUM_FILE_EXTENSION;
		File file = new File(config.getContext().getFilesDir(), checksumFileName);
		if (!file.exists()) return null;
		return readFileOptimized(config, file).trim();
	}
	private static String calculateChecksum(String content, ChecksumType type) {
		byte[] data = content.getBytes();
		switch (type) {
			case MD5: return calculateMD5(data);
			case CRC32: Checksum crc32 = new CRC32(); crc32.update(data, 0, data.length); return Long.toHexString(crc32.getValue());
			default: Checksum adler32 = new Adler32(); adler32.update(data, 0, data.length); return Long.toHexString(adler32.getValue());
		}
	}
	private static String calculateMD5(byte[] data) {
		try { MessageDigest md = MessageDigest.getInstance("MD5"); byte[] digest = md.digest(data); StringBuilder sb = new StringBuilder(); for (byte b : digest) sb.append(String.format("%02x", b)); return sb.toString(); } catch (NoSuchAlgorithmException e) { return null; }
	}
	private static boolean isValidJSON(String json) {
		if (json == null || json.trim().isEmpty()) return false;
		try { new Gson().fromJson(json, Object.class); return true; } catch (JsonSyntaxException e) { return false; }
	}
	public static boolean clearJSON(JSONHelperConfig config) {
		try { boolean deleted = config.getContext().deleteFile(config.getFileName()); boolean checksumDeleted = config.getContext().deleteFile(config.getFileName() + CHECKSUM_FILE_EXTENSION); return deleted; } catch (Exception e) { return false; }
	}
	public static boolean isJSONExists(JSONHelperConfig config) { File file = new File(config.getContext().getFilesDir(), config.getFileName()); return file.exists() && file.length() > 0; }
	public static FileInfo getFileInfo(JSONHelperConfig config) {
		File file = new File(config.getContext().getFilesDir(), config.getFileName());
		File checksumFile = new File(config.getContext().getFilesDir(), config.getFileName() + CHECKSUM_FILE_EXTENSION);
		return new FileInfo(file.exists(), file.length(), file.lastModified(), checksumFile.exists());
	}
	public static class FileInfo {
		public final boolean exists; public final long size; public final long lastModified; public final boolean checksumExists;
		private FileInfo(boolean exists, long size, long lastModified, boolean checksumExists) { this.exists = exists; this.size = size; this.lastModified = lastModified; this.checksumExists = checksumExists; }
		public String getSizeFormatted() { if (size < 1024) return size + " B"; if (size < 1024 * 1024) return String.format(Locale.US, "%.2f KB", size / 1024.0); return String.format(Locale.US, "%.2f MB", size / (1024.0 * 1024.0)); }
		@Override public String toString() { return String.format(Locale.US, "FileInfo{exists=%s, size=%s, checksum=%s}", exists, getSizeFormatted(), checksumExists); }
	}
}