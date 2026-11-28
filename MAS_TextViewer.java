package com.my.rnbarsic;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;

/**
* Класс для отображения текстовых файлов в WebView
*/
public class MAS_TextViewer {
	
	private static final String TAG = "TextViewer";
	private static final int MAX_FILE_SIZE_KB = 500; // 500 KB максимум
	private static final int MAX_DISPLAY_CHARS = 50000; // Лимит отображения
	
	private final Context context;
	private ParserLogger logger;
	
	public MAS_TextViewer(Context context) {
		this.context = context.getApplicationContext();
		this.logger = new ParserLogger(context, TAG);
		logger.log("MAS_TextViewer initialized");
	}
	
	/**
	* Открывает текстовый файл в WebView для просмотра
	* @param file текстовый файл
	* @return true если успешно, false если ошибка
	*/
	public boolean openTextViewer(File file) {
		if (file == null || !file.exists()) {
			logger.logError("File does not exist: " + file, null);
			return false;
		}
		
		if (!file.getName().toLowerCase().endsWith(".txt")) {
			logger.logError("Not a text file: " + file.getName(), null);
			return false;
		}
		
		// Проверка размера файла
		long fileSizeKB = file.length() / 1024;
		if (fileSizeKB > MAX_FILE_SIZE_KB) {
			logger.log("File too large: " + fileSizeKB + " KB");
		}
		
		try {
			String textContent = readTextFile(file);
			String htmlContent = generateHtmlContent(file.getName(), textContent);
			File tempHtml = saveTempHtmlFile(file.getName(), htmlContent);
			
			if (tempHtml != null) {
				openInWebView(tempHtml);
				return true;
			}
			return false;
			
			} catch (IOException e) {
			logger.logError("Error opening text file", e);
			return false;
		}
	}
	
	/**
	* Читает текстовый файл
	*/
	private String readTextFile(File file) throws IOException {
		StringBuilder content = new StringBuilder();
		try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
			String line;
			int charCount = 0;
			while ((line = reader.readLine()) != null) {
				content.append(line).append("\n");
				charCount += line.length() + 1;
				if (charCount > MAX_DISPLAY_CHARS) {
					content.append("\n... [Файл слишком большой, показана только часть] ...\n");
					break;
				}
			}
		}
		return content.toString();
	}
	
	/**
	* Генерирует HTML для отображения текста
	*/
	private String generateHtmlContent(String fileName, String textContent) {
		String escapedFileName = escapeHtml(fileName);
		String escapedContent = escapeHtml(textContent).replace("\n", "<br>");
		
		return "<!DOCTYPE html>\n" +
		"<html>\n" +
		"<head>\n" +
		"    <meta charset=\"UTF-8\">\n" +
		"    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
		"    <title>" + escapedFileName + "</title>\n" +
		"    <style>\n" +
		"        * { margin: 0; padding: 0; box-sizing: border-box; }\n" +
		"        body { \n" +
		"            background: #1a1a2e; \n" +
		"            color: #e0e0e0; \n" +
		"            font-family: 'Courier New', 'Fira Code', monospace; \n" +
		"            font-size: 14px;\n" +
		"            line-height: 1.6;\n" +
		"        }\n" +
		"        .toolbar {\n" +
		"            background: #16213e;\n" +
		"            padding: 12px 16px;\n" +
		"            border-bottom: 1px solid #0f3460;\n" +
		"            display: flex;\n" +
		"            justify-content: space-between;\n" +
		"            align-items: center;\n" +
		"            position: sticky;\n" +
		"            top: 0;\n" +
		"            z-index: 100;\n" +
		"        }\n" +
		"        .filename {\n" +
		"            font-size: 14px;\n" +
		"            color: #88ccff;\n" +
		"            word-break: break-all;\n" +
		"            flex: 1;\n" +
		"        }\n" +
		"        .button {\n" +
		"            background: #4285f4;\n" +
		"            border: none;\n" +
		"            color: white;\n" +
		"            padding: 6px 12px;\n" +
		"            border-radius: 6px;\n" +
		"            cursor: pointer;\n" +
		"            font-size: 12px;\n" +
		"            margin-left: 8px;\n" +
		"        }\n" +
		"        .button:hover {\n" +
		"            background: #5a95f5;\n" +
		"        }\n" +
		"        .button.copy {\n" +
		"            background: #555;\n" +
		"        }\n" +
		"        .button.close {\n" +
		"            background: #d32f2f;\n" +
		"        }\n" +
		"        .button.close:hover {\n" +
		"            background: #f44336;\n" +
		"        }\n" +
		"        .content {\n" +
		"            padding: 20px;\n" +
		"            padding-bottom: 60px;\n" +
		"            white-space: pre-wrap;\n" +
		"            word-wrap: break-word;\n" +
		"        }\n" +
		"        .info {\n" +
		"            background: #0f3460;\n" +
		"            padding: 8px 16px;\n" +
		"            font-size: 12px;\n" +
		"            color: #aaa;\n" +
		"            text-align: center;\n" +
		"            position: fixed;\n" +
		"            bottom: 0;\n" +
		"            left: 0;\n" +
		"            right: 0;\n" +
		"        }\n" +
		"        @media (prefers-color-scheme: light) {\n" +
		"            body { background: #f5f5f5; color: #333; }\n" +
		"            .toolbar { background: #e0e0e0; border-bottom-color: #ccc; }\n" +
		"            .filename { color: #0066cc; }\n" +
		"            .info { background: #ddd; color: #666; }\n" +
		"        }\n" +
		"    </style>\n" +
		"</head>\n" +
		"<body>\n" +
		"    <div class=\"toolbar\">\n" +
		"        <div class=\"filename\">📄 " + escapedFileName + "</div>\n" +
		"        <div>\n" +
		"            <button class=\"button copy\" onclick=\"copyToClipboard()\">📋 Копировать всё</button>\n" +
		"            <button class=\"button close\" onclick=\"closeViewer()\">✕ Закрыть</button>\n" +
		"        </div>\n" +
		"    </div>\n" +
		"    <div class=\"content\">" + escapedContent + "</div>\n" +
		"    <div class=\"info\">\n" +
		"        " + getFileInfoHtml(fileName, textContent.length()) + "\n" +
		"    </div>\n" +
		"    <script>\n" +
		"        function copyToClipboard() {\n" +
		"            var text = " + escapeJavaScriptString(textContent) + ";\n" +
		"            navigator.clipboard.writeText(text).then(function() {\n" +
		"                var btn = document.querySelector('.copy');\n" +
		"                var originalText = btn.textContent;\n" +
		"                btn.textContent = '✅ Скопировано!';\n" +
		"                setTimeout(function() { btn.textContent = originalText; }, 2000);\n" +
		"            }).catch(function() {\n" +
		"                alert('Не удалось скопировать текст');\n" +
		"            });\n" +
		"        }\n" +
		"        function closeViewer() {\n" +
		"            if (window.AndroidTextViewer) {\n" +
		"                window.AndroidTextViewer.close();\n" +
		"            } else if (window.Android) {\n" +
		"                window.Android.closeActivity();\n" +
		"            } else {\n" +
		"                window.history.back();\n" +
		"            }\n" +
		"        }\n" +
		"    </script>\n" +
		"</body>\n" +
		"</html>";
	}
	
	/**
	* Возвращает информацию о файле для отображения
	*/
	private String getFileInfoHtml(String fileName, int charCount) {
		return "📊 " + (charCount / 1024) + " KB, " + "~" + Math.max(1, charCount / 50) + " строк";
	}
	
	/**
	* Экранирует строку для JavaScript
	*/
	private String escapeJavaScriptString(String text) {
		if (text == null) return "";
		return text
		.replace("\\", "\\\\")
		.replace("'", "\\'")
		.replace("\"", "\\\"")
		.replace("\n", "\\n")
		.replace("\r", "\\r");
	}
	
	/**
	* Экранирует HTML специальные символы
	*/
	private String escapeHtml(String text) {
		if (text == null) return "";
		return text
		.replace("&", "&amp;")
		.replace("<", "&lt;")
		.replace(">", "&gt;")
		.replace("\"", "&quot;")
		.replace("'", "&#39;");
	}
	
	/**
	* Сохраняет временный HTML файл
	*/
	private File saveTempHtmlFile(String fileName, String htmlContent) {
		try {
			File cacheDir = context.getCacheDir();
			String sanitizedName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
			File tempHtml = new File(cacheDir, "txt_viewer_" + System.currentTimeMillis() + "_" + sanitizedName + ".html");
			
			try (FileWriter writer = new FileWriter(tempHtml)) {
				writer.write(htmlContent);
			}
			
			// Удаляем старые временные файлы (старше 1 часа)
			cleanOldTempFiles(cacheDir);
			
			return tempHtml;
			
			} catch (IOException e) {
			logger.logError("Error saving temp HTML file", e);
			return null;
		}
	}
	
	/**
	* Очищает старые временные файлы
	*/
	private void cleanOldTempFiles(File cacheDir) {
		File[] files = cacheDir.listFiles();
		if (files == null) return;
		
		long oneHourAgo = System.currentTimeMillis() - 3600000;
		for (File file : files) {
			if (file.getName().startsWith("txt_viewer_") && file.lastModified() < oneHourAgo) {
				boolean deleted = file.delete();
				if (deleted) {
					logger.log("Deleted old temp file: " + file.getName());
				}
			}
		}
	}
	
	/**
	* Открывает HTML файл в WebView
	*/
	private void openInWebView(File htmlFile) {
		Intent intent = new Intent(context, MAS_www.class);
		intent.putExtra("urlkey", "file://" + htmlFile.getAbsolutePath());
		intent.putExtra("list", new ArrayList<>());
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		context.startActivity(intent);
		logger.log("Opened text viewer for: " + htmlFile.getAbsolutePath());
	}
	
	/**
	* Статический метод для быстрого вызова
	*/
	public static boolean showTextFile(Context context, File file) {
		MAS_TextViewer viewer = new MAS_TextViewer(context);
		return viewer.openTextViewer(file);
	}
}