package com.my.rnbarsic;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class TrashManager {
	private static final String TAG = "TrashManager";
	private static final String TRASH_DIR_NAME = "Trash";
	private static final String METADATA_FILE = "trash_metadata.json";
	private static final long AUTO_DELETE_DAYS = 10;
	private static final long AUTO_DELETE_MS = TimeUnit.DAYS.toMillis(AUTO_DELETE_DAYS);
	
	private final Context context;
	private final File trashDir;
	private final File metadataFile;
	private final Gson gson;
	private ParserLogger logger;
	
	public static class TrashItem {
		public String originalPath;
		public String trashFileName;
		public long deletionTime;
		public boolean isDirectory;
		public String originalName;
		
		public TrashItem(String originalPath, String trashFileName, boolean isDirectory, String originalName) {
			this.originalPath = originalPath;
			this.trashFileName = trashFileName;
			this.deletionTime = System.currentTimeMillis();
			this.isDirectory = isDirectory;
			this.originalName = originalName;
		}
	}
	
	public TrashManager(Context context) {
		this.context = context.getApplicationContext();
		this.gson = new GsonBuilder().setPrettyPrinting().create();
		this.logger = new ParserLogger(context, TAG);
		this.trashDir = new File(context.getFilesDir(), TRASH_DIR_NAME);
		this.metadataFile = new File(trashDir, METADATA_FILE);
		ensureTrashDirExists();
		logger.log("TrashManager initialized, trash dir: " + trashDir.getAbsolutePath());
	}
	
	private void ensureTrashDirExists() {
		if (!trashDir.exists()) {
			boolean created = trashDir.mkdirs();
			logger.log("Trash directory created: " + created);
		}
	}
	
	/**
	* Перемещает файл или папку в корзину
	* @param source исходный файл
	* @return true если успешно, false иначе
	*/
	public boolean moveToTrash(File source) {
		if (source == null || !source.exists()) {
			logger.log("moveToTrash: source does not exist: " + source);
			return false;
		}
		
		// Генерируем уникальное имя в корзине (время_имя)
		String uniqueName = System.currentTimeMillis() + "_" + source.getName();
		File dest = new File(trashDir, uniqueName);
		
		boolean moved = source.renameTo(dest);
		if (!moved) {
			logger.logError("moveToTrash: rename failed for " + source.getAbsolutePath(), null);
			return false;
		}
		
		// Сохраняем метаданные
		TrashItem item = new TrashItem(source.getAbsolutePath(), uniqueName, source.isDirectory(), source.getName());
		List<TrashItem> items = loadMetadata();
		items.add(item);
		saveMetadata(items);
		
		logger.log("Moved to trash: " + source.getAbsolutePath() + " -> " + dest.getAbsolutePath());
		return true;
	}
	
	/**
	* Восстанавливает файл из корзины
	* @param trashFileName имя файла внутри корзины
	* @return true если успешно
	*/
	public boolean restoreFromTrash(String trashFileName) {
		File trashFile = new File(trashDir, trashFileName);
		if (!trashFile.exists()) {
			logger.log("restoreFromTrash: file not found in trash: " + trashFileName);
			return false;
		}
		
		List<TrashItem> items = loadMetadata();
		TrashItem target = null;
		for (TrashItem item : items) {
			if (item.trashFileName.equals(trashFileName)) {
				target = item;
				break;
			}
		}
		
		if (target == null) {
			logger.log("restoreFromTrash: no metadata for " + trashFileName);
			return false;
		}
		
		File original = new File(target.originalPath);
		// Проверяем, существует ли уже файл по оригинальному пути
		if (original.exists()) {
			// Добавляем суффикс "restored"
			String parent = original.getParent();
			String name = original.getName();
			String base, ext;
			int dot = name.lastIndexOf('.');
			if (dot > 0) {
				base = name.substring(0, dot);
				ext = name.substring(dot);
				} else {
				base = name;
				ext = "";
			}
			String newName = base + "_restored" + ext;
			original = new File(parent, newName);
			logger.log("Original path exists, restoring as: " + original.getName());
		}
		
		boolean restored = trashFile.renameTo(original);
		if (restored) {
			items.remove(target);
			saveMetadata(items);
			logger.log("Restored: " + trashFileName + " -> " + original.getAbsolutePath());
			} else {
			logger.logError("Restore failed for " + trashFileName, null);
		}
		return restored;
	}
	
	/**
	* Удаляет файл из корзины навсегда
	*/
	public boolean deletePermanently(String trashFileName) {
		File trashFile = new File(trashDir, trashFileName);
		boolean deleted = deleteRecursive(trashFile);
		if (deleted) {
			List<TrashItem> items = loadMetadata();
			items.removeIf(item -> item.trashFileName.equals(trashFileName));
			saveMetadata(items);
			logger.log("Permanently deleted from trash: " + trashFileName);
			} else {
			logger.logError("Failed to delete permanently: " + trashFileName, null);
		}
		return deleted;
	}
	
	/**
	* Удаляет все файлы, срок хранения которых превышает AUTO_DELETE_DAYS
	*/
	public void cleanupOldFiles() {
		List<TrashItem> items = loadMetadata();
		long now = System.currentTimeMillis();
		List<String> toDelete = new ArrayList<>();
		for (TrashItem item : items) {
			if (now - item.deletionTime > AUTO_DELETE_MS) {
				toDelete.add(item.trashFileName);
			}
		}
		for (String fileName : toDelete) {
			deletePermanently(fileName);
		}
		if (!toDelete.isEmpty()) {
			logger.log("Cleaned up " + toDelete.size() + " old trash items");
		}
	}
	
	/**
	* Полностью очищает корзину (все файлы)
	*/
	public void emptyTrash() {
		File[] files = trashDir.listFiles();
		if (files != null) {
			for (File f : files) {
				if (f.getName().equals(METADATA_FILE)) continue;
				deleteRecursive(f);
			}
		}
		// Очищаем метаданные
		saveMetadata(new ArrayList<>());
		logger.log("Trash emptied completely");
	}
	
	/**
	* Возвращает список всех элементов в корзине
	*/
	public List<TrashItem> getTrashContents() {
		return loadMetadata();
	}
	
	private List<TrashItem> loadMetadata() {
		if (!metadataFile.exists()) return new ArrayList<>();
		try (FileReader reader = new FileReader(metadataFile)) {
			Type listType = new TypeToken<List<TrashItem>>() {}.getType();
			List<TrashItem> items = gson.fromJson(reader, listType);
			return items != null ? items : new ArrayList<>();
			} catch (IOException e) {
			logger.logError("Failed to load trash metadata (IO)", e);
			return new ArrayList<>();
			} catch (com.google.gson.JsonSyntaxException e) {
			// Файл повреждён – удаляем его и начинаем с пустой корзиной
			logger.logError("Trash metadata corrupted, deleting file", e);
			if (metadataFile.exists()) metadataFile.delete();
			return new ArrayList<>();
		}
	}
	
	private void saveMetadata(List<TrashItem> items) {
		try (FileWriter writer = new FileWriter(metadataFile)) {
			gson.toJson(items, writer);
			} catch (IOException e) {
			logger.logError("Failed to save trash metadata", e);
		}
	}
	
	private boolean deleteRecursive(File file) {
		if (file == null) return false;
		if (file.isDirectory()) {
			File[] children = file.listFiles();
			if (children != null) {
				for (File child : children) {
					deleteRecursive(child);
				}
			}
		}
		return file.delete();
	}
	
	public File getTrashDir() {
		return trashDir;
	}
	
}