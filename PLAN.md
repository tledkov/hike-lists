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
- [ ] Строки: food_strings.xml — en (дефолт) + ru; остальные 5 локалей — en-фолбэк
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
- [ ] README.md / README.en.md синхронно (раздел «Раскладка питания», скриншоты)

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
