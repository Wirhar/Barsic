package com.my.rnbarsic;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

  private static final int REQUEST_CODE_STORAGE = 100;
  private static final String PREF_NAME = "main_activity_prefs";
  private static final String KEY_PASSWORD = "saved_password";
  private static final String KEY_IS_LOCKED = "is_locked";

  private LockableViewPagerWrapper viewPagerWrapper;
  private CardView cardSave;
  private CardView cardSaveParsing;
  private EditText urlInput;
  private Spinner storageSpinner;
  private TextView inputIcon;
  private View downloadSection;

  private ParserLogger logger;
  private MAS_FileDownloadManager downloadManager;
  private SharedPreferences prefs;

  private String[] storageOptions = { "Внутреннее хранилище", "Внешняя память (Downloads)" };
  private boolean isLocked = true;
  private String savedPassword = null;
  private boolean passwordControlsVisible = false;

  // Фрагменты - порядок слева направо:
  // 0 - Календарь (карточка), 1 - Электродвигателя, 2 - Калькулятор (ЦЕНТР), 3 - Меню действий
  private CalendarCardFragment calendarCardFragment; // position 0 - Календарь (САМЫЙ ЛЕВЫЙ, КАРТОЧКА)
  private EmptyFragment emptyFragment; // position 1 - Электродвигателя
  private CalculatorFragment calculatorFragment; // position 2 - Калькулятор (ЦЕНТР)
  private MenuActionsFragment menuActionsFragment; // position 3 - Меню действий (САМЫЙ ПРАВЫЙ)

  // Текущая позиция (по умолчанию калькулятор - position 2)
  private int currentPosition = 2;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    try {
      setContentView(R.layout.activity_main);
    } catch (Exception e) {
      e.printStackTrace();
      Toast.makeText(this, "Ошибка загрузки разметки: " + e.getMessage(), Toast.LENGTH_LONG).show();
      finish();
      return;
    }

    try {
      logger = new ParserLogger(this, "MainActivity");
      logger.log("onCreate started");
    } catch (Exception e) {
      e.printStackTrace();
    }

    try {
      prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
      savedPassword = prefs.getString(KEY_PASSWORD, null);
      if (savedPassword != null && !savedPassword.isEmpty()) {
        isLocked = true;
        prefs.edit().putBoolean(KEY_IS_LOCKED, true).apply();
      } else {
        isLocked = false;
        prefs.edit().putBoolean(KEY_IS_LOCKED, false).apply();
      }
    } catch (Exception e) {
      e.printStackTrace();
      savedPassword = null;
      isLocked = false;
    }

    try {
      downloadManager = new MAS_FileDownloadManager(this);
      downloadManager.setCallback(new MAS_FileDownloadManager.DownloadCallback() {
        @Override
        public void onStart(String fileName) {
          runOnUiThread(() -> Toast
              .makeText(MainActivity.this, "📥 Начало загрузки: " + fileName, Toast.LENGTH_SHORT)
              .show());
        }

        @Override
        public void onProgress(int percent) {
        }

        @Override
        public void onSuccess(File file) {
          runOnUiThread(() -> Toast
              .makeText(MainActivity.this, "✅ Файл сохранён: " + file.getName(), Toast.LENGTH_LONG)
              .show());
        }

        @Override
        public void onError(String error) {
          runOnUiThread(() -> Toast
              .makeText(MainActivity.this, "❌ Ошибка: " + error, Toast.LENGTH_LONG).show());
        }

        @Override
        public void onCancel() {
          runOnUiThread(() -> Toast
              .makeText(MainActivity.this, "Загрузка отменена", Toast.LENGTH_SHORT).show());
        }
      });
    } catch (Exception e) {
      e.printStackTrace();
    }

    initViews();
    setupViewPager();
    setupListeners();
    setupSpinner();
    checkPermissions();
    updateLockState();
    updatePasswordControlsVisibility();
  }

  private void initViews() {
    viewPagerWrapper = findViewById(R.id.cardsViewPager);
    cardSave = findViewById(R.id.cardSave);
    cardSaveParsing = findViewById(R.id.cardSaveParsing);
    urlInput = findViewById(R.id.urlInput);
    storageSpinner = findViewById(R.id.storageSpinner);
    inputIcon = findViewById(R.id.inputIcon);
    downloadSection = findViewById(R.id.downloadSection);

    if (downloadSection != null) {
      downloadSection.setVisibility(View.GONE);
    }
  }

  private void setupViewPager() {
    // Создаём фрагменты в правильном порядке (слева направо)
    calendarCardFragment = new CalendarCardFragment(); // position 0 - Календарь (САМЫЙ ЛЕВЫЙ, КАРТОЧКА)
    emptyFragment = new EmptyFragment(); // position 1 - Электродвигателя
    calculatorFragment = new CalculatorFragment(); // position 2 - Калькулятор (ЦЕНТР)
    menuActionsFragment = new MenuActionsFragment(); // position 3 - Меню действий (САМЫЙ ПРАВЫЙ)

    ViewPagerAdapter adapter = new ViewPagerAdapter(this);
    viewPagerWrapper.setAdapter(adapter);
    viewPagerWrapper.setUserInputEnabled(true);

    // Устанавливаем начальную позицию на калькулятор (position 2)
    currentPosition = 2;
    viewPagerWrapper.setCurrentItem(2, false);

    viewPagerWrapper.post(() -> {
      ViewGroup.LayoutParams params = viewPagerWrapper.getLayoutParams();
      params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
      viewPagerWrapper.setLayoutParams(params);
    });

    viewPagerWrapper.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
      @Override
      public void onPageSelected(int position) {
        super.onPageSelected(position);

        // Блокируем только переход на Меню действий (position 3) при блокировке
        // Календарь (0) и Электродвигателя (1) доступны всегда
        if (isLocked && position == 3) {
          viewPagerWrapper.setCurrentItem(currentPosition, false);
          if (logger != null) {
            logger.log("Blocked navigation to menu, returned to position: " + currentPosition);
          }
          return;
        }

        currentPosition = position;

        updateDownloadSectionVisibility(position);

        if (logger != null) {
          String pageName;
          switch (position) {
            case 0:
              pageName = "Calendar (Карточка)";
              break;
            case 1:
              pageName = "Empty (Электродвигателя)";
              break;
            case 2:
              pageName = "Calculator";
              break;
            case 3:
              pageName = "Menu Actions";
              break;
            default:
              pageName = "Unknown";
          }
          logger.log("Page changed to: " + pageName);
        }
      }
    });
  }

  private void updateDownloadSectionVisibility(int position) {
    // Показываем загрузку по ссылке только на вкладках:
    // position 2 - Калькулятор
    // position 3 - Меню действий
    boolean showDownload = (position == 2 || position == 3);
    if (downloadSection != null) {
      downloadSection.setVisibility(showDownload ? View.VISIBLE : View.GONE);
    }
    if (logger != null) {
      logger.log("Download section visibility: " + (showDownload ? "VISIBLE" : "GONE")
          + " (position: " + position + ")");
    }
  }

  private class ViewPagerAdapter extends FragmentStateAdapter {
    public ViewPagerAdapter(@NonNull FragmentActivity fragmentActivity) {
      super(fragmentActivity);
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
      switch (position) {
        case 0:
          return calendarCardFragment;
        case 1:
          return emptyFragment;
        case 2:
          return calculatorFragment;
        case 3:
          return menuActionsFragment;
        default:
          return calculatorFragment;
      }
    }

    @Override
    public int getItemCount() {
      return 4;
    }
  }

  private void setupListeners() {
    if (cardSave != null) {
      cardSave.setOnClickListener(v -> {
        if (isLocked) {
          showUnlockDialog();
          return;
        }
        if (logger != null)
          logger.log("Save direct");
        String url = urlInput != null ? urlInput.getText().toString().trim() : "";
        if (url.isEmpty()) {
          Toast.makeText(this, "Введите ссылку", Toast.LENGTH_SHORT).show();
          return;
        }
        performDownload(url, false);
      });
    }

    if (cardSaveParsing != null) {
      cardSaveParsing.setOnClickListener(v -> {
        if (isLocked) {
          showUnlockDialog();
          return;
        }
        if (logger != null)
          logger.log("Save with parsing");
        String url = urlInput != null ? urlInput.getText().toString().trim() : "";
        if (url.isEmpty()) {
          Toast.makeText(this, "Введите ссылку", Toast.LENGTH_SHORT).show();
          return;
        }
        performDownload(url, true);
      });
    }
  }

  private void setupSpinner() {
    if (storageSpinner == null) {
      return;
    }
    try {
      ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
          storageOptions);
      adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
      storageSpinner.setAdapter(adapter);

      storageSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override
        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
          updatePasswordControlsVisibility();
        }

        @Override
        public void onNothingSelected(AdapterView<?> parent) {
        }
      });
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void updatePasswordControlsVisibility() {
    if (storageSpinner == null) {
      return;
    }
    int position = storageSpinner.getSelectedItemPosition();
    passwordControlsVisible = (position == 1);
    invalidateOptionsMenu();
    if (logger != null) {
      logger.log("Password controls visibility: " + (passwordControlsVisible ? "VISIBLE" : "GONE"));
    }
  }

  private void performDownload(String url, boolean useParsing) {
    checkPermissions();
    MAS_FileDownloadManager.StorageType storageType = getSelectedStorageType();

    if (useParsing) {
      MediaUrlRouter.resolveWithTypeAsync(url, this, result -> {
        if (result == null || result.url == null) {
          runOnUiThread(() -> Toast
              .makeText(MainActivity.this, "❌ Не удалось обработать ссылку", Toast.LENGTH_SHORT)
              .show());
          return;
        }

        String fileName = result.sourceName + "_" + System.currentTimeMillis();

        switch (result.type) {
          case MediaUrlRouter.ResolutionResult.TYPE_DIRECT_URL:
            downloadManager.download(result.url, fileName, storageType);
            break;
          case MediaUrlRouter.ResolutionResult.TYPE_HLS_STREAM:
            runOnUiThread(() -> Toast
                .makeText(MainActivity.this, "🎬 Загрузка HLS потока...", Toast.LENGTH_LONG)
                .show());
            downloadManager.download(result.url, fileName, storageType);
            break;
          case MediaUrlRouter.ResolutionResult.TYPE_PAGE_WRAPPER:
            downloadManager.savePageWrapper(result.url, result.sourceName, storageType);
            break;
          default:
            runOnUiThread(() -> Toast
                .makeText(MainActivity.this, "❌ Неизвестный тип ресурса", Toast.LENGTH_SHORT)
                .show());
            break;
        }
      });
    } else {
      String fileName = "download_" + System.currentTimeMillis();
      downloadManager.download(url, fileName, storageType);
    }
  }

  private MAS_FileDownloadManager.StorageType getSelectedStorageType() {
    if (storageSpinner == null) {
      return MAS_FileDownloadManager.StorageType.INTERNAL;
    }
    int position = storageSpinner.getSelectedItemPosition();
    return position == 1 ? MAS_FileDownloadManager.StorageType.EXTERNAL
        : MAS_FileDownloadManager.StorageType.INTERNAL;
  }

  private void checkPermissions() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      List<String> permissionsList = new ArrayList<>();
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
        permissionsList.add(Manifest.permission.READ_MEDIA_IMAGES);
      }
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
        permissionsList.add(Manifest.permission.READ_MEDIA_VIDEO);
      }
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        permissionsList.add(Manifest.permission.READ_MEDIA_AUDIO);
      }
      if (!permissionsList.isEmpty()) {
        ActivityCompat.requestPermissions(this, permissionsList.toArray(new String[0]),
            REQUEST_CODE_STORAGE);
      }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
        ActivityCompat.requestPermissions(this,
            new String[] { Manifest.permission.READ_EXTERNAL_STORAGE }, REQUEST_CODE_STORAGE);
      }
    }
  }

  // ==================== УПРАВЛЕНИЕ ПАРОЛЕМ ====================

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    try {
      getMenuInflater().inflate(R.menu.menu_main, menu);
      updateMenuVisibility(menu);
      return true;
    } catch (Exception e) {
      e.printStackTrace();
      return super.onCreateOptionsMenu(menu);
    }
  }

  @Override
  public boolean onPrepareOptionsMenu(Menu menu) {
    updateMenuVisibility(menu);
    return super.onPrepareOptionsMenu(menu);
  }

  private void updateMenuVisibility(Menu menu) {
    if (menu == null)
      return;

    MenuItem setPassword = menu.findItem(R.id.action_set_password);
    MenuItem changePassword = menu.findItem(R.id.action_change_password);
    MenuItem unlock = menu.findItem(R.id.action_unlock);
    MenuItem lock = menu.findItem(R.id.action_lock);
    MenuItem clearPassword = menu.findItem(R.id.action_clear_password);

    if (!passwordControlsVisible) {
      if (setPassword != null)
        setPassword.setVisible(false);
      if (changePassword != null)
        changePassword.setVisible(false);
      if (unlock != null)
        unlock.setVisible(false);
      if (lock != null)
        lock.setVisible(false);
      if (clearPassword != null)
        clearPassword.setVisible(false);
      return;
    }

    boolean hasPassword = savedPassword != null && !savedPassword.isEmpty();

    if (setPassword != null)
      setPassword.setVisible(!hasPassword);
    if (changePassword != null)
      changePassword.setVisible(hasPassword);
    if (clearPassword != null)
      clearPassword.setVisible(hasPassword);
    if (unlock != null)
      unlock.setVisible(hasPassword && isLocked);
    if (lock != null)
      lock.setVisible(hasPassword && !isLocked);
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    if (item == null)
      return super.onOptionsItemSelected(item);

    int id = item.getItemId();

    if (id == R.id.action_set_password) {
      showSetPasswordDialog();
      return true;
    }

    if (id == R.id.action_change_password) {
      showChangePasswordDialog();
      return true;
    }

    if (id == R.id.action_unlock) {
      showUnlockDialog();
      return true;
    }

    if (id == R.id.action_lock) {
      lockApp();
      return true;
    }

    if (id == R.id.action_clear_password) {
      showClearPasswordDialog();
      return true;
    }

    return super.onOptionsItemSelected(item);
  }

  private void showSetPasswordDialog() {
    try {
      // Если пароль уже установлен, предлагаем его сменить
      if (savedPassword != null && !savedPassword.isEmpty()) {
        Toast.makeText(this, "Пароль уже установлен. Используйте 'Сменить пароль'",
            Toast.LENGTH_SHORT).show();
        return;
      }

      AlertDialog.Builder builder = new AlertDialog.Builder(this);
      builder.setTitle("🔑 Установить пароль");

      final android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
      layout.setOrientation(android.widget.LinearLayout.VERTICAL);
      layout.setPadding(40, 20, 40, 20);

      final EditText input = new EditText(this);
      input.setHint("Введите пароль (мин. 4 символа)");
      input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
      input.setTextColor(android.graphics.Color.WHITE);
      input.setHintTextColor(android.graphics.Color.GRAY);

      final EditText confirmInput = new EditText(this);
      confirmInput.setHint("Подтвердите пароль");
      confirmInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
      confirmInput.setTextColor(android.graphics.Color.WHITE);
      confirmInput.setHintTextColor(android.graphics.Color.GRAY);
      confirmInput.setPadding(0, 20, 0, 0);

      layout.addView(input);
      layout.addView(confirmInput);
      builder.setView(layout);

      builder.setPositiveButton("Установить", (dialog, which) -> {
        String password = input.getText().toString().trim();
        String confirmPassword = confirmInput.getText().toString().trim();

        if (password.isEmpty() || confirmPassword.isEmpty()) {
          Toast.makeText(this, "Заполните все поля", Toast.LENGTH_SHORT).show();
          return;
        }

        if (password.length() < 4) {
          Toast.makeText(this, "Пароль должен содержать минимум 4 символа", Toast.LENGTH_SHORT)
              .show();
          return;
        }

        if (!password.equals(confirmPassword)) {
          Toast.makeText(this, "❌ Пароли не совпадают", Toast.LENGTH_SHORT).show();
          return;
        }

        savedPassword = password;
        isLocked = true;
        if (prefs != null) {
          prefs.edit().putString(KEY_PASSWORD, password).putBoolean(KEY_IS_LOCKED, true).apply();
        }
        updateLockState();
        Toast.makeText(this, "✅ Пароль установлен", Toast.LENGTH_SHORT).show();
        if (logger != null) {
          logger.log("Password set successfully");
        }
      });

      builder.setNegativeButton("Отмена", null);
      builder.show();
    } catch (Exception e) {
      e.printStackTrace();
      Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void showChangePasswordDialog() {
    try {
      // Проверяем, установлен ли пароль
      if (savedPassword == null || savedPassword.isEmpty()) {
        Toast.makeText(this, "Сначала установите пароль", Toast.LENGTH_SHORT).show();
        showSetPasswordDialog();
        return;
      }

      AlertDialog.Builder builder = new AlertDialog.Builder(this);
      builder.setTitle("✏️ Сменить пароль");

      final android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
      layout.setOrientation(android.widget.LinearLayout.VERTICAL);
      layout.setPadding(40, 20, 40, 20);

      final EditText oldPasswordInput = new EditText(this);
      oldPasswordInput.setHint("Текущий пароль");
      oldPasswordInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
      oldPasswordInput.setTextColor(android.graphics.Color.WHITE);
      oldPasswordInput.setHintTextColor(android.graphics.Color.GRAY);

      final EditText newPasswordInput = new EditText(this);
      newPasswordInput.setHint("Новый пароль (мин. 4 символа)");
      newPasswordInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
      newPasswordInput.setTextColor(android.graphics.Color.WHITE);
      newPasswordInput.setHintTextColor(android.graphics.Color.GRAY);
      newPasswordInput.setPadding(0, 20, 0, 0);

      // Подтверждение нового пароля для предотвращения ошибок
      final EditText confirmPasswordInput = new EditText(this);
      confirmPasswordInput.setHint("Подтвердите новый пароль");
      confirmPasswordInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
      confirmPasswordInput.setTextColor(android.graphics.Color.WHITE);
      confirmPasswordInput.setHintTextColor(android.graphics.Color.GRAY);
      confirmPasswordInput.setPadding(0, 20, 0, 0);

      layout.addView(oldPasswordInput);
      layout.addView(newPasswordInput);
      layout.addView(confirmPasswordInput);
      builder.setView(layout);

      builder.setPositiveButton("Сменить", (dialog, which) -> {
        String oldPassword = oldPasswordInput.getText().toString().trim();
        String newPassword = newPasswordInput.getText().toString().trim();
        String confirmPassword = confirmPasswordInput.getText().toString().trim();

        // Проверяем, что все поля заполнены
        if (oldPassword.isEmpty() || newPassword.isEmpty() || confirmPassword.isEmpty()) {
          Toast.makeText(this, "Заполните все поля", Toast.LENGTH_SHORT).show();
          return;
        }

        // Проверяем старый пароль
        if (!oldPassword.equals(savedPassword)) {
          Toast.makeText(this, "❌ Неверный текущий пароль", Toast.LENGTH_SHORT).show();
          return;
        }

        // Проверяем длину нового пароля
        if (newPassword.length() < 4) {
          Toast.makeText(this, "Пароль должен содержать минимум 4 символа", Toast.LENGTH_SHORT)
              .show();
          return;
        }

        // Проверяем, совпадают ли новый пароль и подтверждение
        if (!newPassword.equals(confirmPassword)) {
          Toast.makeText(this, "❌ Пароли не совпадают", Toast.LENGTH_SHORT).show();
          return;
        }

        // Проверяем, отличается ли новый пароль от старого
        if (newPassword.equals(oldPassword)) {
          Toast.makeText(this, "Новый пароль совпадает со старым", Toast.LENGTH_SHORT).show();
          return;
        }

        // Сохраняем новый пароль
        savedPassword = newPassword;
        isLocked = true;
        if (prefs != null) {
          prefs.edit().putString(KEY_PASSWORD, newPassword).putBoolean(KEY_IS_LOCKED, true).apply();
        }
        updateLockState();
        Toast.makeText(this, "✅ Пароль изменён", Toast.LENGTH_SHORT).show();
        if (logger != null) {
          logger.log("Password changed successfully");
        }
      });

      builder.setNegativeButton("Отмена", null);
      builder.show();
    } catch (Exception e) {
      e.printStackTrace();
      Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void showUnlockDialog() {
    try {
      AlertDialog.Builder builder = new AlertDialog.Builder(this);
      builder.setTitle("🔓 Введите пароль");

      final EditText input = new EditText(this);
      input.setHint("Пароль");
      input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
      input.setTextColor(android.graphics.Color.WHITE);
      input.setHintTextColor(android.graphics.Color.GRAY);
      builder.setView(input);

      builder.setPositiveButton("Разблокировать", (dialog, which) -> {
        String password = input.getText().toString().trim();
        if (password.isEmpty()) {
          Toast.makeText(this, "Введите пароль", Toast.LENGTH_SHORT).show();
          return;
        }
        if (password.equals(savedPassword)) {
          isLocked = false;
          if (prefs != null) {
            prefs.edit().putBoolean(KEY_IS_LOCKED, false).apply();
          }
          updateLockState();
          Toast.makeText(this, "🔓 Разблокировано", Toast.LENGTH_SHORT).show();
          if (logger != null)
            logger.log("App unlocked");
        } else {
          Toast.makeText(this, "❌ Неверный пароль", Toast.LENGTH_SHORT).show();
        }
      });

      builder.setNegativeButton("Отмена", null);
      builder.show();
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void lockApp() {
    isLocked = true;
    if (prefs != null) {
      prefs.edit().putBoolean(KEY_IS_LOCKED, true).apply();
    }
    updateLockState();
    Toast.makeText(this, "🔒 Заблокировано", Toast.LENGTH_SHORT).show();
    if (logger != null)
      logger.log("App locked");
  }

  private void showClearPasswordDialog() {
    try {
      // Проверяем, установлен ли пароль
      if (savedPassword == null || savedPassword.isEmpty()) {
        Toast.makeText(this, "Пароль не установлен", Toast.LENGTH_SHORT).show();
        return;
      }

      AlertDialog.Builder builder = new AlertDialog.Builder(this);
      builder.setTitle("🗑️ Удалить пароль");
      builder.setMessage("Для удаления пароля введите текущий пароль:");

      // Создаём поле для ввода пароля
      final EditText input = new EditText(this);
      input.setHint("Введите текущий пароль");
      input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
      input.setTextColor(android.graphics.Color.WHITE);
      input.setHintTextColor(android.graphics.Color.GRAY);
      builder.setView(input);

      builder.setPositiveButton("Удалить", (dialog, which) -> {
        String enteredPassword = input.getText().toString().trim();

        // Проверяем, что поле не пустое
        if (enteredPassword.isEmpty()) {
          Toast.makeText(this, "Введите текущий пароль", Toast.LENGTH_SHORT).show();
          return;
        }

        // Проверяем, совпадает ли введённый пароль с сохранённым
        if (enteredPassword.equals(savedPassword)) {
          // Пароль верный - удаляем
          savedPassword = null;
          isLocked = false;
          if (prefs != null) {
            prefs.edit().remove(KEY_PASSWORD).putBoolean(KEY_IS_LOCKED, false).apply();
          }
          updateLockState();
          Toast.makeText(this, "🗑️ Пароль удалён", Toast.LENGTH_SHORT).show();
          if (logger != null) {
            logger.log("Password cleared with verification");
          }
        } else {
          // Пароль неверный
          Toast.makeText(this, "❌ Неверный пароль", Toast.LENGTH_SHORT).show();
          // Даём возможность попробовать снова
          showClearPasswordDialog();
        }
      });

      builder.setNegativeButton("Отмена", (dialog, which) -> {
        if (logger != null) {
          logger.log("Password clear cancelled");
        }
      });

      builder.show();
    } catch (Exception e) {
      e.printStackTrace();
      Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void updateLockState() {
    try {
      boolean hasPassword = savedPassword != null && !savedPassword.isEmpty();

      if (!hasPassword) {
        isLocked = false;
        if (prefs != null) {
          prefs.edit().putBoolean(KEY_IS_LOCKED, false).apply();
        }
      }

      boolean locked = isLocked;

      if (viewPagerWrapper != null) {
        viewPagerWrapper.setSwipeLocked(locked);
        if (logger != null) {
          logger.log("ViewPager swipe locked: " + locked);
        }
      }

      if (inputIcon != null && urlInput != null) {
        if (!hasPassword || !locked) {
          inputIcon.setText("🔗");
          urlInput.setHint("Введите ссылку...");
          urlInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
              | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        } else {
          inputIcon.setText("🔒");
          urlInput.setHint("Ушла на базу...");
          urlInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
              | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        }
      }

      boolean enabled = !locked;
      float alpha = enabled ? 1.0f : 0.5f;

      if (cardSave != null) {
        cardSave.setEnabled(enabled);
        cardSave.setAlpha(alpha);
      }
      if (cardSaveParsing != null) {
        cardSaveParsing.setEnabled(enabled);
        cardSaveParsing.setAlpha(alpha);
      }

      if (menuActionsFragment != null) {
        menuActionsFragment.updateLockState(locked);
      }

      // Если мы на вкладке меню (position 3) и она заблокирована - переключаем на калькулятор (position 2)
      if (locked && viewPagerWrapper != null && viewPagerWrapper.getCurrentItem() == 3) {
        currentPosition = 2;
        viewPagerWrapper.setCurrentItem(2, false);
        if (logger != null)
          logger.log("Returned to calculator page from locked menu");
      }

      invalidateOptionsMenu();
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (downloadManager != null) {
      try {
        downloadManager.cleanup();
      } catch (Exception e) {
        e.printStackTrace();
      }
      downloadManager = null;
    }
    if (logger != null) {
      try {
        logger.close();
      } catch (Exception e) {
        e.printStackTrace();
      }
      logger = null;
    }
  }
}