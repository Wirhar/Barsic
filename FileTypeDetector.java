package com.my.rnbarsic;

import android.content.Context;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.net.URLDecoder;

public class FileTypeDetector {
	private static final String TAG = "FileTypeDetector";
	private static final int HEADER_SIZE = 2048;
	
	private static final Map<String, String> MAGIC_MAP = new HashMap<>();
	private static final Map<String, String> EXTENSION_MAP = new HashMap<>();
	
	private static ParserLogger logger;
	
	static {
		MAGIC_MAP.put("0000001466747970", "video/mp4");
		MAGIC_MAP.put("0000001866747970", "video/mp4");
		MAGIC_MAP.put("1a45dfa3", "video/webm");
		MAGIC_MAP.put("52494646", "video/x-msvideo");
		MAGIC_MAP.put("000001ba", "video/mpeg");
		MAGIC_MAP.put("000001b3", "video/mpeg");
		MAGIC_MAP.put("66747970", "video/mp4");
		
		MAGIC_MAP.put("ffd8ff", "image/jpeg");
		MAGIC_MAP.put("89504e47", "image/png");
		MAGIC_MAP.put("47494638", "image/gif");
		MAGIC_MAP.put("424d", "image/bmp");
		
		MAGIC_MAP.put("494433", "audio/mpeg");
		MAGIC_MAP.put("fffb", "audio/mpeg");
		MAGIC_MAP.put("664c6143", "audio/flac");
		MAGIC_MAP.put("52494646", "audio/wav");
		
		MAGIC_MAP.put("25504446", "application/pdf");
		MAGIC_MAP.put("504b0304", "application/zip");
		MAGIC_MAP.put("52617221", "application/x-rar");
		MAGIC_MAP.put("7f454c46", "application/octet-stream");
		
		MAGIC_MAP.put("3c3f786d6c", "application/xml");
		MAGIC_MAP.put("3c68746d6c", "text/html");
		MAGIC_MAP.put("7b5c727466", "text/rtf");
		
		EXTENSION_MAP.put(".mp4", "video/mp4");
		EXTENSION_MAP.put(".webm", "video/webm");
		EXTENSION_MAP.put(".avi", "video/x-msvideo");
		EXTENSION_MAP.put(".mpg", "video/mpeg");
		EXTENSION_MAP.put(".mpeg", "video/mpeg");
		EXTENSION_MAP.put(".m3u8", "application/x-mpegURL");
		EXTENSION_MAP.put(".ts", "video/MP2T");
		EXTENSION_MAP.put(".jpg", "image/jpeg");
		EXTENSION_MAP.put(".jpeg", "image/jpeg");
		EXTENSION_MAP.put(".png", "image/png");
		EXTENSION_MAP.put(".gif", "image/gif");
		EXTENSION_MAP.put(".webp", "image/webp");
		EXTENSION_MAP.put(".bmp", "image/bmp");
		EXTENSION_MAP.put(".mp3", "audio/mpeg");
		EXTENSION_MAP.put(".flac", "audio/flac");
		EXTENSION_MAP.put(".wav", "audio/wav");
		EXTENSION_MAP.put(".pdf", "application/pdf");
		EXTENSION_MAP.put(".zip", "application/zip");
		EXTENSION_MAP.put(".rar", "application/x-rar");
		EXTENSION_MAP.put(".apk", "application/vnd.android.package-archive");
		EXTENSION_MAP.put(".txt", "text/plain");
		EXTENSION_MAP.put(".json", "application/json");
		EXTENSION_MAP.put(".xml", "application/xml");
		EXTENSION_MAP.put(".html", "text/html");
		EXTENSION_MAP.put(".css", "text/css");
		EXTENSION_MAP.put(".js", "application/javascript");
	}
	
	private static void initLogger(Context context) {
		if (logger == null && context != null) {
			logger = new ParserLogger(context, TAG);
			logger.log("FileTypeDetector initialized");
		}
	}
	
	public static class FileTypeInfo {
		public final String mimeType;
		public final String extension;
		
		public FileTypeInfo(String mimeType, String extension) {
			this.mimeType = mimeType;
			this.extension = extension;
		}
		
		@Override
		public String toString() {
			return "FileTypeInfo{mimeType='" + mimeType + "', extension='" + extension + "'}";
		}
	}
	
	public static FileTypeInfo detect(String urlString) {
		return detect(urlString, null);
	}
	
	public static FileTypeInfo detect(String urlString, Context context) {
		if (context != null) {
			initLogger(context);
		}
		
		log("Detecting file type for: " + urlString);
		
		HttpURLConnection conn = null;
		InputStream is = null;
		try {
			URL url = new URL(urlString);
			conn = (HttpURLConnection) url.openConnection();
			conn.setRequestMethod("GET");
			conn.setRequestProperty("Range", "bytes=0-" + (HEADER_SIZE - 1));
			conn.setConnectTimeout(15000);
			conn.setReadTimeout(15000);
			conn.connect();
			
			String contentType = conn.getContentType();
			if (contentType != null && contentType.contains(";")) {
				contentType = contentType.split(";")[0].trim();
			}
			log("Content-Type from server: " + contentType);
			
			is = conn.getInputStream();
			byte[] header = new byte[HEADER_SIZE];
			int bytesRead = is.read(header);
			if (bytesRead > 0) {
				String magic = bytesToHex(header, bytesRead);
				String detected = detectByMagic(magic);
				if (detected != null) {
					log("✅ Detected by magic bytes: " + detected + " (hex: " + magic.substring(0, Math.min(16, magic.length())) + "...)");
					String extension = mimeToExtension(detected);
					return new FileTypeInfo(detected, extension);
					} else {
					log("No magic match for hex: " + magic.substring(0, Math.min(20, magic.length())) + "...");
				}
			}
			
			String extFromUrl = getExtensionFromUrlImproved(urlString);
			if (extFromUrl != null && !extFromUrl.isEmpty()) {
				String extMime = extensionToMime(extFromUrl);
				if (extMime != null) {
					log("✅ Using extension from URL: " + extFromUrl + " -> " + extMime);
					return new FileTypeInfo(extMime, extFromUrl);
				}
			}
			
			if (contentType != null && !contentType.equals("application/octet-stream") && !contentType.equals("text/html")) {
				log("Using Content-Type: " + contentType);
				String extension = mimeToExtension(contentType);
				if (extension.equals(".bin") && extFromUrl != null) {
					extension = extFromUrl;
				}
				return new FileTypeInfo(contentType, extension);
			}
			
			String fileName = extractFileNameFromUrl(urlString);
			if (fileName != null && fileName.contains(".")) {
				String ext = fileName.substring(fileName.lastIndexOf('.'));
				String mime = extensionToMime(ext);
				if (mime != null) {
					log("✅ Detected by filename: " + fileName + " -> " + mime);
					return new FileTypeInfo(mime, ext);
				}
			}
			
			log("⚠️ Unknown type, fallback to .bin");
			return new FileTypeInfo("application/octet-stream", ".bin");
			
			} catch (Exception e) {
			logError("Detection failed", e);
			return new FileTypeInfo("application/octet-stream", ".bin");
			} finally {
			try { if (is != null) is.close(); } catch (IOException ignored) {}
			if (conn != null) conn.disconnect();
		}
	}
	
	private static String extractFileNameFromUrl(String url) {
		if (url == null) return null;
		try {
			String decoded = URLDecoder.decode(url, "UTF-8");
			int lastSlash = decoded.lastIndexOf('/');
			if (lastSlash > 0 && lastSlash < decoded.length() - 1) {
				String fileName = decoded.substring(lastSlash + 1);
				int queryIndex = fileName.indexOf('?');
				if (queryIndex > 0) {
					fileName = fileName.substring(0, queryIndex);
				}
				return fileName;
			}
			} catch (Exception e) {
			logError("Failed to extract filename", e);
		}
		return null;
	}
	
	private static String getExtensionFromUrlImproved(String url) {
		if (url == null) return null;
		try {
			url = URLDecoder.decode(url, "UTF-8");
		} catch (Exception ignored) {}
		
		int lastSlash = url.lastIndexOf('/');
		if (lastSlash < 0) return null;
		
		String afterLastSlash = url.substring(lastSlash + 1);
		int queryIndex = afterLastSlash.indexOf('?');
		if (queryIndex > 0) {
			afterLastSlash = afterLastSlash.substring(0, queryIndex);
		}
		
		int dotIndex = afterLastSlash.lastIndexOf('.');
		if (dotIndex > 0 && dotIndex < afterLastSlash.length() - 1) {
			String ext = afterLastSlash.substring(dotIndex).toLowerCase();
			if (ext.length() <= 10) return ext;
		}
		return null;
	}
	
	private static String bytesToHex(byte[] bytes, int len) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < len && i < bytes.length; i++) {
			sb.append(String.format("%02x", bytes[i]));
		}
		return sb.toString();
	}
	
	private static String detectByMagic(String hex) {
		for (Map.Entry<String, String> entry : MAGIC_MAP.entrySet()) {
			if (hex.startsWith(entry.getKey())) {
				return entry.getValue();
			}
		}
		if (hex.startsWith("52494646") && hex.contains("57454250")) {
			return "image/webp";
		}
		if (hex.length() >= 8 && (hex.contains("66747970") || hex.contains("6d6f6f76"))) {
			return "video/mp4";
		}
		if (hex.length() >= 8 && hex.startsWith("25504446")) {
			return "application/pdf";
		}
		return null;
	}
	
	private static String mimeToExtension(String mime) {
		if (mime == null) return ".bin";
		switch (mime) {
			case "video/mp4": return ".mp4";
			case "video/webm": return ".webm";
			case "video/x-msvideo": return ".avi";
			case "video/mpeg": return ".mpg";
			case "image/jpeg": return ".jpg";
			case "image/png": return ".png";
			case "image/gif": return ".gif";
			case "image/webp": return ".webp";
			case "image/bmp": return ".bmp";
			case "audio/mpeg": return ".mp3";
			case "audio/flac": return ".flac";
			case "audio/wav": return ".wav";
			case "application/pdf": return ".pdf";
			case "application/zip": return ".zip";
			case "application/x-rar": return ".rar";
			case "text/html": return ".html";
			case "text/plain": return ".txt";
			case "application/json": return ".json";
			case "application/xml": return ".xml";
			default: return ".bin";
		}
	}
	
	private static String extensionToMime(String ext) {
		if (ext == null) return null;
		String lowerExt = ext.toLowerCase();
		return EXTENSION_MAP.getOrDefault(lowerExt, null);
	}
	
	private static void log(String message) {
		if (logger != null) {
			logger.log(message);
			} else {
			Log.d(TAG, message);
		}
	}
	
	private static void logError(String message, Throwable e) {
		if (logger != null) {
			logger.logError(message, e);
			} else {
			Log.e(TAG, message, e);
		}
	}
}