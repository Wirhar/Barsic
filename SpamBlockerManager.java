package com.my.rnbarsic;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import java.util.HashSet;
import java.util.Set;

/**
 * Менеджер для управления настройками блокировки спама. Расширенная версия: блокировка overlay-рекламы, редиректов, beforeunload, notification API.
 */
public class SpamBlockerManager {

  private static final String TAG = "SpamBlockerManager";

  // ===== СУЩЕСТВУЮЩИЕ КЛЮЧИ (НЕ МЕНЯЕМ — обратная совместимость) =====
  private static final String PREF_SPAM_BLOCKER_ENABLED = "spam_blocker_enabled";
  private static final String PREF_BLOCK_ALERT = "spam_block_alert";
  private static final String PREF_BLOCK_CONFIRM = "spam_block_confirm";
  private static final String PREF_BLOCK_PROMPT = "spam_block_prompt";
  private static final String PREF_BLOCK_POPUPS = "spam_block_popups";
  private static final String PREF_BLOCK_NOTIFICATIONS = "spam_block_notifications";
  private static final String PREF_ANTI_SPAM_TIMER = "spam_anti_spam_timer";
  private static final String PREF_WHITELIST_DOMAINS = "spam_whitelist_domains";

  // ===== НОВЫЕ КЛЮЧИ =====
  private static final String PREF_BLOCK_WINDOW_OPEN = "spam_block_window_open";
  private static final String PREF_BLOCK_REDIRECTS = "spam_block_redirects";
  private static final String PREF_BLOCK_OVERLAYS = "spam_block_overlays";
  private static final String PREF_BLOCK_BEFOREUNLOAD = "spam_block_beforeunload";
  private static final String PREF_BLOCK_NOTIFICATION_API = "spam_block_notification_api";
  private static final String PREF_BLOCK_FULLSCREEN_HIJACK = "spam_block_fullscreen_hijack";
  private static final String PREF_BLOCK_FAKE_VIDEO = "spam_block_fake_video";
  private static final String PREF_BLOCK_PUSH_SUBSCRIBE = "spam_block_push_subscribe";
  // ===== НОВЫЙ КЛЮЧ: диалоги по долгому нажатию =====
  private static final String PREF_LONG_PRESS_MENU_ENABLED = "long_press_menu_enabled";

  private final SharedPreferences prefs;
  private final ParserLogger logger;

  public SpamBlockerManager(Context context) {
    this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
    this.logger = new ParserLogger(context, TAG);
    logger.log("SpamBlockerManager initialized");
  }

  // ===== СУЩЕСТВУЮЩИЕ МЕТОДЫ (без изменений) =====

  public boolean isSpamBlockerEnabled() {
    return prefs.getBoolean(PREF_SPAM_BLOCKER_ENABLED, true);
  }

  public void setSpamBlockerEnabled(boolean enabled) {
    prefs.edit().putBoolean(PREF_SPAM_BLOCKER_ENABLED, enabled).apply();
    logger.log("Spam blocker enabled: " + enabled);
  }

  public boolean isBlockAlert() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_ALERT, true);
  }

  public void setBlockAlert(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_ALERT, block).apply();
  }

  public boolean isBlockConfirm() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_CONFIRM, true);
  }

  public void setBlockConfirm(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_CONFIRM, block).apply();
  }

  public boolean isBlockPrompt() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_PROMPT, true);
  }

  public void setBlockPrompt(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_PROMPT, block).apply();
  }

  public boolean isBlockPopups() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_POPUPS, true);
  }

  public void setBlockPopups(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_POPUPS, block).apply();
  }

  public boolean isBlockNotifications() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_NOTIFICATIONS, false);
  }

  public void setBlockNotifications(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_NOTIFICATIONS, block).apply();
  }

  public boolean isAntiSpamTimerEnabled() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_ANTI_SPAM_TIMER, true);
  }

  public void setAntiSpamTimerEnabled(boolean enabled) {
    prefs.edit().putBoolean(PREF_ANTI_SPAM_TIMER, enabled).apply();
  }

  public Set<String> getWhitelistDomains() {
    return prefs.getStringSet(PREF_WHITELIST_DOMAINS, new HashSet<>());
  }

  public void setWhitelistDomains(Set<String> domains) {
    prefs.edit().putStringSet(PREF_WHITELIST_DOMAINS, domains).apply();
  }

  public void addWhitelistDomain(String domain) {
    Set<String> domains = getWhitelistDomains();
    domains.add(domain.toLowerCase().trim());
    setWhitelistDomains(domains);
  }

  public boolean isDomainWhitelisted(String url) {
    if (url == null)
      return false;
    try {
      android.net.Uri uri = android.net.Uri.parse(url);
      String host = uri.getHost();
      if (host == null)
        return false;
      host = host.replaceFirst("^www\\.", "").toLowerCase();
      for (String whitelisted : getWhitelistDomains()) {
        if (host.equals(whitelisted) || host.endsWith("." + whitelisted)) {
          return true;
        }
      }
    } catch (Exception e) {
      logger.logError("Error checking whitelist", e);
    }
    return false;
  }

  public boolean shouldBlockForUrl(String url) {
    if (!isSpamBlockerEnabled())
      return false;
    if (isDomainWhitelisted(url))
      return false;
    return true;
  }

  // ===== НОВЫЕ МЕТОДЫ =====

  public boolean isBlockWindowOpen() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_WINDOW_OPEN, true);
  }

  public void setBlockWindowOpen(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_WINDOW_OPEN, block).apply();
  }

  public boolean isBlockRedirects() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_REDIRECTS, true);
  }

  public void setBlockRedirects(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_REDIRECTS, block).apply();
  }

  public boolean isBlockOverlays() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_OVERLAYS, true);
  }

  public void setBlockOverlays(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_OVERLAYS, block).apply();
  }

  public boolean isBlockBeforeUnload() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_BEFOREUNLOAD, true);
  }

  public void setBlockBeforeUnload(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_BEFOREUNLOAD, block).apply();
  }

  public boolean isBlockNotificationApi() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_NOTIFICATION_API, true);
  }

  public void setBlockNotificationApi(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_NOTIFICATION_API, block).apply();
  }

  public boolean isBlockFullscreenHijack() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_FULLSCREEN_HIJACK, true);
  }

  public void setBlockFullscreenHijack(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_FULLSCREEN_HIJACK, block).apply();
  }

  public boolean isBlockFakeVideo() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_FAKE_VIDEO, true);
  }

  public void setBlockFakeVideo(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_FAKE_VIDEO, block).apply();
  }

  public boolean isBlockPushSubscribe() {
    return isSpamBlockerEnabled() && prefs.getBoolean(PREF_BLOCK_PUSH_SUBSCRIBE, true);
  }

  public void setBlockPushSubscribe(boolean block) {
    prefs.edit().putBoolean(PREF_BLOCK_PUSH_SUBSCRIBE, block).apply();
  }

  /**
   * Проверяет, нужно ли блокировать открытие окна для данного URL. Возвращает true, если блокировать.
   */
  public boolean shouldBlockWindowOpen(String url) {
    if (!isSpamBlockerEnabled())
      return false;
    if (isDomainWhitelisted(url))
      return false;
    return isBlockWindowOpen();
  }

  /**
   * Проверяет, нужно ли блокировать редирект. Возвращает true, если блокировать.
   */
  public boolean shouldBlockRedirect(String url) {
    if (!isSpamBlockerEnabled())
      return false;
    if (isDomainWhitelisted(url))
      return false;
    return isBlockRedirects();
  }

  // ===== ДИАЛОГИ ПО ДОЛГОМУ НАЖАТИЮ =====

  /**
   * Включено ли меню действий по долгому нажатию на WebView. По умолчанию: true (включено).
   */
  public boolean isLongPressMenuEnabled() {
    return prefs.getBoolean(PREF_LONG_PRESS_MENU_ENABLED, true);
  }

  public void setLongPressMenuEnabled(boolean enabled) {
    prefs.edit().putBoolean(PREF_LONG_PRESS_MENU_ENABLED, enabled).apply();
    logger.log("Long-press menu enabled: " + enabled);
  }
}