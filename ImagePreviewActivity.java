package com.my.rnbarsic;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;
import libcore.util.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.viewpager2.widget.ViewPager2;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import libcore.util.NonNull;

public class ImagePreviewActivity extends AppCompatActivity {
	private static final String EXTRA_IMAGE_PATHS = "image_paths";
	private static final String EXTRA_START_POSITION = "start_position";
	private ParserLogger logger;
	private ViewPager2 viewPager;
	private List<String> imagePaths;
	private int currentPosition;
	
	public static void start(AppCompatActivity context, ArrayList<String> imagePaths, int startPosition) {
		Intent intent = new Intent(context, ImagePreviewActivity.class);
		intent.putStringArrayListExtra(EXTRA_IMAGE_PATHS, imagePaths);
		intent.putExtra(EXTRA_START_POSITION, startPosition);
		context.startActivityForResult(intent, 1001);
	}
	
	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		logger = new ParserLogger(this, "ImagePreviewActivity");
		logger.log("onCreate");
		setContentView(R.layout.activity_image_preview);
		
		imagePaths = getIntent().getStringArrayListExtra(EXTRA_IMAGE_PATHS);
		currentPosition = getIntent().getIntExtra(EXTRA_START_POSITION, 0);
		if (imagePaths == null || imagePaths.isEmpty()) {
			logger.log("No images, finishing");
			finish();
			return;
		}
		
		Toolbar toolbar = findViewById(R.id.toolbar);
		setSupportActionBar(toolbar);
		getSupportActionBar().setDisplayHomeAsUpEnabled(true);
		getSupportActionBar().setTitle((currentPosition + 1) + " / " + imagePaths.size());
		
		viewPager = findViewById(R.id.viewPager);
		viewPager.setAdapter(new ImagePagerAdapter());
		viewPager.setCurrentItem(currentPosition, false);
		viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
			@Override
			public void onPageSelected(int position) {
				currentPosition = position;
				getSupportActionBar().setTitle((position + 1) + " / " + imagePaths.size());
				supportInvalidateOptionsMenu();
			}
		});
	}
	
	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		getMenuInflater().inflate(R.menu.menu_image_preview, menu);
		return true;
	}
	
	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		int id = item.getItemId();
		if (id == android.R.id.home) {
			finish();
			return true;
			} else if (id == R.id.action_delete) {
			deleteCurrentFile();
			return true;
			} else if (id == R.id.action_share) {
			shareCurrentFile();
			return true;
			} else if (id == R.id.action_select) {
			selectCurrentFile();
			return true;
			} else if (id == R.id.action_info) {
			showFileInfo();
			return true;
			} else if (id == R.id.action_copy_path) {
			copyPathToClipboard();
			return true;
			} else if (id == R.id.action_open_with) {
			openWithOtherApp();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}
	
	private void selectCurrentFile() {
		String selectedPath = imagePaths.get(currentPosition);
		Intent result = new Intent();
		result.putExtra("selected_file_path", selectedPath);
		setResult(RESULT_OK, result);
		super.finish();
	}
	
	private void deleteCurrentFile() {
		File file = new File(imagePaths.get(currentPosition));
		new AlertDialog.Builder(this)
		.setTitle("Удаление")
		.setMessage("Удалить файл \"" + file.getName() + "\"?\n\nЭто действие нельзя отменить!")
		.setPositiveButton("Удалить", (dialog, which) -> {
			if (file.delete()) {
				imagePaths.remove(currentPosition);
				if (imagePaths.isEmpty()) {
					setResult(RESULT_OK, new Intent().putStringArrayListExtra(EXTRA_IMAGE_PATHS, new ArrayList<>()));
					finish();
					} else {
					if (currentPosition >= imagePaths.size()) {
						currentPosition = imagePaths.size() - 1;
					}
					viewPager.setAdapter(new ImagePagerAdapter());
					viewPager.setCurrentItem(currentPosition, false);
					getSupportActionBar().setTitle((currentPosition + 1) + " / " + imagePaths.size());
					Toast.makeText(this, "Файл удалён", Toast.LENGTH_SHORT).show();
					logger.log("Deleted file: " + file.getAbsolutePath());
				}
				} else {
				Toast.makeText(this, "Не удалось удалить файл", Toast.LENGTH_SHORT).show();
				logger.logError("Failed to delete file: " + file.getAbsolutePath(), null);
			}
		})
		.setNegativeButton("Отмена", null)
		.show();
	}
	
	private void shareCurrentFile() {
		File file = new File(imagePaths.get(currentPosition));
		Uri uri = FileProvider.getUriForFile(this, "com.my.rnbarsic.fileprovider", file);
		Intent shareIntent = new Intent(Intent.ACTION_SEND);
		shareIntent.setType("image/*");
		shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
		shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		startActivity(Intent.createChooser(shareIntent, "Поделиться через"));
		logger.log("Shared file: " + file.getAbsolutePath());
	}
	
	private void showFileInfo() {
		File file = new File(imagePaths.get(currentPosition));
		long fileSize = file.length();
		String sizeStr;
		if (fileSize < 1024) sizeStr = fileSize + " B";
		else if (fileSize < 1024 * 1024) sizeStr = (fileSize / 1024) + " KB";
		else sizeStr = String.format("%.2f MB", fileSize / (1024.0 * 1024.0));
		
		String info = "📄 Имя: " + file.getName() + "\n\n" +
		"📁 Путь: " + file.getAbsolutePath() + "\n" +
		"💾 Размер: " + sizeStr + "\n" +
		"📅 Изменён: " + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss")
		.format(new java.util.Date(file.lastModified()));
		
		new AlertDialog.Builder(this)
		.setTitle("Информация")
		.setMessage(info)
		.setPositiveButton("OK", null)
		.show();
		logger.log("File info shown for: " + file.getName());
	}
	
	private void copyPathToClipboard() {
		ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
		ClipData clip = ClipData.newPlainText("file_path", imagePaths.get(currentPosition));
		clipboard.setPrimaryClip(clip);
		Toast.makeText(this, "Путь скопирован", Toast.LENGTH_SHORT).show();
		logger.log("Copied path to clipboard: " + imagePaths.get(currentPosition));
	}
	
	private void openWithOtherApp() {
		File file = new File(imagePaths.get(currentPosition));
		Uri uri = FileProvider.getUriForFile(this, "com.my.rnbarsic.fileprovider", file);
		Intent intent = new Intent(Intent.ACTION_VIEW);
		intent.setDataAndType(uri, "image/*");
		intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		try {
			startActivity(Intent.createChooser(intent, "Открыть с помощью"));
			logger.log("Opened with external app: " + file.getAbsolutePath());
			} catch (Exception e) {
			Toast.makeText(this, "Нет приложения для открытия", Toast.LENGTH_SHORT).show();
			logger.logError("No app to open file", e);
		}
	}
	
	@Override
	public void finish() {
		Intent result = new Intent();
		result.putStringArrayListExtra(EXTRA_IMAGE_PATHS, new ArrayList<>(imagePaths));
		setResult(RESULT_OK, result);
		super.finish();
	}
	
	private class ImagePagerAdapter extends androidx.viewpager2.adapter.FragmentStateAdapter {
		public ImagePagerAdapter() { super(ImagePreviewActivity.this); }
		@Override public int getItemCount() { return imagePaths.size(); }
		@NonNull @Override
		public androidx.fragment.app.Fragment createFragment(int position) {
			return ImageFragment.newInstance(imagePaths.get(position));
		}
	}
	
	public static class ImageFragment extends androidx.fragment.app.Fragment {
		private static final String ARG_PATH = "path";
		public static ImageFragment newInstance(String path) {
			ImageFragment fragment = new ImageFragment();
			Bundle args = new Bundle();
			args.putString(ARG_PATH, path);
			fragment.setArguments(args);
			return fragment;
		}
		@Override
		public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
			ImageView imageView = new ImageView(getContext());
			imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
			String path = getArguments().getString(ARG_PATH);
			Bitmap bitmap = BitmapFactory.decodeFile(path);
			if (bitmap != null) imageView.setImageBitmap(bitmap);
			else imageView.setImageResource(android.R.drawable.ic_menu_gallery);
			return imageView;
		}
	}
}