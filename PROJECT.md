# PROJECT.md — карта знаний о проекте HikeLists

> Файл для быстрой реориентации (после очистки контекста). План фич и открытые вопросы —
> в [PLAN.md](PLAN.md). Этот файл — устройство проекта, конвенции, грабли, команды.
> Обновляй оба файла по ходу работы. Точка входа для агентов — [AGENTS.md](AGENTS.md)
> (автоматически читается клиентом). Публичная документация — [README.md](README.md).

## Что это

Android-приложение для управления снаряжением и чек-листами походов (аналоги:
HikePack, Hikt). Пакет `io.github.tledkov.hikelists`, debug-суффикс `.debug`.
Автор: Taras Ledkov (локальный git user настроен). Репозиторий публичный:
github.com/tledkov/hike-lists (лицензия MIT). Разрешений в манифесте нет вообще
(даже INTERNET) — это заявлено в README («приватность»), не добавлять молча.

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
  CLI без java в PATH: `export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"`.
  Wrapper обновляется правкой `distributionUrl` в
  `gradle/wrapper/gradle-wrapper.properties` (старый wrapper-jar качает новый дистрибутив нормально).
- **Тесты** (47 unit-тестов в 7 классах + 3 класса androidTest, все зелёные):
  - `./gradlew :app:testDebugUnitTest` — JUnit4 + Robolectric 4.11.1:
    `WeightTest`, `WeightInputTest`, `InventoryListTest`, `CatalogFilterTest`, `CsvUtilTest`
    (чистый JVM), `SettingsRepositoryTest`, `BackupRepositoryTest` (Robolectric).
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
  - скриншот: `adb exec-out screencap -p > /tmp/x.png` (экран 1080x2220; слепые adb-тапы
    легко промахиваются). Надёжный способ тапнуть по виджету — взять центр его
    `bounds` из `adb shell uiautomator dump /sdcard/ui.xml` по resource-id.
  Исключение — выпадающий список категорий в редакторе предмета: в дампе его не видно,
  и от дампа он закрывается; там тапать по координатам со скриншота. Какой `inputType`
  реально получила клавиатура: `adb shell dumpsys input_method | grep inputType`.
  - тема эмулятора: `adb shell cmd uimode night no|yes`.
- git user (локально): Taras Ledkov <tledkov@apache.org>.

## Архитектура

Слои: `domain` (чистые модели) → `data` (Room + репозитории, Flow) → `ui` (Fragment + ViewModel + Adapter).

### domain/
- `InventoryItem(id, category?, Weight(weightGr), name, description, img)`
- `Weight(weightGr)` + `WeightUnit { GRAM, OUNCE, POUND }` (`gramsPerUnit` — единый
  источник коэффициентов пересчёта): `value(unit)` — целые единицы, `inUnit(unit)` —
  дробное значение, `from(Int, unit)` и `fromFractional(Double, unit)` → граммы.
- `Category(id, name, description, color)` — `toString()` = name (для spinner/dropdown)
- `InventoryList(id, name, description, items: List<UsedItem>, color)` + `weight()`
  (вес с учётом ×count), `checkedCount()` (число отмеченных строк), `firstUncheckedIndex()`
  (индекс первой неотмеченной или -1); `UsedItem(item, count, checked)`
- **Конвенции домена**: цвет — ARGB `Int` (НЕ android.graphics.Color, НЕ строка);
  коллекции иммутабельные (`List`); Serializable не используется; никаких
  импортов `android.*` (юнит-тесты падают на заглушке android.jar).

### data/
- Entities: `ItemEntity`, `CategoryEntity`, `ItemsListEntity`, `RelationItemToItemsListEntity`
  (все color: Int; в entity-файлах НЕ удалять импорт `...Companion.TABLE_NAME` — Room/KSP падает).
- DAO (в пакете `data/`, не `data/dao/`): `ItemDao`, `CategoryDao`, `ItemListsDao`,
  `RelationItemToItemListsDao` (`deleteByListId`, `deleteByItemId`).
- Репозитории: `InventoryItemRepositoryImpl(itemDao, categoryRepository, relationDao)`
  (категории читает **реактивно** через `combine`; `delete` чистит связи предмета),
  `InventoryListRepositoryImpl` (`getAllInventoryLists` — один `combine` трёх
  потоков, без N+1; `deleteById` чистит связи списка), `CategoryRepositoryImpl`.
- `SettingsRepository` — object на SharedPreferences (`init` в App.kt); синхронный,
  не реактивный: экраны перечитывают при пересоздании вьюхи.
- `BackupRepository` — backup/restore ZIP (4 CSV + `manifest.txt`); restore = полная
  замена в транзакции с валидацией ссылок; `importEquipment` — CSV с обязательным
  заголовком `name,description,weightGr`, строки ДОБАВЛЯЮТСЯ (без категории).
- `data/csv/CsvUtil` (`line`/`rows`).
- `HikeListsDatabase`: version 2 + `fallbackToDestructiveMigration()` (схема нестабильна;
  TODO миграции). Внешних ключей в схеме НЕТ — целостность связей держится кодом.
  **Сид демо-данных в `onOpen`** (НЕ onCreate! onCreate не вызывается
  после destructive-миграции — уже обжигались), идемпотентно «только на полностью
  пустой БД»: 5 категорий + 31 предмет (id 1..31) + списки Weekend hike (id 1, 12
  позиций, 2 отмечены) и Day hike (id 2).
- App.kt — ручной DI (без Hilt): `database.getInstance` → репозитории. Никакого
  `runBlocking` в onCreate.

### ui/
- `ui/lists/`: `ListsFragment` (вкладка Lists; меню: add + duplicate) +
  `InventoryListsAdapter` (НЕ называть ListAdapter — конфликт с androidx) +
  `ListsViewModel` (черновик, `duplicateList`, `Event`) + `EditListFragment`
  (меню Save / toggle-checked / palette / Delete / + / Share; строка краткой
  статистики над списком — `updateStats(draft)`: общий вес и «отмечено/всего»,
  тап по счётчику = `scrollToFirstUnchecked()`) +
  `ListItemsAdapter` (строки `list_item_element.xml`, инлайн-редактор количества).
- `ui/inventory/`: `AllInventoryFragment` (вкладка Inventory, табы+ViewPager),
  `CategoryItemsFragment` (общая вкладка каталога, режимы `MODE_EDIT`/`MODE_SELECT`
  через аргументы), `CategoryTabsPagerAdapter`, `ItemAdapter`/`ItemViewHolder` (строки
  `item.xml`), `EditItemFragment`, `InventoryViewModel` (tabs/allItems/editingItem),
  `CatalogFilter` (чистая фильтрация/сортировка), `SortMode`, `InventoryMenus`.
- `ui/picker/`: `ItemPickerFragment` + `ItemPickerViewModel` (выбор предметов в список;
  применяется кнопкой Save, back — отмена).
- `ui/settings/`: `SettingsFragment` (единицы веса, категории, Backup/Restore/Import,
  секция About: версия + ссылка на GitHub), `SettingsViewModel`, `EditCategoriesFragment`
  + `EditCategoriesViewModel` + `CategoriesAdapter`.
- `ui/common/`: `CheckCircleBinder` (кружок: цвет категории ↔ зелёная галочка — общий
  для редактора списка, инвентаря и пикера), `ListColorPalette` (10 пастельных цветов +
  random()), `SwatchRow`, `WeightFormatter` (отображение по настройкам), `WeightInput`
  (поле ввода веса ⇄ `Weight`: чистый Kotlin, без Android), `Event` (одноразовое LiveData-событие).
- Навигация: `res/navigation/mobile_navigation.xml`; destinations: navigation_lists,
  navigation_inventory, navigation_settings, editItemFragment, editListFragment (arg
  listId, -1 = новый), itemPickerFragment (action из editListFragment).

### Ключевые паттерны (НЕ нарушать)
- **Черновик редактора списка — в `ListsViewModel`** (`draftLd` + loadDraft/setDraftName/
  setDraftItemChecked/setDraftItemCount/removeDraftItemAt/applyItemSelection/saveDraft/
  deleteDraft/resetDraft). `loadDraft` **пропускается**, если черновик уже загружен для
  того же listId (иначе возврат из пикера/поворот затирают правки состоянием из БД —
  это был баг). `resetDraft()` — при выходе из редактора (back/стрелка/Delete):
  **вышел без Save — изменения потеряны** (задокументировано в README).
- Адаптеры: снимок списка + `DiffUtil.calculateDiff(...).dispatchUpdatesTo(this)`;
  локальные UI-состояния (например `editingPosition` кластера количества) — в адаптере.
- Кнопка Save в редакторе списка — **сохраняет и остаётся** (Toast «Saved»), без
  навигации; после вставки нового списка VM записывает полученный id в черновик
  (иначе повторный Save создаёт дубликат).
- `saveDraft`/методы черновика защищены флагом `draftLoaded`.
- Cancel = системный back + стрелка тулбара (без кнопок Cancel). Закрытие кластера
  количества: back-диспетчер, row-click, Done на клавиатуре, тап по пустому месту.
- Все пункты меню редактора списка — `showAsAction="always"` (иначе прячутся в overflow).
- При изменении состава табов инвентаря: пересобирать вкладки ДО уведомления LiveData,
  иначе вкладки залипают на старом состоянии.

## Известные грабли (уже обожглись, не повторять)

1. **Android-классы в JVM-тестах** (`android.icu.MeasureUnit` в `Weight`) — юнит-тесты
   падают на заглушке android.jar. Правило: никаких `android.*` импортов в `domain/`;
   для Android-контекста в тестах — Robolectric (+ `--add-opens`, иначе
   FileDescriptor-интерцептор падает с InaccessibleObjectException).
2. **Пробелы в backtick-именах методов androidTest** — D8 не дексирует («Space
   characters in SimpleName»): в androidTest имена методов — только camelCase
   (в JVM unit-тестах пробелы допустимы).
3. **AGP сносит приложение после connectedDebugAndroidTest** — после прогона APK
   деинсталлируется; для ручной проверки переустановить (`installDebug`/adb install).
4. **BottomNavigationView** — у пункта ДВА TextView подписи (selected/unselected):
   Espresso `withText` находит оба (AmbiguousViewMatcher) → кликать по id пункта
   меню (`R.id.navigation_inventory` и т.п.).
5. **pm clear стирает и per-app locale override** — локаль приложения
   (`cmd locale set-app-locales`) выставлять ПОСЛЕ pm clear.
6. **RecyclerView с `wrap_content` + `setHasFixedSize(true)`** — RV не делает
   requestLayout при приходе данных → пустой экран (баг Lists после рестарта);
   правило: высота RV — `0dp` с констрейнтами, флаг не ставить.
7. **RecyclerView «съедает» касания** — тапы по строкам не доходят до
   root-обработчика фрагмента; dismiss-логику вешать на корень строки.
8. **Чекбокс/листенер при рецикле ViewHolder** — классическая ловушка; сейчас
   используется tap-логика, не onCheckedChange.
9. **Изменение схемы БД без смены version** = рантайм-падение; меняя entities —
   поднимай версию (пока destructive-миграция = потеря данных на устройствах).
10. **Room-сущности**: `@Entity(tableName = TABLE_NAME)` требует явного импорта
    Companion-константы, иначе KSP падает с малопонятным `ClassCastException
    ... KSErrorType`.
11. **Транзиентный сбой KSP** при правках DAO — каскад ложных ошибок
    `Unresolved reference` в DAO; лечится `gradle --stop` + `--rerun-tasks`.
12. **Цвет как строка** — `Color.toString()` не парсится `Color.parseColor`: списки
    всегда становились серыми. Теперь ARGB Int на всех уровнях.
13. **`RoomDatabase.Callback#onCreate`** не вызывается после destructive-миграции —
    сидить в `onOpen` с проверками «таблица пустая».
14. **Удаление без чистки связей → «сироты» в relation.** Внешних ключей нет:
    удаляя предмет или список, удаляй и их строки в
    `relation_item_to_items_list` (`deleteByItemId` / `deleteByListId`). Список
    сирот не показывает (mapNotNull), но `restore` такого бэкапа падал с
  `BackupFormatException: unknown itemId` (исправлено, есть регрессионные тесты
  в `BackupRepositoryTest`; при экспорте сироты отфильтровываются).
15. **PEPK (`pepk.jar`) требует настоящий терминал**: пароли читает через
    `System.console()` (без TTY падает), а флаги `--keystore-pass`/`--key-pass`
    светили бы пароль в списке процессов. Запускать скриптом
    `~/hikelists-release/tools/run_pepk.exp` (expect подставляет пароль из
    `keystore.password` через псевдотерминал, не печатая его) под
    `sandbox-exec -f ~/hikelists-release/tools/pepk.sb` (сеть запрещена, запись
    только в `rustore/`). Аргументы скрипта: jar, keystore, alias, output,
    encryptionkey-hex, файл пароля, профиль; существующий `--output` не
    перезаписывает — удалить вручную. Сверить хеш `pepk.jar` с официальным не с чем
    (старые хосты Google недоступны) — поэтому только в песочнице. Совет инструкции
    RuStore «конвертировать `.jks` → `.keystore`» не нужен: это лишь расширение,
    реальный тип хранилища PKCS12, PEPK читает его напрямую.
16. **На эмуляторе может стоять старая сборка.** Снапшот сохраняет давно
    установленную версию (2026-12-25 там была сборка 1.0 со стандартной иконкой
    Android). Перед любой сверкой интерфейса или иконки — `./gradlew :app:installDebug`
    и проверить `adb shell dumpsys package <pkg> | grep versionName`.
17. **Дробный ввод числа с локальным разделителем.** `editText.inputType = …numberDecimal`
    создаёт фильтр цифр, принимающий только «.» (на русской клавиатуре разделитель «,» —
    он молча отбрасывается). Явный `keyListener = DigitsKeyListener.getInstance(locale, false, true)`
    принимает локальный разделитель, но сбрасывает тип поля в текст — клавиатура
    становится буквенной. Задавать оба, по порядку: сначала `keyListener`, затем
    `setRawInputType(number[|decimal])` (`EditItemFragment.setupWeightField`).
18. **Проверка обновления «поверх» релизными APK** (например, 0.2.0 → 0.3.0): APK
    из GitHub Releases ставится на эмулятор рядом с debug-пакетом (applicationId
    без `.debug`), `adb install -r` обновляет поверх, данные и настройки
    сохраняются. Путь к APK — Windows-путь (`cygpath -w`): с
    `MSYS_NO_PATHCONV=1` Git Bash не конвертирует `/tmp/...`, и adb пишет
    `failed to stat`. Системный «Package Installer» из adb shell открыть нельзя
    (API 34): `am start -a INSTALL -d content://…` → `SecurityException: UID 2000
    does not have permission`, с `file://` intent не резолвится — сценарий
    «скачал APK → системное окно установки» на эмуляторе не воспроизводится.
19. **`versionCode` не монотонен между 0.1.0 и 0.2.0**: формула
    `major*10000 + minor*100 + patch` даёт 0.1.0 → 10000, 0.2.0 → 200, 0.3.0 → 300.
    На устройстве с билдом 0.1.0 (в том числе debug-сборка из Studio) установка
    0.2.x/0.3.x поверх падает с `INSTALL_FAILED_VERSION_DOWNGRADE` — только
    удалить и поставить заново. С 0.2.0 код растёт монотонно (до 1.0.0 → 10000).

## Состояние (2026-12-28)

- **Миграция тулчейна под новую Android Studio (Rabbit 3 / 2026.2.3, 2026-12-28,
  не закоммичено)**: Gradle 8.2→9.6.0, AGP 8.2.2→9.5.0 с built-in Kotlin (убраны
  `kotlin-android` и kapt — kapt и так не использовался), KSP→2.3.16,
  Room→2.8.5 (fallbackToDestructiveMigration → `dropAllTables = true`),
  Navigation/safeargs→2.9.8, Robolectric→4.18.1. compileSdk/target 34 не менялись.
  Проверено на JDK 25 (JBR студии): assembleDebug, 47 юнит-тестов, lint,
  компиляция androidTest — все зелёные. CI не менялся (JDK 21 совместим).
  Известные предупреждения (не блокеры, существовали и раньше): Room
  «Schema export directory», deprecated `Resources.getColor` (5 мест в сид-коде),
  K2-warning на nullable `Writer` в vendored `CSVWriter`, «source/target 8
  obsolete» от JDK 25. `.gitignore`: добавлены `*.db`, `q`, `pepk.jar`.
- **Открыто: пользователь сообщает о зависании обновления 0.2.0 → 0.3.0**
  (где именно — клиент RuStore, системный установщик или само приложение —
  не уточнено, 2026-12-28). Проверено на эмуляторе: слой данных между релизами
  не менялся (схема и `version = 2` те же, миграции нет); оба APK с GitHub
  подписаны одним сертификатом `CN=HikeLists` (SHA-256 `28da8046…5667c`),
  versionCode 200 → 300; `adb install -r` 0.2.0 → 0.3.0 проходит без ANR, данные
  (списки, отметки) и настройка единиц сохраняются, новые экраны 0.3.0 на старых
  данных работают. Не проверено: путь RuStore (шаг R7 старого PLAN — «с
  GitHub-версии обновиться из RuStore») и вендорские установщики — нужен телефон
  с USB-отладкой (logcat во время обновления; `dumpsys package` → `signatures`).
  После проверки на эмуляторе остался релизный пакет `io.github.tledkov.hikelists`
  0.3.0 с тестовыми данными (`signatures:[aa382ce3]`).
- **`main`** = `561fe74` = тег **v0.3.0** (PR #3–#10: интерфейс и демо-данные,
  настройки и Share, сортировка/поиск/локализация, CI, тесты, About, Duplicate,
  README; #9 — краткая статистика списка и ввод веса в выбранных единицах; #10 —
  релиз). На GitHub опубликованы только v0.2.0 и v0.3.0 (оба 2026-12-25 UTC,
  `hikelists-<версия>.aab/.apk`).
- **Краткая статистика списка и ввод веса предмета в выбранных единицах** —
  работа 2026-12-26 в ветке `feature/stats` (исправление «в имперских единицах
  поле веса остаётся в граммах»); вошла в `main` через PR #9 и вышла в v0.3.0.
  Проверено на эмуляторе (en и ru, имперские и метрика); решения — в истории
  PLAN.md.
- **RuStore**: все работы завершены успешно (со слов пользователя, 2026-12-26);
  прежние шаги фазы R — в истории PLAN.md.
- Открыто: первый ручной запуск `instrumented.yml`.
- Локальные файлы пользователя в корне репо — НЕ добавлять в git: `pepk.jar`, `q`.
- **Локализация**: `values-ru`, `values-es`, `values-de`, `values-fr`,
  `values-it`, `values-zh` (упрощённый китайский) — полный перевод UI + plurals
  `items_count_plural` (в коде — `getQuantityString`).
  ВАЖНО про категории: они сеются в БД **при первой установке** с ресурсами той
  локали, что была на устройстве; смена локали потом категории в БД не переводит
  (это данные). Названия списков/предметов — тоже данные. oz/lb в ru-локали —
  международные обозначения.
- Единицы веса: `WeightUnit` + `SettingsRepository` (если не задано — дефолт из
  локали устройства: US/LR/MM → имперская, остальные — метрическая; явный выбор
  приоритетен). Ввод веса в редакторе предмета — в единицах из настроек: целые граммы
  либо унции с точностью 0.1 (`WeightInput`; суффикс и клавиатура —
  `EditItemFragment.setupWeightField`); в доме и БД всегда граммы. Точность — одна
  десятая, как и при отображении веса (сотые не нужны). Поле показывает унции
  округлённо: шаг 0.1 oz ≈ 2.83 г, и 330 г показываются как «11.6», хотя «11.6» —
  это 329 г. Поэтому **текст поля, который пользователь не менял, при сохранении не
  пересчитывается** (`EditItemFragment.readWeight`) — иначе вес молча сдвигался бы.
- **Тёмная тема** (DayNight) проверена. В **светлой** теме осталась косметика
  (видно на скриншотах README, решение за пользователем): заголовок «Lists» и
  стрелка «назад» в редакторе/пикере тёмные на фиолетовом тулбаре, тогда как
  иконки меню заданы белыми (`app:iconTint`).
- Отложенные мелочи: кружок цвета категории в ExposedDropdownMenu,
  динамическая иконка toggle-checked,
  `editingItem`/tabs-by-position в инвентаре (хрупко — переделать при ревизии
  inventory).

## Демо-данные (кратко)

Категории: Backpack, To Sleep, Primary (снаряжение первой необходимости),
Secondary (лагерь/кухня), Clothing — по 5–7 предметов, итого 31. Списки:
Weekend hike (12 позиций, Headlamp и Socks отмечены, Socks ×2, цвет teal
#4DB6AC), Day hike (10 позиций, цвет indigo #7986CB).
