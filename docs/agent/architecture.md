# Архитектура (domain / data / ui)

> Маршрутизация: читать при любой правке кода или новой фиче (правило в
> [AGENTS.md](../../../AGENTS.md)). Сводка и «Состояние» — в [PROJECT.md](../../PROJECT.md),
> грабли — в [gotchas.md](gotchas.md). Новые паттерны и конвенции дописывать сюда.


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

## Ключевые паттерны (НЕ нарушать)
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


## Локализация и единицы веса

- **Локали ×7**: en (дефолт) + ru, es, de, fr, it, zh. `demo_data.xml` и
  `food_strings.xml` — en-дефолт + ru, остальные локали — en-фолбэк
  (`tools:ignore="MissingTranslation"` на корне файла, иначе lint MissingTranslation
  роняет сборку; полный перевод — перед релизом).
- Категории и имена предметов/списков — **данные, не ресурсы**: сеются в БД
  ресурсами локали устройства при первом запуске; смена локали потом их не
  переводит. oz/lb в ru-локали — международные обозначения.
- **Единицы веса**: если не задано — дефолт из локали устройства (US/LR/MM →
  имперская, остальные — метрическая); явный выбор в настройках приоритетен.
  В доме и БД всегда граммы. Ввод веса — в единицах настроек, точность 0.1
  (`WeightInput`; клавиатура/разделитель — `EditItemFragment.setupWeightField`,
  грабля 17). **Текст поля веса, который пользователь не менял, при сохранении
  не пересчитывается** (`EditItemFragment.readWeight`) — 0.1 oz ≈ 2.83 г, и
  обратный пересчёт молча сдвигал бы вес (330 г показываются как «11.6» = 329 г).
- **Еда (Ф20)**: единицы — по той же настройке. Отображение — `FoodText.weight`
  (метрика: г / кг с двумя знаками; имперская: oz до фунта, дальше lb —
  как `WeightFormatter.formatWeight`); диапазон дней — `weightRange` (одна
  единица по одну сторону фунта, иначе два весa). Ввод: кластеры ± — через
  `ui/food/FoodQuantity` (метрика ±5 г, имперская ±0.5 oz = 14 г, штуки ±1;
  floor не подтягивает вверх «легаси»-граммы меньше минимума), «вес 1 шт»
  продукта — `WeightInput` с суффиксом, как вес предмета. Хранение — всегда
  граммы; **экспорт** (`FoodPlanExport`) — всегда целые граммы независимо от
  настройки. Подписи с юнитом («Вес (г)») — шаблоны `%1$s` +
  `FoodText.quantityUnitShort`.
