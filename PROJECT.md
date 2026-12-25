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
- minSdk 26, target/compile 34; AGP 8.2.2, Kotlin 1.9.23, KSP 1.9.23-1.0.19.
- **Gradle wrapper восстановлен** (версия 8.2) — собирать
  `./gradlew :app:assembleDebug`; APK: `app/build/outputs/apk/debug/app-debug.apk`.
  Локальный Gradle 8.5 (sdkman) тоже работает; JDK 21.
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
    (`~/hikelists-release/`), в GitHub — 4 Secrets (настроены: APK v0.1.0 подписан
    сертификатом `CN=HikeLists`). Локальный `assembleRelease` без этих env-переменных
    уходит на debug-подпись — фоллбэк.
  - **RuStore (AAB)** — модель как у Play App Signing, но ключ подписи приложения
    загружает сам разработчик (через PEPK; RuStore его не генерирует), а AAB
    подписывается «ключом загрузки». Решение (2026-12-25): ключ подписи приложения =
    ключ загрузки = релизный ключ `CN=HikeLists` — `applicationId` один в GitHub
    Releases и RuStore, обновление из одного канала поверх другого работает.
    Файлы для консоли лежат вне репо: `~/hikelists-release/rustore/pepk_out.zip`
    (приватный ключ, зашифрованный открытым ключом RuStore) и `upload_cert.pem`
    (сертификат, публичный). AAB для загрузки — из GitHub Release (уже подписан тем
    же ключом). Команда PEPK с `--encryptionkey` из консоли — в локальном файле `q`.
    Тексты карточки витрины — `docs/rustore/card.md` (править вместе с README).
    Иконка витрины — `docs/rustore/icon-512.png`: центральные 72 из 108 dp адаптивной
    иконки на фоне `#26A69A`, без альфа-канала (требование RuStore). Получена так:
    VectorDrawable → `docs/rustore/icon.svg` (viewBox 18 18 72 72, `pathData` =
    SVG `d`) → headless Chrome (`--screenshot --window-size=512,512
    --user-data-dir=<временный каталог>`; процесс не выходит сам — остановить).
    Сверена с «App info» на эмуляторе. При смене иконки приложения перерисовать.
  - `instrumented.yml` — ручной запуск, эмулятор API 34.
- **Грабли KSP**: при правках DAO/`HikeListsDatabase` каскад ложных ошибок
  `Unresolved reference: entity` — транзиентный кэш (повторился 2026-12-25 при
  добавлении запроса в DAO). Лечится:
  `./gradlew --stop && ./gradlew :app:testDebugUnitTest --rerun-tasks`.
- **Эмулятор** (adb: `~/Library/Android/sdk/platform-tools/adb`, устройство emulator-5554):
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

## Состояние (2026-12-26)

- **`main`** = `303d52c` = тег **v0.2.0** (PR #3–#8: интерфейс и демо-данные, настройки
  и Share, сортировка/поиск/локализация, CI, тесты, About, Duplicate; #8 — README,
  скриншоты, фикс «осиротевших» связей). Релиз v0.2.0 опубликован на GitHub
  2026-12-25 (`hikelists-0.2.0.aab/.apk`).
- **Ветка `feature/stats`** (запушена в `4920fad` — то же, что `feature/prepare-to-release`;
  относительно `main` там только `docs/rustore/` и правки PLAN/PROJECT) — в ней
  **незакоммиченная работа 2026-12-26: краткая статистика списка** (план и решения —
  PLAN.md, раздел «Краткая статистика списка»). Готово и проверено на эмуляторе,
  новые файлы добавлены в индекс (`git add`), коммитит пользователь. Для релиза
  нужно поднять `VERSION`.
- **В той же ветке, незакоммичено (2026-12-26): ввод веса предмета в выбранных
  единицах** — исправление «в имперских единицах поле веса остаётся в граммах»
  (план, решения и известное ограничение — PLAN.md, раздел «Ввод веса предмета»).
  Готово, проверено на эмуляторе (en и ru, имперские и метрика).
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
