package com.my.rnbarsic;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.webkit.WebView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import java.io.FileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Класс для управления сетевыми настройками и геолокацией Поддерживает: изменение IP через VPN, подмену геолокации
 */
public class NetworkLocationManager {

  private static final String TAG = "NetworkLocationManager";
  private static final String PREF_FAKE_IP = "fake_ip_enabled";
  private static final String PREF_FAKE_LOCATION = "fake_location_enabled";
  private static final String PREF_FAKE_LAT = "fake_latitude";
  private static final String PREF_FAKE_LNG = "fake_longitude";
  private static final String PREF_FAKE_ALT = "fake_altitude";

  private final Context context;
  private final WebView webView;
  private final ParserLogger logger;
  private final SharedPreferences prefs;
  private final Handler mainHandler;
  private final ExecutorService executorService;
  private final Activity activity;

  private boolean isFakeIpEnabled = false;
  private boolean isFakeLocationEnabled = false;
  private double fakeLatitude = 55.7558; // Москва по умолчанию
  private double fakeLongitude = 37.6173;
  private float fakeAltitude = 0;

  // Для VPN
  private VpnService vpnService;
  private Thread vpnThread;
  private ParcelFileDescriptor vpnInterface;
  private boolean vpnRunning = false;

  // Колбэк для геолокации
  private GeolocationCallback geolocationCallback;

  public interface GeolocationCallback {
    void onLocationRequested(String origin, GeolocationCallbackHandler callback);
  }

  public interface GeolocationCallbackHandler {
    void allow(String origin);

    void deny();

    void setCoordinates(double latitude, double longitude, float accuracy);
  }

  public NetworkLocationManager(Activity activity, WebView webView) {
    this.activity = activity; // Сохраняем Activity
    this.context = activity.getApplicationContext();
    this.webView = webView;
    this.logger = new ParserLogger(context, TAG);
    this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
    this.mainHandler = new Handler(Looper.getMainLooper());
    this.executorService = Executors.newSingleThreadExecutor();

    loadSettings();
    logger.log("NetworkLocationManager initialized");
  }

  // ==================== ЗАГРУЗКА/СОХРАНЕНИЕ НАСТРОЕК ====================

  private void loadSettings() {
    isFakeIpEnabled = prefs.getBoolean(PREF_FAKE_IP, false);
    isFakeLocationEnabled = prefs.getBoolean(PREF_FAKE_LOCATION, false);
    fakeLatitude = Double
        .longBitsToDouble(prefs.getLong(PREF_FAKE_LAT, Double.doubleToLongBits(55.7558)));
    fakeLongitude = Double
        .longBitsToDouble(prefs.getLong(PREF_FAKE_LNG, Double.doubleToLongBits(37.6173)));
    fakeAltitude = prefs.getFloat(PREF_FAKE_ALT, 0);
    logger.log(
        "Settings loaded: fakeIp=" + isFakeIpEnabled + ", fakeLocation=" + isFakeLocationEnabled);
  }

  private void saveSettings() {
    SharedPreferences.Editor editor = prefs.edit();
    editor.putBoolean(PREF_FAKE_IP, isFakeIpEnabled);
    editor.putBoolean(PREF_FAKE_LOCATION, isFakeLocationEnabled);
    editor.putLong(PREF_FAKE_LAT, Double.doubleToLongBits(fakeLatitude));
    editor.putLong(PREF_FAKE_LNG, Double.doubleToLongBits(fakeLongitude));
    editor.putFloat(PREF_FAKE_ALT, fakeAltitude);
    editor.apply();
    logger.log("Settings saved");
  }

  // ==================== УПРАВЛЕНИЕ IP (VPN) ====================

  /**
   * Включает/выключает подмену IP через встроенный VPN
   */
  public void toggleFakeIp() {
    isFakeIpEnabled = !isFakeIpEnabled;
    saveSettings();

    if (isFakeIpEnabled) {
      startVpn();
    } else {
      stopVpn();
    }

    notifyUser(isFakeIpEnabled ? "🌐 Fake IP включён" : "🌐 Fake IP выключен");
    logger.log("Fake IP toggled: " + isFakeIpEnabled);
  }

  /**
   * Запускает VPN-сервис для подмены IP
   */
  private void startVpn() {
    if (vpnRunning) {
      logger.log("VPN already running");
      return;
    }

    logger.log("Starting VPN...");

    try {
      // Проверяем, есть ли системный VPN сервис
      Intent intent = VpnService.prepare(context);
      if (intent != null) {
        // Нужно запросить разрешение у пользователя
        logger.log("VPN permission required");
        notifyUser("⚠️ Для работы Fake IP требуется разрешение VPN");

        // Показываем диалог с инструкцией
        showVpnSetupDialog();
        isFakeIpEnabled = false;
        saveSettings();
        return;
      }

      // Создаём VPN интерфейс через системный VpnService
      // В реальном приложении нужно использовать отдельный Service,
      // наследующий VpnService
      logger.log("VPN not fully implemented - requires VpnService");
      notifyUser("⚠️ Для полноценной работы Fake IP требуется реализация VpnService");
      isFakeIpEnabled = false;
      saveSettings();

    } catch (Exception e) {
      logger.logException("Failed to start VPN", e);
      isFakeIpEnabled = false;
      saveSettings();
      notifyUser("❌ Ошибка запуска VPN: " + e.getMessage());
    }
  }

  /**
   * Останавливает VPN
   */
  private void stopVpn() {
    logger.log("Stopping VPN...");

    vpnRunning = false;

    if (vpnThread != null) {
      vpnThread.interrupt();
      vpnThread = null;
    }

    if (vpnInterface != null) {
      try {
        vpnInterface.close();
      } catch (IOException e) {
        logger.logError("Error closing VPN interface", e);
      }
      vpnInterface = null;
    }

    if (vpnService != null) {
      vpnService = null;
    }

    logger.log("VPN stopped");
  }

  /**
   * Обрабатывает VPN трафик
   */
  private void handleVpnTraffic() {
    logger.log("VPN traffic handler started");

    FileInputStream inputStream = null;
    FileOutputStream outputStream = null;
    FileChannel inputChannel = null;
    FileChannel outputChannel = null;

    try {
      // Получаем FileDescriptor из ParcelFileDescriptor
      FileDescriptor fd = vpnInterface.getFileDescriptor();

      // Создаём потоки для чтения/записи
      inputStream = new FileInputStream(fd);
      outputStream = new FileOutputStream(fd);
      inputChannel = inputStream.getChannel();
      outputChannel = outputStream.getChannel();

      ByteBuffer buffer = ByteBuffer.allocate(32767);

      while (vpnRunning) {
        buffer.clear();
        int read = inputChannel.read(buffer);

        if (read <= 0) {
          Thread.sleep(10);
          continue;
        }

        buffer.flip();
        // В реальном приложении здесь должна быть обработка пакетов
        // Для демонстрации просто передаём обратно
        outputChannel.write(buffer);
      }
    } catch (Exception e) {
      if (vpnRunning) {
        logger.logException("VPN traffic handler error", e);
      }
    } finally {
      // Закрываем ресурсы
      try {
        if (inputChannel != null)
          inputChannel.close();
      } catch (IOException ignored) {
      }
      try {
        if (outputChannel != null)
          outputChannel.close();
      } catch (IOException ignored) {
      }
      try {
        if (inputStream != null)
          inputStream.close();
      } catch (IOException ignored) {
      }
      try {
        if (outputStream != null)
          outputStream.close();
      } catch (IOException ignored) {
      }
    }

    logger.log("VPN traffic handler stopped");
  }

  /**
   * Показывает диалог настройки VPN
   */
  private void showVpnSetupDialog() {
    mainHandler.post(() -> {
      if (activity == null || activity.isFinishing()) {
        logger.log("Activity is null or finishing, cannot show dialog");
        return;
      }
      new AlertDialog.Builder(activity).setTitle("🌐 Настройка VPN")
          .setMessage(
              "Для изменения IP необходимо:\n\n" + "1. Перейти в Настройки → Подключения → VPN\n"
                  + "2. Добавить VPN-профиль \"Barsic\"\n" + "3. Включить его\n\n"
                  + "Или используйте системный VPN-клиент.")
          .setPositiveButton("Открыть настройки VPN", (dialog, which) -> {
            Intent intent = new Intent(Settings.ACTION_VPN_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
          }).setNegativeButton("Отмена", null).show();
    });
  }

  // ==================== УПРАВЛЕНИЕ ГЕОЛОКАЦИЕЙ ====================

  /**
   * Включает/выключает подмену геолокации
   */
  public void toggleFakeLocation() {
    isFakeLocationEnabled = !isFakeLocationEnabled;
    saveSettings();

    // Внедряем JS для подмены геолокации
    if (isFakeLocationEnabled) {
      injectFakeLocation();
    } else {
      disableFakeLocation();
    }

    notifyUser(isFakeLocationEnabled ? "📍 Fake Location включена" : "📍 Fake Location выключена");
    logger.log("Fake Location toggled: " + isFakeLocationEnabled);
  }

  /**
   * Устанавливает координаты для подмены (без высоты)
   */
  public void setFakeLocation(double latitude, double longitude) {
    setFakeLocation(latitude, longitude, 0);
  }

  /**
   * Устанавливает координаты для подмены
   */
  public void setFakeLocation(double latitude, double longitude, float altitude) {
    this.fakeLatitude = latitude;
    this.fakeLongitude = longitude;
    this.fakeAltitude = altitude;
    saveSettings();

    if (isFakeLocationEnabled) {
      injectFakeLocation();
    }

    logger.log("Fake location set: " + latitude + ", " + longitude);
    notifyUser("📍 Координаты установлены");
  }

  /**
   * Внедряет JavaScript для подмены геолокации
   */
  private void injectFakeLocation() {
    if (webView == null) {
      logger.log("WebView is null, cannot inject fake location");
      return;
    }

    logger.log("Injecting fake location: " + fakeLatitude + ", " + fakeLongitude);

    String jsCode = "javascript:(function() {"
        + "    console.log('[FakeLocation] Injecting fake location');" + "    "
        + "    // Сохраняем оригинальные методы" + "    if (!window.__originalGeolocation) {"
        + "        window.__originalGeolocation = {"
        + "            getCurrentPosition: navigator.geolocation.getCurrentPosition.bind(navigator.geolocation),"
        + "            watchPosition: navigator.geolocation.watchPosition.bind(navigator.geolocation)"
        + "        };" + "    }" + "    " + "    // Флаг активности"
        + "    window.__fakeLocationActive = true;" + "    window.__fakeLatitude = " + fakeLatitude
        + ";" + "    window.__fakeLongitude = " + fakeLongitude + ";"
        + "    window.__fakeAltitude = " + fakeAltitude + ";" + "    window.__fakeAccuracy = 10;"
        + "    " + "    // Создаём фейковую позицию" + "    function createFakePosition() {"
        + "        return {" + "            coords: {"
        + "                latitude: window.__fakeLatitude,"
        + "                longitude: window.__fakeLongitude,"
        + "                altitude: window.__fakeAltitude,"
        + "                accuracy: window.__fakeAccuracy,"
        + "                altitudeAccuracy: 5," + "                heading: 0,"
        + "                speed: 0" + "            }," + "            timestamp: Date.now()"
        + "        };" + "    }" + "    " + "    // Перехватываем getCurrentPosition"
        + "    navigator.geolocation.getCurrentPosition = function(success, error, options) {"
        + "        console.log('[FakeLocation] getCurrentPosition intercepted');"
        + "        if (window.__fakeLocationActive) {"
        + "            console.log('[FakeLocation] Returning fake position');"
        + "            var position = createFakePosition();" + "            if (success) {"
        + "                setTimeout(function() { success(position); }, 100);" + "            }"
        + "        } else {" + "            if (window.__originalGeolocation) {"
        + "                window.__originalGeolocation.getCurrentPosition(success, error, options);"
        + "            }" + "        }" + "    };" + "    " + "    // Перехватываем watchPosition"
        + "    navigator.geolocation.watchPosition = function(success, error, options) {"
        + "        console.log('[FakeLocation] watchPosition intercepted');"
        + "        if (window.__fakeLocationActive) {"
        + "            console.log('[FakeLocation] Returning fake position for watch');"
        + "            var position = createFakePosition();" + "            if (success) {"
        + "                success(position);" + "            }"
        + "            // Возвращаем ID для очистки" + "            return 1;" + "        } else {"
        + "            if (window.__originalGeolocation) {"
        + "                return window.__originalGeolocation.watchPosition(success, error, options);"
        + "            }" + "        }" + "        return 0;" + "    };" + "    "
        + "    // Добавляем индикатор" + "    var indicator = document.createElement('div');"
        + "    indicator.id = 'fake-location-indicator';"
        + "    indicator.style.cssText = 'position:fixed;bottom:10px;right:10px;"
        + "        background:rgba(26,35,126,0.85);color:#88ccff;padding:4px 10px;"
        + "        border-radius:12px;z-index:999999;font-family:sans-serif;"
        + "        font-size:10px;border:1px solid rgba(66,133,244,0.3);"
        + "        pointer-events:auto;cursor:pointer;user-select:none;';"
        + "    indicator.textContent = '📍 ' + window.__fakeLatitude.toFixed(4) + ', ' + window.__fakeLongitude.toFixed(4);"
        + "    indicator.title = 'Нажмите для скрытия';"
        + "    indicator.onclick = function() { this.style.display = 'none'; };"
        + "    document.body.appendChild(indicator);" + "    "
        + "    console.log('[FakeLocation] Fake location injected');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("Fake location injected successfully");
      } catch (Exception e) {
        logger.logError("Error injecting fake location", e);
      }
    });
  }

  /**
   * Отключает подмену геолокации
   */
  private void disableFakeLocation() {
    if (webView == null) {
      return;
    }

    String jsCode = "javascript:(function() {"
        + "    console.log('[FakeLocation] Disabling fake location');"
        + "    window.__fakeLocationActive = false;" + "    "
        + "    // Восстанавливаем оригинальные методы" + "    if (window.__originalGeolocation) {"
        + "        navigator.geolocation.getCurrentPosition = window.__originalGeolocation.getCurrentPosition;"
        + "        navigator.geolocation.watchPosition = window.__originalGeolocation.watchPosition;"
        + "        delete window.__originalGeolocation;" + "    }" + "    "
        + "    // Удаляем индикатор"
        + "    var indicator = document.getElementById('fake-location-indicator');"
        + "    if (indicator) {" + "        indicator.remove();" + "    }" + "    "
        + "    console.log('[FakeLocation] Fake location disabled');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("Fake location disabled");
      } catch (Exception e) {
        logger.logError("Error disabling fake location", e);
      }
    });
  }

  /**
   * Обрабатывает запрос геолокации от WebView Вызывается из MAS_ChromeClient
   */
  public void handleGeolocationRequest(String origin, GeolocationCallbackHandler callback) {
    if (!isFakeLocationEnabled) {
      if (callback != null) {
        callback.deny();
      }
      return;
    }

    logger.log("Handling geolocation request from: " + origin);
    if (callback != null) {
      callback.setCoordinates(fakeLatitude, fakeLongitude, 10);
      callback.allow(origin);
    }
  }

  // ==================== МЕТОДЫ ДЛЯ JS INTERFACE ====================

  /**
   * Добавляет JavaScript интерфейс в WebView
   */
  public void addJavascriptInterface() {
    if (webView == null) {
      logger.log("WebView is null, cannot add JS interface");
      return;
    }

    webView.addJavascriptInterface(new Object() {
      @android.webkit.JavascriptInterface
      public void setFakeLocation(double lat, double lng) {
        mainHandler.post(() -> {
          // Используем метод с двумя параметрами
          setFakeLocation(lat, lng);
        });
      }

      @android.webkit.JavascriptInterface
      public void toggleFakeLocation() {
        mainHandler.post(() -> {
          toggleFakeLocation();
        });
      }

      @android.webkit.JavascriptInterface
      public void toggleFakeIp() {
        mainHandler.post(() -> {
          toggleFakeIp();
        });
      }

      @android.webkit.JavascriptInterface
      public String getCurrentFakeLocation() {
        return String.format(Locale.US, "%.6f,%.6f", fakeLatitude, fakeLongitude);
      }

      @android.webkit.JavascriptInterface
      public boolean isFakeLocationActive() {
        return isFakeLocationEnabled;
      }

      @android.webkit.JavascriptInterface
      public boolean isFakeIpActive() {
        return isFakeIpEnabled;
      }
    }, "NetworkManager");

    logger.log("NetworkManager JS interface added");
  }

  // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

  private void notifyUser(String message) {
    mainHandler.post(() -> {
      try {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
      } catch (Exception e) {
        logger.logError("Failed to show toast", e);
      }
    });
  }

  /**
   * Показывает диалог выбора координат
   */
  public void showLocationPickerDialog() {
    mainHandler.post(() -> {
      if (activity == null || activity.isFinishing()) {
        logger.log("Activity is null or finishing, cannot show dialog");
        return;
      }

      String[] presets = { "📍 Москва (55.7558, 37.6173)", "📍 Санкт-Петербург (59.9343, 30.3351)",
          "📍 Лондон (51.5074, -0.1278)", "📍 Нью-Йорк (40.7128, -74.0060)",
          "📍 Токио (35.6762, 139.6503)", "📍 Сидней (-33.8688, 151.2093)",
          "📍 Берлин (52.5200, 13.4050)", "📍 Париж (48.8566, 2.3522)", "✏️ Свои координаты" };

      final double[][] coords = { { 55.7558, 37.6173 }, // Москва
          { 59.9343, 30.3351 }, // СПб
          { 51.5074, -0.1278 }, // Лондон
          { 40.7128, -74.0060 }, // Нью-Йорк
          { 35.6762, 139.6503 }, // Токио
          { -33.8688, 151.2093 }, // Сидней
          { 52.5200, 13.4050 }, // Берлин
          { 48.8566, 2.3522 }, // Париж
          { 0, 0 } // Свои координаты
      };

      new AlertDialog.Builder(activity).setTitle("📍 Выберите локацию")
          .setItems(presets, (dialog, which) -> {
            if (which == presets.length - 1) {
              showCustomCoordinatesDialog();
            } else {
              setFakeLocation(coords[which][0], coords[which][1], 0);
            }
          }).setNegativeButton("Отмена", null).show();
    });
  }

  /**
   * Показывает диалог ввода произвольных координат
   */
  private void showCustomCoordinatesDialog() {
    if (activity == null || activity.isFinishing()) {
      logger.log("Activity is null or finishing, cannot show dialog");
      return;
    }

    android.widget.LinearLayout layout = new android.widget.LinearLayout(activity);
    layout.setOrientation(android.widget.LinearLayout.VERTICAL);
    layout.setPadding(40, 20, 40, 20);

    final android.widget.EditText latInput = new android.widget.EditText(activity);
    latInput.setHint("Широта (например: 55.7558)");
    latInput.setText(String.valueOf(fakeLatitude));
    latInput.setInputType(
        android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
    latInput.setTextColor(android.graphics.Color.WHITE);
    latInput.setHintTextColor(android.graphics.Color.GRAY);

    final android.widget.EditText lngInput = new android.widget.EditText(activity);
    lngInput.setHint("Долгота (например: 37.6173)");
    lngInput.setText(String.valueOf(fakeLongitude));
    lngInput.setInputType(
        android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
    lngInput.setTextColor(android.graphics.Color.WHITE);
    lngInput.setHintTextColor(android.graphics.Color.GRAY);
    lngInput.setPadding(0, 20, 0, 0);

    layout.addView(latInput);
    layout.addView(lngInput);

    new AlertDialog.Builder(activity).setTitle("✏️ Введите координаты").setView(layout)
        .setPositiveButton("Установить", (dialog, which) -> {
          try {
            double lat = Double.parseDouble(latInput.getText().toString().trim());
            double lng = Double.parseDouble(lngInput.getText().toString().trim());

            if (lat < -90 || lat > 90) {
              Toast.makeText(activity, "Широта должна быть от -90 до 90", Toast.LENGTH_SHORT)
                  .show();
              return;
            }
            if (lng < -180 || lng > 180) {
              Toast.makeText(activity, "Долгота должна быть от -180 до 180", Toast.LENGTH_SHORT)
                  .show();
              return;
            }

            setFakeLocation(lat, lng, 0);
          } catch (NumberFormatException e) {
            Toast.makeText(activity, "❌ Неверный формат координат", Toast.LENGTH_SHORT).show();
          }
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== СТАТУСЫ ====================

  public boolean isFakeIpEnabled() {
    return isFakeIpEnabled;
  }

  public boolean isFakeLocationEnabled() {
    return isFakeLocationEnabled;
  }

  public double getFakeLatitude() {
    return fakeLatitude;
  }

  public double getFakeLongitude() {
    return fakeLongitude;
  }

  public String getCurrentLocationString() {
    return String.format(Locale.US, "%.6f, %.6f", fakeLatitude, fakeLongitude);
  }

  // ==================== ОЧИСТКА ====================

  public void cleanup() {
    stopVpn();
    disableFakeLocation();

    if (executorService != null && !executorService.isShutdown()) {
      executorService.shutdownNow();
    }

    logger.log("NetworkLocationManager cleaned up");
  }
}