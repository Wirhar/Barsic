package com.my.rnbarsic;

import android.Manifest;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.util.SparseBooleanArray;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.AbsListView;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.SimpleAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import libcore.util.NonNull;

public class MAS_History extends AppCompatActivity {
	
	private static final int PAGE_SIZE = 20;
	private static final int PERMISSION_READ_STORAGE = 101;
	private static final int REQUEST_IMPORT_PREVIEW = 1;
	
	private HistoryManager historyManager;
	private ListView booklist;
	private ArrayList<HashMap<String, String>> userlist = new ArrayList<>();
	private SimpleAdapter adapter;
	private int currentOffset = 0;
	private boolean isLoading = false;
	private boolean hasMore = true;
	private ActionMode actionMode;
	private ActivityResultLauncher<Intent> importFileLauncher;
	private ParserLogger logger;
	private ProgressDialog importProgressDialog;
	
	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.solution16_history);
		
		logger = new ParserLogger(this, "MAS_History");
		logger.log("=== onCreate started ===");
		
		importFileLauncher = registerForActivityResult(
		new ActivityResultContracts.StartActivityForResult(),
		result -> {
			if (result.getResultCode() == RESULT_OK && result.getData() != null) {
				Uri uri = result.getData().getData();
				if (uri != null) {
					String mime = getContentResolver().getType(uri);
					if ("application/json".equals(mime) || uri.toString().endsWith(".json")) {
						importJsonDirectly(uri);
						} else {
						Toast.makeText(this, "Пожалуйста, выберите JSON-файл (.json)", Toast.LENGTH_SHORT).show();
					}
				}
			}
		}
		);
		
		Toolbar toolbar = findViewById(R.id.toolbar);
		if (toolbar != null) {
			setSupportActionBar(toolbar);
			if (getSupportActionBar() != null) {
				getSupportActionBar().setTitle("История");
				getSupportActionBar().setDisplayHomeAsUpEnabled(true);
			}
		}
		
		historyManager = HistoryManager.getInstance(this);
		booklist = findViewById(R.id.histlistview);
		
		adapter = new SimpleAdapter(this, userlist,
		android.R.layout.simple_list_item_2,
		new String[]{"Title", "Url"},
		new int[]{android.R.id.text1, android.R.id.text2});
		booklist.setAdapter(adapter);
		
		booklist.setOnItemClickListener((parent, view, position, id) -> {
			if (position < userlist.size()) {
				String url = userlist.get(position).get("Url");
				if (url != null && !url.isEmpty()) {
					Intent intent = new Intent(MAS_History.this, MAS_www.class);
					intent.putExtra("urlkey", url);
					intent.putExtra("list", new ArrayList<>());
					startActivity(intent);
					} else {
					Toast.makeText(this, "Некорректный URL", Toast.LENGTH_SHORT).show();
				}
			}
		});
		
		booklist.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE_MODAL);
		booklist.setMultiChoiceModeListener(new AbsListView.MultiChoiceModeListener() {
			@Override
			public void onItemCheckedStateChanged(ActionMode mode, int position, long id, boolean checked) {
				mode.setTitle(booklist.getCheckedItemCount() + " выбрано");
			}
			
			@Override
			public boolean onCreateActionMode(ActionMode mode, Menu menu) {
				MenuInflater inflater = mode.getMenuInflater();
				inflater.inflate(R.menu.solution16_hist_context_menu, menu);
				actionMode = mode;
				return true;
			}
			
			@Override
			public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return false; }
			
			@Override
			public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
				if (item.getItemId() == R.id.Delete_hist) {
					SparseBooleanArray checked = booklist.getCheckedItemPositions();
					Set<Integer> positions = new HashSet<>();
					for (int i = 0; i < checked.size(); i++) {
						if (checked.valueAt(i)) positions.add(checked.keyAt(i));
					}
					deleteSelected(positions);
					mode.finish();
					return true;
					} else if (item.getItemId() == R.id.select_all_hist) {
					selectAllItems();
					return true;
				}
				return false;
			}
			
			@Override
			public void onDestroyActionMode(ActionMode mode) {
				actionMode = null;
			}
		});
		
		loadNextPage();
		
		booklist.setOnScrollListener(new AbsListView.OnScrollListener() {
			@Override
			public void onScrollStateChanged(AbsListView view, int scrollState) {}
			@Override
			public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
				if (!isLoading && hasMore && (firstVisibleItem + visibleItemCount >= totalItemCount - 3)) {
					loadNextPage();
				}
			}
		});
	}
	
	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		super.onCreateOptionsMenu(menu);
		getMenuInflater().inflate(R.menu.menu_history, menu);
		MenuItem searchItem = menu.findItem(R.id.action_search);
		if (searchItem != null && searchItem.getActionView() instanceof SearchView) {
			SearchView searchView = (SearchView) searchItem.getActionView();
			searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
				@Override
				public boolean onQueryTextSubmit(String query) {
					searchHistory(query);
					return true;
				}
				@Override
				public boolean onQueryTextChange(String newText) {
					if (newText.isEmpty()) reloadAll();
					else searchHistory(newText);
					return true;
				}
			});
		}
		return true;
	}
	
	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		int id = item.getItemId();
		if (id == R.id.action_export) {
			showExportDialog();
			return true;
			} else if (id == R.id.action_import) {
			showImportSourceDialog();
			return true;
			} else if (id == R.id.action_refresh) {
			reloadAll();
			return true;
			} else if (id == R.id.action_clear_all) {
			confirmClearAll();
			return true;
			} else if (id == android.R.id.home) {
			finish();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}
	
	private void showImportSourceDialog() {
		String[] options = {"📁 Внешнее хранилище (выбрать файл)", "📂 Внутреннее хранилище (экспортированные)"};
		new AlertDialog.Builder(this)
		.setTitle("Импорт истории")
		.setItems(options, (dialog, which) -> {
			if (which == 0) {
				Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
				intent.setType("*/*");
				intent.addCategory(Intent.CATEGORY_OPENABLE);
				intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
				requestReadPermissionIfNeeded();
				importFileLauncher.launch(intent);
				} else {
				showInternalFilePicker();
			}
		})
		.setNegativeButton("Отмена", null)
		.show();
	}
	
	private void showInternalFilePicker() {
		File historyDir = new File(getFilesDir(), "History");
		if (!historyDir.exists() || !historyDir.isDirectory()) {
			Toast.makeText(this, "Папка History не найдена. Сначала выполните экспорт.", Toast.LENGTH_LONG).show();
			return;
		}
		File[] jsonFiles = historyDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".json"));
		if (jsonFiles == null || jsonFiles.length == 0) {
			Toast.makeText(this, "Нет JSON-файлов в папке History.\nСначала выполните экспорт.", Toast.LENGTH_LONG).show();
			return;
		}
		String[] fileNames = new String[jsonFiles.length];
		SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
		for (int i = 0; i < jsonFiles.length; i++) {
			fileNames[i] = jsonFiles[i].getName() + "  (" + sdf.format(new Date(jsonFiles[i].lastModified())) + ")";
		}
		new AlertDialog.Builder(this)
		.setTitle("Выберите файл для импорта")
		.setItems(fileNames, (dialog, which) -> importJsonDirectly(Uri.fromFile(jsonFiles[which])))
		.setNegativeButton("Отмена", null)
		.show();
	}
	
	private void importJsonDirectly(Uri uri) {
		new AlertDialog.Builder(this)
		.setTitle("Замена всей истории")
		.setMessage("Импорт заменит текущую историю новыми записями из файла. Продолжить?")
		.setPositiveButton("Заменить", (d, w) -> {
			ProgressDialog progress = new ProgressDialog(this);
			progress.setMessage("Импорт...");
			progress.setCancelable(false);
			progress.show();
			
			historyManager.importJsonAndReplaceAll(uri, this, new HistoryManager.ReplaceImportCallback() {
				@Override
				public void onSuccess(int importedCount, int skippedCount) {
					progress.dismiss();
					Toast.makeText(MAS_History.this,
					"Импортировано: " + importedCount + ", пропущено (невалидные): " + skippedCount,
					Toast.LENGTH_LONG).show();
					reloadAll();
				}
				@Override
				public void onError(String errorMessage) {
					progress.dismiss();
					Toast.makeText(MAS_History.this, "Ошибка: " + errorMessage, Toast.LENGTH_LONG).show();
				}
			});
		})
		.setNegativeButton("Отмена", null)
		.show();
	}
	
	private void searchHistory(String query) {
		currentOffset = 0;
		hasMore = false;
		isLoading = false;
		historyManager.searchHistoryAsync(query, new HistoryManager.HistoryLoadCallback() {
			@Override
			public void onHistoryLoaded(List<HistoryItem> items) {
				userlist.clear();
				for (HistoryItem item : items) {
					HashMap<String, String> map = new HashMap<>();
					map.put("_id", String.valueOf(item.getId()));
					map.put("Title", item.getTitle());
					map.put("Url", item.getUrl());
					userlist.add(map);
				}
				adapter.notifyDataSetChanged();
				updateEmptyView();
			}
			@Override
			public void onError(String errorMessage) {
				Toast.makeText(MAS_History.this, errorMessage, Toast.LENGTH_SHORT).show();
			}
		});
	}
	
	private void showExportDialog() {
		new AlertDialog.Builder(this)
		.setTitle("Экспорт истории")
		.setItems(new String[]{"JSON", "HTML"}, (dialog, which) -> {
			if (which == 0) historyManager.exportToJson(new ExportCallbackImpl());
			else historyManager.exportToHtml(new ExportCallbackImpl());
		})
		.show();
	}
	
	private void confirmClearAll() {
		new AlertDialog.Builder(this)
		.setTitle("Очистка истории")
		.setMessage("Удалить все записи истории?")
		.setPositiveButton("Да", (d, w) -> historyManager.clearAllHistory(new ClearCallbackImpl()))
		.setNegativeButton("Нет", null)
		.show();
	}
	
	private void loadNextPage() {
		if (isLoading) return;
		isLoading = true;
		historyManager.getHistoryPaginatedAsync(currentOffset, PAGE_SIZE, new HistoryManager.HistoryLoadCallback() {
			@Override
			public void onHistoryLoaded(List<HistoryItem> items) {
				runOnUiThread(() -> {
					if (items == null || items.isEmpty()) {
						hasMore = false;
						} else {
						for (HistoryItem item : items) {
							HashMap<String, String> map = new HashMap<>();
							map.put("_id", String.valueOf(item.getId()));
							String title = item.getTitle();
							String url = item.getUrl();
							map.put("Title", (title != null && !title.isEmpty()) ? title : url);
							map.put("Url", url != null ? url : "");
							userlist.add(map);
						}
						adapter.notifyDataSetChanged();
						currentOffset += items.size();
					}
					isLoading = false;
					updateEmptyView();
				});
			}
			@Override
			public void onError(String errorMessage) {
				runOnUiThread(() -> {
					Toast.makeText(MAS_History.this, "Ошибка: " + errorMessage, Toast.LENGTH_SHORT).show();
					isLoading = false;
				});
			}
		});
	}
	
	private void updateEmptyView() {
		View emptyView = findViewById(R.id.emptyviewhist);
		if (emptyView != null) {
			emptyView.setVisibility((!hasMore && userlist.isEmpty()) ? View.VISIBLE : View.GONE);
		}
	}
	
	private void reloadAll() {
		currentOffset = 0;
		hasMore = true;
		userlist.clear();
		adapter.notifyDataSetChanged();
		loadNextPage();
	}
	
	private void deleteSelected(Set<Integer> positions) {
		List<Long> idsToDelete = new ArrayList<>();
		for (int pos : positions) {
			if (pos < userlist.size()) {
				String idStr = userlist.get(pos).get("_id");
				if (idStr != null) {
					try {
						idsToDelete.add(Long.parseLong(idStr));
						} catch (NumberFormatException e) {
						Log.e("MAS_History", "Failed to parse ID: " + idStr, e);
					}
				}
			}
		}
		if (idsToDelete.isEmpty()) {
			if (actionMode != null) actionMode.finish();
			return;
		}
		historyManager.deleteHistoryItems(idsToDelete, new HistoryManager.DeleteCallback() {
			@Override
			public void onDeleted(boolean success) {
				runOnUiThread(() -> {
					if (success) {
						Toast.makeText(MAS_History.this, "Удалено: " + idsToDelete.size(), Toast.LENGTH_SHORT).show();
						reloadAll();
					}
					if (actionMode != null) actionMode.finish();
				});
			}
			@Override
			public void onError(String errorMessage) {
				runOnUiThread(() -> {
					Toast.makeText(MAS_History.this, "Ошибка: " + errorMessage, Toast.LENGTH_SHORT).show();
					if (actionMode != null) actionMode.finish();
				});
			}
		});
	}
	
	private void selectAllItems() {
		for (int i = 0; i < userlist.size(); i++) booklist.setItemChecked(i, true);
		if (actionMode != null) actionMode.setTitle(userlist.size() + " выбрано");
	}
	
	@Override
	protected void onPause() {
		super.onPause();
		logger.log("onPause called");
	}
	
	@Override
	protected void onResume() {
		super.onResume();
		logger.log("onResume called");
	}
	
	@Override
	protected void onStop() {
		super.onStop();
		logger.log("onStop called");
	}
	
	private void requestReadPermissionIfNeeded() {
		logger.log("Checking READ_EXTERNAL_STORAGE permission");
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
			try {
				if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
					logger.log("Permission not granted, requesting");
					requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, PERMISSION_READ_STORAGE);
					} else {
					logger.log("Permission already granted");
				}
				} catch (Exception e) {
				logger.logError("Error checking permission", e);
			}
			} else {
			logger.log("API < 23, no need for permission");
		}
	}
	
	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == PERMISSION_READ_STORAGE && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
			Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
			intent.setType("*/*");
			intent.addCategory(Intent.CATEGORY_OPENABLE);
			intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
			importFileLauncher.launch(intent);
			} else if (requestCode == PERMISSION_READ_STORAGE) {
			Toast.makeText(this, "Для импорта из внешнего хранилища нужно разрешение", Toast.LENGTH_LONG).show();
		}
	}
	
	private class ExportCallbackImpl implements HistoryManager.ExportCallback {
		@Override
		public void onExportResult(String filePath, boolean success) {
			if (success) {
				Toast.makeText(MAS_History.this, "Экспорт завершён: " + filePath, Toast.LENGTH_LONG).show();
				} else {
				Toast.makeText(MAS_History.this, "Ошибка экспорта", Toast.LENGTH_SHORT).show();
			}
		}
		@Override
		public void onError(String errorMessage) {
			runOnUiThread(() -> Toast.makeText(MAS_History.this, "Ошибка: " + errorMessage, Toast.LENGTH_SHORT).show());
		}
	}
	
	private class ClearCallbackImpl implements HistoryManager.ClearCallback {
		@Override
		public void onCleared(int deletedCount) {
			runOnUiThread(() -> {
				Toast.makeText(MAS_History.this, "Удалено записей: " + deletedCount, Toast.LENGTH_SHORT).show();
				reloadAll();
			});
		}
		@Override
		public void onError(String errorMessage) {
			runOnUiThread(() -> Toast.makeText(MAS_History.this, "Ошибка: " + errorMessage, Toast.LENGTH_SHORT).show());
		}
	}
	
	@Override
	protected void onDestroy() {
		super.onDestroy();
		logger.log("onDestroy called");
		logger.close();
	}
}