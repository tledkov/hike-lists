# HikeLists — план развития

> Рабочий план фич. Отмечай выполненное прямо здесь (`[x]`). Каждая фаза самодостаточна —
> можно останавливаться после любого шага. Раздел «Открытые вопросы» внизу — закрыть перед реализацией фазы.

## Конвенции проекта (сложились, придерживаться)

- Cancel = системный «назад» + стрелка влево в тулбаре (без кнопок Cancel).
- Черновики редактируемых сущностей живут в ViewModel (`ListsViewModel.draftLd` — образец); адаптеры только отображают.
- Адаптеры: снимок списка + `DiffUtil.calculateDiff().dispatchUpdatesTo(this)`.
- Цвет — ARGB `Int` на всех уровнях (домен/Room/UI).
- Строки — только в `strings.xml` (никаких хардкодов «kg»/«items»).
- Тестовые данные: идемпотентный сид в `HikeListsDatabase` (`onOpen` + проверка «таблица пустая»), debug-данные под `BuildConfig.DEBUG`.
- Схема БД пока нестабильна: версия + `fallbackToDestructiveMigration()`.
- Паттерн тулбара: `AppBarLayout` + `MaterialToolbar` (`navigationIcon`, `menu`).

---

## Фаза 1. Добавление предметов в список из инвентаря (item picker) — `приоритет: высокий`

Цель: FAB `list_main_edit_add_item_fab` открывает экран выбора из всего инвентаря (табы по категориям),
мультивыбор, кнопка «Add» внизу добавляет выбранное в редактируемый список. Отмена = возврат назад.

### Шаги

- [x] 1.1 Общий визуал кружка: вынести логику из `ListItemsAdapter.updateCheckCircle`
      в `ui/common/CheckCircleBinder.kt` — `bind(view, checked, categoryColor)`.
      Переиспользовать в `ListItemsAdapter` и `ItemViewHolder`.
- [x] 1.2 Рефакторинг табов: `InventoryFragment` + `DynamicFragmentAdapter` → общий
      `CategoryItemsFragment` (TabLayout + ViewPager2, каталог из `InventoryViewModel`),
      режим передаётся через аргументы фрагмента: `MODE_EDIT` (тап → редактирование предмета)
      / `MODE_SELECT` (тап → toggle выбора). Layout: общий `view_category_tabs.xml`
      (include: TabLayout + ViewPager2; попутно высота ViewPager исправлена на 0dp);
      `AllInventoryFragment` и пикер используют его.
- [x] 1.3 `ItemAdapter`: параметр `mode` + `setSelectedIds` (обновление `notifyDataSetChanged`).
      В режиме SELECT кружок выбранного предмета = зелёная галочка (`baseline_green_check_24`),
      как в `list_item_element.xml`.
- [x] 1.4 `ui/picker/ItemPickerFragment.kt` + layout `fragment_item_picker.xml`:
      тулбар (back + title «Select items»), общий таб-контейнер, кнопка **Save** внизу
      (MaterialButton, закреплена над нижним краем; bottom nav скрывается автоматически —
      `MainActivity` уже прячет для не-top destination). Save неактивен при пустом выборе.
- [x] 1.5 Состояние выбора: `ItemPickerViewModel` (activity scope, чтобы таб-фрагменты видели):
      `selectedIdsLd: LiveData<Set<Int>>`; при входе инициализируется из черновика
      (см. Q1 -> вариант A), очищается после применения.
      Каталог (категории/предметы) — из `InventoryViewModel` (общий).
- [x] 1.6 `ListsViewModel.applyItemSelection(items: List<InventoryItem>)`:
      синхронизация состава черновика с выбором пикера (Q1 -> вариант A):
      снятые с выбора удаляются, новые добавляются `count=1, checked=false`,
      существующие сохраняют count/checked. Save → `popBackStack()` в редактор списка.
- [x] 1.7 Навигация: destination `itemPickerFragment` в `mobile_navigation.xml`,
      action `action_editListFragment_to_itemPickerFragment`; FAB в `EditListFragment` навигирует.

### Рефакторинг в составе (не копировать код!)

- Таб-контейнер и строка предмета — общие с инвентарём.
- `AllInventoryFragment` переводится на общий контейнер, поведение не меняется.

### Правки по итогам ручной проверки

- [x] 1.8 Баг: применённый в пикере выбор не менял состав списка. Причина: возврат в
      `EditListFragment` снова звал `loadDraft`, который перечитывал список из БД и
      затирал черновик (правки в черновике ещё не были сохранены). Фикс:
      `loadDraft` пропускается, если черновик уже загружен для того же `listId`
      (заодно несохранённые правки переживают поворот экрана); сброс черновика —
      явно при выходе из редактора: `ListsViewModel.resetDraft()` на back / стрелке /
      после Save / после Delete.
- [x] 1.9 Тап по кружку предмета не переключал выбор (кликабельный FAB «съедал»
      касание до root-обработчика строки). Фикс: `ItemViewHolder` вешает один и тот же
      обработчик на root и на кружок — toggle/переход работает по любой области строки.

---

## Фаза 2. Настройки (`fragment_settings.xml`) — `приоритет: средний, объёмная`

Цель: третья вкладка bottom nav. Компоновка: вертикальный список секций
(LinearLayout в ScrollView или RecyclerView; на старте достаточно LinearLayout):

```
ЕДИНИЦЫ ВЕСА      (·) Метрическая (г/кг)   ( ) Имперская (oz/lb)
КАТЕГОРИИ         [ Редактировать категории > ]
ДАННЫЕ            [ Экспорт (ZIP/CSV) ]  [ Импорт из ZIP/CSV ]
О ПРОГРАММЕ       версия (позже)
```

### Шаги

- [x] 2.1 Единицы веса: `domain/WeightUnit` (GRAM/OUNCE/POUND) + `data/SettingsRepository`
      (SharedPreferences `settings`/`weight_unit`, init в App.onCreate, синхронный доступ).
      `ui/common/WeightFormatter` — единая точка отображения: предмет — g / oz (0.1),
      итог списка — kg (0.1) / lb (0.1); подключён в ItemViewHolder, ListItemsAdapter,
      ListViewHolder (хардкод «%.1f kg» убран). `Weight.value()` — округление вместо
      усечения. Ввод веса — по-прежнему целые граммы (Q5); FLOAT в БД не нужен:
      погрешность Int-граммов (≤0.5 г = 0.018 oz) несопоставимо меньше десятой доли
      унции (2.8 г). Проверено: imperial → 63.5 oz в инвентаре, 17.6 lb в списках.
      Настройки не реактивны (синхронный store): экраны перечитывают при пересоздании.
      **Дефолт из локали устройства** (по предложению пользователя): если в приложении
      единицы не заданы — страна локали US/LR/MM → Imperial (OUNCE), остальные → Metric;
      явный выбор пользователя сохраняется и имеет приоритет. Проверено: чистая
      установка при en_US → Imperial выбрана; явный Metric → переживает рестарт.
- [x] 2.2 Редактор категорий: `EditCategoriesFragment` + `EditCategoriesViewModel` +
      `CategoriesAdapter` (DiffUtil) + `fragment_edit_categories.xml` / `item_category.xml`
      / `dialog_edit_category.xml`. FAB «+», тап по строке → диалог «имя + свотчи»
      (переиспользуют `ui/common/SwatchRow` + `ListColorPalette`, Save неактивен при
      пустом имени). Удаление — иконка корзины → подтверждение → отвязка предметов
      (Q4 вариант b): `ItemDao.detachCategory` + `InventoryItemRepository.clearCategory`
      + `CategoryRepository.deleteById`. Проверено: добавление, редактирование,
      удаление Clothing — предметы остались «без категории» (светлые кружки).
- [x] 2.3 Экспорт: SAF `CreateDocument("application/zip")`, имя
      `hikelists-backup-YYYY-MM-DD.zip`; ZIP: `category.csv`, `item.csv`,
      `items_list.csv`, `relation_item_to_items_list.csv` + `manifest.txt` (версия/дата).
      Экспорт пишет CSV собственным минимальным райтером с квотингом
      (CSVWriter.close закрывает нижележащий zip-поток — не пригодился).
- [x] 2.4 Импорт: SAF `OpenDocument` → подтверждение замены (Q3: полная замена) →
      `db.withTransaction`: deleteAll 4 таблиц → вставка. Валидация: заголовки CSV,
      itemId/listId/categoryId существуют (`BackupFormatException`). Zip-записи
      читаются целиком в память (BufferedReader мог бы переехать в следующую запись).
      Импорт через CSVReader (у него close() есть, но нет Closeable — try/finally).
- [x] 2.5 `data/backup/BackupRepository(context, db)` — export/import через
      ContentResolver, без storage-разрешений; добавлен в App (`backupRepository`).
- [x] 2.6 `SettingsFragment` — секции: Weight units (RadioGroup metric/imperial,
      хранится GRAM/OUNCE), Categories → `EditCategoriesFragment` (новая destination +
      action), Data → Backup/Restore (SAF-лаунчеры, подтверждение restore, тосты
      «Backup saved»/«Data restored»/ошибка). `SettingsViewModel` — backup-операции.
- [x] 2.7 Правки по пользователю: Export/Import переименованы в **Backup/Restore**
      (строки «Backup data (ZIP)» / «Restore data (ZIP)», методы `backup()`/`restore()`,
      тост «Data restored»). Новая функция **Import equipment (CSV)**:
      один CSV со схемой `name,description,weightGr` (заголовок валидируется),
      строки **добавляются** в таблицу item (новые id, без категории),
      тост «Items imported: N». Проверено на эмуляторе: push CSV → импорт (3 предмета
      появились) → restore из бэкапа → CSV-предметы исчезли (полная замена).

---

## Фаза 3. Редактор списка: количество и сброс отметок — `приоритет: средний`

- [x] 3.1 Inline-редактор количества в `list_item_element.xml`: правая зона строки — два
      кластера (обычный «×N + корзина» / редактирование `[минус] [ввод ≥1] [плюс]`),
      переключаются видимостью. Цвета кнопок: плюс — красный фон, минус — зелёный
      (реализовано по ТЗ, Q2; легко поменять — `drawable/bg_count_plus|minus.xml`).
- [x] 3.2 Состояние: `editingPosition` + `editingHolder` в `ListItemsAdapter`
      (UI-состояние), notifyItemChanged. Изменения сразу в VM:
      `ListsViewModel.setDraftItemCount(position, count)` (clamp ≥1).
      Поле ввода: `inputType=number, maxLength=4`; невалидный ввод игнорируется,
      при закрытии откатывается к последнему валидному.
- [x] 3.3 Закрытие редактора количества (в обоих случаях значение применяется):
      - навигация «назад»: `OnBackPressedCallback` в `EditListFragment` — если строка
        открыта → collapse+commit, иначе системный back;
      - клик вне открытой строки (другая строка / пустое место экрана — click-listener
        на корне фрагмента) → collapse+commit; стрелка тулбара и Save тоже collapse.
- [x] 3.4 Кнопка в меню редактора списка: `action_reset_checked`, иконка —
      **заполненный чекбокс с галочкой** (`baseline_check_box_24`; пустой квадрат
      малоинформативен). Функция — **переключатель** (по предложению пользователя,
      вместо первоначального «сбросить отмеченные»):
      `ListsViewModel.toggleAllDraftItemsChecked()` — если отмечены все, снимает все;
      иначе (включая «ничего не отмечено») отмечает все.
      → DiffUtil сам перерисовывает кружки. Проверено на эмуляторе в обе стороны.

---

## Фаза 4. Косметика редактора предмета (`fragment_item_edit.xml`) — `приоритет: низкий, быстрая`

Текущие проблемы: заголовок-ImageButton + TextView вместо тулбара, TableLayout с парами
«label+поле», Spinner, кнопки Cancel/Save/Delete внизу, AlertDialog при ошибке веса,
нет валидации имени.

Предлагаемые правки (единый паттерн с редактором списка):

- [x] 4.1 Тулбар: back-стрелка, заголовок «Новый предмет» / «Изменить предмет»,
      Save — иконка в меню, Delete — иконка в меню (только для существующего).
      Кнопки Cancel/Save/Delete убраны (cancel = back). Проверено скриншотом.
- [x] 4.2 Поля → Material `TextInputLayout` (outlined) вместо пар TextView+EditText:
      «Имя» (обязательное, inline error), «Вес» (`number`, maxLength 6, suffixText «g»
      — заменится на единицу из настроек после фазы 2.1), «Заметки» (multiline).
      Проверено скриншотом.
- [x] 4.3 Категория: `Spinner` → `ExposedDropdownMenu`
      (TextInputLayout + MaterialAutoCompleteTextView). Цветной кружок категории рядом
      с полем — отложено (после редактора категорий, фаза 2.2).
- [x] 4.4 Валидация: пустое имя / некорректный вес / категория не выбрана → inline
      ошибки `TextInputLayout.error` вместо AlertDialog (строки `error_*`; старые
      `alert_invalid_weight_*` остались в strings — вынести при ревизии).
- [x] 4.5 TableLayout → вертикальный LinearLayout в ScrollView, отступы 16dp.

### Правки по пользователю (та же фаза)

- [x] 4.6 Имя списка в редакторе: перенесено строкой ниже кнопок тулбара (внутри
      AppBarLayout), цветовая схема меню сохранена (панель прежняя, текст
      `?attr/colorOnPrimary` — белый, как иконки). Тап по имени по-прежнему
      открывает редактирование (курсор + клавиатура), автофокус у нового списка.
      Проверено скриншотом.
- [x] 4.7 Метка `list_main_edit_items_title` («Items») удалена из layout и strings
      (не информативна); RecyclerView поднят к AppBar.
- [x] 4.8 Багфикс: кластер редактирования количества не закрывался тапом вне +/-.
      Причина: RecyclerView «съедает» касания (scroll-handling) — тапы по строкам
      не доходили до root-обработчика фрагмента. Фикс: обработчик клика на корне
      строки (`ListItemsAdapter`, тап по имени/категории/весу/пустой части строки)
      → collapse с применением; плюс `imeOptions=actionDone` на поле количества →
      Done закрывает редактор.
- [x] 4.9 Save в редакторе списка (`action_save`) больше не уходит с экрана:
      сохраняет и показывает Toast «Saved» (строка `saved`). Следствие закрыто:
      `ListsViewModel.saveDraft` после вставки нового списка записывает полученный
      id обратно в черновик — повторный Save обновляет запись, а не создаёт дубликат.
      Сброс черновика — по-прежнему при выходе (back/стрелка/Delete).
- [x] 4.10 FAB «+» в редакторе списка удалён; добавление предметов — пунктом меню
      `action_add_item` (иконка «+», крайняя правая). Всем пунктам меню редактора
      списка выставлен `showAsAction="always"` — с 4-мя иконками Delete/Add не
      должны прятаться в overflow. Проверено на эмуляторе: тулбар (back, Save,
      reset-checked, Delete, +), «+» открывает пикер, Save пикера возвращает
      состав в редактор.
- [x] 4.11 Цвет полоски списка:
      - `ui/common/ListColorPalette` — 10 спокойных пастельных цветов;
      - новый список при создании получает **случайный** цвет палитры
        (`ListsViewModel.loadDraft`, вместо прежнего серого);
      - в редакторе списка панель выбора цвета **скрыта по умолчанию** и
        показывается кнопкой «палитра» в меню (`action_change_color`,
        `baseline_palette_24`); повторный тап тоже закрывает, а **тап по свотчу
        применяет цвет и закрывает панель** (без диалогов); свотчи — круглые 28dp
        (drawable `bg_swatch` + tint), выбранного отмечает белое кольцо
        (`bg_swatch_ring`); применяется сразу (`ListsViewModel.setDraftColor`);
      - сохраняется в БД и отображается полоской на вкладке Lists.
      Проверено на эмуляторе: случайный цвет у нового списка, выбор свотча,
      сохранение, полоска на Lists.
- [x] 4.12 **Share** в меню редактора списка (`action_share`, иконка
      `baseline_share_24`): формирует текст списка в Markdown — заголовок `# имя`,
      жирный итог (`WeightFormatter` — учитывает выбранные единицы), чек-лист
      `- [x]/[ ] имя ×count — вес`; отправка через `ACTION_SEND` chooser
      (Telegram/email/соцсети — что установлено). Проверено на эмуляторе: chooser
      открылся, превью текста корректное.

---

## Фаза 5. Инвентарь: сортировка и поиск (`fragment_all_inventory.xml`) — `приоритет: средний`

- [ ] 5.1 Перевести два ImageButton (add/delete) на полноценный `MaterialToolbar` с меню:
      `search`, `sort`, `add`, `delete` (delete — contextual, как сейчас). Консистентно и
      освобождает место под новые пункты.
- [ ] 5.2 Поиск: пункт `search` — `SearchView` в тулбаре (сворачивается в иконку).
      Фильтр: подстрока, ignoreCase, по имени предмета; применяется при пересчёте табов.
      Пустой результат → «ничего не найдено» (паттерн idle-текста из lists).
- [ ] 5.3 Сортировка: пункт `sort` → PopupMenu с радио-опциями: имя ↑ / имя ↓ / вес ↑ / вес ↓
      (вес — базовые граммы). Выбор в `InventoryViewModel.sortMode` (позже — в prefs).
- [ ] 5.4 `InventoryViewModel`: `searchQuery` + `sortMode` влетают в `updateTabs()`
      (пересчёт при изменении любого из: categories, items, query, sort).
      `ItemAdapter` на DiffUtil — обновление табов будет плавным.
- [ ] 5.5 Пикер (фаза 1): включить поиск/сортировку там же (Q7 закрыт: нужны —
      для поиска предмета при добавлении в список).

---

## Фаза 6. Начальные и тестовые данные — `приоритет: средний, маленькая`

Цель: при первом старте пользователь сразу видит понятное наполнение (категории +
предметы + 2 готовых списка), а мусорные тестовые данные остаются только в debug.

Механизм: НЕ `RoomDatabase.Callback#onCreate` (он не срабатывает после
destructive-миграции — уже обжигались), а тот же идемпотентный `onOpen`, разбитый на
два сида с независимыми проверками «пусто»:

- [x] 6.1 `seedInitialDataIfEmpty` — **все сборки**: 5 категорий (текущий список) +
      демо-предметы (ниже) + 2 демо-списка. Гард: категории/предметы/списки пустые.
      Правило id: предметы с явными id 1..31, списки — id 1, 2. Состав подтверждён
      пользователем; проверено на эмуляторе (pm clear + запуск): Lists — Weekend hike
      (8.0 kg / 12 items, 2 отмечены), Day hike (2.1 kg / 10 items), Inventory —
      предметы по категориям с цветными кружками.
- [x] 6.2 ~~`seedTestDataIfEmpty` — только DEBUG~~ **УДАЛЕНО** (решение пользователя:
      демо-данных 6.1 достаточно для всех ручных проверок). Из проекта убраны
      `seedTestDataIfEmpty`, `ItemDao.countTestItems`, импорт `BuildConfig` и флаг
      `buildConfig = true` в gradle. Проверено на эмуляторе после `pm clear`:
      только Weekend hike (8.0 kg / 12 items) и Day hike (2.1 kg / 10 items).

### Демо-пресет (предложение — согласовать/поправить состав)

Интерпретация категорий: **Primary** = снаряжение первой необходимости
(свет/навигация/безопасность), **Secondary** = лагерь и кухня. Если закладывал другой
смысл — скажи, переименуем категории и переразложим предметы.

Backpack (5): Hiking backpack 60 L (1800 g), Backpack rain cover (180), Daypack 20 L (450),
Dry bag 10 L (95), Hydration bladder 2 L (180)

To Sleep (6): Tent 2 person (2600), Tent footprint (300), Sleeping bag comfort 0 °C (1500),
Sleeping mat inflatable (550), Inflatable pillow (90), Emergency blanket (60)

Primary (6): Headlamp (120), First aid kit (250), Multitool knife (120),
Power bank 10000 mAh (210), Map and compass (100), Fire starter (40)

Secondary (7): Gas stove (330), Gas canister 230 g (380), Titanium pot 0.9 L (140),
Spork (20), Water filter (310), Mug 450 ml (85), Repair tape (30)

Clothing (7): Rain jacket (350), Rain pants (220), Fleece jacket (380),
Merino base layer (280), Hiking socks pair (70), Warm hat (60), Sun cap (90)

Демо-списки (~10 позиций):
- **Weekend hike** (12): Tent 2P, Sleeping bag, Sleeping mat, Pillow, Backpack 60 L,
  Gas stove, Gas canister, Pot 0.9 L, Spork, Water filter, Headlamp (checked), Socks ×2 (checked)
- **Day hike** (10): Daypack 20 L, Rain jacket, Fleece jacket, Warm hat, First aid kit,
  Headlamp, Map and compass, Power bank, Hydration bladder, Repair tape

Примечание: названия на английском — под текущий UI; при появлении values-ru
(локализация) данные не переводятся автоматически, при желании можно перегенерить пресет.

---

## Багфиксы (вне фаз)

- [x] Lists пуст после полного рестарта приложения (данные появляются только после
      переключения вкладки). Причина: RecyclerView `wrap_content` + `setHasFixedSize(true)`
      — ресайклер не делает requestLayout при приходе данных, оставаясь нулевой высоты
      с первого (пустого) отмера. Фикс: `fragment_lists.xml` — высота `0dp` с констрейнтами
      сверху/снизу; флаг `setHasFixedSize(true)` убран из `ListsFragment` (с комментарием).

---

## Порядок работ (предложение)

1 → 3 → 4 → 5 → 2, фаза 6 (данные) — маленькая, вставить в любой момент (логично перед 2).
Обоснование: фаза 1 разблокирует основную ценность списков;
3 и 4 маленькие; 2 (настройки + backup/SAF + редактор категорий) — самая объёмная.
Жёстких зависимостей нет; единственная — suffixText единицы веса в фазе 4.2 ждёт 2.1
(до этого показывать «g»).

---

## Открытые вопросы (закрыть перед соответствующей фазой)

- **Q1 (фаза 1):** ЗАКРЫТО — вариант **A**: предметы, уже лежащие в списке, показываются
  в пикере отмеченными; снятие галочки = удаление из списка, установка = добавление.
  Экран — «синхронизация состава списка», кнопка Save применяет выбор; count и checked
  существующих предметов сохраняются; новые — count=1, unchecked. Выбор при входе
  инициализируется из черновика, back без Save ничего не меняет.
- **Q2 (фаза 3):** ЗАКРЫТО — реализовано буквально по ТЗ: плюс — красный фон, минус —
  зелёный. Если хотелось классику (плюс зелёный / минус красный) — поменять цвета
  в `drawable/bg_count_plus.xml` и `drawable/bg_count_minus.xml`.
- **Q3 (фаза 2):** ЗАКРЫТО — импорт = полная замена данных (реализовано, подтверждено
  на эмуляторе: созданный после экспорта Temp-список исчез после импорта).
- **Q4 (фаза 2):** ЗАКРЫТО — вариант (b): предметы отвязываются и остаются «без
  категории» (реализовано, подтверждено на эмуляторе).
- **Q5 (фазы 2.1/4.2):** ЗАКРЫТО — oz с десятыми, lb с десятыми; ввод веса — целые
  граммы. Предложение про FLOAT в БД отклонено по расчёту: хранение в целых граммах
  даёт погрешность ≤0.5 г (= 0.018 oz), тогда как шаг отображения 0.1 oz = 2.8 г —
  точность хранения заведомо выше точности отображения, FLOAT ничего не добавит.
  Если когда-нибудь понадобится ввод в oz с десятыми — тогда вернуться к этому вопросу.
 
- **Q6 (фаза 3):** ЗАКРЫТО — пункт «сбросить отмеченные» показывается всегда
  (простейший вариант; если захочется показывать только при наличии отмеченных —
  скрывать в `updateToolbar` по состоянию draft).
- **Q7 (фаза 5):** ЗАКРЫТО (ответ пользователя): поиск (фильтрация) и сортировка нужны
  и в пикере предметов — для более лёгкого поиска предмета при добавлении в список.
