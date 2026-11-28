package com.my.rnbarsic;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Видеоплеер для просмотра видеофайлов из файлового менеджера
 */
public class MAS_VideoPlayerActivity extends AppCompatActivity {

  private static final String TAG = "VideoPlayer";
  private static final int HIDE_CONTROLS_DELAY_MS = 3000;
  private static final int MAX_VIDEO_LIST = 50;
  private static final int REQUEST_CODE_OPEN_FILE = 1001;

  private boolean isSurfaceReady = false;
  private String pendingFilePath = null;
  private boolean isPreparing = false;

  // UI элементы
  private AspectRatioSurfaceView surfaceView;
  private SurfaceHolder surfaceHolder;
  private FrameLayout playerContainer;
  private View controlsLayout;
  private View topControls;
  private View bottomControls;
  private Toolbar toolbar;
  private TextView titleTextView;
  private TextView timeCurrentTextView;
  private TextView timeTotalTextView;
  private SeekBar seekBar;
  private ImageButton playPauseButton;
  private ImageButton fullscreenButton;
  private ProgressBar loadingProgressBar;

  // Плеер
  private MediaPlayer mediaPlayer;
  private boolean isPrepared = false;
  private boolean isPlaying = false;
  private boolean isPaused = false;
  private boolean isControlsVisible = true;
  private boolean isFullscreen = false;
  private boolean isSeeking = false;
  private String currentFilePath = null;
  private String currentFileName = null;

  // Потоки
  private ExecutorService executorService;
  private Handler mainHandler;

  // Таймеры
  private Handler controlsHandler;
  private Runnable hideControlsRunnable;
  private Runnable updateProgressRunnable;

  // Список видео в папке
  private List<File> videoFiles = new ArrayList<>();
  private int currentIndex = -1;

  // Logger
  private ParserLogger logger;

  // ===== Превью кадра при перетаскивании =====
  private PopupWindow seekPreviewPopup;
  private ImageView seekPreviewImage;
  private TextView seekPreviewTime;
  private View seekPreviewView;
  private MediaMetadataRetriever metadataRetriever;
  private Handler previewHandler;
  private Runnable previewLoadRunnable;
  private int pendingPreviewPositionMs = -1;
  private int lastPreviewPositionMs = -1;
  private static final int PREVIEW_WIDTH_DP = 160;
  private static final int PREVIEW_HEIGHT_DP = 90;
  private static final long PREVIEW_THROTTLE_MS = 120;

  // ===== Обработка тапов =====
  private android.view.GestureDetector gestureDetector;
  private ImageButton centerPlayButton;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    requestWindowFeature(Window.FEATURE_NO_TITLE);
    getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
        WindowManager.LayoutParams.FLAG_FULLSCREEN);

    setContentView(R.layout.activity_video_player);

    logger = new ParserLogger(this, TAG);
    logger.log("VideoPlayer onCreate");

    executorService = Executors.newSingleThreadExecutor();
    mainHandler = new Handler(Looper.getMainLooper());
    controlsHandler = new Handler(Looper.getMainLooper());
    previewHandler = new Handler(Looper.getMainLooper());

    initViews();
    setupControls();
    setupSurfaceHolder();

    // Получаем путь к файлу из Intent
    String filePath = getIntent().getStringExtra("file_path");
    if (filePath != null && !filePath.isEmpty()) {
      File videoFile = new File(filePath);
      if (videoFile.exists()) {
        currentFilePath = filePath;
        currentFileName = videoFile.getName();
        loadVideoList(videoFile.getParentFile());
        pendingFilePath = filePath;

        if (isSurfaceReady) {
          playVideo(filePath);
        } else {
          logger.log("Surface not ready, waiting...");
          showToast("⏳ Подготовка плеера...");
        }
      } else {
        showError("Файл не найден");
      }
    } else {
      showFilePicker();
    }

    // Установка слушателя для SurfaceHolder
    surfaceHolder.addCallback(new SurfaceHolder.Callback() {
      @Override
      public void surfaceCreated(SurfaceHolder holder) {
        logger.log("Surface created");
        isSurfaceReady = true;

        if (pendingFilePath != null && !isPrepared) {
          playVideo(pendingFilePath);
          pendingFilePath = null;
        }
      }

      @Override
      public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        logger.log("Surface changed: " + width + "x" + height);
        if (mediaPlayer != null && isPrepared) {
          int vw = mediaPlayer.getVideoWidth();
          int vh = mediaPlayer.getVideoHeight();
          if (vw > 0 && vh > 0) {
            surfaceView.setAspectRatio(vw, vh);
          }
        }
      }

      @Override
      public void surfaceDestroyed(SurfaceHolder holder) {
        logger.log("Surface destroyed");
        isSurfaceReady = false;
        releasePlayer();
      }
    });

    logger.log("VideoPlayer onCreate completed");
  }

  /**
   * Инициализация View
   */
  private void initViews() {
    playerContainer = findViewById(R.id.player_container);
    surfaceView = findViewById(R.id.surface_view);
    surfaceHolder = surfaceView.getHolder();
    controlsLayout = findViewById(R.id.controls_layout);
    topControls = findViewById(R.id.top_controls);
    bottomControls = findViewById(R.id.bottom_controls);
    toolbar = findViewById(R.id.toolbar_player);
    titleTextView = findViewById(R.id.video_title);
    timeCurrentTextView = findViewById(R.id.time_current);
    timeTotalTextView = findViewById(R.id.time_total);
    seekBar = findViewById(R.id.video_seekbar);
    playPauseButton = findViewById(R.id.btn_play_pause);
    fullscreenButton = findViewById(R.id.btn_fullscreen);
    loadingProgressBar = findViewById(R.id.loading_progress);

    // Центральная кнопка Play (если добавлена в разметку)
    centerPlayButton = findViewById(R.id.btn_center_play);

    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
      getSupportActionBar().setDisplayShowTitleEnabled(false);
    }

    titleTextView.setSelected(true);
  }

  /**
   * Настройка SurfaceHolder
   */
  private void setupSurfaceHolder() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB) {
      surfaceHolder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
    }
  }

  private void setupControls() {

    // ===== 1. GestureDetector для тапов =====
    gestureDetector = new android.view.GestureDetector(this,
        new android.view.GestureDetector.SimpleOnGestureListener() {
          @Override
          public boolean onSingleTapConfirmed(MotionEvent e) {
            logger.log("Gesture: onSingleTapConfirmed — toggling controls");
            toggleControlsVisibility();
            return true;
          }

          @Override
          public boolean onDoubleTap(MotionEvent e) {
            logger.log("Gesture: onDoubleTap — toggle play/pause");
            togglePlayPause();
            return true;
          }
        });

    // ===== 2. SurfaceView — тап на случай, если панель скрыта =====
    surfaceView.setOnTouchListener((v, event) -> {
      boolean handled = gestureDetector.onTouchEvent(event);
      if (event.getAction() == MotionEvent.ACTION_UP && !handled) {
        logger.log("SurfaceView: ACTION_UP (fallback tap)");
        toggleControlsVisibility();
        handled = true;
      }
      return handled;
    });
    surfaceView.setClickable(true);
    surfaceView.setFocusable(true);
    logger.log("setupControls: surfaceView tap listener set");

    // ===== 3. controlsLayout — тап по пустым областям =====
    if (controlsLayout != null) {
      controlsLayout.setClickable(false);
      controlsLayout.setFocusable(false);
      controlsLayout.setOnTouchListener((v, event) -> {
        boolean handled = gestureDetector.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_UP && !handled) {
          float y = event.getY();
          int toolbarHeight = (int) (56 * getResources().getDisplayMetrics().density);
          int bottomPanelHeight = (int) (100 * getResources().getDisplayMetrics().density);
          int screenHeight = controlsLayout.getHeight();

          boolean inTopPanel = y < toolbarHeight;
          boolean inBottomPanel = y > screenHeight - bottomPanelHeight;

          if (!inTopPanel && !inBottomPanel) {
            logger.log("controlsLayout: tap in empty area → toggling controls");
            toggleControlsVisibility();
            return true;
          }
          logger.log("controlsLayout: tap in top/bottom panel — ignored");
        }
        return handled;
      });
      logger.log("setupControls: controlsLayout tap listener set");
    }

    // ===== 4. Кнопки =====
    if (playPauseButton != null) {
      playPauseButton.setOnClickListener(v -> {
        logger.log("playPause button clicked");
        togglePlayPause();
      });
    }

    if (centerPlayButton != null) {
      centerPlayButton.setOnClickListener(v -> {
        logger.log("centerPlay button clicked");
        togglePlayPause();
      });
    }

    if (fullscreenButton != null) {
      fullscreenButton.setOnClickListener(v -> {
        logger.log("fullscreen button clicked");
        toggleFullscreen();
      });
    }

    // ===== 5. SeekBar =====
    if (seekBar != null) {
      seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        @Override
        public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
          if (fromUser && mediaPlayer != null && isPrepared) {
            int duration = mediaPlayer.getDuration();
            int newPosition = (int) ((progress / 100.0) * duration);
            timeCurrentTextView.setText(formatTime(newPosition));
            showSeekPreview(sb, newPosition);
          }
        }

        @Override
        public void onStartTrackingTouch(SeekBar sb) {
          logger.log("SeekBar: onStartTrackingTouch");
          isSeeking = true;
          controlsHandler.removeCallbacks(hideControlsRunnable);
          showControls();
          if (mediaPlayer != null && isPrepared) {
            int duration = mediaPlayer.getDuration();
            int newPosition = (int) ((sb.getProgress() / 100.0) * duration);
            showSeekPreview(sb, newPosition);
          }
        }

        @Override
        public void onStopTrackingTouch(SeekBar sb) {
          logger.log("SeekBar: onStopTrackingTouch, progress=" + sb.getProgress());
          isSeeking = false;
          if (mediaPlayer != null && isPrepared) {
            int duration = mediaPlayer.getDuration();
            int newPosition = (int) ((sb.getProgress() / 100.0) * duration);
            mediaPlayer.seekTo(newPosition);
            updateProgress();
          }
          hideSeekPreview();
          startHideControlsTimer();
        }
      });
    }

    // ===== 6. Таймеры =====
    hideControlsRunnable = () -> {
      if (isControlsVisible && isPlaying) {
        logger.log("Auto-hiding controls");
        hideControls();
      }
    };

    updateProgressRunnable = new Runnable() {
      @Override
      public void run() {
        updateProgress();
        if (isPlaying && !isSeeking) {
          mainHandler.postDelayed(this, 500);
        }
      }
    };

    logger.log("setupControls: completed");
  }

  private boolean isVideoFile(String fileName) {
    if (fileName == null)
      return false;
    String lower = fileName.toLowerCase();
    return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi")
        || lower.endsWith(".mov") || lower.endsWith(".wmv") || lower.endsWith(".flv")
        || lower.endsWith(".webm") || lower.endsWith(".3gp") || lower.endsWith(".m4v")
        || lower.endsWith(".ts");
  }

  /**
   * Подготавливает MediaPlayer
   */
  private void preparePlayer(String filePath) {
    logger.log("preparePlayer: " + filePath);

    if (!isSurfaceReady) {
      logger.log("Surface not ready, waiting...");
      pendingFilePath = filePath;
      return;
    }

    if (isPreparing) {
      logger.log("Already preparing, skipping");
      return;
    }

    isPreparing = true;
    loadingProgressBar.setVisibility(View.VISIBLE);

    // Инициализируем MediaMetadataRetriever для превью кадров
    try {
      if (metadataRetriever != null) {
        metadataRetriever.release();
      }
      metadataRetriever = new MediaMetadataRetriever();
      metadataRetriever.setDataSource(filePath);
      logger.log("MediaMetadataRetriever initialized for preview");
    } catch (Exception e) {
      logger.logException("Failed to init MediaMetadataRetriever", e);
      metadataRetriever = null;
    }

    try {
      if (mediaPlayer != null) {
        releasePlayer();
      }

      mediaPlayer = new MediaPlayer();
      mediaPlayer.setSurface(surfaceHolder.getSurface());

      mediaPlayer.setOnPreparedListener(mp -> {
        logger.log("MediaPlayer prepared");
        isPrepared = true;
        isPreparing = false;
        loadingProgressBar.setVisibility(View.GONE);
        onPlayerPrepared();
      });

      mediaPlayer.setOnCompletionListener(mp -> {
        logger.log("Playback completed");
        onPlaybackComplete();
      });

      mediaPlayer.setOnErrorListener((mp, what, extra) -> {
        logger.logError("MediaPlayer error: what=" + what + ", extra=" + extra, null);
        isPreparing = false;
        loadingProgressBar.setVisibility(View.GONE);
        if (what == MediaPlayer.MEDIA_ERROR_SERVER_DIED) {
          showError("Ошибка сервера, попробуйте снова");
        } else {
          showError("Ошибка воспроизведения (" + what + ")");
        }
        return true;
      });

      mediaPlayer.setOnInfoListener((mp, what, extra) -> {
        if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) {
          loadingProgressBar.setVisibility(View.VISIBLE);
        } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) {
          loadingProgressBar.setVisibility(View.GONE);
        } else if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
          logger.log("Video rendering started");
          loadingProgressBar.setVisibility(View.GONE);
        }
        return false;
      });

      mediaPlayer.setDataSource(filePath);
      mediaPlayer.prepareAsync();

    } catch (IOException e) {
      logger.logException("Error preparing player", e);
      isPreparing = false;
      loadingProgressBar.setVisibility(View.GONE);
      showError("Ошибка открытия файла: " + e.getMessage());
    } catch (IllegalStateException e) {
      logger.logException("Illegal state preparing player", e);
      isPreparing = false;
      loadingProgressBar.setVisibility(View.GONE);
      showError("Ошибка состояния плеера");
    } catch (Exception e) {
      logger.logException("Unexpected error preparing player", e);
      isPreparing = false;
      loadingProgressBar.setVisibility(View.GONE);
      showError("Ошибка: " + e.getMessage());
    }
  }

  /**
   * Вызывается когда плеер готов
   */
  private void onPlayerPrepared() {
    logger.log("onPlayerPrepared");

    if (mediaPlayer == null || !isPrepared)
      return;

    // Устанавливаем соотношение сторон видео
    int videoWidth = mediaPlayer.getVideoWidth();
    int videoHeight = mediaPlayer.getVideoHeight();
    if (videoWidth > 0 && videoHeight > 0) {
      surfaceView.setAspectRatio(videoWidth, videoHeight);
      logger.log("Video aspect ratio set: " + videoWidth + "x" + videoHeight);
    }

    int duration = mediaPlayer.getDuration();
    timeTotalTextView.setText(formatTime(duration));
    seekBar.setProgress(0);
    seekBar.setMax(100);

    startPlayback();
    updatePlayPauseButton();
    updateProgress();
    startHideControlsTimer();
  }

  /**
   * Запускает воспроизведение
   */
  private void startPlayback() {
    if (mediaPlayer != null && isPrepared && !isPlaying) {
      mediaPlayer.start();
      isPlaying = true;
      isPaused = false;
      updatePlayPauseButton();
      updateProgressRunnable.run();
      logger.log("Playback started");
    }
  }

  private void pausePlayback() {
    if (mediaPlayer != null && isPlaying) {
      mediaPlayer.pause();
      isPlaying = false;
      isPaused = true;
      updatePlayPauseButton();
      logger.log("Playback paused");
    }
  }

  private void resumePlayback() {
    if (mediaPlayer != null && isPaused) {
      mediaPlayer.start();
      isPlaying = true;
      isPaused = false;
      updatePlayPauseButton();
      updateProgressRunnable.run();
      logger.log("Playback resumed");
    }
  }

  private void onPlaybackComplete() {
    isPlaying = false;
    isPaused = false;
    updatePlayPauseButton();
    seekBar.setProgress(0);
    timeCurrentTextView.setText(formatTime(0));
    showControls();

    if (currentIndex >= 0 && currentIndex < videoFiles.size() - 1) {
      logger.log("Auto-play next video");
      showToast("▶️ Следующее видео...");
      playNextVideo();
    } else {
      logger.log("End of playlist");
      showToast("⏹ Воспроизведение завершено");
    }
  }

  private void updateProgress() {
    if (mediaPlayer == null || !isPrepared || isSeeking)
      return;

    try {
      int position = mediaPlayer.getCurrentPosition();
      int duration = mediaPlayer.getDuration();

      if (duration > 0) {
        int progress = (int) ((position / (float) duration) * 100);
        seekBar.setProgress(progress);
        timeCurrentTextView.setText(formatTime(position));
      }
    } catch (IllegalStateException e) {
      // Игнорируем
    }
  }

  private void updatePlayPauseButton() {
    int res = isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play;

    if (playPauseButton != null) {
      playPauseButton.setImageResource(res);
    }
    if (centerPlayButton != null) {
      centerPlayButton.setImageResource(res);
      // Прячем центральную кнопку, когда видео играет и панель скрыта
      if (isPlaying && !isControlsVisible) {
        centerPlayButton.setVisibility(View.GONE);
      } else {
        centerPlayButton.setVisibility(View.VISIBLE);
      }
    }
  }

  private void showControls() {
    logger.log("showControls");
    isControlsVisible = true;
    if (controlsLayout != null) {
      controlsLayout.setVisibility(View.VISIBLE);
      controlsLayout.bringToFront();
    }
    if (centerPlayButton != null) {
      centerPlayButton.setVisibility(isPlaying ? View.GONE : View.VISIBLE);
    }
    startHideControlsTimer();
  }

  private void hideControls() {
    if (!isControlsVisible)
      return;
    logger.log("hideControls");
    isControlsVisible = false;
    if (controlsLayout != null) {
      controlsLayout.setVisibility(View.GONE);
    }
    controlsHandler.removeCallbacks(hideControlsRunnable);
  }

  private void toggleControlsVisibility() {
    logger.log("toggleControlsVisibility, current state: " + isControlsVisible);
    if (isControlsVisible) {
      hideControls();
    } else {
      showControls();
    }
  }

  private void startHideControlsTimer() {
    controlsHandler.removeCallbacks(hideControlsRunnable);
    if (isPlaying) {
      controlsHandler.postDelayed(hideControlsRunnable, HIDE_CONTROLS_DELAY_MS);
    }
  }

  private void toggleFullscreen() {
    isFullscreen = !isFullscreen;
    if (isFullscreen) {
      getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
      getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
      setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
      fullscreenButton.setImageResource(android.R.drawable.ic_menu_crop);
      if (getSupportActionBar() != null) {
        getSupportActionBar().hide();
      }
    } else {
      getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
      getWindow().addFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
      setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
      fullscreenButton.setImageResource(android.R.drawable.ic_menu_crop);
      if (getSupportActionBar() != null) {
        getSupportActionBar().show();
      }
    }
    showControls();
  }

  private void playNextVideo() {
    if (currentIndex >= 0 && currentIndex < videoFiles.size() - 1) {
      currentIndex++;
      File nextFile = videoFiles.get(currentIndex);
      playVideo(nextFile.getAbsolutePath());
    } else {
      showToast("❌ Следующее видео не найдено");
    }
  }

  private void playPreviousVideo() {
    if (currentIndex > 0) {
      currentIndex--;
      File prevFile = videoFiles.get(currentIndex);
      playVideo(prevFile.getAbsolutePath());
    } else {
      showToast("❌ Предыдущее видео не найдено");
    }
  }

  private void releasePlayer() {
    logger.log("releasePlayer");

    isPreparing = false;

    if (mediaPlayer != null) {
      try {
        if (isPlaying) {
          mediaPlayer.stop();
        }
        mediaPlayer.release();
      } catch (Exception e) {
        logger.logException("Error releasing player", e);
      }
      mediaPlayer = null;
    }

    if (metadataRetriever != null) {
      try {
        metadataRetriever.release();
      } catch (Exception e) {
        logger.logException("Error releasing metadata retriever", e);
      }
      metadataRetriever = null;
    }

    isPrepared = false;
    isPlaying = false;
    isPaused = false;
    mainHandler.removeCallbacks(updateProgressRunnable);
    controlsHandler.removeCallbacks(hideControlsRunnable);
    loadingProgressBar.setVisibility(View.GONE);
    hideSeekPreview();
  }

  private void playVideo(String filePath) {
    logger.log("playVideo: " + filePath);

    if (!isSurfaceReady) {
      logger.log("Surface not ready, saving file path");
      pendingFilePath = filePath;
      showToast("⏳ Подготовка плеера...");
      return;
    }

    if (mediaPlayer != null && isPrepared) {
      releasePlayer();
    }

    currentFilePath = filePath;
    File file = new File(filePath);
    currentFileName = file.getName();
    titleTextView.setText(currentFileName);

    preparePlayer(filePath);
  }

  private void showFilePicker() {
    Intent intent = new Intent(this, MAS_FileExplorer.class);
    startActivityForResult(intent, REQUEST_CODE_OPEN_FILE);
  }

  private void showError(String message) {
    logger.logError(message, null);
    runOnUiThread(() -> {
      new AlertDialog.Builder(this).setTitle("❌ Ошибка")
          .setMessage(message + "\n\nПопробовать снова?")
          .setPositiveButton("Повторить", (dialog, which) -> retryPlayback())
          .setNegativeButton("Закрыть", (dialog, which) -> finish()).setCancelable(false).show();
    });
  }

  private void showToast(String message) {
    runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_SHORT).show());
  }

  private String formatTime(int milliseconds) {
    long seconds = milliseconds / 1000;
    long hours = seconds / 3600;
    long minutes = (seconds % 3600) / 60;
    long secs = seconds % 60;

    if (hours > 0) {
      return String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, secs);
    } else {
      return String.format(Locale.getDefault(), "%02d:%02d", minutes, secs);
    }
  }

  // ==================== ПРЕВЬЮ КАДРА ПРИ ПЕРЕТАСКИВАНИИ ====================

  /**
   * Показывает всплывающее превью кадра возле бегунка SeekBar
   */
  private void showSeekPreview(SeekBar seekBar, int positionMs) {
    if (metadataRetriever == null) {
      logger.log("showSeekPreview: metadataRetriever is null, skipping");
      return;
    }

    // Инициализация PopupWindow (один раз)
    if (seekPreviewPopup == null) {
      initSeekPreview();
    }

    if (seekPreviewPopup == null) {
      logger.log("showSeekPreview: failed to init popup");
      return;
    }

    // Показываем PopupWindow, если ещё не показан
    if (!seekPreviewPopup.isShowing()) {
      try {
        // Вычисляем позицию: над бегунком
        int[] location = new int[2];
        seekBar.getLocationOnScreen(location);

        int seekBarWidth = seekBar.getWidth();
        int thumbOffset = seekBar.getThumbOffset();
        int progressWidth = seekBarWidth - 2 * thumbOffset;
        float progressRatio = seekBar.getProgress() / (float) seekBar.getMax();
        int thumbX = (int) (thumbOffset + progressWidth * progressRatio);

        int popupWidth = (int) (PREVIEW_WIDTH_DP * getResources().getDisplayMetrics().density);
        int popupHeight = (int) (PREVIEW_HEIGHT_DP * getResources().getDisplayMetrics().density);

        // Позиция popup: центр над бегунком
        int x = location[0] + thumbX - popupWidth / 2;
        int y = location[1] - popupHeight - 8; // 8dp над бегунком

        // Не даём выйти за пределы экрана
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        if (x < 0)
          x = 0;
        if (x + popupWidth > screenWidth)
          x = screenWidth - popupWidth;

        seekPreviewPopup.showAtLocation(seekBar, Gravity.NO_GRAVITY, x, y);
        logger.log("showSeekPreview: popup shown at x=" + x + ", y=" + y);

        // Позиционируем бегунок превью
        updatePreviewThumbPosition(progressRatio, popupWidth);
      } catch (Exception e) {
        logger.logException("showSeekPreview: failed to show popup", e);
      }
    } else {
      // Обновляем позицию
      try {
        int[] location = new int[2];
        seekBar.getLocationOnScreen(location);

        int seekBarWidth = seekBar.getWidth();
        int thumbOffset = seekBar.getThumbOffset();
        int progressWidth = seekBarWidth - 2 * thumbOffset;
        float progressRatio = seekBar.getProgress() / (float) seekBar.getMax();
        int thumbX = (int) (thumbOffset + progressWidth * progressRatio);

        int popupWidth = (int) (PREVIEW_WIDTH_DP * getResources().getDisplayMetrics().density);
        int popupHeight = (int) (PREVIEW_HEIGHT_DP * getResources().getDisplayMetrics().density);

        int x = location[0] + thumbX - popupWidth / 2;
        int y = location[1] - popupHeight - 8;

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        if (x < 0)
          x = 0;
        if (x + popupWidth > screenWidth)
          x = screenWidth - popupWidth;

        seekPreviewPopup.update(x, y, popupWidth, popupHeight);
        updatePreviewThumbPosition(progressRatio, popupWidth);
      } catch (Exception e) {
        logger.logException("showSeekPreview: failed to update popup", e);
      }
    }

    // Обновляем текст времени
    if (seekPreviewTime != null) {
      seekPreviewTime.setText(formatTime(positionMs));
    }

    // Загружаем кадр с троттлингом
    schedulePreviewLoad(positionMs);
  }

  /**
   * Обновляет позицию индикатора (бегунка) внутри превью
   */
  private void updatePreviewThumbPosition(float progressRatio, int popupWidth) {
    if (seekPreviewView == null)
      return;
    View thumb = seekPreviewView.findViewById(R.id.preview_thumb);
    if (thumb == null)
      return;

    int thumbWidth = thumb.getWidth();
    if (thumbWidth == 0) {
      thumbWidth = (int) (2 * getResources().getDisplayMetrics().density);
    }
    int x = (int) (popupWidth * progressRatio) - thumbWidth / 2;
    if (x < 0)
      x = 0;
    if (x > popupWidth - thumbWidth)
      x = popupWidth - thumbWidth;

    thumb.setX(x);
  }

  /**
   * Планирует загрузку кадра с троттлингом
   */
  private void schedulePreviewLoad(int positionMs) {
    pendingPreviewPositionMs = positionMs;

    if (previewLoadRunnable != null) {
      previewHandler.removeCallbacks(previewLoadRunnable);
    }

    previewLoadRunnable = () -> {
      int pos = pendingPreviewPositionMs;
      if (pos < 0)
        return;
      if (pos == lastPreviewPositionMs)
        return;
      lastPreviewPositionMs = pos;
      loadPreviewFrame(pos);
    };

    previewHandler.postDelayed(previewLoadRunnable, PREVIEW_THROTTLE_MS);
  }

  /**
   * Загружает кадр видео в фоновом потоке и отображает его
   */
  private void loadPreviewFrame(int positionMs) {
    if (metadataRetriever == null)
      return;

    executorService.submit(() -> {
      Bitmap bitmap = null;
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
          bitmap = metadataRetriever.getScaledFrameAtTime(positionMs * 1000L,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
              (int) (PREVIEW_WIDTH_DP * getResources().getDisplayMetrics().density),
              (int) (PREVIEW_HEIGHT_DP * getResources().getDisplayMetrics().density));
        } else {
          bitmap = metadataRetriever.getFrameAtTime(positionMs * 1000L,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        }
      } catch (Exception e) {
        logger.logException("loadPreviewFrame: error extracting frame at " + positionMs + "ms", e);
      }

      final Bitmap finalBitmap = bitmap;
      mainHandler.post(() -> {
        if (seekPreviewImage != null && finalBitmap != null) {
          seekPreviewImage.setImageBitmap(finalBitmap);
          logger.log("loadPreviewFrame: frame updated at " + positionMs + "ms");
        }
      });
    });
  }

  /**
   * Скрывает превью
   */
  private void hideSeekPreview() {
    logger.log("hideSeekPreview");
    if (previewLoadRunnable != null) {
      previewHandler.removeCallbacks(previewLoadRunnable);
      previewLoadRunnable = null;
    }
    pendingPreviewPositionMs = -1;
    lastPreviewPositionMs = -1;
    if (seekPreviewPopup != null && seekPreviewPopup.isShowing()) {
      try {
        seekPreviewPopup.dismiss();
      } catch (Exception e) {
        logger.logException("hideSeekPreview: failed to dismiss", e);
      }
    }
  }

  /**
   * Инициализирует PopupWindow для превью
   */
  private void initSeekPreview() {
    try {
      LayoutInflater inflater = LayoutInflater.from(this);
      seekPreviewView = inflater.inflate(R.layout.seek_preview_layout, null);

      seekPreviewImage = seekPreviewView.findViewById(R.id.preview_image);
      seekPreviewTime = seekPreviewView.findViewById(R.id.preview_time);

      int width = (int) (PREVIEW_WIDTH_DP * getResources().getDisplayMetrics().density);
      int height = (int) (PREVIEW_HEIGHT_DP * getResources().getDisplayMetrics().density);

      seekPreviewPopup = new PopupWindow(seekPreviewView, width, height, false);
      seekPreviewPopup.setOutsideTouchable(false);
      seekPreviewPopup.setFocusable(false);
      seekPreviewPopup.setTouchable(false);
      seekPreviewPopup.setBackgroundDrawable(null);
      seekPreviewPopup.setClippingEnabled(true);
      // Устанавливаем elevation для тени
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        seekPreviewPopup.setElevation(8f * getResources().getDisplayMetrics().density);
      }

      logger.log("initSeekPreview: popup initialized, size=" + width + "x" + height);
    } catch (Exception e) {
      logger.logException("initSeekPreview: failed", e);
      seekPreviewPopup = null;
    }
  }

  // ==================== КОНЕЦ ПРЕВЬЮ ====================

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_video_player, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();

    if (id == android.R.id.home) {
      finish();
      return true;
    }

    if (id == R.id.action_next) {
      playNextVideo();
      return true;
    }

    if (id == R.id.action_previous) {
      playPreviousVideo();
      return true;
    }

    if (id == R.id.action_share) {
      shareVideo();
      return true;
    }

    if (id == R.id.action_delete) {
      deleteVideo();
      return true;
    }

    if (id == R.id.action_info) {
      showVideoInfo();
      return true;
    }

    return super.onOptionsItemSelected(item);
  }

  private void shareVideo() {
    if (currentFilePath == null)
      return;

    try {
      File file = new File(currentFilePath);
      Uri uri = FileProvider.getUriForFile(this, "com.my.rnbarsic.fileprovider", file);

      Intent shareIntent = new Intent(Intent.ACTION_VIEW);
      shareIntent.setDataAndType(uri, "video/*");
      shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

      Intent chooser = Intent.createChooser(shareIntent, "Открыть с помощью");
      startActivity(chooser);

    } catch (Exception e) {
      logger.logException("Error sharing video", e);
      showToast("❌ Ошибка: " + e.getMessage());
    }
  }

  private void deleteVideo() {
    if (currentFilePath == null)
      return;

    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Удалить файл \"" + currentFileName + "\"?\n\nЭто действие нельзя отменить!")
        .setPositiveButton("Удалить", (dialog, which) -> {
          File file = new File(currentFilePath);
          if (file.delete()) {
            showToast("✅ Файл удалён");
            videoFiles.remove(currentIndex);
            if (videoFiles.isEmpty()) {
              finish();
            } else {
              if (currentIndex >= videoFiles.size()) {
                currentIndex = videoFiles.size() - 1;
              }
              playVideo(videoFiles.get(currentIndex).getAbsolutePath());
            }
          } else {
            showToast("❌ Ошибка удаления");
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void showVideoInfo() {
    if (currentFilePath == null)
      return;

    File file = new File(currentFilePath);
    long fileSize = file.length();
    String sizeStr = formatFileSize(fileSize);
    String modified = new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
        .format(new Date(file.lastModified()));

    StringBuilder info = new StringBuilder();
    info.append("📄 Имя: ").append(file.getName()).append("\n\n");
    info.append("📁 Путь: ").append(file.getAbsolutePath()).append("\n");
    info.append("💾 Размер: ").append(sizeStr).append("\n");
    info.append("📅 Изменён: ").append(modified).append("\n");

    if (mediaPlayer != null && isPrepared) {
      int duration = mediaPlayer.getDuration();
      info.append("⏱ Длительность: ").append(formatTime(duration)).append("\n");
    }

    new AlertDialog.Builder(this).setTitle("Информация о видео").setMessage(info.toString())
        .setPositiveButton("OK", null).show();
  }

  private String formatFileSize(long size) {
    if (size < 1024) {
      return size + " B";
    } else if (size < 1024 * 1024) {
      return String.format("%.1f KB", size / 1024.0);
    } else if (size < 1024 * 1024 * 1024) {
      return String.format("%.1f MB", size / (1024.0 * 1024.0));
    } else {
      return String.format("%.1f GB", size / (1024.0 * 1024.0 * 1024.0));
    }
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (isPlaying && mediaPlayer != null && isPrepared) {
      pausePlayback();
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (isPaused && mediaPlayer != null && isPrepared && isSurfaceReady) {
      resumePlayback();
    }

    if (!isSurfaceReady && pendingFilePath != null) {
      logger.log("Resume: Surface not ready, waiting...");
    }
  }

  private void togglePlayPause() {
    if (mediaPlayer == null || !isPrepared || !isSurfaceReady) {
      logger.log("Cannot toggle play: player not ready");
      return;
    }

    if (isPlaying) {
      pausePlayback();
    } else {
      if (isPaused) {
        resumePlayback();
      } else {
        startPlayback();
      }
    }
  }

  private void retryPlayback() {
    logger.log("retryPlayback");

    if (currentFilePath != null) {
      releasePlayer();
      mainHandler.postDelayed(() -> {
        if (isSurfaceReady) {
          playVideo(currentFilePath);
        } else {
          pendingFilePath = currentFilePath;
        }
      }, 500);
    }
  }

  @Override
  protected void onStop() {
    super.onStop();
    releasePlayer();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    releasePlayer();
    if (seekPreviewPopup != null) {
      try {
        seekPreviewPopup.dismiss();
      } catch (Exception ignored) {
      }
      seekPreviewPopup = null;
    }
    if (executorService != null && !executorService.isShutdown()) {
      executorService.shutdownNow();
    }
    if (logger != null) {
      logger.close();
    }
  }

  @Override
  public boolean onKeyDown(int keyCode, KeyEvent event) {
    switch (keyCode) {
      case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
      case KeyEvent.KEYCODE_SPACE:
        togglePlayPause();
        return true;
      case KeyEvent.KEYCODE_MEDIA_NEXT:
        playNextVideo();
        return true;
      case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
        playPreviousVideo();
        return true;
      case KeyEvent.KEYCODE_DPAD_LEFT:
        if (mediaPlayer != null && isPrepared) {
          int seekTo = mediaPlayer.getCurrentPosition() - 5000;
          if (seekTo < 0)
            seekTo = 0;
          mediaPlayer.seekTo(seekTo);
          updateProgress();
        }
        return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT:
        if (mediaPlayer != null && isPrepared) {
          int seekTo = mediaPlayer.getCurrentPosition() + 5000;
          if (seekTo > mediaPlayer.getDuration()) {
            seekTo = mediaPlayer.getDuration();
          }
          mediaPlayer.seekTo(seekTo);
          updateProgress();
        }
        return true;
      case KeyEvent.KEYCODE_BACK:
        if (isFullscreen) {
          toggleFullscreen();
          return true;
        }
        break;
    }
    return super.onKeyDown(keyCode, event);
  }

  @Override
  public void onConfigurationChanged(Configuration newConfig) {
    super.onConfigurationChanged(newConfig);
    showControls();
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == REQUEST_CODE_OPEN_FILE && resultCode == RESULT_OK && data != null) {
      String filePath = data.getStringExtra("selected_file_path");
      if (filePath != null && !filePath.isEmpty()) {
        File file = new File(filePath);
        if (file.exists()) {
          currentFilePath = filePath;
          currentFileName = file.getName();
          loadVideoList(file.getParentFile());
          playVideo(filePath);
        } else {
          showError("Файл не найден");
        }
      }
    }
  }

  private void playHlsStream(String url) {
    logger.log("playHlsStream: " + url);

    if (mediaPlayer != null) {
      releasePlayer();
    }

    titleTextView.setText("HLS Stream");
    loadingProgressBar.setVisibility(View.VISIBLE);

    try {
      mediaPlayer = new MediaPlayer();
      mediaPlayer.setSurface(surfaceHolder.getSurface());
      mediaPlayer.setDataSource(this, Uri.parse(url));
      mediaPlayer.setOnPreparedListener(mp -> {
        isPrepared = true;
        loadingProgressBar.setVisibility(View.GONE);
        onPlayerPrepared();
      });
      mediaPlayer.setOnCompletionListener(mp -> onPlaybackComplete());
      mediaPlayer.setOnErrorListener((mp, what, extra) -> {
        loadingProgressBar.setVisibility(View.GONE);
        showError("Ошибка HLS (" + what + ")");
        return true;
      });
      mediaPlayer.prepareAsync();
    } catch (IOException e) {
      logger.logException("Error playing HLS", e);
      loadingProgressBar.setVisibility(View.GONE);
      showError("Ошибка HLS: " + e.getMessage());
    }
  }

  /**
   * Статический метод для запуска плеера
   */
  public static void start(Context context, String filePath) {
    Intent intent = new Intent(context, MAS_VideoPlayerActivity.class);
    intent.putExtra("file_path", filePath);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(intent);
  }

  private void loadVideoList(File directory) {
    logger.log("loadVideoList: " + (directory != null ? directory.getAbsolutePath() : "null"));

    if (directory == null || !directory.exists()) {
      logger.log("loadVideoList: directory is null or doesn't exist");
      return;
    }

    videoFiles.clear();
    File[] files = directory.listFiles();
    if (files != null) {
      for (File file : files) {
        if (file.isFile() && isVideoFile(file.getName())) {
          videoFiles.add(file);
        }
      }
    }

    // Ограничиваем список
    if (videoFiles.size() > MAX_VIDEO_LIST) {
      videoFiles = videoFiles.subList(0, MAX_VIDEO_LIST);
    }

    for (int i = 0; i < videoFiles.size(); i++) {
      if (videoFiles.get(i).getAbsolutePath().equals(currentFilePath)) {
        currentIndex = i;
        break;
      }
    }

    logger.log("Loaded " + videoFiles.size() + " video files, currentIndex=" + currentIndex);
  }

}