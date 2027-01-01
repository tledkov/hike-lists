# PROJECT.md — карта знаний о проекте HikeLists

> Файл для быстрой реориентации (после очистки контекста). План фич и открытые вопросы —
> в [PLAN.md](PLAN.md). Этот файл — устройство проекта, конвенции, грабли, команды.
> Обновляй оба файла по ходу работы. Точка входа для агентов — [AGENTS.md](AGENTS.md)
> (автоматически читается клиентом). Публичная документация — [README.md](README.md)
> (русская версия) и [README.en.md](README.en.md) (английская; править синхронно).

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

## Архитектура

Слои: `domain` (чистые модели) → `data` (Room + репозитории, Flow) → `ui` (Fragment + ViewModel + Adapter).

### domain/
- `InventoryItem(id, category?, Weight(weightGr), name, description)`
- `Weight(weightGr)` + `WeightUnit { GRAM, OUNCE, POUND }` (`gramsPerUnit` — единый
  источник коэффициентов пересчёта): `value(unit)` — целые единицы, `inUnit(unit)` —
  дробное значение, `from(Int, unit)` и `fromFractional(Double, unit)` → граммы.
- `Category(id, name, description, color, isBigThree = false, isVariable = false,
  isFood = false, manualOrder = 0)` — `toString()`
  = name (для spinner/dropdown). Флаги гонят статистику списка: «большая тройка»
  (палатка, спальник, рюкзак) и «переменный вес» (еда, топливо).
- `InventoryList(id, name, description, items: List<UsedItem>, color, savedAt = 0,
  targetGr = null, path = "", manualOrder = 0)` + `weight()` (вес с учётом ×count),
  `checkedCount()` (число отмеченных строк), `checklistOrder()` (неотмеченные, потом
  отмеченные; внутри — порядок списка); `UsedItem(item, count, checked)`. `savedAt` —
  время последнего сохранения, мс (0 — неизвестно, карточка его прячет); `targetGr` —
  целевой вес (лимит багажа) в граммах, null = не задан; `path` — materialized path
  предков: `''` корень, `'3'` ребёнок списка 3, `'3/7'` — внук; `manualOrder` — позиция
  в ручной сортировке, сравнивается ТОЛЬКО среди соседей (детей одного родителя).
- `ListNode(list, depth, children)` (дерево списков; `subtreeWeightGr`/`subtreeItemCount`),
  enum `ListSort` (7 режимов: `NAME_ASC/DESC`, `WEIGHT_ASC/DESC`, `SAVED_AT_ASC/DESC` — дефолт DESC — и `MANUAL`; при равенстве стабильный id), `TreeOrderPlan(paths, manualOrders)`
  и `object ListTree` — **вся иерархия считается чистыми функциями**: `chainOf` (позиция
  узла), `of(lists, sort)` (сборка дерева: сироты → корни, циклы обрезаются; порядок
  соседей — по режиму сортировки, вес — по поддереву), `flatten` (DFS-строки),
  `subtreeOf(lists, rootId)` (поддерево плоско, корень первый; для чеклиста и дубликата),
  `subtreeSize(rows, position)` (блок «строка + потомки» в плоском списке),
  `dragPlan(rows, draggedId, span, visualDepth, lists)` (план после перетаскивания:
  допустимая глубина на «шве» — от глубины строки снизу до «строка сверху + 1»
  (между корнями допускает 1 — карточка на месте вкладывается в соседа сверху),
  родитель — ближайшая строка сверху с глубиной на 1 меньше, порядок
  перенумеровывается плоско; span передаёт вызывающий —
  глубины строк блока при drag «застряли» старыми), `movePlan(rows, movedId, parentId,
  lists)` («Переместить список»: последним ребёнком / последним корнем, пишет один
  manualOrder = max+1, чужой порядок не трогает; null — уже на месте/цель внутри
  поддерева), `reparentedPaths`/`reparentedToRootPaths` (перенос поддерева под родителя
  / в корень; null = запрет — родитель внутри переносимого поддерева). Формулы путей и
  «швов» выверены тестами `ListTreeTest` (20 тестов).
- `ListStats.of(list)` / `ofLists(lists)` — статистика веса: общий вес, по категориям
  (вес, доля), большая тройка, базовое (включая предметы без категории), расходуемое;
  инвариант `base + variable = total`; `ofLists` — то же по всему дереву багажа.
- **Конвенции домена**: цвет — ARGB `Int` (НЕ android.graphics.Color, НЕ строка);
  коллекции иммутабельные (`List`); Serializable не используется; никаких
  импортов `android.*` (юнит-тесты падают на заглушке android.jar).

### data/
- Entities: `ItemEntity`, `CategoryEntity` (`isBigThree`, `isVariable`,
  `isFood`, `manualOrder`), `FoodGroupEntity` (`manualOrder`),
  `ItemsListEntity` (`savedAt`, `targetGr`, `path`, `manualOrder`),
  `RelationItemToItemsListEntity`
  (все color: Int; в entity-файлах НЕ удалять импорт `...Companion.TABLE_NAME` — Room/KSP падает).
  Новые колонки получают `@ColumnInfo(defaultValue = …)`, повторяющий миграцию.
- DAO (в пакете `data/`, не `data/dao/`): `ItemDao`, `CategoryDao`, `ItemListsDao`
  (`getAllItemsLists` — `ORDER BY savedAt DESC, id ASC`; `updatePath` + `updateManualOrder`
  — переносы/порядок; `maxManualOrder` — новой вставке max+1; `deleteByIds` —
  каскадное удаление поддерева), `RelationItemToItemListsDao`
  (`deleteByListId`, `deleteByListIds`, `deleteByItemId`, `setChecked`, `setAllChecked`
  — точечные UPDATE для чеклиста).
- Репозитории: `InventoryItemRepositoryImpl(itemDao, categoryRepository, relationDao)`
  (категории читает **реактивно** через `combine`; `delete` чистит связи предмета),
  `InventoryListRepositoryImpl(db, itemListsDao, relationDao, itemRepository)`
  (`getAllInventoryLists` — один `combine` трёх потоков, без N+1; `upsert` штампует
  `savedAt`, новой вставке даёт `manualOrder = max+1` — последней в ручной
  сортировке; **`deleteById` — каскад по поддереву** (список + потомки по цепочке,
  их связи); `observeById`, `setItemChecked`, `setAllChecked`; иерархия:
  `applyTreeOrder(paths, manualOrders)` — единственный писатель переносов (планы
  считают `ListTree.dragPlan`/`movePlan`; свайповые `moveUnder`/`promote` удалены),
  `duplicateDeep` (глубокая копия: структура, предметы, количества,
  отметки, целевые веса; savedAt корня — сейчас), `saveTree` (Save редактора: список +
  состав «грязных» подсписков, одна транзакция)),
  `CategoryRepositoryImpl`.
- `SettingsRepository` — object на SharedPreferences (`init` в App.kt); синхронный,
  не реактивный: экраны перечитывают при пересоздании вьюхи. Ключи: `weightUnit`,
  `listsSort` (режим сортировки вкладки «Списки», дефолт — по дате).
- `BackupRepository` — backup/restore ZIP (11 CSV + `manifest.txt`, `schemaVersion=8`;
  `items_list.csv` — 8 колонок, последняя `manualOrder`; `item.csv` — 5 колонок,
  `img` удалено в v7; с v8 — `food_group/food_product/meal_option/
  meal_option_ingredient/food_plan/food_plan_extra/food_plan_slot.csv`);
  restore = полная замена в
  транзакции с валидацией ссылок + `sanitizePaths` (битые цепочки предков → корни);
  заголовки `category.csv` и `items_list.csv` принимаются старых версий (category:
  4/6/7 колонок и v8-до-Ф19 с isFood без manualOrder → флаги/порядок по умолчанию;
  items_list: 4–7 колонок → время/лимит/path/порядок по умолчанию) и новые;
  `food_group.csv` — `manualOrder` (заголовок v8-до-Ф19 `sortOrder` принимается);
  заголовок `item.csv`
  с `img` (копии до v6) принимается, колонка отбрасывается; food-файлы в копиях
  до v8 отсутствуют — допустимо (таблицы остаются пустыми); `importEquipment` — CSV
  с обязательным заголовком `name,description,weightGr`, строки ДОБАВЛЯЮТСЯ (без
  категории).
- `data/csv/CsvUtil` (`line`/`rows`).
- `HikeListsDatabase`: **version 8** + `MIGRATION_2_3` (флаги категорий `isBigThree`/`isVariable`, `savedAt`),
  `MIGRATION_3_4` (`targetGr`), `MIGRATION_4_5` (`path TEXT NOT NULL DEFAULT ''`),
  `MIGRATION_5_6` (`manualOrder INTEGER NOT NULL DEFAULT 0`, затем UPDATE —
  плоский индекс текущего порядка `savedAt DESC, id ASC`: ручная сортировка
  ничего не переставляет), `MIGRATION_6_7` (удаление спящего `item.img`
  копией таблицы — `ALTER TABLE DROP COLUMN` требует SQLite 3.35+, на
  minSdk 26 встроенный SQLite старее), `MIGRATION_7_8` (7 таблиц модуля
  «Раскладка» + `category.isFood`; только CREATE/ALTER ADD — существующие
  таблицы не трогаются) —
  настоящие миграции (приложение опубликовано, destructive стёр бы данные);
  `fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)` — при апгрейде
  **без** миграции Room падает (см. граблю 20). Внешних ключей в схеме НЕТ —
  целостность связей и дерева держится кодом.
  **Сид демо-данных в `onOpen`** (НЕ onCreate! onCreate не вызывается после
  destructive-миграции — уже обжигались), идемпотентно «только на полностью пустой БД»:
  6 категорий + 34 предмета (id 1..34) + иерархия «Поход на Енисей» (id 1,
  корень без своих предметов) → «Багаж» (id 3, `path='1'`, targetGr 23000,
  16 позиций) + «Ручная кладь» (id 4, `path='1'`, 11 позиций, документы и
  фонарик отмечены), отдельно корень «Однодневный поход» (id 2, `savedAt` =
  день раньше). `savedAt` корня Енисея = сейчас (сверху по дате); manualOrder:
  Енисей 0 / Однодневный 1, Багаж 0 / Ручная кладь 1. Имена предметов и
  списков — строковые ресурсы `demo_*` из `values{,-ru}/demo_data.xml`
  (`tools:ignore="MissingTranslation"`: en дефолт + ru, остальные локали —
  английский фолбэк; сеются ресурсами локали устройства на момент сида,
  как категории).
- App.kt — ручной DI (без Hilt): `database.getInstance` → репозитории. Никакого
  `runBlocking` в onCreate.

### ui/
- `ui/lists/`: `ListsFragment` (вкладка Lists: дерево списков в DFS-порядке, отступ
  = глубина; **перетаскивание ItemTouchHelper во всех режимах сортировки**:
  ручки на карточке НЕТ (drag стартует движением с любого места карточки —
  RV-слушатель добавлен ДО ItemTouchHelper: после slop вызывает startDrag и
  возвращает false, ITH перехватывает тот же MOVE, прокрутка не включается;
  тап и лонг-тап живы), вертикально — порядок (пишется только в MANUAL),
  горизонтальный сдвиг карточки — глубина («ниже и правее родителя» → подсписок;
  блок едет с поддеревом построчными notifyItemMoved); **свайпов больше нет**;
  меню: sort (радио-PopupMenu `menu_lists_sort.xml`, 7 режимов — имя/вес/дата
  по возрастанию и убыванию + ручная; подписи имени/веса переиспользуют строки
  сортировки инвентаря) + add + duplicate — глубокая
  копия, диалог с отступами имён; контекстное меню карточки: Чеклист /
  **Копировать** (глубокая копия «X (копия)», копия открывается в редакторе —
  тот же `duplicateList`, что у тулбарного duplicate) /
  **Переместить список** (диалог: дерево целей с отступами, себя и потомков нет,
  сверху «Верхний уровень») / Удалить)
  + `InventoryListsAdapter`/`ListViewHolder` (карточка показывает вес/счёт **всего
  поддерева** и время последнего сохранения `savedAt` (0 — скрыто); drag-поддержка:
  `moveDraggedBlock` — блочный перенос с уведомлениями; НЕ называть ListAdapter —
  конфликт с androidx) + `ListsViewModel`
  (черновик `draftLd` + **черновики подсписков `SublistDraft`** с dirty-флагом;
  `sortLd` — режим сортировки (persist в SettingsRepository), `treeRowsLd` —
  MediatorLiveData поверх listLd+sortLd; `editorTreeLd` — дерево редактора (черновики поверх
  БД) для «Итого»/статистики/Share; `moveItem`/`removeSublistItem` — переносы
  предметов через черновики; `applyDrag` (режимная логика: MANUAL —
  `paths + manualOrders`, автрежимы — только `paths`, пустой paths —
  no-op с `rebuildTreeRows()`)/`moveListTo`/`duplicateList` (глубокая копия
  «X (копия)» + событие `duplicateCreatedLd` → редактор копии; тот же путь —
  «Копировать» из контекстного меню карточки);
  `refreshItemSnapshots` — после правки предмета в инвентаре)
  + `EditListFragment` (меню: иконки **+ / чеклист / Save**, overflow с иконками:
  целевой вес / цвет списка / Share / Delete; строка статистики — вес всего багажа,
  «Итого: X / Y» красным при превышении, тап → экран статистики; **долгий тап на
  предмете — контекстное меню** PopupMenu с иконками: Редактировать (→ инвентарь) /
  Переложить (диалог целей) / Удалить) + `ListItemsAdapter` (три типа строк:
  свой предмет — редактор количества/корзина, вторая строка — **description**
  предмета (категория видна цветом полоски; пустое описание скрывается);
  заголовок секции подсписка `item_list_section.xml` — имя, полоска, вес;
  предмет подсписка — только просмотр и долгий тап, с отступом 20dp;
  свои предметы идут первыми — индекс строки = индекс в черновике).
  Отметок «собрано» в редакторе нет. **`EditListMetaFragment`** — «Редактирование»
  из overflow: целевой вес (пустое поле снимает лимит), description списка
  и **цвет** (ряд SwatchRow: выбор — сразу в черновик; «ромашка» через
  Fragment Result API). Поля применяются к черновику кнопкой Save.
  Меню редактора: add/checklist/save + overflow «Редактирование»/Share/Delete
  (пункт «Цвет списка» и панель цвета в AppBar удалены).
- `ui/checklist/`: `ChecklistFragment` (arg listId) + `ChecklistViewModel`
  (дерево багажа реактивно: `getAllInventoryLists` → `ListTree.subtreeOf`; отметка —
  `setItemChecked(listId владельца, …)`; toggleAll — по всем спискам дерева)
  + `ChecklistAdapter` (три типа строк: предмет, разделитель, заголовок секции
  подсписка; отмеченные — ниже черты; счётчик в шапке по всему дереву). Работает
  напрямую с базой, без Save.
- `ui/stats/`: `ListStatsFragment` (arg listId; отчёт по `editorTreeLd` — что видно
  в редакторе, включая несохранённые правки) + `ListStatsReport` (bind report-layout
  по `List<ListNode>`: категории по `ListStats.ofLists`, мини-таблица «Sublists» —
  прямые дети с весом поддерева и `вес / лимит` красным при превышении;
  `renderBitmap` — тот же layout в светлой теме → PNG) + `CategoryDonutChart`
  (Canvas, без библиотек). Share — PNG из `cacheDir/share` через FileProvider
  (authority `${applicationId}.fileprovider`, `res/xml/file_paths.xml`, разрешений нет).
- `ui/inventory/`: `AllInventoryFragment` (вкладка Inventory, табы+ViewPager),
  `CategoryItemsFragment` (общая вкладка каталога, режимы `MODE_EDIT`/`MODE_SELECT`
  через аргументы), `CategoryTabsPagerAdapter`, `ItemAdapter`/`ItemViewHolder` (строки
  `item.xml`; в пикере выбранные строки подсвечиваются фоном `bg_row_selected`),
  `EditItemFragment`, `InventoryViewModel` (tabs/allItems/editingItem),
  `CatalogFilter` (чистая фильтрация/сортировка), `SortMode`, `InventoryMenus`.
- `ui/picker/`: `ItemPickerFragment` + `ItemPickerViewModel` (выбор предметов в список;
  применяется кнопкой Save, back — отмена).
- `ui/settings/`: `SettingsFragment` (единицы веса, справочники — категории и
  типы продуктов, Backup/Restore/Import, секция About: версия + ссылка на GitHub),
  `SettingsViewModel`, `EditCategoriesFragment`
  (меню «+» в тулбаре вместо FAB; диалог категории: имя, палитра, «ромашка»,
  чекбоксы «большая тройка»/«переменный вес»/«еда» с подписями-пояснениями;
  drag-порядок), `FoodGroupsFragment` (типы продуктов, Ф19 — из настроек, VM
  общий `ui.food.FoodViewModel`; диалог тот же по устройству)
  + `EditCategoriesViewModel` + `CategoriesAdapter` (метки нестандартных флагов)
  + `FoodGroupsAdapter` + `DictionaryDragHelper` (общий drag справочников:
  ITH UP|DOWN, старт с любого места строки — RV-слушатель до ITH, запись
  порядка на отпускании) + `ui/common/ColorDotDropdownAdapter` (кружок цвета
  в дропдаунах: категория предмета, тип продукта, «без …» — серый).
- `ui/common/`: `CategoryStripeBinder` (полоска цвета категории слева в строках
  редактора списка, инвентаря и пикера; без категории — серый), `ListColorPalette`
  (12 пастельных цветов Material 300 + random()), `SwatchRow` (класс: свотчи в
  горизонтальном RecyclerView + «ромашка» произвольного цвета за тонкой
  линией-разделителем; `SwatchSnapHelper` доводит скролл до целого кружка;
  свой цвет помечается цветной обводкой), `ColorPickerDialogFragment` (тон/насыщенность/
  яркость, результат через Fragment Result API), `WeightFormatter` (отображение по
  настройкам; `formatWeight` — г до кг / oz до lb без потери мелких значений),
  `WeightInput` (поле ввода веса ⇄ `Weight`: чистый Kotlin, без Android), `Event`
  (одноразовое LiveData-событие), `MenuIcons` (иконки у пунктов overflow/PopupMenu-меню,
  правило интерфейса «иконка слева от названия»), `TapThroughHorizontalScrollView`
  (горизонтальный скролл, не съедающий тапы по чипам во время докрутки — грабля 43;
  полосы чипов раскладки).
- Навигация: `res/navigation/mobile_navigation.xml`; destinations: navigation_lists,
  navigation_inventory, navigation_settings, editItemFragment, editListFragment (arg
  listId, -1 = новый), itemPickerFragment, checklistFragment (listId),
  listStatsFragment (listId; -1 = новый) — все три с actions из editListFragment.

### Ключевые паттерны (НЕ нарушять)
- **Черновик редактора списка — в `ListsViewModel`** (`draftLd` + loadDraft/setDraftName/
  setDraftItemCount/removeDraftItemAt/applyItemSelection/saveDraft/deleteDraft/resetDraft)
  и **черновики его подсписков — `SublistDraft(list, dirty)` в `sublistsLd`**
  (загружаются вместе с черновиком: прямые дети по `path == chainOf(list)`).
  `loadDraft` **пропускается**, если черновик уже загружен для того же listId (иначе
  возврат из пикера/поворот затирают правки состоянием из БД — это был баг).
  `resetDraft()` — при выходе из редактора (back/стрелка/Delete): **вышел без Save —
  изменения потеряны**, включая переносы предметов между подсписками (задокументировано
  в README). Save пишет дерево одной транзакцией: `saveTree(draft, грязные подсписки)`.
- `editorTreeLd` (MediatorLiveData из draftLd/sublistsLd/listLd) — дерево редактора:
  сам список и его дети — из черновиков, глубокие потомки — из БД; потребитель строк
  «Итого», Share-текста и экрана статистики (корень — первый узел).
- **Чеклист — единственное исключение:** пункт «Чеклист» делает неявный Save
  (`saveDraft(name) { id -> navigate }`) и открывает экран отметок; тот пишет прямо в
  базу, а при выходе вызывает `listsVm.reloadDraft(listId)` — иначе черновик с устаревшими
  `checked` перезаписал бы отметки при следующем Save. Отметки в редакторе не живут.
- Экран статистики читает тот же черновик (`loadDraft(args.listId)`), без Save.
- Адаптеры: снимок списка + `DiffUtil.calculateDiff(...).dispatchUpdatesTo(this)`;
  локальные UI-состояния (например `editingPosition` кластера количества) — в адаптере.
- Кнопка Save в редакторе списка — **сохраняет и остаётся** (Toast «Saved»), без
  навигации; после вставки нового списка VM записывает полученный id в черновик
  (иначе повторный Save создаёт дубликат).
- `saveDraft`/методы черновика защищены флагом `draftLoaded`.
- Cancel = системный back + стрелка тулбара (без кнопок Cancel). Закрытие кластера
  количества: back-диспетчер, row-click, Done на клавиатуре, тап по пустому месту.
- Меню редактора списка: иконки `showAsAction="always"` (add, checklist, save),
  остальное `never` → overflow. Иконка overflow задаётся **в коде**
  (`toolbar.overflowIcon = …`, `baseline_more_vert_24`) — атрибута `overflowIcon` в XML
  у Toolbar нет, а штатная в светлой теме тёмная.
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
   поднимай версию и пиши миграцию с тестом (см. 20).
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
    и проверить `adb shell dumpsys package <pkg> | grep versionName`. **Не путать
    пакеты**: релиз — `io.github.tledkov.hikelists` (на эмуляторе стоит 0.3.0
    поверх GitHub-APK), debug — `io.github.tledkov.hikelists.debug` (applicationIdSuffix).
    `monkey`/`dumpsys`/`pm clear` по релизному пакету проверяют НЕ то, что вы
    только что собрали (обжигались: свайпы «не работали» в релизной 0.3.0).
    Эмуляторные хелперы: `adb` — `$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe`
    (Git Bash), скриншот — `adb exec-out screencap -p > file.png`, UI-дамп —
    `adb shell uiautomator dump` (перед дампом удалять старый `/sdcard/ui.xml`,
    иначе `cat` вернёт вчерашний файл). Бинарники из app-кэша тянуть только
    `adb exec-out run-as <pkg.debug> cat` — `adb shell` портит их (PTY-конвертация
    CRLF).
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
20. **Смена схемы БД = версия + `Migration` + тест.** Приложение опубликовано, и
    `fallbackToDestructiveMigrationOnDowngrade` теперь роняет Room при апгрейде без
    миграции — так и задумано (забытая миграция не должна молча стирать данные).
    Правило: новой колонке — `@ColumnInfo(defaultValue = …)`, в миграции — тот же
    `DEFAULT`; тест — `MigrationTest` (файл БД старой версии создаётся руками; в нём
    нужны `room_master_table` с чужим хешем — без этой таблицы Room считает файл
    «предзаполненным» и миграцию не запускает). JSON схемы версии 2 не существует
    (тогда не экспортировался); с версии 3 схемы лежат в `app/schemas/`.
21. **LinearLayoutManager «уезжает» вниз, когда с самого верха уезжает первая строка**
    (чеклист: первую неотмеченную отметили — она перенеслась вниз, а список
    прокрутился почти на строку; в середине списка и на прокрученном — стабильно).
    Лечение: если до обновления список был в начале (`!canScrollVertically(-1)`) —
    после `setItems` сделать `scrollToPositionWithOffset(0, 0)`
    (`ChecklistFragment.render`).
22. **Атрибута `app:overflowIcon` у Toolbar в XML нет** — ошибка линковки ресурсов;
    иконка overflow задаётся в коде: `toolbar.overflowIcon = …`.
23. **`Fragment.setFragmentResultListener`** — extension без параметра
    `LifecycleOwner` (всегда `viewLifecycleOwner`): `setFragmentResultListener(key) { _, bundle -> }`.
24. **Foreground рисуется по всему View, включая padding** — кольцо выбора на кнопке
    с padding делается `InsetDrawable`, иначе оно больше самого свотча.
25. **Обычный апостроф в строковом ресурсе** ломает aapt («Invalid unicode escape
    sequence»): в локализациях — типографский `’` или `\'`.
26. **Картинка отчёта в светлой теме из тёмной**: `createConfigurationContext` с
    `UI_MODE_NIGHT_NO` даёт контекст с системной темой, а не с темой приложения —
    оборачивать в `ContextThemeWrapper(…, R.style.Theme_HikeLists)`.
27. **Иконки в overflow-меню скрыты по умолчанию** (даже с `android:icon` у
    never-пунктов). Включаются `MenuBuilder.setOptionalIconsVisible(true)` через
    reflection — класс androidx, скрытых API не касается, при сбое просто без
    иконок. Белые векторы на светлой панели невидимы: never-пунктам нужен
    `iconTint="?attr/colorControlNormal"`; для PopupMenu в коде — тинт через
    `MaterialColors.getColor(view, android.R.attr.colorControlNormal)`.
28. **`bindingAdapterPosition` у RecyclerView.ViewHolder недоступен** — transitivный
    recyclerview в проекте старый (1.0/1.1 через material 1.11): «Unresolved reference».
    Позицию брать через `adapterPosition` (в т.ч. в `ItemTouchHelper.onSwiped`).
29. **ItemTouchHelper «свайп-действие» уводит строку за экран, и сам её не
    возвращает.** postDispatchSwipe анимирует view за границу (translationX ±width,
    alpha=0) и вызывает `onSwiped` ПОСЛЕ анимации: свайп у нас не удаление, а перенос
    в иерархии, поэтому строку надо возвращать руками —
    `viewHolder.itemView.animate().cancel(); translationX = 0f; alpha = 1f` +
    `notifyItemChanged(position)`; без этого строка «пропадала» до пересоздания
    фрагмента. DB-поток затем переставит дерево DiffUtil-анимацией.
30. **DiffUtil узлов дерева обязан сравнивать поддерево.** Когда ребёнок переезжает
    под список (или уезжает), сам список узла не меняется — без `subtreeWeightGr`/
    `subtreeItemCount` в `areContentsTheSame` карточка родителя не перебиндится и
    показывает старые вес/счёт «всего багажа» (обожглись на эмуляторе: «13 items»
    вместо 23).
31. **Удаление списка — только каскадом по поддереву.** Удаляя список с подсписками
    «в лоб» (только его id), оставляешь сирот: подсписки всплывают корнями на вкладке
    «Списки» (ListTree честно делает их корнями). `deleteById` собирает поддерево по
    `chainOf` и удаляет списки (`deleteByIds`) и все их связи (`deleteByListIds`)
    одной транзакцией.
32. **TextView без явного `textColor` — СЕРЫЙ, а не основной.** Дефолтный
    textAppearance у внешнего TextView — `AppCompat.Small`, а у него
    `textColor = ?attr/textColorSecondary` (54% чёрного): «главные» тексты
    (имена предметов, названия списков) молча рисовались приглушёнными —
    заметил пользователь. Правило: каждому тексту в layout — явный
    `?android:attr/textColorPrimary` (главное) или `?android:attr/textColorSecondary`
    (вторичное); никакой «наследственности по умолчанию». Заодно в теме
    переопределён `android:textColorPrimary` до сплошного чёрного/белого:
    у Material Components в светлой теме он 87% чёрного (#DE000000) и тоже
    выглядит серым.
33. **До релиза схему БД можно переписывать на месте** — редактировать саму
    миграцию (2→3: isBase → isVariable) и даже переименовывать колонки, не
    поднимая version. ВСЕ debug-установки при этом сносятся (pm clear): их
    БД несовместимы со «стёртой» историей, Room падает на открытии. После
    релиза это запрещено — только новые миграции поверх (грабли 9/20).
    Устаревшие JSON-схемы (`3.json`, `4.json`) при этом удаляются: они
    описывают версию, которой больше не существует (история — в git).
34. **Программный `setNavigationIcon(resId)` НЕ тинтится темой тулбара.**
    XML-атрибут `app:navigationIcon` у AppCompat-тулбара проходит через
    theme-tinting, а тот же вызов из кода — нет: вектор с `android:tint`
    остаётся чёрным и на тёмном AppBar невидим (поймано на «✕» CAB-режима
    инвентаря: ночью 0.0 белых пикселей в зоне иконки). Решение — тинтовать
    явно, как иконки меню (`iconTint="@android:color/white"`):
    `AppCompatResources.getDrawable(...)?.apply { setTint(Color.WHITE) }`.
35. **ItemTouchHelper без горизонтальных флагов зануляет dX.** `updateDxDy`
    режет смещение по осям, которых нет в `getMovementFlags`: dragDirs только
    `UP|DOWN` → карточка не едет вбок, `onChildDraw` всегда получает dX=0 —
    «перетащить ниже и правее родителя» невозможно. Для жеста глубины нужны
    `UP|DOWN|START|END` (свайпы при этом по-прежнему выключены — swipeDirs 0).
    Связанное: дефолтный `chooseDropTarget` требует, чтобы карточка проехала
    ЦЕЛЬ ЦЕЛИКОМ (для движения вниз — её bottom ниже target.bottom), короткий
    свайп «на полстроки» цель не выберет; и `onSelectedChanged(IDLE)` при
    отпускании приходит с `viewHolder=null`, горизонтальный сдвиг надо брать
    из последнего `onChildDraw` dX.
36. **Чтение БД приложения через `run-as`: копировать WAL вместе с файлом.**
    База в WAL-режиме: свежие записи лежат в `databases/hiking-list.db-wal`,
    и если скопировать только `.db` (или переименовать копию — sqlite ищет
    `имя-wal`), python-sqlite3 увидит СТАРОЕ состояние и «проверка» солжёт.
    Копировать все три файла (.db/-wal/-shm) под ОДНИМИ именами и открывать
    основной файл.
37. **Внешняя запись в БД (`run-as sqlite3 INSERT/UPDATE`) не обновляет UI**
    — Room-инвалидация от постороннего процесса не срабатывает (поймано
    2026-12-31: вставленный список появился только после перезапуска).
    Записанные через sqlite3 данные видимы приложению, но чтобы UI их
    показал — `am force-stop` + `am start`. ЧИТАТЬ через sqlite3 можно
    свободно (WAL — см. 36).
38. **Room `@Upsert` на СУЩЕСТВУЮЩЕЙ строке возвращает -1, а не rowId**
    (update-ветка). `savePlan`/`saveOption` брали `.toInt()` от результата:
    повторный Save существующего плана давал id=-1 → «план не найден» в
    мосте «Раскладка → список» (поймано 2027-01-01 на эмуляторе; до fix
    вторые Save вариантов меню молча теряли id тоже). Правило: id брать
    из entity (`if (entity.id != 0) entity.id else rowId.toInt()`).
39. **Тулбар с `ThemeOverlay.MaterialComponents.Dark.ActionBar` + overflow-пункты
    = БЕЛЫЙ popup** (текст и иконки невидимы на белой панели; пункты есть в
    uiautomator dump). Правило (как в `list_main_edit.xml`): тулбары с
    overflow — БЕЗ Dark-оверлея; заголовок и нав-иконка всё равно белые
    (colorOnPrimarySurface / iconTint в коде), never-пунктам —
    `app:iconTint="?attr/colorControlNormal"`. Тулбары без overflow
    (категории, пикер предметов) Dark-оверлей держат.
40. **uiautomator dump закрывает toolbar-overflow popup** (AlertDialog
    дампится безопасно) и пункт popup после закрытия тапом «по памяти»
    не гарантирован: координаты пунктов popup — из dump pp-файла,
    снимаемого ДО закрытия; надёжнее тапать сразу после открытия меню.
41. **Ресурсы по фичам (Ф18)**: студийный «New Resource File» по умолчанию
    предлагает `src/main/res/layout` — этот путь НЕ res-корень, файл там
    молча не станет ресурсом (поймается на компиляции R/ViewBinding).
    Создавать ресурсы в `src/main/res/common/…` или фичевом корне
    (вписать путь в диалоге). Одинаковые имена в двух корнях = ошибка мержа
    ресурсов. Прямые подпапки внутри каталога типа (`common/layout/…`)
    AAPT2 запрещает — только отдельные res-корни (`res.setSrcDirs`
    в `app/build.gradle.kts`).
42. **`setOnCheckedChangeListener` на отдельном RadioButton подменяет внутренний
    трекер RadioGroup** (группа вешает его в `addView` при инфляции). Группа
    при этом всё равно снимает прежнюю кнопку, но УЖЕ ПОСЛЕ чужого слушателя:
    наш колбэк срабатывает с `piece.isChecked == true` (прежний ещё не снят),
    «видимость по состоянию группы» ломается молча (поймано на редакторе
    продукта, 2027-01-01). Правило: состояние радиогруппы слушать на самой
    группе (`radioGroup.setOnCheckedChangeListener { _, checkedId -> }` —
    приходит после того, как группа разобрала кнопки), а не на её кнопках.
43. **HorizontalScrollView во время докрутки съедает тапы по детям.**
    `onInterceptTouchEvent` при ACTION_DOWN возвращает
    `mIsBeingDragged = !mScroller.isFinished()` — чип под пальцем не получает
    DOWN и не кликается; первый тап сразу после флинга «мёртв» (у края полосы
    докрутка + overscroll-пружина живут дольше всего — «чипы в конце не
    реагируют», поймано на пикере продуктов, 2027-01-02). Фикс: общий виджет
    `ui/common/TapThroughHorizontalScrollView` — тап (быстро, без сдвига
    больше touchSlop), пойманный самим HS, доставляется ребёнку
    `performClick()`; подключён во все три полосы чипов раскладки.
44. **Выбор CAB ведёт ОДИН источник — фрагмент/VM, не адаптер.** Если
    адаптер хранит свою копию множества выбора и тап в режиме выбора
    меняет её (а лонг-тап — множество фрагмента), счётчик CAB и действия
    работают по фрагментному множеству: подсвечено 3 строки — удалилась
    одна (поймано на ингредиентах варианта меню, 2027-01-02). Правило:
    адаптер только рендерит `setSelectedIndices(...)`; любые изменения
    выбора — колбэком наружу (`onToggleSelect`), как у инвентаря
    (`InventoryViewModel.selectedIdsLd`).

## Состояние (2027-01-02)

- **Багфиксы раскладки (2027-01-02, НЕ закоммичено; ветка `feature/food`).**
  Чипы-полосы не реагировали на первый тап сразу после прокрутки (HS съедал
  касание во время докрутки, грабля 43) — `TapThroughHorizontalScrollView`
  в `ui/common`, подключён в `fragment_food_product_picker`,
  `fragment_food_meals`, `fragment_food_products`. CAB редактора варианта
  меню удалял по тапу-выбору только один продукт (адаптер хранил свою копию
  множества, грабля 44) — выбор ведёт фрагмент через `toggleSelection`/
  `onToggleSelect`. Проверено на эмуляторе (флинг+тап в пикере и на табе
  «Продукты», «Выбрано: 3» → удаление всех трёх, toggle-off, БД не менялась
  после выхода без Save), 133 юнит-теста + lint — зелёные.

- **Фаза 19: унификация справочников (2027-01-01, НЕ закоммичено; ветка
  `feature/food`).** Типы продуктов переехали в настройки (строка «Типы
  продуктов» рядом с категориями; иконка с таба «Продукты» удалена;
  `FoodGroupsFragment`/адаптер/ресурсы → `ui.settings`/`res/settings`,
  VM остался общий `FoodViewModel`). Обе таблицы получили `manualOrder`
  (v8 правлена на месте: `category` — ALTER+инициализация плоским индексом
  id-порядка, `food_group` — переименование `sortOrder`→`manualOrder` в
  CREATE TABLE; debug-БД сносятся). Кружки цвета везде (квадраты типов —
  был баг `setBackgroundColor`, теперь `backgroundTintList`; у имени
  категории появился явный textColorPrimary — грабля 32). Drag в обоих
  справочниках (`DictionaryDragHelper`: ITH UP|DOWN, старт с любого места
  строки, запись порядка сразу, DiffUtil не сравнивает manualOrder — без
  перебиндов после drag). Вставка — max+1 (репозитории, одной транзакцией,
  `CategoryRepositoryImpl(db)` теперь принимает БД). Порядок потребляется
  табами/чипами/дропдаунами/CAB-диалогом; отчёты остались по весу desc.
  Дропдауны с кружками (`ColorDotDropdownAdapter`: категория в редакторе
  предмета, тип в редакторе продукта, «без типа» — серый; закрывает
  отложенный пункт про ExposedDropdownMenu). Бэкап: `category.csv` +1
  колонка (принимаются заголовки 4/6/7/7-с-isFood), `food_group.csv` —
  `manualOrder` (старый `sortOrder`-заголовок принимается). Тесты: 133
  (+2 бэкапа). Проверено на эмуляторе: сид, кружки (пиксельно), drag ×2
  (sqlite3: плоская перенумерация), табы/чипы следуют порядку, дропдауны,
  тёмная тема, новая запись = max+1; скриншоты settings.png ×2 пересняты.

- **Фаза 18: реорганизация res-каталогов (2027-01-01, НЕ закоммичено; ветка
  `feature/food`).** Ресурсы разложены по фичам через несколько res-корней
  (`res.setSrcDirs`): `res/{common,inventory,lists,foodplan,settings}/
  {layout,menu,…}/` — все корни сиблинги под `res/`; `common/` держит общие
  (56 layout + 23 меню + values/drawable/mipmap/navigation/xml). «Категории» —
  в `settings/` (экран из настроек, `ui.settings`). Только `git mv` +
  `app/build.gradle.kts`, имена ресурсов не менялись — код не тронут.
  assembleDebug + 131 юнит-тест + lint — зелёные, смоук на эмуляторе (все
  корни). Детали — Ф18 в PLAN.md.

- **Фаза 17: «Раскладка питания» (2027-01-01, НЕ закоммичено; ветка
  `feature/food`).** Новая 4-я вкладка BottomNav «Раскладка» (хаб с 3 табами:
  Раскладки | Меню | Продукты), Room v7→v8 (7 таблиц + `category.isFood`,
  миграция и тест на живой БД), домен `domain/food` (FoodMath/FoodPlanExport,
  чистый Kotlin, 19 JVM-тестов; фикстура = прототип: 3 035 г, дни 250–489),
  редакторы варианта меню (черновик+CAB+кластеры ±) и продукта (Навес/Штуки,
  `notNormalizedPerPerson`), пикер продуктов (target=meal|extras), справочник
  типов (копия категорий), планировщик по дням (слоты, «Общее на поход»,
  BottomSheet выбора меню с «было в ДN-1», шаблон, мета: дни/участники/дата),
  отчёт (KPI+донат `CategoryDonutChart`+закупка по группам; матрица
  «Дни×Приёмы»), экспорт (TSV→буфер; CSV UTF-8 BOM через SAF; Markdown→Share),
  мост в инвентарь: «Добавить в список снаряжения» → одна позиция
  «Раскладка: \<имя\>» весом на группу в первой категории с флагом «Еда»
  (повтор — обновление веса без дубля; чекбокс «Еда» в диалоге категории).
  Демо-сид (только fresh-install): 6 типов + 16 продуктов + 5 меню + раскладка
  Енисея (как в прототипе). Бэкап v8 (+7 CSV, приём копий ≤7). Пойманы и
  закрыты грабли 38 (Upsert −1), 39 (Dark-оверлей → белый popup), 40 (dump
  закрывает popup), 42 (RadioButton-слушатель подменяет трекер RadioGroup).
  Скриншоты: `docs/screenshots{,/ru}/food-{plans,planner,
  report}.png` (светлая, метрика). Сборка, 131 юнит-тест, lint — зелёные.
  food_strings.xml — en+ru (остальные локали — en-фолбэк, паттерн
  demo_data; полный перевод перед релизом). Не проверено: поворот экрана,
  connectedDebugAndroidTest, путь обновления через RuStore.

- **Правки UI раскладки по замечаниям (2027-01-01, НЕ закоммичено; ветка
  `feature/food`).** Пикер слота — только варианты типа приёма слота (было:
  все с приоритетом подходящего); «+ приём пищи» скрыт для дней с полным
  набором типов; редактор продукта — слушатель учёта перенесён на RadioGroup
  (грабля 42), при «Вес» кусочные поля пишутся в БД нулями/пусто (проверено
  sqlite3). Чипы-фильтры (меню/продукты/пикер продуктов) — `singleSelection`
  + `selectionRequired`: тап по выбранному чипу больше не снимает его,
  пустой выбор «Все»-фильтра невозможен. Таб инвентаря «Все предметы»
  переименован в «Все» (`category_all_items`, ×7 локалей; README ×2, карточка,
  inventory.png ×2 пересняты). Детали — в PLAN.md, раздел
  «Правки UI раскладки».

- **Фазы 14–16 — закоммичены** (PR #12 `47d2c18`, `8d4fb66`; записи ниже
  устарели в части «НЕ закоммичено»).
- **Фаза 16: удаление спящего поля img (2026-12-31, НЕ закоммичено).**
  Домен/entity/мапперы/`EditItemFragment` без `img`; миграция 6→7 копией
  таблицы (`DROP COLUMN` недоступен на minSdk 26), схема `7.json`;
  бэкап `schemaVersion=7`, `item.csv` — 5 колонок, старый 6-колоночный
  заголовок (с `img`) принимается, колонка отбрасывается. Проверено:
  106 юнит-тестов (было 104), lint; эмулятор — debug 0.5.0 поверх живой
  БД v6: миграция без ошибок, `user_version`=7, колонки `item` без
  `img`, данные на месте (34/4/37), списки на экране. Restore старого
  ZIP на устройстве не гонялся (SAF-диалог; покрыт юнит-тестами).
  Решение пользователя: изображений в приложении нет вовсе — это
  условие концепции онлайн-версии (локальный `ONLINE.md`).

- **Фаза 15: «Копировать» в меню карточки, русские демо-данные, скриншоты
  ru-локали (2026-12-31, НЕ закоммичено).** Контекстное меню карточки списка:
  Чеклист / **Копировать** / Переместить список / Удалить — «Копировать» =
  существующий `duplicateList` (глубокая копия «X (копия)», событие
  `duplicateCreatedLd` открывает копию в редакторе, как тулбарный Duplicate);
  строка `copy` ×7 локалей, иконка `baseline_content_copy_24`. Демо-сид
  переписан: имена предметов/списков — ресурсы `demo_*`
  (`values{,-ru}/demo_data.xml`, en дефолт + ru, прочие локали — фолбэк en,
  `tools:ignore="MissingTranslation"` на корне файла — иначе lint
  MissingTranslation роняет сборку); иерархия «Поход на Енисей» (корень без
  предметов) → Багаж (targetGr 23000, еда ×7) + Ручная кладь (2 отмечены),
  корень «Однодневный поход»; +2 предмета (Документы и наличные id 33,
  Репеллент от комаров id 34); схема БД не менялась, тесты от сида не зависят.
  Проверено на эмуляторе (обе локали): ru — «Поход на Енисей»/«Багаж»/
  «Ручная кладь» с отступами, 14,8 кг/27 предметов; en — Yenisei trip/Luggage/
  Carry-on; БД: path='1', manualOrder, targetGr (run-as sqlite3); «Копировать»:
  копия «Багаж (копия)» path='1', targetGr скопирован, открылась в редакторе.
  Скриншоты: en-набор переснят (docs/screenshots, демо изменилось), ru-набор
  добавлен (docs/screenshots/ru, светлая тема, метрика; для en после pm clear
  единицы включались руками — дефолт en-US имперский); RuStore — 4 кропа
  1080×1920 (docs/rustore/screenshots). README ×2 (пути/подписи, «Копировать»,
  «Первые шаги», примеры Share с новыми именами, 2/27) и card.md (первый
  запуск, скриншоты готовы) обновлены. Сборка, 104 юнит-теста, lint — зелёные.
  Замечено: `duplicateDeep` не назначает копии manualOrder=max+1 среди соседей
  (копия получает 0, при равенстве порядок стабильный по id — терпимо);
  PopupMenu контекстного меню и sort-меню не попадают в uiautomator dump —
  тапать по пересчитанным координатам скриншота (коэф. 2340/2000).

- **Фаза 14: drag иерархии во всех режимах сортировки; карточка без ручки;
  равномерная рамка карточек 16dp (2026-12-31, НЕ закоммичено).** Drag
  разрешён в автрежимах (имя/вес/дата): `getMovementFlags` —
  UP|DOWN|START|END всегда; `ListsViewModel.applyDrag` режимная: MANUAL
  пишет `paths + manualOrders`, автрежимы — только `paths` (manualOrder
  не трогается — иначе drag «по имени» затёр бы ручной порядок), пустой
  paths — no-op (БД не пишется, `rebuildTreeRows()` + DiffUtil молча
  возвращают карточку на сортированное место). Чистка: ручка
  `list_item_drag_handle` и drawable `baseline_drag_handle_24` удалены,
  полоска цвета крепится к левому краю строки; `ListViewHolder.bind`
  без `dragEnabled`, `OnDragStartListener`/`onDragHandleTouched` и
  свойство `InventoryListsAdapter.dragEnabled` удалены (условие
  RV-слушателя drag — просто `dragCallback.drag == null`). Рамка: у
  строки `paddingTop/start/end=16dp`, `paddingBottom=0`; RecyclerView —
  `paddingBottom=16dp`: зазор между карточками 16dp вместо двойных 32dp,
  и 16dp над первой / под последней. Проверено на эмуляторе (debug):
  «по имени» Weekend утащен вниз-вправо под Day → `path='2'`,
  `manualOrder` не изменился (sqlite3, дважды), карточка в сортированной
  позиции, у Day 23 items; чеклист Day — 2/23 с секцией Weekend;
  вертикальный drag в автрежиме — no-op; ручной режим цел: порядок
  (плоская перенумерация manualOrder) и вынос подсписка влево в корень
  (`path=''`). Рамка пиксельно: 44px (density 2.75) сверху, между
  карточками и до верха BottomNav под последней; тап и лонг-тап живы.
  Скриншоты `lists.png` и `lists-manual.png` пересняты (ручки нет,
  новая рамка, метрика); README ×2 и карточка RuStore обновлены.
  Сборка, 104 юнит-теста, lint — зелёные. Не проверялось: поворот
  экрана во время drag.

- **Фаза 13, доработка по замечаниям пользователя (2026-12-31, НЕ закоммичено).**
  1) Сортировки — в обе стороны: `ListSort` = 7 режимов (имя/вес/дата asc+desc +
  ручная; дефолт — дата, новые сверху); подписи имени/веса переиспользуют строки
  сортировки инвентаря, новые строки только для даты (×8 локалей). 2) Баг
  drag-иерархии исправлен (шов, см. выше) + тесты. 3) Ручка — шесть точек слева
  (Google Tasks), полоска цвета после неё; в немануальном режиме gone → вид как
  раньше. 4) Drag стартует с любого места карточки (RV-слушатель до ITH).
  5) `lists-manual.png` переснят (ручки слева, Weekend вложен в Day); README ×2
  и карточка RuStore обновлены. Проверено на эмуляторе: сценарий пользователя с
  тремя списками (Day → ребёнок Weekend правым сдвигом на месте, Copy остаётся
  корнем), обратно влево → корень, reorder за ручку, тап → редактор, лонг-тап →
  меню; записи сверены run-as sqlite3. Сборка, 104 юнит-теста, lint — зелёные.

- **Фаза 13: сортировка и ручной порядок списков, время сохранения на карточке,
  иерархия перетаскиванием (2026-12-29, НЕ закоммичено).** Вкладка Lists:
  пункт меню сортировки (радио-PopupMenu, как в инвентаре): имя / вес поддерева /
  дата изменения — в обе стороны, плюс ручная (7 режимов; дефолт — дата, новые
  сверху); выбор в SharedPreferences
  (`SettingsRepository.listsSort`). `ItemsListEntity.manualOrder` (миграция
  5→6, схема `6.json`; инициализация — плоский индекс порядка savedAt;
  новая вставка — max+1, последней); бэкап `schemaVersion=6`, 8-я колонка
  `manualOrder`, старые заголовки (7 колонок) принимаются. Карточка списка
  показывает время последнего сохранения (`DateFormat MEDIUM/SHORT`,
  `savedAt=0` — скрыто). Ручной режим: drag handle слева, шесть точек (Google
  Tasks; за него — `ItemTouchHelper.startDrag`; долгий тап занят контекстным
  меню; drag также стартует движением с любого места карточки),
  вертикально — порядок (плоская перенумерация manualOrder), горизонтальный
  сдвиг — глубина («ниже и правее родителя» → подсписок; блок с поддеревом
  едет построчными notifyItemMoved, план — `ListTree.dragPlan`: шов между
  строками ограничивает глубину — от «строка снизу» до «строка сверху + 1»
  (исправлено: было max(below, above), из-за чего карточка НА МЕСТЕ между
  корнями не вкладывалась в соседа сверху — баг пользователя с тремя
  списками), родитель — ближайшая строка сверху с
  глубиной на 1 меньше). **Свайпы удалены** (грабли-контекст: `moveUnder`/
  `promote` репозитория и `indentParent`/`promotedPath` ListTree удалены);
  вместо них контекстное меню карточки: Чеклист / **Переместить список**
  (диалог: дерево целей с отступами, себя+потомков нет, сверху «Верхний
  уровень»; `ListTree.movePlan` — последним ребёнком/корнем, пишет один
  manualOrder=max+1, чужой порядок не затирает) / Удалить. Проверено на
  эмуляторе (debug): реальное обновление БД v5→v6 с сохранением данных и
  инициализацией порядка; сортировки (имя/вес/ручная + рестарт приложения);
  drag-переупорядочивание (запись в БД сверена run-as sqlite3, грабля 36);
  drag ниже-правее → подсписок (path + отступ 16dp); «Переместить список» →
  конкретный родитель и «Верхний уровень»; время на карточке и ручка в обеих
  темах пиксельно (ручка — `app:tint` colorControlNormal). Попутно пойманы
  грабли 35 (dX без горизонтальных флагов = 0) и снят устаревший скриншот:
  `lists.png` переснят, добавлен `lists-manual.png` (ручки + подсписок);
  README ×2 и карточка RuStore переписаны со свайпов на drag/меню.
  Сборка: 102 юнит-теста (было 88), lint 0 ошибок/без новых предупреждений.
  Не проверялось: поворот экрана во время drag, `connectedDebugAndroidTest`.

- **Фаза 12: CAB и в редакторе списка; сброс выбора при смене вкладки инвентаря
  (2026-12-29, в том же незакоммиченном наборе).** Инвентарь: смена вкладки
  (тап по табу ИЛИ свайп страницы — TabLayoutMediator синхронизирует выделение
  таба) сбрасывает мультиселект; `clearSelection` в VM стал no-op при пустом
  выборе (иначе LiveData зря перестраивала бы тулбар на каждый onTabSelected).
  Редактор списка: контекстное меню долгого тапа заменено **мультиселектом
  с CAB-шапкой** (как в инвентаре) — выбор по stableKey строк адаптера
  («own-/sub-»), состояние во фрагменте (поворот сбрасывает — это UI-режим,
  правки не теряются, они в VM). Действия: «Редактировать» (виден при одном
  выбранном), «Переложить» (виден при наличии подсписков; цели — сам список
  + все подсписки, уже лежащие в цели — no-op), «Удалить предмет» (без
  подтверждения — правка черновика до Save). **Корзина с карточки предмета
  удалена** (`item_element_remove_btn` и onItemRemoveClicked). Тап по строке
  в режиме выбора — toggle, ×N на время выбора не кликабелен; back: выбор →
  редактор количества → выход. Тулбар редактора перестраивается
  `updateToolbar()`-диспетчером; восстановление обычного меню тянет за собой
  MenuIcons, белый overflow и состояние пунктов (refreshActionsEnabled теперь
  null-safe — в CAB-меню нет action_save; наблюдатель draftLd дергает его
  при refreshItemSnapshots). VM: `removeItems(ownIds, fromSublists)` —
  id-based, одним обновлением на черновик. Проверено на эмуляторе в обеих
  темах: CAB-иконки (белым, грабля 34), подсветка, перенос своих+чужих
  (предмет уехал в секцию, уже лежавший остался), удаление из своих и из
  секции, правка одного, back, свайпы indent/promote не сломаны. Затем по
  просьбе пользователя в контекстное меню карточки списка добавлен пункт
  **«Удалить»** (рядом с «Чеклист»): без подтверждения — как Delete
  в редакторе; каскад — `deleteList(id)` → репозиторийный `deleteById`
  (поддерево из фазы 9). Подтверждение с сообщением обдумывалось —
  пользователь явно выбрал «просто пункт», строка `delete_list_confirm`
  добавлялась и была откачена.

- **Фаза 11: прямой вход в чеклист + массовые операции в инвентаре
  (2026-12-29, в том же незакоммиченном наборе).** Долгий тап по карточке
  списка → контекстное меню «Чеклист» (PopupMenu + MenuIcons, иконка
  `checklist_24px` с тинтом colorControlNormal — паттерн showItemMenu
  редактора) → `action_navigation_lists_to_checklistFragment` → чеклист
  напрямую, без захода в редактор. Мультиселект инвентаря: long-tap включает
  выбор в `InventoryViewModel` (`selectedIdsLd`, пустое множество = режим
  выключен — это же источник для CAB и подсветки); тап в режиме выбора —
  toggle; CAB-тулбар `AllInventoryFragment` («Selected: N», ✕ / Back /
  снятие последнего закрывают); действия — смена категории (диалог:
  категории + «No category», применяется по тапу) и удаление с
  подтверждением (каскад: `ItemDao.deleteByIds` +
  `RelationItemToItemListsDao.deleteByItemIds` одной транзакцией, грабля 14).
  `ItemAdapter` упрощён: подсветка без mode-проверки (параметр `mode`
  удалён — в пикере selectedIds приходят из pickerVm, в инвентаре из
  inventoryVm). Новые иконки `baseline_close_24`/`baseline_category_24`;
  «✕» тинтуется явно белым (грабля 34). Строки ×7 (`selection_count`,
  `change_category`, `delete_items_confirm`); тесты
  `InventoryItemRepositoryTest` (удаление чистит связи; перекатегоризация,
  в т. ч. NULL) — итого 88 юнит. Эмулятор: CAB в обеих темах (иконки и
  подсветка пиксельно), перекатегоризация и удаление проверены запросами
  `run-as sqlite3` (run-as cp в /data/local/tmp запрещён — sqlite3
  открывает БД прямо из-под uid приложения), пикер после рефакторинга
  адаптера не сломан; демо-данные восстановлены pm clear.

- **Фаза 10: косметика и доработки UI по замечаниям пользователя (2026-12-28,
  в том же незакоммиченном наборе).** Партия 1 — полоски 8dp+отступ, фоны
  строк «Итого»/секций, сплошной основной цвет текста, чеклист без моргания
  (грабли 32, скриншоты пересняты). Палитра цветов: свотчи переехали с
  HorizontalScrollView на RecyclerView + `SwatchSnapHelper` (после инерции —
  доводка к целому кружку, разделитель перед «ромашкой»; проверено пиксельно
  в редакторе и в диалоге категории). Затем палитра переехала из панели
  редактора (AppBar) на экран «Редактирование» — пункт меню «Цвет списка»
  удален; кольцо выбранного свотча — `?android:attr/textColorPrimary`
  вместо белого (на белом фоне диалога и нового экрана белое было невидимо;
  проверено: чёрное в светлой, белое в тёмной). Партия 2 — вторая строка предмета в
  редакторе = description (категория — цветом полоски), предметы подсписков
  с отступом 20dp; **`isBase` → `isVariable`** с редактированием миграции 2→3
  без подъёма версии (грабля 33: релиза не было, debug-БД сносятся; схемы
  3.json/4.json удалены; бэкап-колонка `isVariable`, isBase-заголовки не
  принимаются); фрагмент **«Редактирование»** (`EditListMetaFragment`):
  целевой вес + описание списка (диалог целевого веса удалён вместе с
  `dialog_target_weight.xml` и `baseline_flag_24`); диалог категории — чекбоксы
  «Большая тройка»/«Переменный вес» с подписями («Палатка (укрытие), спальник,
  рюкзак» / про расходники); экран категорий — меню «+» вместо FAB; демо-сид:
  описания у ключевых предметов (Tent «Double wall, two poles» и т. д.),
  Food & fuel `isVariable=true`. Строки ×7 (`category_variable`,
  `category_big_three_hint`, `category_variable_hint`, `edit_list_meta`,
  `list_description_label`, переформулированный `target_weight_hint`; удалены
  `category_base`, `category_flags_hint`, `target_weight_clear`). Проверено на
  эмуляторе: диалог категории (подписи под обоими чекбоксами), метка Variable
  у Food & fuel, меню «+», строки с описаниями (пустые — скрыты) и отступами
  подсписков, «Редактирование» → вес 12 + описание → черновик → Save → дробь
  «Total: 10.7 kg / 12.0 kg» и описание на карточке; README ×2 и RuStore-
  карточка переформулированы, `list-editor.png` переснят. 86 юнит-тестов,
  lint — без новых предупреждений.

- **Косметические правки UI по замечаниям пользователя (2026-12-28, в том же
  незакоммиченном наборе).** Полоска категории в редакторе списка, инвентаре и
  пикере — 8dp (было 4) с отступом 8dp от левого края; строка «Итого» редактора
  и заголовок секции подсписка — 40dp (было 48) с фоном `subtle_row_bg`
  (#F0F0F0 / #1E1E1E), у строки «Итого» ripple сохранён через foreground;
  `android:textColorPrimary` в теме — сплошной чёрный/белый (в MDC светлой —
  87%), именам во всех строках задан явный primary (грабля 32 — раньше имена
  были 54% серыми от дефолтного AppCompat.Small); в карточке списка жёсткий
  `darker_gray` заменён на вторичный цвет темы. Моргание чеклиста при отметке
  верхней строки устранено: пост-скролл из грабли 21 заменён синхронным якорем
  `scrollToPositionWithOffset(0, 0)` после diff — один layout-проход, вместо
  «утянул-вернул» теперь виден только плавный переезд отмеченной строки.
  Проверено пиксельно на эмуляторе в обеих темах (имя 0,0,0 / фон 240,240,240
  и т.д.); скриншоты README пересняты (lists/list-editor/checklist/list-stats/
  list-stats-sublists/inventory/item-picker). 86 тестов, lint — без новых
  предупреждений.
- **Иерархические списки (фаза 9 плана; 2026-12-28, в рабочем дереве `main`,
  НЕ закоммичено).** Список может содержать подсписки («Багаж в самолёт» →
  «Рюкзак»/«Сумка»/«Ручная кладь»); иерархия — materialized path (`ItemsListEntity.path`,
  миграция 4→5, `version = 5`, схема `5.json`). Все правила переносов — чистые функции
  `domain/ListTree` (`of/flatten/subtreeOf/indentParent/promotedPath/reparentedPaths`,
  9 тестов). Решения пользователя: Q2 → a (свайп вправо — семантика аутлайнера),
  Q3 → a (дубликат — глубокая копия), Q4/Q5 → a (чеклист и статистика родителя —
  весь багаж). Экраны: Lists — дерево DFS с отступами, вес/счёт поддерева на карточке,
  свайпы с фонами-подсказками, диалог дубликата с отступами имён; редактор — секции
  подсписков (`item_list_section.xml`), долгий тап → контекстное меню
  (Редактировать/Переложить/Удалить, иконки слева), переносы предметов через
  мини-черновики `SublistDraft` (Save = `saveTree`, выход без Save — отмена
  переносов); чеклист — дерево багажа секциями, счётчик по всему дереву, отметки
  пишутся в список-владелец; статистика — `ListStats.ofLists` + мини-таблица
  «Sublists» с целевыми весами (красным при превышении), всё то же в PNG-отчёте;
  Share-текст — секции `##` по дереву. Бэкап: `schemaVersion=5`, колонка `path`,
  приём заголовков v2–v5, `sanitizePaths` (битые цепочки → корни). Удаление списка —
  каскад по поддереву (грабля 31 — поймали на эмуляторе). Строки ×7 (`menu_edit`,
  `move_item`, `move_item_to`, `stats_sublists`, `list_copy_name`…), иконки
  `baseline_edit/move/chevron_left`. README ×2 и карточка RuStore дополнены;
  скриншоты пересняты (lists/list-editor/checklist/list-stats) + новый
  `list-stats-sublists.png`. Проверено: `assembleDebug`, **86 юнит-тестов** (было 66),
  `lintDebug` — 0 ошибок; эмулятор (debug-пакет `.debug`): реальное обновление
  поверх БД версии 4 (данные фазы 7 на месте, все списки — корни), свайпы
  (вправо/влево/no-op первого списка и корня), каскадное удаление, перенос
  предмета между подсписками (с отменой при выходе без Save), правка предмета
  из контекстного меню + обновление снимка при возврате, чеклист дерева
  (секции, счётчик, отметка предмета подсписка), статистика с мини-таблицей
  (красная «4.7 lb / 3.0 lb»), PNG-отчёт с Sublists, глубокий дубликат
  (структура + целевой вес подсписка). Не проверялось руками: бэкап v4→v5
  через restore (покрыт юнит-тестами), поворот экрана на обновлённых экранах,
  `connectedDebugAndroidTest`. Замечено в этой сессии: у релизного пакета
  0.3.0 на эмуляторе `pm clear` стёр тестовые данные (не критично, APK
  переустановим).
- **Чеклист, подробная статистика, флаги категорий, палитра, время сохранения,
  целевой вес, README на двух языках (фазы 1–8 плана; 2026-12-28, в рабочем дереве
  `main`, НЕ закоммичено; `VERSION` уже 0.4.0 — поднял пользователь)**.
  Решения и шаги — в PLAN.md. Что сделано: отметки «собрано» вынесены из редактора
  на экран чеклиста (`ui/checklist`, пишутся сразу, открытие = неявный Save); полоска
  цвета категории вместо кружка в строках предмета; меню редактора — три иконки +
  overflow с иконками; палитра — 12 цветов в горизонтальном скролле, «ромашка» и
  `ColorPickerDialogFragment`; у категорий флаги «большая тройка»/«базовая» (чекбоксы
  в диалоге, метки в списке); у списков `savedAt`, порядок «свежесохранённые сверху»
  и целевой вес `targetGr` (диалог «Целевой вес…», строка «Итого: X / Y» красным при
  превышении, строка в отчёте статистики); экран статистики (`ui/stats`) с кольцевой
  диаграммой и «поделиться картинкой»; миграции БД 2→3 и 3→4, экспорт схемы
  (`app/schemas`, Room Gradle plugin), бэкап со `schemaVersion=4` и приёмом старых
  заголовков; новые строки в 7 локалях; README — русский `README.md` + английский
  `README.en.md` (ссылки друг на друга), карточка RuStore, скриншоты (`checklist.png`,
  `list-stats.png` новые, остальные пересняты).
  Проверено: `assembleDebug`, 66 юнит-тестов (было 47), `lintDebug` — 0 ошибок, новых
  предупреждений нет, 5 androidTest. Эмулятор: настоящее обновление поверх баз
  версий 2 и 3 — данные на месте, миграции без исключений; чеклист (отметка/снятие,
  переезд за черту, снять все, возврат в редактор и повторный вход, новый список);
  overflow с иконками; целевой вес (обычный цвет, красный, PNG со строкой, «Снять»);
  экран статистики и PNG-отчёт в светлой и тёмной теме
  (картинка в обоих случаях светлая); диалог категории с флагами; порядок списков
  после Save. Не проверялось: поворот экрана на новых экранах, `connectedDebugAndroidTest`,
  путь обновления через RuStore. Известная косметика: в светлой теме стрелка «назад»
  на новых экранах тёмная, как и раньше на остальных.
- **Миграция тулчейна под новую Android Studio (Rabbit 3 / 2026.2.3, 2026-12-28,
  закоммичена — `e458ae9`)**: Gradle 8.2→9.6.0, AGP 8.2.2→9.5.0 с built-in Kotlin (убраны
  `kotlin-android` и kapt — kapt и так не использовался), KSP→2.3.16,
  Room→2.8.5 (fallbackToDestructiveMigration → `dropAllTables = true`),
  Navigation/safeargs→2.9.8, Robolectric→4.18.1. compileSdk/target 34 не менялись.
  Проверено на JDK 25 (JBR студии): assembleDebug, 47 юнит-тестов, lint,
  компиляция androidTest — все зелёные. CI не менялся (JDK 21 совместим).
  Известные предупреждения (не блокеры, существовали и раньше): K2-warning
  на nullable `Writer` в vendored `CSVWriter`, «source/target 8 obsolete» от JDK 25.
  Ушли с работой 2026-12-28: Room «Schema export directory» (Room Gradle plugin)
  и deprecated `Resources.getColor` в сид-коде (`ContextCompat`). `.gitignore`:
  добавлены `*.db`, `q`, `pepk.jar`.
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
- **`main`** = `e458ae9` (миграция тулчейна и план) поверх тега **v0.3.0** = `561fe74`
  (PR #3–#10: интерфейс и демо-данные, настройки и Share, сортировка/поиск/локализация,
  CI, тесты, About, Duplicate, README; #9 — краткая статистика списка и ввод веса
  в выбранных единицах; #10 — релиз). На GitHub опубликованы только v0.2.0 и v0.3.0
  (оба 2026-12-25 UTC, `hikelists-<версия>.aab/.apk`).
- **Краткая статистика списка и ввод веса предмета в выбранных единицах** —
  работа 2026-12-26 в ветке `feature/stats` (исправление «в имперских единицах
  поле веса остаётся в граммах»); вошла в `main` через PR #9 и вышла в v0.3.0.
  Проверено на эмуляторе (en и ru, имперские и метрика); решения — в истории
  PLAN.md.
- **RuStore**: все работы завершены успешно (со слов пользователя, 2026-12-26);
  прежние шаги фазы R — в истории PLAN.md.
- Открыто: первый ручной запуск `instrumented.yml`.
- Локальные файлы в корне репо — НЕ добавлять в git: `pepk.jar`, `q`,
  `ONLINE.md` (концепция онлайн-версии, исключён через `.git/info/exclude`).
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
- Отложенные мелочи: `editingItem`/tabs-by-position в инвентаре (хрупко —
  переделать при ревизии inventory).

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
