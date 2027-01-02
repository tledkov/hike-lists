# PROJECT.md — карта знаний о проекте HikeLists

> Точка входа для агентов — [AGENTS.md](AGENTS.md) (читается клиентом автоматически;
> там же — что читать по типу задачи). Этот файл: стек и сборка, команды эмулятора,
> сводка архитектуры и раздел «Состояние» (ветки/публикация, зафиксированные
> решения, открытые вопросы). План фич и открытые вопросы — [PLAN.md](PLAN.md).
> Архитектура по слоям и паттерны — [docs/agent/architecture.md](docs/agent/architecture.md),
> грабли — [docs/agent/gotchas.md](docs/agent/gotchas.md). Публичная документация —
> [README.md](README.md) и [README.en.md](README.en.md) (править синхронно).

## Что это

Android-приложение для управления снаряжением и чек-листами походов (аналоги:
HikePack, Hikt). Пакет `io.github.tledkov.hikelists`, debug-суффикс `.debug`.
Автор: Taras Ledkov (локальный git user настроен). Репозиторий публичный:
github.com/tledkov/hike-lists (лицензия MIT). Разрешений в манифесте нет вообще
(даже INTERNET) — это заявлено в README («приватность»), не добавлять молча.
Изображений нет вовсе (v7 удалил `item.img`) — принципиальное продуктовое
решение, условие концепции онлайн-версии (локальный `ONLINE.md`).

## Стек и сборка

- **Kotlin + XML Views + ViewBinding** (НЕ Compose). Room (KSP), Navigation Component
  + safe args, ViewModel + LiveData + Flow/корутины, Material Components.
- minSdk 26, target/compile 34; **AGP 9.5.0, Gradle 9.6.0** (миграция 2026-12-28
  под Android Studio Rabbit 3 / 2026.2.3, JDK 25 — встроенный JBR студии; CI — JDK 21,
  тоже работает). **Built-in Kotlin** (AGP 9): плагин `org.jetbrains.kotlin.android`
  и kapt НЕ применяются, KGP подтягивается AGP (по умолчанию 2.2.10); jvmTarget
  берётся из `compileOptions`, блок `kotlinOptions` удалён. KSP 2.3.16 (с 2.3.x
  версии KSP не привязаны к версии Kotlin), Room 2.8.5 (KSP2, `room-ktx` слит в
  `room-runtime`), Navigation/safeargs 2.9.8 (SafeArgs совместим с AGP 9 только
  с 2.9.5), Robolectric 4.18.1.
- Собирать `./gradlew :app:assembleDebug`; APK: `app/build/outputs/apk/debug/app-debug.apk`.
- **Ресурсы по фичам (Ф18, 2027-01-01)**: все каталоги под `src/main/res/` —
  res-корни-сиблинги: `res/common/{layout,menu,values…,drawable,mipmap,
  navigation,xml}/` (общие: `activity_main`, `dialog_color_picker`,
  `view_category_tabs`, `bottom_nav_menu`, строки/темы/иконки) и фичевые
  `res/{inventory,lists,foodplan,settings}/{layout,menu}/`. Корни перечислены
  в `res.setSrcDirs` в `app/build.gradle.kts`; каждый корень обязан содержать
  папку типа (`layout/`, `menu/`). Имена ресурсов не кодируют фичу и не
  менялись при переносе — R/ViewBinding/код не тронуты (грабля 41).
  CLI без java в PATH: `export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"`.
  Wrapper обновляется правкой `distributionUrl` в
  `gradle/wrapper/gradle-wrapper.properties` (старый wrapper-jar качает новый дистрибутив нормально).
- **Схема Room** выгружается Room Gradle plugin (`androidx.room` 2.8.5, в root и app
  `plugins`; `room { schemaDirectory("$projectDir/schemas") }` в `app/build.gradle.kts`)
  в `app/schemas/…/HikeListsDatabase/<n>.json` — хранится в git. На AGP 9.5 завёлся.
- **Тесты** (131 unit-тест в 15 классах + 3 класса androidTest, все зелёные):
    - `./gradlew :app:testDebugUnitTest` — JUnit4 + Robolectric 4.18.1:
    `WeightTest`, `WeightInputTest`, `InventoryListTest`, `ListStatsTest`, `ListTreeTest`,
    `CatalogFilterTest`, `CsvUtilTest` (чистый JVM), `SettingsRepositoryTest`,
    `BackupRepositoryTest`, `MigrationTest`, `InventoryListRepositoryTest` (Robolectric),
    `FoodMathTest`, `FoodPlanExportTest`, `FoodPlanBridgeTest` (модуль «Раскладка»).
    В `build.gradle.kts`: `isIncludeAndroidResources = true` и
    `--add-opens java.base/java.io=ALL-UNNAMED` (+ `java.util`) для юнит-тестов.
  - `./gradlew :app:connectedDebugAndroidTest` — нужен эмулятор/устройство:
    `RoomDaoSmokeTest`, `MainActivitySmokeTest` (Espresso).
  - `./gradlew :app:lintDebug`.
- **CI/релиз** (`.github/workflows/`):
  - `ci.yml` — push/PR: `assembleDebug` + `testDebugUnitTest` + `lintDebug`;
  - `release.yml` — push в main с изменением `VERSION` или `workflow_dispatch`:
    сборка подписанных AAB/APK → тег `v<версия>` → GitHub Release с файлами
    `hikelists-<версия>.aab/.apk`. `versionCode = major*10000 + minor*100 + patch`
    считается в `app/build.gradle.kts` из `VERSION`. Ключ подписи — вне репо
    (`~/hikelists-release/`; на этой Windows-машине — `D:\work\android\hikelists-release`:
    `hikelists-release.jks`, `keystore.base64` — источник секрета `KEYSTORE_BASE64`,
    `keystore.password` — не читать и не выводить), в GitHub — 4 Secrets (настроены:
    APK v0.1.0 подписан сертификатом `CN=HikeLists`). Локальный `assembleRelease` без этих env-переменных
    уходит на debug-подпись — фоллбэк.
  - **RuStore (AAB)** — модель как у Play App Signing, но ключ подписи приложения
    загружает сам разработчик (через PEPK; RuStore его не генерирует), а AAB
    подписывается «ключом загрузки». Решение (2026-12-25): ключ подписи приложения =
    ключ загрузки = релизный ключ `CN=HikeLists` — `applicationId` один в GitHub
    Releases и RuStore, обновление из одного канала поверх другого работает.
    Файлы для консоли лежат вне репо: `~/hikelists-release/rustore/pepk_out.zip`
    (приватный ключ, зашифрованный открытым ключом RuStore) и `upload_cert.pem`
    (сертификат, публичный). AAB для загрузки — из GitHub Release (уже подписан тем
    же ключом). Проверено 2026-12-28: `upload_cert.pem` = сертификат
    `hikelists-release.jks` = подписант обоих APK с GitHub (SHA-256
    `28da8046…5667c`) — схема «один ключ» сходится. Команда PEPK с `--encryptionkey` из консоли — в локальном файле `q`.
    Тексты карточки витрины — `docs/rustore/card.md` (править вместе с README).
    Иконка витрины — `docs/rustore/icon-512.png`: центральные 72 из 108 dp адаптивной
    иконки на фоне `#26A69A`, без альфа-канала (требование RuStore). Получена так:
    VectorDrawable → `docs/rustore/icon.svg` (viewBox 18 18 72 72, `pathData` =
    SVG `d`) → headless Chrome (`--screenshot --window-size=512,512
    --user-data-dir=<временный каталог>`; процесс не выходит сам — остановить).
    Сверена с «App info» на эмуляторе. При смене иконки приложения перерисовать.
  - `instrumented.yml` — ручной запуск, эмулятор API 34.
- **Грабли KSP**: при правках DAO/`HikeListsDatabase` каскад ложных ошибок
  `Unresolved reference: entity` — транзиентный кэш (наблюдался на KSP 1.9.23,
  2026-12-25; на KSP 2.3.16 не воспроизводился пока). Лечится:
  `./gradlew --stop && ./gradlew :app:testDebugUnitTest --rerun-tasks`.
- **Эмулятор** (машина Windows; adb:
  `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb`, обычно устройство emulator-5554):
  - AVD **Pixel_5_API_34** (system-images;android-34;google_apis;x86_64, профиль
    pixel_5; cmdline-tools 12.0 установлены 2026-12-28 в
    `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest` — AVD и образы ставились
    вручную, студия их не создала). Гипервизор уже активен на машине — эмулятор
    ходит через WHPX, AEHD не нужен.
  - **Git Bash конвертирует `/sdcard/...` в Windows-пути** (`adb shell cat
    /sdcard/x` ищет `C:/Program Files/Git/sdcard/x`) — ставить
    `export MSYS_NO_PATHCONV=1` перед adb-командами с unix-путями.
  - установка+сброс базы: `adb install -r ...apk && adb shell pm clear io.github.tledkov.hikelists.debug`
  - запуск: `adb shell am start -n io.github.tledkov.hikelists.debug/io.github.tledkov.hikelists.MainActivity`
  - иконка приложения крупно (сверка с витриной): `adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:io.github.tledkov.hikelists.debug`
  - скриншот: `adb exec-out screencap -p > /tmp/x.png` (экран 1080x2340, density
    2.75 → 16dp = 44px; слепые adb-тапы
    легко промахиваются). Надёжный способ тапнуть по виджету — взять центр его
    `bounds` из `adb shell uiautomator dump /sdcard/ui.xml` по resource-id.
  Исключение — выпадающий список категорий в редакторе предмета: в дампе его не видно,
  и от дампа он закрывается; там тапать по координатам со скриншота. Какой `inputType`
  реально получила клавиатура: `adb shell dumpsys input_method | grep inputType`.
  - тема эмулятора: `adb shell cmd uimode night no|yes`.
- git user (локально): Taras Ledkov <tledkov@apache.org>.

## Архитектура — кратко

Слои: `domain` (чистые модели) → `data` (Room + репозитории, Flow) → `ui`
(Fragment + ViewModel + Adapter); иерархия списков — materialized path, вся
логика дерева — чистые функции `domain/ListTree`. Полное описание слоёв (модели,
DAO/репозитории, экраны), «Ключевые паттерны (НЕ нарушать)» и конвенции
локализации/единиц — в [docs/agent/architecture.md](docs/agent/architecture.md).
Нумерованные грабли 1–44 — в [docs/agent/gotchas.md](docs/agent/gotchas.md).

## Состояние (2027-01-02)

- **Ветки/публикация.** `main` = `8d4fb66` (влиты PR #11 «иерархия, флаги
  категорий, статистика» и #12 «drag, ручная сортировка»); опубликованы только
  v0.2.0 и v0.3.0 (2026-12-25, GitHub Releases; v0.3.0 — и в RuStore), их БД =
  схема v2. Ветка `feature/food` = `d4b8f1e` (запушена, в `main` не влита), на
  3 коммита впереди: `e95e673` food plan (Ф17 + правки UI), `1ec942a` resource
  paths (Ф18), `d4b8f1e` bugfix (Ф19 + багфиксы чипов/CAB 2027-01-02; там же
  VERSION → 0.6.0). На `d4b8f1e` дерево чистое, 133 юнит-теста + lint — зелёные.
  В рабочем дереве поверх — Ф20 (имперские единицы в «Раскладке», 2027-01-02),
  не закоммичено; 141 юнит-тест + lint — зелёные.
  Схема БД = **v8**, не публиковалась ⇒ до релиза правится на месте (грабля 33),
  после релиза — только миграции поверх цепочки.
- **Перед релизом 0.6.0:** полный перевод `food_strings.xml` ×7 (сейчас en + ru,
  остальные локали — en-фолбэк); не проверены: поворот экрана на экранах
  раскладки, `connectedDebugAndroidTest`, обновление поверх v0.3.0 из RuStore.
- **Открытые вопросы:** зависание обновления 0.2.0 → 0.3.0 у пользователя
  (2026-12-28; на эмуляторе не воспроизвелось — подписи и versionCode сходятся,
  для диагностики нужен телефон с USB-отладкой). Первый ручной запуск
  `instrumented.yml`. Косметика светлой темы: заголовок «Lists» и стрелка
  «назад» тёмные на фиолетовом тулбаре (иконки меню белые) — решение за
  пользователем.
- **Зафиксированные решения (долговечные; детали и обоснования — в PLAN.md
  и architecture.md):**
  - удаление из черновиков (CAB редактора списка, строки предметов) — без
    подтверждения; destructive-операции по БД (массовое удаление предметов,
    продукт/вариант меню/раскладка с каскадом) — с подтверждением; «Удалить»
    в PopupMenu карточки списка — без подтверждения (выбор пользователя);
  - множественный выбор — CAB-паттерн (лонг-тап → «Selected: N», тап = toggle);
    попап-меню на строках нет; исключение — карточки списков (лонг-тап
    PopupMenu: Чеклист / Копировать / Переместить список / Удалить);
  - отчёты (донат категорий, «закупка по группам») — всегда по весу desc;
    `manualOrder` справочников на отчёты не влияет;
  - еда следует настройке единиц веса (Ф20): отображение и ввод — г/кг или oz/lb;
    хранение и экспорт TSV/CSV/Markdown — всегда граммы; шаг кластера в
    imperial — ±0.5 oz;
  - `duplicateDeep` списка не назначает копии `manualOrder = max+1` (копия
    получает 0, порядок стабилен по id) — принято «терпимо».
- **Отложенное:** `editingItem`/tabs-by-position в инвентаре (хрупко — переделать
  при ревизии inventory). Локальные файлы в корне репо — в git НЕ добавлять:
  `pepk.jar`, `q`, `ONLINE.md` (исключён через `.git/info/exclude`).

## Демо-данные (кратко)

Категории: Backpack («большая тройка»), To Sleep («большая тройка»), Primary
(первая необходимость), Secondary (лагерь/кухня), Clothing, Food & fuel
(`isVariable=true`, расходуемое) — 34 предмета. Списки (фаза 15, 2026-12-31):
«Поход на Енисей» (id 1, teal #4DB6AC, «Летний поход, 7 дней», корень без своих
предметов — вес 14,8 кг/27 предметов складывается из подсписков) → «Багаж»
(id 3, orange #FFB74D, 16 позиций, целевой вес 23 000 г — авиа-лимит) и
«Ручная кладь» (id 4, light green #AED581, 11 позиций, Документы и Фонарик
отмечены); отдельно «Однодневный поход» (id 2, indigo #7986CB, 10 позиций,
`savedAt` = день раньше). Еда ×7 — переменный вес. Имена предметов/списков —
ресурсы `demo_*` (values = en, values-ru = ru; прочие локали — английский
фолбэк), сеются локалью устройства при первом запуске; названия категорий —
ресурсы локали ×7.
