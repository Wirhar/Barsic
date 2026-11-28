package com.my.rnbarsic;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

public class MAS_UrlShortcut {
	private static final String TAG = "UrlShortcut";
	private static final String URL_SHORTCUT_PREFIX = "URL_SHORTCUT:";
	private static ParserLogger logger;
	
	public static void initLogger(Context context) {
		if (logger == null && context != null) {
			logger = new ParserLogger(context, TAG);
			logger.log("UrlShortcut logger initialized");
		}
	}
	private static void log(String message) { if (logger != null) logger.log(message); else Log.d(TAG, message); }
	private static void logError(String message, Throwable e) { if (logger != null) logger.logError(message, e); else Log.e(TAG, message, e); }
	
	public static boolean saveUrlShortcut(Context context, String url, String fileName, boolean isExternal) {
		String cleanUrl = url;
		if (cleanUrl != null && cleanUrl.startsWith("URL_SHORTCUT:")) cleanUrl = cleanUrl.substring("URL_SHORTCUT:".length());
		if (cleanUrl == null || cleanUrl.isEmpty()) { Log.e(TAG, "Cannot save shortcut: URL is empty"); return false; }
		try {
			String shortcutFileName = fileName + ".html";
			File outputFile;
			if (isExternal) {
				File dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
				if (!dir.exists()) dir.mkdirs();
				outputFile = new File(dir, shortcutFileName);
				} else {
				File dir = new File(context.getFilesDir(), "downloads");
				if (!dir.exists()) dir.mkdirs();
				outputFile = new File(dir, shortcutFileName);
			}
			String htmlContent = generateWrapperHtml(cleanUrl, fileName);
			try (FileWriter writer = new FileWriter(outputFile)) { writer.write(htmlContent); }
			log("✅ Shortcut saved as HTML: " + outputFile.getAbsolutePath());
			return true;
		} catch (IOException e) { logError("Error saving shortcut", e); return false; }
	}
	
	private static String generateWrapperHtml(String targetUrl, String fileName) {
		String escapedUrl = targetUrl.replace("'", "\\'").replace("\"", "&quot;");
		String displayUrl = targetUrl.length() > 80 ? targetUrl.substring(0, 77) + "..." : targetUrl;
		return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"><title>Ссылка на видео</title><style>*{margin:0;padding:0;box-sizing:border-box;}body{background:linear-gradient(135deg,#1a1a2e 0%,#16213e 100%);font-family:system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;min-height:100vh;display:flex;justify-content:center;align-items:center;padding:20px;}.card{background:rgba(255,255,255,0.1);backdrop-filter:blur(10px);border-radius:24px;padding:32px;max-width:500px;width:100%;box-shadow:0 25px 50px -12px rgba(0,0,0,0.5);border:1px solid rgba(255,255,255,0.2);}.icon{font-size:64px;text-align:center;margin-bottom:24px;}h2{color:white;text-align:center;margin-bottom:16px;font-size:24px;}.url-container{background:rgba(0,0,0,0.3);border-radius:12px;padding:16px;margin:20px 0;word-break:break-all;}.url-text{color:#88ccff;font-size:14px;font-family:monospace;}.button{display:block;width:100%;padding:16px;background:#4285f4;color:white;border:none;border-radius:12px;font-size:18px;font-weight:600;cursor:pointer;text-align:center;text-decoration:none;transition:background 0.3s;margin-bottom:12px;}.button:hover{background:#5a95f5;}.button.secondary{background:#555;}.info{color:#aaa;text-align:center;font-size:12px;margin-top:20px;}</style></head><body><div class=\"card\"><div class=\"icon\">🔗</div><h2>Ссылка на видео</h2><div class=\"url-container\"><div class=\"url-text\">"+displayUrl+"</div></div><button class=\"button\" onclick=\"openInBrowser()\">🌐 Открыть в браузере</button><button class=\"button secondary\" onclick=\"copyUrl()\">📋 Копировать ссылку</button><div class=\"info\">Файл создан: "+new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date())+"<br><span id=\"copyStatus\"></span></div></div><script>var targetUrl='"+escapedUrl+"';function openInBrowser(){window.location.href=targetUrl;}function copyUrl(){navigator.clipboard.writeText(targetUrl).then(function(){var status=document.getElementById('copyStatus');status.textContent='✅ Ссылка скопирована!';status.style.color='#4caf50';setTimeout(function(){status.textContent='';},2000);},function(){var status=document.getElementById('copyStatus');status.textContent='❌ Ошибка копирования';status.style.color='#f44336';});}</script></body></html>";
	}
	
	public static boolean isUrlShortcut(String url) { return url != null && url.startsWith(URL_SHORTCUT_PREFIX); }
	public static String extractOriginalUrl(String wrapperUrl) {
		if (wrapperUrl == null) return null;
		if (wrapperUrl.startsWith(URL_SHORTCUT_PREFIX)) return wrapperUrl.substring(URL_SHORTCUT_PREFIX.length());
		return wrapperUrl;
	}
}