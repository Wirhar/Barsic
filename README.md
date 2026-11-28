# Barsic 🐱

**Персональный Android-«комбайн»**: инженерные калькуляторы и конвертеры, справочники
электродвигателей и тех-единиц, календарь с напоминаниями и дневник, файловый менеджер
с текстовым редактором и видеоплеером, загрузчик файлов/видео/HLS по ссылкам,
WebView-браузер с парсером медиа, менеджер паролей и Google OAuth.

| | |
|---|---|
| **Пакет** | `com.my.rnbarsic` |
| **Версия** | 1.0 (versionCode 1) |
| **Android** | 10+ · minSdk 29 · targetSdk 34 |
| **Язык** | Java (~100 классов) |
| **IDE** | [CodeAssist](https://github.com/CodeAssistApp/CodeAssist) — разработка прямо на телефоне |
| **Сборка** | Gradle 8.13 · AGP 8.13.0 · Kotlin 2.4.0 (пины экспорта CodeAssist) |
| **Автор** | Wirhar (Alexander) |

> ⚠️ **Репозиторий устроен необычно**: это экспорт CodeAssist, где **каждая папка
> проекта лежит в отдельной ветке** (26 веток). В `main` — только Gradle-скелет и
> манифест. Подробности и скрипт сборки — в разделе [Структура репозитория](#структура-репозитория).

## Содержание

- [Главный экран](#главный-экран)
- [Возможности](#возможности)
- [Архитектура](#архитектура)
- [Зависимости](#зависимости)
- [Разрешения](#разрешения)
- [OAuth и браузерное расширение](#oauth-и-браузерное-расширение)
- [Структура репозитория](#структура-репозитория)
- [Сборка](#сборка)
- [Известные особенности и ограничения](#известные-особенности-и-ограничения)

## Главный экран

`MainActivity` — ViewPager2 из **4 вкладок** (свайп слева направо), обёрнутый в
`LockableViewPagerWrapper` (свайп можно запирать):

| # | Вкладка | Фрагмент | Примечание |
|---|---|---|---|
| 0 | 📅 Календарь-карточка | `CalendarCardFragment` | быстрый обзор событий |
| 1 | ⚡ Электродвигатели | `EmptyFragment` | placeholder, в разработке |
| 2 | 🧮 Калькулятор | `CalculatorFragment` | **стартовая вкладка** |
| 3 | 🗂 Меню действий | `MenuActionsFragment` | вход во все модули; **запирается паролем** |

Прямо на главном экране — **загрузка по ссылке**: поле URL + две карточки
(«Скачать напрямую» и «Скачать с парсингом») + выбор хранилища
(внутреннее / внешнее `Downloads`). Парсинг идёт через `MediaUrlRouter` и различает
прямой файл, HLS-поток и страницу-обёртку (сохраняется как wrapper). Секция загрузки
видна только на вкладках «Калькулятор» и «Меню действий».

**Блокировка приложения**: пароль (мин. 4 символа) ставится/меняется/снимается через
меню. При блокировке: свайп к «Меню действий» запрещён, кнопки загрузки гаснут,
а поле URL превращается в поле пароля (подсказка «Ушла на базу... 🔒») — ввод пароля
разблокирует. Календарь и калькулятор доступны всегда.

## Возможности

### 🧮 Калькуляторы
- Обычный калькулятор — `CalculatorFragment`
- Ток электродвигателя — `MAS_MotorCurrentCalculatorActivity`
- Сечение кабеля — `MAS_CableCalculatorActivity`
- Освещённость — `MAS_LightingCalculatorActivity`
- Учёт рабочего времени — `MAS_WorkTimeCalculatorActivity`

### 🔁 Конвертеры
- Единицы измерения — `MAS_UnitConverterActivity`
- Системы счисления — `MAS_BaseConverterActivity`
- Десятичные ↔ обыкновенные дроби — `MAS_FractionConverterActivity`

### 📚 Справочники
- **Электродвигатели**: список/редактор (`MotorListActivity`, `MotorEditorActivity`,
  модель `ElectricMotor`, хранение `MotorStorageManager`)
- **Тех-единицы**: `TechUnitListActivity`, `TechUnitEditorActivity`, `TechUnit`,
  `TechUnitStorageManager`

### 📅 Календарь и дневник
- Календарь с видами **день/неделя/месяц/год** (`DayView`, `WeekView`, `MonthView`,
  `YearView`), события `CalendarEvent`, хранение `CalendarStorageManager`
- Напоминания — `CalendarReminderReceiver` + `NotificationHelper`
- Дневник: заметки и события (`DiaryActivity`, `DiaryAddEventActivity`,
  `DiaryNote`, `DiaryEvent`, `DiaryStorageManager`)

### 📁 Файловый менеджер
- Проводник `MAS_FileExplorer` (+ `MAS_List`), корзина `TrashManager`
- Текстовый редактор `MAS_TextEditor` и просмотрщик `MAS_TextViewer`
- Просмотр JSON (`JsonFileViewerActivity`) и изображений (`ImagePreviewActivity`)
- Определение типов файлов — `FileTypeHelper`, `FileTypeDetector`

### 🎬 Медиа и загрузки
- Видеоплеер `MAS_VideoPlayerActivity` (`AspectRatioSurfaceView`)
- Загрузки: `MAS_FileDownloadManager`, `DownloadService` (foreground `dataSync`),
  `MAS_VideoDownloadHelper`, **HLS** — `HlsDownloader`
- Разбор медиа-ссылок: `MediaUrlRouter`, `MediaUrlCallback`, `DirectUrlParser`,
  `UrlResourceParser`, конвертация blob-URL — `MAS_BlobUrlConverter`

### 🌐 Браузер (WebView)
- Ядро: `MAS_www` + `MAS_setupWebView`, `MAS_ChromeClient`, `MAS_myClient`,
  JS-мост `UnifiedJSInterface`
- История (`MAS_History`, `HistoryManager`, `HistoryItem`), сохранённые страницы
  (`SavedPagesManager`), списки/ярлыки URL (`UrlListManager`, `MAS_UrlShortcut`,
  `MAS_Url`, `MAS_UrlHandler`, `UrlNormalizer`)
- Парсеры сайтов: `SiteParser`, `UnifiedSiteParser` (Jsoup)
- Анти-спам (`SpamBlockerManager`), оптимизация под сеть
  (`SmartNetworkOptimizer`, `NetworkQualityDetector`, `NetworkLocationManager`)
- Инспектор WebView — `WebViewInspector`

### 🔑 Пароли и OAuth
- Менеджер паролей: `PasswordManagerActivity`, `PasswordManager`, `PasswordItem`
- Автозаполнение в WebView — `PasswordAutofillHelper`
- Google-вход: `MAS_GoogleAuthManager` (play-services-auth),
  `CustomTabsOAuthManager` (androidx.browser), AppAuth,
  `OAuthRedirectActivity` (loopback `http://localhost/oauth2callback`,
  кастомная схема `com.my.rnbarsic://oauth2callback`), `OAuthWebViewActivity`
- Шифрованное хранение — androidx.security-crypto (Tink)

### 📷 Подмена камеры/микрофона в WebView
`CameraReplacementHelper`, `VirtualCameraHelper`, `WebRTCReplacementHelper`,
`MediaProjectionHelper` — подмена потоков камеры/микрофона (например, для
видеозвонков внутри браузера).

### 🪟 Прочее
- Плавающее окно — `FloatingWindowService`
- Загрузка «страницы-обёртки» вместо медиа, если поток не вытащить
- Логирование — `ParserLogger` + Timber

## Архитектура

- **Хранение**: SQLite (`MAS_DatabaseHelper`, `MAS_DBContract`, `SampleDBContract`);
  JSON-менеджеры поверх файлов/SharedPreferences (`MotorStorageManager`,
  `TechUnitStorageManager`, `CalendarStorageManager`, `DiaryStorageManager`,
  `HistoryManager`, `SavedPagesManager`, `UrlListManager`, `PasswordManager`);
  настройки главного экрана — `main_activity_prefs`.
- **Сервисы**: `DownloadService` (FGS `dataSync`), `FloatingWindowService`;
  ресивер напоминаний `CalendarReminderReceiver`.
- **FileProvider**: `com.my.rnbarsic.fileprovider` (`res/xml/file_paths`) — обмен
  файлами с внешними приложениями (камера, просмотрщики).
- **Сеть**: OkHttp 4.11 (+ logging-interceptor), Jsoup; WebView — системный
  (androidx.webkit), в зависимостях также экспериментальные GeckoView и WPE WebKit.
- **Безопасность**: security-crypto/Tink для секретов; `network_security_config`
  + `usesCleartextTraffic=true` (LAN-сценарии).

## Зависимости

Полный список — в `libraries.json` (ветки `app`/`src`). Основные:

| Библиотека | Версия | Назначение |
|---|---|---|
| androidx.appcompat | 1.6.1 | базовые Activity/темы |
| com.google.android.material | 1.4.0 | Material-компоненты |
| androidx.viewpager2 / recyclerview / cardview / constraintlayout | 1.0.0 / 1.3.2 / 1.0.0 / 2.1.4 | UI |
| androidx.browser | 1.8.0 | Custom Tabs (OAuth) |
| androidx.webkit | 1.9.0* | WebView-расширения |
| androidx.security:security-crypto (+ Tink 1.8.0) | 1.1.0-alpha06 | шифрованное хранение |
| com.google.android.gms:play-services-auth / base / fido | 21.2.0 / 18.5.0 / 20.0.1 | Google-вход |
| net.openid.appauth | 0.11.1 | OAuth 2.0 / OIDC |
| com.squareup.okhttp3:okhttp (+ logging-interceptor) | 4.11.0 | HTTP |
| org.jsoup | 1.18.3* | парсинг HTML |
| com.google.code.gson | 2.10.1 | JSON |
| com.jakewharton.timber | 5.0.1 | логи |
| org.jetbrains.kotlin:kotlin-stdlib (+ coroutines) | 1.9.0 (1.6.4) | транзитивно |
| org.mozilla.geckoview / org.wpewebkit:wpeview | 125.x / 1.0.0 | экспериментальные движки (опционально) |

\* В `libraries.json` есть дубли версий (jsoup 1.17.2/1.18.3, webkit 1.7.0/1.9.0) —
при генерации `build.gradle.kts` оставьте по одной (старшей).

## Разрешения

| Разрешение | Зачем |
|---|---|
| `READ/WRITE_CONTACTS`, `RECEIVE/SEND_SMS` | интеграции браузера/автозаполнения |
| `CAMERA`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS` | медиа и подмена потоков в WebView |
| `INTERNET`, `ACCESS_NETWORK/WIFI_STATE` | браузер, загрузки, OAuth, качество сети |
| `ACCESS_MEDIA_LOCATION` | EXIF-геоданные при просмотре фото |
| `READ_MEDIA_IMAGES/VIDEO/AUDIO` (13+) | файловый менеджер/галерея |
| `READ/WRITE_EXTERNAL_STORAGE` (≤32) | то же на старых Android |
| `POST_NOTIFICATIONS`, `VIBRATE` | напоминания календаря, загрузки |
| `GET_ACCOUNTS` | Google-вход |
| `FOREGROUND_SERVICE(+DATA_SYNC/MEDIA_PLAYBACK)` | загрузки и плеер в фоне |

## OAuth и браузерное расширение

Схема входа Google:

```
Приложение → Custom Tabs / WebView → accounts.google.com
   → redirect: com.my.rnbarsic://oauth2callback
              или http://localhost/oauth2callback
   → OAuthRedirectActivity → токены в приложение
```

Ветка `oauth_extension` содержит вспомогательное расширение
**«OAuth Token Extractor» v1.0** (Manifest V2): content-скрипт на
`*://accounts.google.com/*`, background-скрипт, права
`nativeMessaging / webRequest / webRequestBlocking / tabs` — перехват OAuth-токенов
и передача их приложению через native messaging.

Установка (Chrome/Chromium с поддержкой MV2): `chrome://extensions` → режим
разработчика → «Загрузить распакованное» → папка расширения.
> ⚠️ MV2 снят с поддержки в современных Chrome — расширение рассчитано на
> сборки/форки с поддержкой MV2 (или требует миграции на MV3).

## Структура репозитория

Экспорт CodeAssist: **каждая папка проекта = отдельная ветка** (загрузка через
веб-интерфейс GitHub). 26 веток:

| Ветка | Содержимое | Целевой путь при сборке |
|---|---|---|
| `main` | Gradle-скелет (`build.gradle.kts`, `settings.gradle.kts`, `gradlew*`, `gradle.properties`), `AndroidManifest.xml`, `GRADLE-EXPORT.md` | корень; манифест → `app/src/main/` |
| `app`, `src` | конфиг модуля CodeAssist: `app_config.json`, `libraries.json`, `repositories.json`, `proguard-rules.pro` | `app/` (основа для `app/build.gradle.kts`) |
| `gradle`, `wrapper` | gradle-wrapper (jar/properties) | `gradle/wrapper/` |
| `rnbarsic` | **Java-исходники** (~100 классов) | `app/src/main/java/com/my/rnbarsic/` |
| `assets` | ассеты | `app/src/main/assets/` |
| `layout`, `menu`, `values`, `values-night`, `drawable`, `drawable-v24`, `xml`, `raw` | ресурсы | `app/src/main/res/<ветка>/` |
| `mipmap-mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi/anydpi-v26` | иконки (в т.ч. `ic_cat`) | `app/src/main/res/<ветка>/` |
| `oauth_extension` | браузерное расширение | отдельно, не входит в APK |
| `my`, `com`, `java`, `res` | пустые маркеры пути (0 ahead) | игнорировать |

## Сборка

### Вариант 1 — CodeAssist (на телефоне)
Открыть проект в CodeAssist — среда, в которой он разрабатывался; конфиг модуля
(`app_config.json`, `libraries.json`) уже в ветках `app`/`src`.

### Вариант 2 — Android Studio / Gradle
Экспорт Gradle **сгенерирован из модели и не проверялся прогоном**
(см. `GRADLE-EXPORT.md`) — потребуется доводка.

**1. Собрать дерево из веток:**

```bash
git clone https://github.com/Wirhar/Barsic.git && cd Barsic
mkdir -p app/src/main/java/com/my/rnbarsic app/src/main/res app/src/main/assets gradle/wrapper

# исходники
git worktree add ../b-java rnbarsic
cp ../b-java/*.java app/src/main/java/com/my/rnbarsic/

# ресурсы
for b in layout menu values values-night drawable drawable-v24 xml raw \
         mipmap-mdpi mipmap-hdpi mipmap-xhdpi mipmap-xxhdpi \
         mipmap-xxxhdpi mipmap-anydpi-v26; do
  git worktree add ../b-res/$b $b
  mkdir -p app/src/main/res/$b
  cp ../b-res/$b/* app/src/main/res/$b/ || true
done

# ассеты, конфиг модуля, wrapper
git worktree add ../b-assets assets && cp -r ../b-assets/* app/src/main/assets/ || true
git worktree add ../b-app app && cp ../b-app/{app_config.json,libraries.json,repositories.json,proguard-rules.pro} app/ || true
git worktree add ../b-wrap wrapper && cp ../b-wrap/* gradle/wrapper/ || true

cp AndroidManifest.xml app/src/main/AndroidManifest.xml
```

**2. Создать `app/build.gradle.kts`** (в экспорте отсутствует; зависимости — из
`app/libraries.json`, дубли убрать):

```kotlin
plugins { id("com.android.application") }

android {
    namespace = "com.my.rnbarsic"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.my.rnbarsic"
        minSdk = 29          // по манифесту (app_config.json устарел: 21/30)
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes { release { isMinifyEnabled = false } }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.4.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.webkit:webkit:1.9.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("net.openid.appauth:appauth:0.11.1")
    implementation("com.squareup.okhttp3:okhttp:4.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.11.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.jakewharton.timber:timber:5.0.1")
    // экспериментальные движки — включать осознанно (репозиторий Mozilla и т.п.):
    // implementation("org.mozilla.geckoview:geckoview:125.0.202405221648")
    // implementation("org.wpewebkit:wpeview:1.0.0")
}
```

**3. SDK и запуск:**

```bash
echo "sdk.dir=/path/to/Android/sdk" > local.properties   # или Android Studio создаст сам
chmod +x gradlew                                          # zip не хранит executable bit
./gradlew assembleDebug
```

**Возможные шероховатости:**
- Kotlin 2.4.0 новее D8/R8 в AGP 8.13 → предупреждения о metadata; лечится
  повышением AGP (см. `GRADLE-EXPORT.md`).
- Часть activity из манифеста (`RegistrationActivity`, `MAS_JavaScript`, `MAS_List`,
  `MAS_ContractProviderL`, `FloatingWindowService`) может дозаливаться в `rnbarsic`
  по мере разработки — при ошибках компиляции сверьте наличие классов.
- `geckoview` требует репозитория Mozilla, `wpeview` — локального AAR; без них
  закомментируйте зависимости и соответствующий код.

## Известные особенности и ограничения

- **Личный проект**, активная разработка; Gradle-экспорт — отправная точка, не
  проверенная сборка.
- **Пароль блокировки главного экрана хранится в SharedPreferences открытым
  текстом** (`main_activity_prefs`) — это UX-замок, не криптозащита; секреты
  менеджера паролей — через security-crypto.
- В `app_config.json` остались minSdk 21 / targetSdk 30 — **ориентируйтесь на
  манифест (29/34)**.
- Дубли версий зависимостей в `libraries.json` (jsoup, webkit) — дедуплицировать.
- Вкладка «Электродвигатели» на главном экране — placeholder (`EmptyFragment`).
- Расширение — Manifest V2 (см. раздел OAuth).

## Автор

**Wirhar (Alexander)** — разработка в CodeAssist на Android.