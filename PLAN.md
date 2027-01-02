# HikeLists — план развития

## Ф17: «Раскладка питания» (ветка `feature/food`)

Большая фича: вкладка «Раскладка» — справочники продуктов и типов, переиспользуемые
варианты меню, планировщик питания по дням, отчёт/закупка с офлайн-экспортом,
мост в списки снаряжения.
### Зафиксированные решения (валидация дизайна, 2027-01-01)

- **Room 7 → 8, честная миграция.** `MIGRATION_7_8` — только CREATE TABLE новых
  таблиц + `ALTER TABLE category ADD COLUMN isFood`; существующие таблицы не
  трогаются (меньше риска на живых БД). Схема `8.json`, `BackupRepository` →
  `schemaVersion=8` с приёмом старых копий (≤7).
- **«Общее на поход» — отдельная таблица `food_plan_extra`** (прямые продукты
  плана: id, foodPlanId, foodProductId, quantity, sortOrder), а не трюк
  `dayNumber=0` в `food_plan_slot` из PLAN-food.md: в прототипе это прямые
  продукты, а через слот пришлось бы заводить «служебный» вариант меню на каждый
  план — замусоривает общий каталог меню. Итого **+7 таблиц**.
- **Дата одна:** `food_plan.startDate` (epochDay, nullable); конец вычисляется
  как startDate + daysCount − 1 (хранение обоих invites рассинхрон).
- **Q1 (участники):** `participantsCount` в плане (по умолчанию 1) + флаг
  продукта **`notNormalizedPerPerson`** (default false, подпись «Не нормируется
  на человека»): для true количество в меню берётся на весь поход целиком,
  ×participants не применяется (банки тушёнки и т. п.).
- **Q2 (мост в списки):** у категории третий чекбокс **«Еда»** (`isFood`);
  «Добавить в список снаряжения» создаёт/обновляет предмет «Раскладка: \<имя\>»
  (вес = общий вес группы) в первой категории с `isFood` (нет — без категории)
  и связь с выбранным списком. Категория обычная, редактируемая и удаляемая.
- **Q3 (общий котёл):** секция «Общее на поход» в планировщике — да, в MVP.
- **Q4 (удаления):** каскадные, после диалога подтверждения: продукт → его
  ингредиенты в вариантах меню и extras; вариант меню → ингредиенты + слоты,
  где он назначен; раскладка → слоты + extras. Внешних ключей по-прежнему нет
  (грабля 14) — чистка в транзакциях репозитория.
- **Единицы:** еда — всегда метрика (г/кг); настройка единиц веса на food-экраны
  не влияет (как в прототипе; при желании пересматривается).
- **Отчёт MVP** читает сохранённую раскладку (Save → 📊). PNG-отчёт — v1.1.
- **Демо-сид еды** — в общий fresh-install сид (та же проверка «таблица пустая»):
  обновившиеся пользователи демо-еду не получают, `pm clear` показывает её.
- **Сортировка вкладки «Раскладки»:** радио-меню (дата DESC — дефолт / имя / вес),
  persist в `SettingsRepository`.

### Схема Room v8 (все связи — кодом, без FK)

- `food_group(id, name, color ARGB, sortOrder)`
- `food_product(id, foodGroupId?, name, measureType 'WEIGHT'|'PIECE',
  unitWeightGr DEFAULT 0, pieceUnitLabel DEFAULT '', notNormalizedPerPerson
  DEFAULT 0, description DEFAULT '')`
- `meal_option(id, name, mealType 'BREAKFAST'|'SNACK'|'LUNCH'|'DINNER',
  description, savedAt)`
- `meal_option_ingredient(id, mealOptionId, foodProductId, quantity, sortOrder)`
  — г для WEIGHT, шт для PIECE
- `food_plan(id, name, description, color, daysCount, participantsCount DEFAULT 1,
  startDate nullable, savedAt)`
- `food_plan_extra(id, foodPlanId, foodProductId, quantity, sortOrder)` — «Общее на поход»
- `food_plan_slot(id, foodPlanId, dayNumber 1..N, mealType, mealOptionId?, sortOrder)`
  — допускает несколько слотов одного типа в день
- `category.isFood INTEGER NOT NULL DEFAULT 0`

### Ф17.1 — Домен (чистый Kotlin, без android.*; JVM-тесты)

- [x] `domain/food/FoodModels`: `FoodGroup`, `FoodProduct` (`MeasureType WEIGHT/PIECE`),
      `MealOption` + `MealIngredient`, `FoodPlan`, `PlanSlot(dayNumber, mealType,
      mealOptionId?, sortOrder)`, `PlanExtra`; enum `MealType`
- [x] `domain/food/FoodMath` — чистые расчёты: вес ингредиента/варианта меню,
      эффективный вес с учётом `participantsCount` и `notNormalizedPerPerson`,
      веса дней (min–max), сводка закупки по группам (штуки + граммы), матрица
      «Дни × Приёмы» (несколько блюд в слоте — через «+»)
- [x] `domain/food/FoodPlanExport` — генераторы текстов: TSV закупки, TSV/CSV
      раскладки по дням, Markdown-сводка (чистые строки; BOM/Clipboard/SAF — в UI-слое)
- [x] Тесты `FoodMathTest`, `FoodPlanExportTest` (19 тестов; фикстура повторяет
      прототип: 3 035 г, дни 250–489)

### Ф17.2 — Данные (Room v8)

- [x] Entities ×7 + `CategoryEntity.isFood` (`@ColumnInfo(defaultValue)`,
      импорт `Companion.TABLE_NAME` — грабля 10)
- [x] `MIGRATION_7_8`, `version = 8`, схема `8.json`
- [x] DAO: `FoodGroupDao`, `FoodProductDao`, `MealOptionDao` (с ингредиентами),
      `FoodPlanDao` (план + слоты + extras); счётчики использований для диалогов
- [x] Репозитории: food-справочник, меню (вариант + ингредиенты одной транзакцией),
      раскладки (`savePlan`: план + слоты + extras; `duplicateDeep`; каскадные
      удаления; `usageCount` для подтверждений)
- [x] `CategoryRepository`/диалог категории: флаг «Еда»
- [x] Бэкап v8: +7 CSV, `category.csv` с `isFood` (приём старых заголовков),
      валидация ссылок, фильтрация сирот при экспорте
- [x] Тесты: `MigrationTest` 7→8, `BackupRepositoryTest` v8 (roundtrip + старый ZIP),
      `FoodPlanBridgeTest` (мост в инвентарь)

### Ф17.3 — Вкладка «Раскладка» и навигация

- [x] `bottom_nav_menu.xml` + иконка + `navigation_food`; MainActivity — 4 вкладки
- [x] `FoodHubFragment`: TabLayout + ViewPager2 (Раскладки | Меню | Продукты),
      по образцу `AllInventoryFragment`; BottomNav скрыт на вложенных экранах
- [x] Таб «Раскладки»: карточки (полоска цвета, вес на 1 чел., дни/чел/средний,
      savedAt), долгий тап → PopupMenu (Отчёт / Копировать / Удалить), меню сортировки
- [x] Таб «Меню»: чипы-фильтры по типу приёма, строки с бейджем типа, превью
      состава и весом порции; долгий тап → Копировать/Удалить
- [x] Таб «Продукты»: чипы по типам, строки с полоской группы; иконка в AppBar →
      `FoodGroupsFragment` (управление типами, копия `EditCategoriesFragment`)

### Ф17.4 — Редактор меню и продуктов

- [x] `EditMealOptionFragment` (+VM-черновик, Save остаётся, back отменяет):
      форма имя/тип/рецепт + summary bar «Вес порции · N продуктов» + список
      ингредиентов; тап по строке → кластер ± (г или шт); CAB-мультиселект удаления
- [x] `FoodProductPickerFragment` (мульти-выбор, подсветка выбранных, кнопка
      «Создать продукт», Save применяет; аргумент target=meal|extras)
- [x] `EditFoodProductFragment`: имя, тип (справочник с «Без типа»), Навес/Штуки,
      вес 1 шт + подпись единицы (шт/пак./бат.), чекбокс «Не нормируется на
      человека», описание; удаление с каскадным подтверждением
- [x] Строки: food_strings.xml — en (дефолт) + ru; остальные 5 локалей — en-фолбэк
      (tools:ignore, паттерн demo_data.xml); полный перевод ×7 — перед релизом

### Ф17.5 — Планировщик раскладки по дням

- [x] `EditFoodPlanFragment` (+VM-черновик plan+slots+extras): кликабельный
      summary bar «Итого … ›» → отчёт; панель параметров (дни+даты, участники);
      секция «Общее на поход» (продукты с кластерами ±); секции дней со слотами
- [x] Слот: тап → BottomSheet выбора меню («Выбрано», подсказка «было в ДN-1»,
      «Убрать назначение», «Создать меню…»); долгий тап → Очистить/Удалить слот;
      «+ приём пищи» в секции дня (выбор типа); «+» в секции «Общее» → пикер extras
- [x] «+ Добавить день» внизу списка; меню ⋮: Редактирование / Добавить в список
      снаряжения / Заполнить по шаблону (диалог: вариант на каждый тип → слоты на
      все дни) / Удалить
- [x] `EditFoodPlanMetaFragment`: имя, описание, цвет (SwatchRow), дни (степпер),
      участники (степпер), стартовая дата (опционально); при уменьшении дней с
      назначениями — подтверждение

### Ф17.6 — Отчёт и закупка, экспорт

- [x] `FoodPlanReportFragment`: 2 таба (Закупка и сводка | Таблица по дням)
- [x] KPI-карточки (общий вес группы/на 1 чел., средний г/день и min–max дней),
      донат по типам (переиспользован `CategoryDonutChart`), закупка по группам
      (штуки и граммы), матрица «День | Завтрак | Перекус | Обед | Ужин | Итого»
      с горизонтальным скроллом
- [x] Экспорт BottomSheet: TSV → буфер обмена; CSV «Закупка» и «По дням» (UTF-8
      BOM) через SAF `ACTION_CREATE_DOCUMENT`; Markdown через Share (PNG — v1.1)

### Ф17.7 — Мост в инвентарь

- [x] Чекбокс «Еда» в диалоге категории + метка в списке категорий
- [x] «Добавить в список снаряжения»: диалог выбора списка (дерево с отступами,
      по образцу «Переместить список»), создание/обновление предмета
      «Раскладка: \<имя\>» (вес на группу) + связи; Toast-подтверждение;
      проверено на эмуляторе (SQL: item 35, вес 3035, связь с «Багажом»)

### Ф17.8 — Демо-сид, локализация, проверка

- [x] Демо-сид: 6 food-типов + 16 продуктов + 5 вариантов меню + раскладка
      «Поход на Енисей — питание» (как в прототипе), имена — ресурсы `demo_*`
      (values en + values-ru, фолбэк en)
- [x] Строки категории «Еда» ×7 локалей; food_strings — en+ru (фолбэк en)
- [x] `assembleDebug`, `testDebugUnitTest` (131 тест), `lintDebug` — зелёные
- [x] Эмулятор: миграция 7→8 поверх живой БД (данные целы), обе темы, сценарии
      (планировщик → слоты → шаблон → отчёт → экспорт → мост в «Багаж»),
      сверка БД через run-as sqlite3 (WAL-грабля 36)
- [x] Скриншоты `docs/screenshots` + `docs/screenshots/ru` (светлая тема,
      метрика): food-plans / food-planner / food-report
- [x] README.md / README.en.md синхронно (раздел «Раскладка питания», скриншоты)

### Правки UI раскладки по замечаниям (2027-01-01, ветка `feature/food`)

- [x] Пикер слота (`MealSlotPickerFragment`) показывает только варианты
      выбранного типа приёма (было: все, подходящий первым)
- [x] «+ приём пищи» скрыт, когда в дне уже есть слоты всех 4 типов
      (Day 1 демо-плана с 2 слотами — кнопка есть, День 2 с 4 слотами — нет;
      следствие: добавить 5-й слот в полный день через кнопку нельзя —
      дубли типов возможны, пока день неполный)
- [x] Редактор продукта: слушатель учёта — на `RadioGroup` (слушатель
      отдельной кнопки подменял внутренний трекер группы — видимость полей
      обновлялась ДО снятия прежней кнопки, поля не скрывались; грабля 42);
      при «Вес» кусочные поля в БД не пишутся (`unitWeightGr=0`,
      `pieceUnitLabel=''`) — проверено sqlite3 на живой строке «Чая»
- [x] Чипы-фильтры не допускают пустой выбор: на все три ChipGroup
      (`food_meals_chips`, `food_products_chips`, `picker_chips`) —
      `app:singleSelection="true"` + `app:selectionRequired="true"`
      (было: чипы — отдельные чекбоксы, тап по выбранному «Все» снимал его,
      оставляя ни одного выбранного при живом фильтре). Тап по выбранному —
      no-op, переключение работает; проверено на эмуляторе во всех трёх
      местах
- [x] Таб инвентаря «Все предметы» переименован в «Все» (`category_all_items`,
      ×7 локалей) — единообразно с чипами «Все» типов продуктов и приёмов
      пищи; README ×2 и карточка RuStore синхронно, скриншоты inventory.png
      ×2 (en/ru) пересняты

### Багфиксы чипов и CAB редактора меню (2027-01-02, ветка `feature/food`)

- [x] Чипы не реагируют на первый тап сразу после прокрутки полосы
      («отмотал к «Без типа» — тап мёртв»). Причина: штатный
      `HorizontalScrollView` при ACTION_DOWN во время инерционной докрутки
      сам перехватывает касание (`mIsBeingDragged = !mScroller.isFinished()`)
      — чип не получает DOWN и не кликается; у края полосы докрутка+
      overscroll-пружина живут дольше всего. Фикс: общий виджет
      `ui/common/TapThroughHorizontalScrollView` — быстрый тап без сдвига,
      пойманный самим HS, доставляется чипу под пальцем как `performClick`
      (драг перехватывается как обычно). Подключён во все три полосы чипов:
      `fragment_food_product_picker`, `fragment_food_meals`,
      `fragment_food_products`. Проверено на эмуляторе: флинг в конец +
      мгновенный тап — чип чекается и фильтр применяется (пикер и таб
      «Продукты»); драг скролла чипы не чекает
- [x] CAB редактора варианта меню: мультиселект удалял только один продукт.
      Причина: тап по строке в режиме выбора переключал множество выбора
      ВНУТРИ адаптера (`MealIngredientsAdapter` хранил свою копию
      `selectedIndices`), а счётчик CAB и «удалить выбранное» работали по
      множеству фрагмента — оно видело только лонг-тапнутую строку. Фикс:
      тап в режиме выбора зовёт колбэк `onToggleSelect(index)`, единственное
      множество ведёт фрагмент (`toggleSelection`), адаптер только рендерит
      `setSelectedIndices`. Проверено: «Выбрано: 3» при 3 подсвеченных,
      удаление убирает все 3, повторный тап снимает выбор; БД после выхода
      без Save не менялась (sqlite3, у «Ужин 1» осталось 5 ингредиентов)

## Ф18: Реорганизация res-каталогов (ресурсы по фичам, 2027-01-01)

Прямые подпапки внутри `res/layout/` запрещены AAPT2 — группировка сделана
через несколько res-корней (`sourceSets.res.setSrcDirs` в `app/build.gradle.kts`).
Имена ресурсов не менялись — R/ViewBinding/код не тронуты, только `git mv`.

- [x] Фичевые корни `res/inventory/`, `res/lists/`, `res/foodplan/`,
      `res/settings/` — внутри каждого `layout/` + `menu/`
- [x] Общие — свой корень `res/common/` (layout/menu/values ×8/drawable/
      mipmap/navigation/xml): layout — `activity_main`, `dialog_color_picker`,
      `view_category_tabs` (включается и inventory, и foodplan); menu —
      `bottom_nav_menu`. Итог: все корни — сиблинги под `res/`, сам `res/`
      корнем не является (предложение пользователя, 2027-01-01)
- [x] «Категории» (`fragment_edit_categories`, `item_category`,
      `dialog_edit_category`, `menu_edit_categories`) → `settings/`
      (навигация из настроек, пакет `ui.settings`)
- [x] Проверка: `assembleDebug` + `testDebugUnitTest` (131) + `lintDebug` — зелёные

## Ф19: Унификация справочников: настройки, кружки, ручной порядок (ветка `feature/food`)

Симметрия «категории снаряжения» / «типы продуктов»: одно место правки, одна
цветовая метка, один механизм порядка. Факты (ревизия 2027-01-01): квадраты
типов — баг биндинга (`setBackgroundColor` в `FoodGroupsFragment` вместо
`backgroundTintList`, как в `CategoriesAdapter`; в обоих layout'ах один овальный
`bg_swatch`); у `Category` поля порядка нет (все запросы без ORDER BY — id-порядок),
у `FoodGroup` есть `sortOrder`, но единственный списочный запрос — `ORDER BY id ASC`
(sortOrder читает только бэкап).

### Зафиксированные решения (обсуждение 2027-01-01)

- Оба справочника правятся из **настроек**: «Категории» (как есть) + новая строка
  «Типы продуктов»; иконка `action_food_groups` с таба «Продукты» удаляется
  (решение пользователя). Перенос по образцу Ф18: `FoodGroupsFragment` →
  `ui.settings`, ресурсы → `res/settings/`, nav-действие из `navigation_settings`.
- Цветовая метка — **кружок** (oval `bg_swatch`) во всех строках; чинится биндинг
  типов продуктов (грабля-источник: `setBackgroundColor` заменяет drawable целиком).
- DB **v8 правится на месте** (не публиковалась; грабля 33 → debug-БД сносятся
  `pm clear`): `category.manualOrder INTEGER NOT NULL DEFAULT 0` (ALTER + UPDATE —
  плоский индекс текущего id-порядка, паттерн `MIGRATION_5_6`);
  `food_group.sortOrder` → `manualOrder` (rename в CREATE TABLE — таблица
  невыпущенная, одно имя понятия на всё приложение). Схема `8.json`,
  `MigrationTest` 7→8.
- Порядок: все списочные запросы обоих DAO — `ORDER BY manualOrder, id`; вставка —
  `maxManualOrder+1` (как у списков). Потребители подхватят автоматически:
  табы инвентаря, дропдауны (категория/тип), CAB «смена категории», чипы
  «Продуктов». **Отчёты не трогаем**: донаты и «закупка по группам» остаются
  по весу desc (решение пользователя; `ListStats`/`FoodMath`).
- Drag в обоих справочниках как в списках (Ф14): ITH `UP|DOWN`, старт с любого
  места строки (RV-слушатель до ITH; тап остаётся редактированием), без черновика —
  перенумерация 0..n-1 одной транзакцией, запись сразу. Режимов сортировки у
  справочников нет — порядок всегда ручной.
- Дропдауны с **кружком цвета** (категория в `EditItemFragment`, тип в
  `EditFoodProductFragment`) — закрывает отложенный пункт «кружок цвета категории
  в ExposedDropdownMenu» из PROJECT.md.
- Бэкап v8 правится на месте: `category.csv` + колонка `manualOrder` (приём старых
  заголовков, включая 7-колоночный с `isFood`), `food_group.csv` — заголовок
  `manualOrder`; `BackupRepositoryTest`.

### Ф19.1 — Данные (Room v8, правка на месте)

- [x] `MIGRATION_7_8`: `category.manualOrder` (ALTER + UPDATE-индекс по id ASC),
      `food_group`: `sortOrder` → `manualOrder`; схема `8.json`; `MigrationTest`
      (в тесте v7 добавлена вторая категория с «дыркой» в id — проверка индекса)
- [x] Домен/entities: `Category.manualOrder`, `FoodGroup.manualOrder`
      (переименование `sortOrder`), мапперы
- [x] `CategoryDao`/`FoodGroupDao`: `ORDER BY manualOrder, id` во всех списочных
      запросах; `maxManualOrder`; вставка max+1 (репозитории; новая запись —
      последней, одной транзакцией; `CategoryRepositoryImpl(db)` теперь принимает БД)
- [x] Бэкап: заголовки `category.csv` (8 колонок) / `food_group.csv`
      (`manualOrder`; старый `sortOrder`-заголовок принимается), приём v8-до-Ф19
      у `category.csv`; `BackupRepositoryTest` +2 теста (roundtrip порядка,
      старые заголовки)

### Ф19.2 — Настройки: типы продуктов

- [x] Строка «Типы продуктов» на `fragment_settings` (секция «Справочники»,
      строка ×7 локалей), nav-действие из настроек
- [x] `FoodGroupsFragment` → `ui.settings` (VM остался общий `FoodViewModel` —
      activity-scoped, отдельный мини-VM не понадобился), ресурсы → `res/settings/`,
      id назначения `foodGroupsFragment` остался, `android:name` обновлён
- [x] Удалить иконку/обработку `action_food_groups` из `FoodHubFragment`/
      `menu_food_hub.xml` и action из `mobile_navigation.xml`

### Ф19.3 — UI справочников и порядок

- [x] Кружок в `item_food_group` (биндинг `backgroundTintList`, как в
      `CategoriesAdapter`; попутно `category_name` — явный textColorPrimary,
      грабля 32)
- [x] Drag в `EditCategoriesFragment` и `FoodGroupsFragment` (общий
      `DictionaryDragHelper`: ITH UP|DOWN, старт с любого места строки,
      запись на отпускании), мгновенная запись порядка в БД; DiffUtil обоих
      адаптеров не сравнивает manualOrder (без перебиндов после drag-записи)
- [x] Кружки цвета в дропдаунах: категория (`EditItemFragment`), тип
      (`EditFoodProductFragment`) — общий `ColorDotDropdownAdapter`,
      «без типа» — серый (закрыт отложенный пункт PROJECT.md)
- [x] Проверка порядка в потребителях: табы инвентаря, чипы «Продуктов»,
      CAB-диалог смены категории (источник порядка один — DAO)
- [x] `assembleDebug` + `testDebugUnitTest` (133) + `lintDebug` — зелёные;
      эмулятор: свежий сид (manualOrder 0..5 в обеих таблицах, user_version 8),
      кружки пиксельно, drag типов и категорий (sqlite3: плоская перенумерация),
      табы/чипы следуют порядку, дропдауны с кружками (серый «без типа»),
      тёмная тема, новая категория = max+1; скриншоты settings.png ×2
      пересняты; README ×2 (справочники в настройках, drag-порядок)

## Ф20: Имперские единицы в «Раскладке» (ветка `feature/food`)

Решение «еда — всегда метрика» пересмотрено (запрос пользователя, 2027-01-02):
еда следует настройке единиц веса, как остальное приложение. Хранение —
по-прежнему граммы (БД v8, FoodMath); экспорт TSV/CSV/Markdown — всегда граммы
(решение пользователя: данные для таблиц/расчётов). Шаг кластера в imperial —
±0.5 oz ≈ 14 г (решение пользователя).

- [x] `FoodText`: `weight` → по `SettingsRepository.weightUnit` (imperial: oz до
      фунта, дальше lb — как `WeightFormatter.formatWeight`); `weightRange`
      (разброс дней: одна единица, пока обе стороны по одну сторону фунта —
      «8.8–17.2 oz», иначе два весa — «8.8 oz–1.1 lb»); `quantityUnitShort`
      («г»/«oz» для шаблонов); `productInfo` («1 пак. = 338 г» / «Bulk (oz)»)
- [x] `ui/food/FoodQuantity` (чистый, без android.*, `FoodQuantityTest` ×8):
      шаг/минимум кластера (метрика ±5 г, imperial ±0.5 oz = 14 г, штуки и
      неизвестный продукт — ±1), текст значения в кластере (целые граммы или oz
      с одним знаком), floor — минимум, но не выше текущего (сид в граммах при
      imperial-настройке вниз не подтягивается)
- [x] Кластеры ± ингредиентов меню и «Общего на поход» — через FoodQuantity;
      companion `MealIngredientsAdapter.quantityStep/minQuantity` удалён
- [x] Редактор продукта: «вес 1 шт» в единицах настройки (`WeightInput` + суффикс
      g/oz + клавиатура с дробью — грабля 17; неизменённый текст поля при сохранении
      не пересчитывается — правило `readWeight`); радио «Вес (г)/(oz)» и подсказка
      поля — шаблоны с юнитом
- [x] Строки с сырыми граммами → форматированный вес: `food_plan_meta`,
      `food_plan_per_day`, `food_report_avg`/`food_report_avg_sub`,
      `food_product_info_piece`; шаблоны с юнитом: `food_measure_weight`,
      `food_product_info_weight`, `food_product_unit_weight_hint` (en + ru)
- [x] Экспорт не переведён (остаётся в граммах); колонка «вес 1 шт» — всегда с «г»
- [x] `assembleDebug` + `testDebugUnitTest` (141) + `lintDebug` — зелёные;
      эмулятор (en-US — imperial по умолчанию): карточка, планировщик, меню,
      продукты, отчёт — oz/lb (порог фунта «470 г → 1.0 lb», смешанный диапазон
      «8.8 oz–1.1 lb»); кластер ±0.5 oz → в БД ровно +14 г (run-as sqlite3);
      «вес 1 шт»: 2 oz → 57 г, 1.4 oz → 40 г; метрика-регресс — форматирование
      как до Ф20 («250–489 г», «3.06 kg»)
- [x] README.md / README.en.md синхронно (раздел «Раскладка»: еда следует
      настройке единиц, экспорт — граммы)
