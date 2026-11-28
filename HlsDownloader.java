package com.my.rnbarsic;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class HlsDownloader {
	private static final String TAG = "HlsDownloader";
	private final Context context;
	private final ExecutorService executor = Executors.newSingleThreadExecutor();
	private HlsCallback callback;
	private volatile boolean cancelled = false;
	private String sourceName = "video";
	private ParserLogger logger;
	
	public interface HlsCallback {
		void onStart();
		void onProgress(int percent);
		void onSuccess(File outputFile);
		void onError(String error);
	}
	
	public HlsDownloader(Context context) {
		this.context = context.getApplicationContext();
		this.logger = new ParserLogger(context, TAG);
		logger.log("HlsDownloader initialized");
	}
	
	public void setCallback(HlsCallback callback) {
		this.callback = callback;
	}
	
	public void setSourceName(String sourceName) {
		this.sourceName = (sourceName != null && !sourceName.isEmpty()) ? sourceName : "video";
	}
	
	public void downloadAndConvert(String m3u8Url, String fileName) {
		executor.execute(() -> {
			cancelled = false;
			safeCallbackStart();
			try {
				String m3u8Content = downloadString(m3u8Url);
				if (m3u8Content == null) {
					safeCallbackError("Failed to download m3u8 playlist");
					return;
				}
				
				List<String> segmentUrls = extractSegmentUrls(m3u8Content, m3u8Url);
				if (segmentUrls.isEmpty()) {
					safeCallbackError("No TS segments found in playlist");
					return;
				}
				
				File tempDir = new File(context.getCacheDir(), "hls_temp_" + System.currentTimeMillis());
				if (!tempDir.mkdirs()) {
					safeCallbackError("Cannot create temp dir");
					return;
				}
				
				List<File> segmentFiles = new ArrayList<>();
				int total = segmentUrls.size();
				int downloaded = 0;
				
				for (int i = 0; i < total; i++) {
					if (cancelled) {
						deleteDir(tempDir);
						safeCallbackError("Download cancelled");
						return;
					}
					String segUrl = segmentUrls.get(i);
					File segFile = new File(tempDir, String.format("seg_%05d.ts", i));
					boolean ok = downloadFile(segUrl, segFile);
					if (!ok) {
						deleteDir(tempDir);
						safeCallbackError("Failed to download segment " + i);
						return;
					}
					segmentFiles.add(segFile);
					downloaded = i + 1;
					int percent = (downloaded * 100) / total;
					safeCallbackProgress(percent);
				}
				
				String baseFileName;
				if (fileName != null && !fileName.isEmpty()) {
					baseFileName = fileName;
					} else {
					baseFileName = sourceName.replaceAll("[^a-zA-Z0-9._-]", "_");
				}
				String timestamp = String.valueOf(System.currentTimeMillis());
				String finalFileName = baseFileName + "_" + timestamp + ".ts";
				File outputFile = new File(getOutputDir(), finalFileName);
				
				if (!mergeTsFiles(segmentFiles, outputFile)) {
					deleteDir(tempDir);
					safeCallbackError("Failed to merge TS segments");
					return;
				}
				
				deleteDir(tempDir);
				safeCallbackSuccess(outputFile);
				logger.log("HLS download and merge completed: " + outputFile.getAbsolutePath());
				
				} catch (Exception e) {
				logger.logException("Download error", e);
				safeCallbackError("Error: " + e.getMessage());
			}
		});
	}
	
	public void cancel() {
		cancelled = true;
		logger.log("Download cancelled by user");
	}
	
	private File getOutputDir() {
		File dir = new File(context.getFilesDir(), "downloads");
		if (!dir.exists()) dir.mkdirs();
		return dir;
	}
	
	private String downloadString(String urlString) throws Exception {
		OkHttpClient client = new OkHttpClient.Builder().followRedirects(true).build();
		Request request = new Request.Builder().url(urlString).build();
		try (Response response = client.newCall(request).execute()) {
			if (!response.isSuccessful()) return null;
			return response.body() != null ? response.body().string() : null;
		}
	}
	
	private boolean downloadFile(String urlString, File destination) {
		try {
			OkHttpClient client = new OkHttpClient.Builder().followRedirects(true).build();
			Request request = new Request.Builder().url(urlString).build();
			try (Response response = client.newCall(request).execute()) {
				if (!response.isSuccessful()) return false;
				try (InputStream is = response.body().byteStream();
				FileOutputStream fos = new FileOutputStream(destination)) {
					byte[] buffer = new byte[8192];
					int len;
					while ((len = is.read(buffer)) != -1) {
						if (cancelled) return false;
						fos.write(buffer, 0, len);
					}
					fos.flush();
				}
				return true;
			}
			} catch (Exception e) {
			logger.logError("Download error for " + urlString, e);
			return false;
		}
	}
	
	private List<String> extractSegmentUrls(String m3u8Content, String baseUrl) {
		List<String> segments = new ArrayList<>();
		String basePath = getBasePath(baseUrl);
		Pattern pattern = Pattern.compile("^([^#].*\\.ts)$", Pattern.MULTILINE);
		Matcher matcher = pattern.matcher(m3u8Content);
		while (matcher.find()) {
			String seg = matcher.group(1).trim();
			if (!seg.startsWith("http")) {
				if (seg.startsWith("/")) {
					seg = getHost(baseUrl) + seg;
					} else {
					seg = basePath + seg;
				}
			}
			segments.add(seg);
		}
		if (segments.isEmpty()) {
			Pattern extinfPattern = Pattern.compile("#EXTINF:[^\\n]*\\n([^\\n]+\\.ts)");
			Matcher extinfMatcher = extinfPattern.matcher(m3u8Content);
			while (extinfMatcher.find()) {
				String seg = extinfMatcher.group(1).trim();
				if (!seg.startsWith("http")) {
					if (seg.startsWith("/")) {
						seg = getHost(baseUrl) + seg;
						} else {
						seg = basePath + seg;
					}
				}
				segments.add(seg);
			}
		}
		return segments;
	}
	
	private String getBasePath(String url) {
		int lastSlash = url.lastIndexOf('/');
		if (lastSlash > 0) {
			return url.substring(0, lastSlash + 1);
		}
		return url;
	}
	
	private String getHost(String url) {
		try {
			URL u = new URL(url);
			return u.getProtocol() + "://" + u.getHost();
			} catch (Exception e) {
			return "";
		}
	}
	
	private boolean mergeTsFiles(List<File> segments, File output) {
		try (FileOutputStream fos = new FileOutputStream(output)) {
			byte[] buffer = new byte[65536];
			for (File seg : segments) {
				try (InputStream is = new BufferedInputStream(new java.io.FileInputStream(seg))) {
					int len;
					while ((len = is.read(buffer)) != -1) {
						if (cancelled) return false;
						fos.write(buffer, 0, len);
					}
				}
			}
			fos.flush();
			return true;
			} catch (Exception e) {
			logger.logError("Merge failed", e);
			return false;
		}
	}
	
	private void deleteDir(File dir) {
		if (dir != null && dir.exists()) {
			File[] files = dir.listFiles();
			if (files != null) {
				for (File f : files) {
					if (f.isDirectory()) deleteDir(f);
					else f.delete();
				}
			}
			dir.delete();
		}
	}
	
	private void safeCallbackStart() {
		if (callback != null) {
			executor.execute(() -> callback.onStart());
		}
	}
	
	private void safeCallbackProgress(int percent) {
		if (callback != null) {
			executor.execute(() -> callback.onProgress(percent));
		}
	}
	
	private void safeCallbackSuccess(File output) {
		if (callback != null) {
			executor.execute(() -> callback.onSuccess(output));
		}
	}
	
	private void safeCallbackError(String error) {
		if (callback != null) {
			executor.execute(() -> callback.onError(error));
		}
	}
}