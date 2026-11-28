package com.my.rnbarsic;

import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class JsonFileViewerActivity extends AppCompatActivity {
	private RecyclerView recyclerView;
	private ProgressDialog progressDialog;
	private List<HistoryItem> items = new ArrayList<>();
	private ParserLogger logger;
	
	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_json_viewer);
		logger = new ParserLogger(this, "JsonFileViewer");
		logger.log("onCreate");
		
		Uri fileUri = getIntent().getData();
		if (fileUri == null) {
			Toast.makeText(this, "Файл не указан", Toast.LENGTH_SHORT).show();
			logger.logError("File URI is null", null);
			finish();
			return;
		}
		
		recyclerView = findViewById(R.id.recycler_view);
		recyclerView.setLayoutManager(new LinearLayoutManager(this));
		
		progressDialog = new ProgressDialog(this);
		progressDialog.setMessage("Загрузка JSON...");
		progressDialog.setCancelable(false);
		progressDialog.show();
		
		HistoryManager.getInstance(this).loadJsonFileAsList(fileUri, new HistoryManager.JsonLoadCallback() {
			@Override
			public void onLoaded(List<HistoryItem> list) {
				progressDialog.dismiss();
				items.clear();
				items.addAll(list);
				if (items.isEmpty()) {
					Toast.makeText(JsonFileViewerActivity.this, "Файл не содержит данных", Toast.LENGTH_SHORT).show();
					logger.log("JSON file empty");
					finish();
					return;
				}
				SimpleItemAdapter adapter = new SimpleItemAdapter(items);
				adapter.setOnItemClickListener(position -> {
					HistoryItem item = items.get(position);
					String url = item.getUrl();
					if (url != null && !url.isEmpty()) {
						Intent intent = new Intent(JsonFileViewerActivity.this, MAS_www.class);
						intent.putExtra("urlkey", url);
						intent.putExtra("list", new ArrayList<>());
						startActivity(intent);
						} else {
						Toast.makeText(JsonFileViewerActivity.this, "Некорректный URL", Toast.LENGTH_SHORT).show();
					}
				});
				recyclerView.setAdapter(adapter);
				logger.log("Loaded " + items.size() + " entries from " + fileUri);
			}
			
			@Override
			public void onError(String error) {
				progressDialog.dismiss();
				logger.logError("Failed to load JSON", new Exception(error));
				Toast.makeText(JsonFileViewerActivity.this, "Ошибка: " + error, Toast.LENGTH_SHORT).show();
				finish();
			}
		});
	}
}