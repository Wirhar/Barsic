package com.my.rnbarsic;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * Менеджер для сохранения страниц (закладок).
 * Хранит до 10 страниц с перезаписью по кругу.
 * Файл сохраняется в папке History (внутреннее хранилище).
 */
public class SavedPagesManager {

    private static final String TAG = "SavedPagesManager";
    private static final String SAVED_PAGES_DIR = "History";
    private static final String SAVED_PAGES_FILE = "saved_pages.json";
    private static final int MAX_SAVED_PAGES = 10;

    private final Context context;
    private final File savedPagesFile;
    private final Gson gson;
    private ParserLogger logger;

    /**
     * Модель сохранённой страницы
     */
    public static class SavedPage {
        public String url;
        public String title;
        public long timestamp;

        public SavedPage(String url, String title) {
            this.url = url;
            this.title = title != null && !title.isEmpty() ? title : url;
            this.timestamp = System.currentTimeMillis();
        }

        public String getDisplayTitle() {
            if (title != null && !title.isEmpty() && !title.equals(url)) {
                return title;
            }
            return url;
        }

        public String getShortUrl() {
            if (url == null) return "";
            if (url.length() > 50) return url.substring(0, 47) + "...";
            return url;
        }

        @Override
        public String toString() {
            return getDisplayTitle();
        }
    }

    public SavedPagesManager(Context context) {
        this.context = context.getApplicationContext();
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.logger = new ParserLogger(context, TAG);
        this.savedPagesFile = getSavedPagesFile();
        logger.log("SavedPagesManager initialized, file: " + savedPagesFile.getAbsolutePath());
    }

    /**
     * Возвращает файл для сохранения страниц
     */
    private File getSavedPagesFile() {
        File historyDir = new File(context.getFilesDir(), SAVED_PAGES_DIR);
        if (!historyDir.exists()) {
            historyDir.mkdirs();
            logger.log("History directory created: " + historyDir.getAbsolutePath());
        }
        return new File(historyDir, SAVED_PAGES_FILE);
    }

    /**
     * Сохраняет текущую страницу.
     * Если страница уже есть в списке, она перемещается в начало.
     * Если страниц больше 10, удаляется самая старая.
     */
    public void savePage(String url, String title) {
        if (url == null || url.isEmpty()) {
            logger.log("Cannot save: URL is empty");
            return;
        }

        // Проверяем, что это не системная страница
        if (url.startsWith("about:") || url.startsWith("chrome://") || url.startsWith("file://")) {
            logger.log("Cannot save system page: " + url);
            return;
        }

        List<SavedPage> pages = loadPages();
        logger.log("Current pages count: " + pages.size());

        // Проверяем, есть ли уже такая страница
        SavedPage existing = null;
        for (SavedPage page : pages) {
            if (page.url != null && page.url.equals(url)) {
                existing = page;
                break;
            }
        }

        if (existing != null) {
            // Удаляем существующую запись
            pages.remove(existing);
            logger.log("Removed existing page: " + existing.title);
        }

        // Добавляем новую страницу в начало
        SavedPage newPage = new SavedPage(url, title);
        pages.add(0, newPage);
        logger.log("Added new page: " + newPage.title);

        // Ограничиваем количество
        while (pages.size() > MAX_SAVED_PAGES) {
            SavedPage removed = pages.remove(pages.size() - 1);
            logger.log("Removed oldest page: " + removed.title);
        }

        savePages(pages);
        logger.log("Saved pages count: " + pages.size());
    }

    /**
     * Возвращает список сохранённых страниц
     */
    public List<SavedPage> getSavedPages() {
        return loadPages();
    }

    /**
     * Удаляет страницу по индексу
     */
    public boolean deletePage(int index) {
        List<SavedPage> pages = loadPages();
        if (index < 0 || index >= pages.size()) {
            return false;
        }
        pages.remove(index);
        savePages(pages);
        return true;
    }

    /**
     * Удаляет страницу по URL
     */
    public boolean deletePageByUrl(String url) {
        if (url == null) return false;
        List<SavedPage> pages = loadPages();
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).url != null && pages.get(i).url.equals(url)) {
                pages.remove(i);
                savePages(pages);
                return true;
            }
        }
        return false;
    }

    /**
     * Очищает все сохранённые страницы
     */
    public void clearAll() {
        savePages(new ArrayList<>());
        logger.log("All saved pages cleared");
    }

    /**
     * Загружает страницы из файла
     */
    private List<SavedPage> loadPages() {
        if (!savedPagesFile.exists()) {
            return new ArrayList<>();
        }

        try (FileReader reader = new FileReader(savedPagesFile)) {
            Type listType = new TypeToken<List<SavedPage>>() {}.getType();
            List<SavedPage> pages = gson.fromJson(reader, listType);
            return pages != null ? pages : new ArrayList<>();
        } catch (IOException e) {
            logger.logError("Failed to load saved pages", e);
            return new ArrayList<>();
        } catch (com.google.gson.JsonSyntaxException e) {
            logger.logError("Corrupted saved pages file, creating new", e);
            // Файл повреждён - удаляем и создаём новый
            if (savedPagesFile.exists()) {
                savedPagesFile.delete();
            }
            return new ArrayList<>();
        }
    }

    /**
     * Сохраняет страницы в файл
     */
    private void savePages(List<SavedPage> pages) {
        try (FileWriter writer = new FileWriter(savedPagesFile)) {
            gson.toJson(pages, writer);
            logger.log("Saved " + pages.size() + " pages to file");
        } catch (IOException e) {
            logger.logError("Failed to save pages", e);
        }
    }

    /**
     * Проверяет, есть ли сохранённые страницы
     */
    public boolean hasSavedPages() {
        return !loadPages().isEmpty();
    }

    /**
     * Возвращает количество сохранённых страниц
     */
    public int getCount() {
        return loadPages().size();
    }

    /**
     * Получает максимальное количество страниц для сохранения
     */
    public int getMaxPages() {
        return MAX_SAVED_PAGES;
    }
}