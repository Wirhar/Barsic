package com.my.rnbarsic;

import android.content.Context;
import android.content.res.XmlResourceParser;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

/**
 * Менеджер для управления списком URL из XML. Хранит URL в файле urls.xml во внутреннем хранилище. Поддерживает добавление, удаление и загрузку.
 */
public class UrlListManager {

  private static final String TAG = "UrlListManager";
  private static final String URLS_DIR = "History";
  private static final String URLS_FILE = "urls.xml";

  private final Context context;
  private final File urlsFile;
  private ParserLogger logger;

  /**
   * Модель записи URL
   */
  public static class UrlEntry {
    public String name;
    public String url;

    public UrlEntry(String name, String url) {
      this.name = name != null && !name.isEmpty() ? name : extractNameFromUrl(url);
      this.url = url;
    }

    private String extractNameFromUrl(String url) {
      if (url == null)
        return "Сайт";
      try {
        android.net.Uri uri = android.net.Uri.parse(url);
        String host = uri.getHost();
        if (host == null)
          return "Сайт";
        host = host.replaceFirst("^www\\.", "");
        String[] parts = host.split("\\.");
        if (parts.length > 0 && !parts[0].isEmpty()) {
          return parts[0];
        }
        return host;
      } catch (Exception e) {
        return "Сайт";
      }
    }

    public String getDisplayName() {
      return name + " - " + url;
    }

    @Override
    public String toString() {
      return getDisplayName();
    }
  }

  public UrlListManager(Context context) {
    this.context = context.getApplicationContext();
    this.logger = new ParserLogger(context, TAG);
    this.urlsFile = getUrlsFile();
    logger.log("UrlListManager initialized, file: " + urlsFile.getAbsolutePath());

    if (!urlsFile.exists()) {
      copyFromResource();
    }
  }

  /**
   * Возвращает файл для хранения URL
   */
  private File getUrlsFile() {
    File historyDir = new File(context.getFilesDir(), URLS_DIR);
    if (!historyDir.exists()) {
      historyDir.mkdirs();
      logger.log("History directory created: " + historyDir.getAbsolutePath());
    }
    return new File(historyDir, URLS_FILE);
  }

  /**
   * Копирует urls.xml из ресурсов во внутреннее хранилище
   */
  private void copyFromResource() {
    try {
      int resId = context.getResources().getIdentifier("urls", "xml", context.getPackageName());
      if (resId == 0) {
        logger.log("No urls.xml resource found, creating empty file");
        createEmptyFile();
        return;
      }

      XmlResourceParser parser = context.getResources().getXml(resId);
      List<UrlEntry> entries = parseXml(parser);
      saveEntries(entries);
      logger.log("Copied " + entries.size() + " entries from resource");
    } catch (Exception e) {
      logger.logError("Failed to copy from resource", e);
      createEmptyFile();
    }
  }

  /**
   * Создаёт пустой файл
   */
  private void createEmptyFile() {
    List<UrlEntry> entries = new ArrayList<>();
    entries.add(new UrlEntry("Yandex", "https://www.yandex.ru/"));
    entries.add(new UrlEntry("Google", "https://www.google.com/"));
    saveEntries(entries);
    logger.log("Created empty file with default entries");
  }

  /**
   * Парсит XML из ресурса
   */
  private List<UrlEntry> parseXml(XmlResourceParser parser)
      throws XmlPullParserException, IOException {
    List<UrlEntry> entries = new ArrayList<>();
    int eventType = parser.getEventType();
    String currentName = null;
    String currentUrl = null;
    String currentTag = null;

    while (eventType != XmlPullParser.END_DOCUMENT) {
      String tagName = parser.getName();
      switch (eventType) {
        case XmlPullParser.START_TAG:
          currentTag = tagName;
          if ("user".equals(tagName)) {
            currentName = null;
            currentUrl = null;
          }
          break;
        case XmlPullParser.TEXT:
          if (currentTag != null) {
            String text = parser.getText();
            if (text != null) {
              text = text.trim();
              if ("name".equals(currentTag)) {
                currentName = text;
              } else if ("url".equals(currentTag)) {
                currentUrl = text;
              }
            }
          }
          break;
        case XmlPullParser.END_TAG:
          if ("user".equals(tagName)) {
            if (currentUrl != null && !currentUrl.isEmpty()) {
              entries.add(new UrlEntry(currentName, currentUrl));
            }
            currentName = null;
            currentUrl = null;
          }
          currentTag = null;
          break;
      }
      eventType = parser.next();
    }
    return entries;
  }

  /**
   * Загружает список URL из файла
   */
  public List<UrlEntry> loadEntries() {
    if (!urlsFile.exists()) {
      logger.log("URL file does not exist, creating from resource");
      copyFromResource();
    }

    try {
      org.xmlpull.v1.XmlPullParserFactory factory = org.xmlpull.v1.XmlPullParserFactory
          .newInstance();
      org.xmlpull.v1.XmlPullParser parser = factory.newPullParser();
      parser.setInput(new java.io.FileReader(urlsFile));

      List<UrlEntry> entries = new ArrayList<>();
      int eventType = parser.getEventType();
      String currentName = null;
      String currentUrl = null;
      String currentTag = null;

      while (eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
        String tagName = parser.getName();
        switch (eventType) {
          case org.xmlpull.v1.XmlPullParser.START_TAG:
            currentTag = tagName;
            if ("user".equals(tagName)) {
              currentName = null;
              currentUrl = null;
            }
            break;
          case org.xmlpull.v1.XmlPullParser.TEXT:
            if (currentTag != null) {
              String text = parser.getText();
              if (text != null) {
                text = text.trim();
                if ("name".equals(currentTag)) {
                  currentName = text;
                } else if ("url".equals(currentTag)) {
                  currentUrl = text;
                }
              }
            }
            break;
          case org.xmlpull.v1.XmlPullParser.END_TAG:
            if ("user".equals(tagName)) {
              if (currentUrl != null && !currentUrl.isEmpty()) {
                entries.add(new UrlEntry(currentName, currentUrl));
              }
              currentName = null;
              currentUrl = null;
            }
            currentTag = null;
            break;
        }
        eventType = parser.next();
      }

      logger.log("Loaded " + entries.size() + " entries from file");
      return entries;

    } catch (Exception e) {
      logger.logError("Failed to load entries", e);
      copyFromResource();
      return loadEntries();
    }
  }

  /**
   * Сохраняет список URL в файл
   */
  public void saveEntries(List<UrlEntry> entries) {
    try {
      StringBuilder xml = new StringBuilder();
      xml.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
      xml.append("<urls>\n");

      for (UrlEntry entry : entries) {
        xml.append("\t<user>\n");
        xml.append("\t\t<name>").append(escapeXml(entry.name)).append("</name>\n");
        xml.append("\t\t<url>").append(escapeXml(entry.url)).append("</url>\n");
        xml.append("\t</user>\n");
      }

      xml.append("</urls>");

      try (Writer writer = new OutputStreamWriter(new FileOutputStream(urlsFile), "UTF-8")) {
        writer.write(xml.toString());
      }

      logger.log("Saved " + entries.size() + " entries to file");

    } catch (Exception e) {
      logger.logError("Failed to save entries", e);
    }
  }

  /**
   * Добавляет новую запись в список
   */
  public void addEntry(String name, String url) {
    if (url == null || url.isEmpty()) {
      logger.log("Cannot add: URL is empty");
      return;
    }

    List<UrlEntry> entries = loadEntries();

    for (UrlEntry entry : entries) {
      if (entry.url != null && entry.url.equals(url)) {
        logger.log("URL already exists: " + url);
        return;
      }
    }

    if (name == null || name.isEmpty()) {
      name = extractNameFromUrl(url);
    }

    entries.add(new UrlEntry(name, url));
    saveEntries(entries);
    logger.log("Added entry: " + name + " - " + url);
  }

  /**
   * Удаляет запись по индексу
   */
  public boolean deleteEntry(int index) {
    List<UrlEntry> entries = loadEntries();
    if (index < 0 || index >= entries.size()) {
      return false;
    }
    UrlEntry removed = entries.remove(index);
    saveEntries(entries);
    logger.log("Deleted entry: " + removed.name + " - " + removed.url);
    return true;
  }

  /**
   * Удаляет запись по URL
   */
  public boolean deleteEntryByUrl(String url) {
    if (url == null)
      return false;
    List<UrlEntry> entries = loadEntries();
    for (int i = 0; i < entries.size(); i++) {
      if (entries.get(i).url != null && entries.get(i).url.equals(url)) {
        entries.remove(i);
        saveEntries(entries);
        logger.log("Deleted entry by URL: " + url);
        return true;
      }
    }
    return false;
  }

  /**
   * Проверяет, существует ли URL в списке
   */
  public boolean containsUrl(String url) {
    if (url == null)
      return false;
    List<UrlEntry> entries = loadEntries();
    for (UrlEntry entry : entries) {
      if (entry.url != null && entry.url.equals(url)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Возвращает количество записей с безопасной обработкой
   */
  public int getCount() {
    try {
      List<UrlEntry> entries = loadEntries();
      return entries != null ? entries.size() : 0;
    } catch (Exception e) {
      logger.logError("Failed to get count", e);
      return 0;
    }
  }

  /**
   * Извлекает имя из URL
   */
  private String extractNameFromUrl(String url) {
    if (url == null)
      return "Сайт";
    try {
      android.net.Uri uri = android.net.Uri.parse(url);
      String host = uri.getHost();
      if (host == null)
        return "Сайт";
      host = host.replaceFirst("^www\\.", "");
      String[] parts = host.split("\\.");
      if (parts.length > 0 && !parts[0].isEmpty()) {
        return parts[0].substring(0, 1).toUpperCase() + parts[0].substring(1);
      }
      return host;
    } catch (Exception e) {
      return "Сайт";
    }
  }

  /**
   * Экранирует XML специальные символы
   */
  private String escapeXml(String text) {
    if (text == null)
      return "";
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;");
  }

  /**
   * Очищает весь список
   */
  public void clearAll() {
    saveEntries(new ArrayList<>());
    logger.log("All entries cleared");
  }

  /**
   * Восстанавливает список из ресурса
   */
  public void restoreFromResource() {
    copyFromResource();
    logger.log("Restored from resource");
  }

}