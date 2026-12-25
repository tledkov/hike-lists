# PROJECT.md — карта знаний о проекте HikeLists

> Файл для быстрой реориентации (после очистки контекста). План фич и открытые вопросы —
> в [PLAN.md](PLAN.md). Этот файл — устройство проекта, конвенции, грабли, команды.
> Обновляй оба файла по ходу работы. Точка входа для агентов — [AGENTS.md](AGENTS.md)
> (автоматически читается клиентом; работа идёт в ветке `feature/lists-init`).

## Что это

Android-приложение для управления снаряжением и чек-листами походов (аналоги:
HikePack, Hikt). Пакет `io.github.tledkov.hikelists`, debug-суффикс `.debug`.
Автор: Taras Ledkov (локальный git user настроен).

## Стек и сборка

- **Kotlin + XML Views + ViewBinding** (НЕ Compose). Room (KSP), Navigation Component
  + safe args, ViewModel + LiveData + Flow/корутины, Material Components.
- minSdk 26, target/compile 34; AGP 8.2.2, Kotlin 1.9.23, KSP 1.9.23-1.0.19.
- **Gradle wrapper восстановлен** (2026-12-25, версия 8.2 по properties) — собирать
  `./gradlew :app:assembleDebug`; APK: `app/build/outputs/apk/debug/app-debug.apk`.
  Локальный Gradle 8.5 (sdkman) тоже работает.
  - `gradle :app:testDebugUnitTest` (тестов по сути нет — ExampleUnitTest)
- **Грабли KSP**: при правках `HikeListsDatabase`/DAO иногда каскад ложных ошибок
  `Unresolved reference: entity` в DAO — транзиентный кэш. Лечится:
  `gradle --stop && gradle :app:assembleDebug --rerun-tasks`.
- **Эмулятор** (adb: `~/Library/Android/sdk/platform-tools/adb`, устройство emulator-5554):
  - установка+сброс базы: `adb install -r ...apk && adb shell pm clear io.github.tledkov.hikelists.debug`
  - запуск: `adb shell am start -n io.github.tledkov.hikelists.debug/io.github.tledkov.hikelists.MainActivity`
  - скриншот: `adb exec-out screencap -p > /tmp/x.png` (экран 1080x2220; слепые adb-тапы
    легко промахиваются — для кликов лучше уточнять координаты по свежему скриншоту).
- git user (локально): Taras Ledkov <tledkov@apache.org>.

## Архитектура

Слои: `domain` (чистые модели) → `data` (Room + репозитории, Flow) → `ui` (Fragment + ViewModel + Adapter).

### domain/
- `InventoryItem(id, category?, Weight(weightGr), name, description, img)`
- `Category(id, name, description, color)` — `toString()` = name (для spinner/dropdown)
- `InventoryList(id, name, description, items: List<UsedItem>, color)` + `weight()`;
  `UsedItem(item, count, checked)`
- **Конвенции домена**: цвет — ARGB `Int` (НЕ android.graphics.Color, НЕ строка);
  коллекции иммутабельные (`List`); Serializable не используется.

### data/
- Entities: `ItemEntity`, `CategoryEntity`, `ItemsListEntity`, `RelationItemToItemsListEntity`
  (все color: Int; в entity-файлах НЕ удалять импорт `...Companion.TABLE_NAME` — Room/KSP падает).
- DAO + репозитории: `InventoryItemRepositoryImpl` (категории читает **реактивно** через
  `combine` с Flow категорий), `InventoryListRepositoryImpl` (`getAllInventoryLists` —
  один `combine` трёх потоков, без N+1; `getById` через `first().find`).
- `HikeListsDatabase`: version 2 + `fallbackToDestructiveMigration()` (схема нестабильна;
  TODO миграции). **Сид демо-данных в `onOpen`** (НЕ onCreate! onCreate не вызывается
  после destructive-миграции — уже обжигались), идемпотентно «только на полностью
  пустой БД»: 5 категорий + 31 предмет (id 1..31) + списки Weekend hike (id 1, 12
  позиций, 2 отмечены) и Day hike (id 2). Тестовые данные (Test item, Winter staff и
  пр.) удалены по решению пользователя — демо хватает.
- App.kt — ручной DI (без Hilt): `database.getInstance` → 3 репозитория. Никакого
  `runBlocking` в onCreate.

### ui/
- `ui/lists/`: `ListsFragment` (вкладка Lists) + `InventoryListsAdapter` (НЕ называть
  ListAdapter — конфликт с androidx) + `ListsViewModel` + `EditListFragment` +
  `ListItemsAdapter` (строки `list_item_element.xml`).
- `ui/inventory/`: `AllInventoryFragment` (вкладка Inventory, табы+ViewPager),
  `CategoryItemsFragment` (общая вкладка каталога, режимы `MODE_EDIT`/`MODE_SELECT`
  через аргументы), `CategoryTabsPagerAdapter`, `ItemAdapter`/`ItemViewHolder` (строки
  `item.xml`), `EditItemFragment`, `InventoryViewModel` (tabs/allItems/editingItem).
- `ui/picker/`: `ItemPickerFragment` + `ItemPickerViewModel` (выбор предметов в список).
- `ui/common/`: `CheckCircleBinder` (кружок: цвет категории ↔ зелёная галочка — общий
  для редактора списка, инвентаря и пикера), `ListColorPalette` (10 пастельных цветов +
  random()).
- Навигация: `res/navigation/mobile_navigation.xml`; destinations: navigation_lists,
  navigation_inventory, navigation_settings, editItemFragment, editListFragment (arg
  listId, -1 = новый), itemPickerFragment (action из editListFragment).

### Ключевые паттерны (НЕ нарушать)
- **Черновик редактора списка — в `ListsViewModel`** (`draftLd` + loadDraft/setDraftName/
  setDraftItemChecked/setDraftItemCount/removeDraftItemAt/applyItemSelection/saveDraft/
  deleteDraft/resetDraft). `loadDraft` **пропускается**, если черновик уже загружен для
  того же listId (иначе возврат из пикера/поворот затирают правки состоянием из БД —
  это был баг 1.8). `resetDraft()` — при выходе из редактора (back/стрелка/Delete).
- Адаптеры: снимок списка + `DiffUtil.calculateDiff(...).dispatchUpdatesTo(this)`;
  локальные UI-состояния (например `editingPosition` кластера количества) — в адаптере.
- Кнопка Save в редакторе списка — **сохраняет и остаётся** (Toast «Saved»), без
  навигации; после вставки нового списка VM записывает полученный id в черновик
  (иначе повторный Save создаёт дубликат).
- `saveDraft`/методы черновика защищены флагом `draftLoaded`.
- Cancel = системный back + стрелка тулбара (без кнопок Cancel). Закрытие кластера
  количества: back-диспетчер, row-click, Done на клавиатуре, тап по пустому месту.
- Все пункты меню редактора списка — `showAsAction="always"` (иначе прячутся в overflow).

## Известные грабли (уже обожглись, не повторять)

- **Android-классы в JVM-тестах** (`android.icu.MeasureUnit` в `Weight`) — юнит-тесты
  падают на заглушке android.jar. Правило: никаких `android.*` импортов в `domain/`;
  для Android-контекста в тестах — Robolectric (в `build.gradle.kts` для него
  добавлены `--add-opens java.base/java.io=ALL-UNNAMED`, иначе FileDescriptor-интерцептор
  падает с InaccessibleObjectException).
- **Пробелы в backtick-именах методов androidTest** — D8 не дексирует («Space
  characters in SimpleName»): в androidTest имена методов — только camelCase
  (в JVM unit-тестах пробелы допустимы).
- **AGP сносит приложение после connectedDebugAndroidTest** — после прогона APK
  деинсталлируется; для ручной проверки переустановить (`installDebug`/adb install).
- **BottomNavigationView** — у пункта ДВА TextView подписи (selected/unselected):
  Espresso `withText` находит оба (AmbiguousViewMatcher) → кликать по id пункта
  меню (`R.id.navigation_inventory` и т.п.).
- **pm clear стирает и per-app locale override** — локаль приложения
  (`cmd locale set-app-locales`) выставлять ПОСЛЕ pm clear.
- **RecyclerView с `wrap_content` + `setHasFixedSize(true)`** — RV не делает
  requestLayout при приходе данных → пустой экран (баг Lists после рестарта);
  правило: высота RV — `0dp` с констрейнтами, флаг не ставить.
- **RecyclerView «съедает» касания** — тапы по строкам не доходят до
  root-обработчика фрагмента; dismiss-логику вешать на корень строки.
- **Чекбокс/листенер при рецикле ViewHolder** — классическая ловушка; сейчас
  используется tap-логика — ок.
- **Изменение схемы БД без смены version** = рантайм-падение; меняя entities —
  поднимай версию (пока destructive-миграция = потеря данных на устройствах).
- **Room-сущности**: `@Entity(tableName = TABLE_NAME)` требует явного импорта
  Companion-константы, иначе KSP падает с малопонятным `ClassCastException
  ... KSErrorType`.
- **Транзиентный сбой KSP** при правках `HikeListsDatabase`/DAO — каскад ложных
  ошибок в DAO; лечится `gradle --stop` + `--rerun-tasks`.

8. **Android-классы в JVM-тестах** (`android.icu.MeasureUnit` в `Weight`) —
   юнит-тесты падают на заглушке android.jar. Правило: никаких `android.*`
   импортов в `domain/`; для Android-контекста в тестах — Robolectric
   (в `build.gradle.kts` для unit-тестов добавлены
   `--add-opens java.base/java.io=ALL-UNNAMED` и `java.base/java.util`).
9. **Пробелы в backtick-именах методов androidTest** — D8 не дексирует
   («Space characters in SimpleName»): в androidTest имена методов — camelCase.
10. **AGP сносит приложение после connectedDebugAndroidTest** — для ручной
    проверки переустановить (`installDebug` или adb install).
11. **BottomNavigationView** — у пункта два TextView подписи (selected/unselected):
    Espresso `withText` находит оба → кликать по id пункта меню
    (`R.id.navigation_*`).
12. **pm clear стирает и per-app locale override** — локаль приложения
    (`cmd locale set-app-locales`) выставлять ПОСЛЕ pm clear.

1. **Цвет как строка** — `Color.toString()` не парсится `Color.parseColor`: списки
   всегда становились серыми. Теперь ARGB Int на всех уровнях.
2. **`RoomDatabase.Callback#onCreate`** не вызывается после destructive-миграции —
   сидеть в `onOpen` с проверками «таблица пустая».
3. **`RecyclerView.setHasFixedSize(true)` при `wrap_content` высоте** → пустой экран
   после рестарта (RV не делает requestLayout при приходе данных). Баг Lists исправлен:
   высота `0dp` + флаг убран (комментарий в `ListsFragment.initRecyclerView`).
4. **RecyclerView «съедает» касания** — тапы по строкам не доходят до root-обработчика
   фрагмента; для dismiss-логики вешать обработчик на корень строки.
5. **Чекбокс/листенер при рецикле ViewHolder** — классическая ловушка; сейчас тап-логика,
   не onCheckedChange — ок.
6. **Изменение схемы БД без смены version** = рантайм-падение; меняя entities —
   поднимай версию (пока destructive-миграция = потеря данных на устройствах).
7. Room-сущности: `@Entity(tableName = TABLE_NAME)` требует явного импорта Companion-
   константы, иначе KSP падает с малопонятным `ClassCastException ... KSErrorType`.

## Состояние (на момент записи файла)

- **Все фазы плана (1–6) выполнены и проверены на эмуляторе** — включая фазу 5
  (поиск SearchView + сортировка PopupMenu в инвентаре и пикере, общее состояние
  каталога через `InventoryViewModel`; важно: пересборка табов ДО уведомления
  LiveData, иначе вкладки залипают на старом состоянии). Открытых фаз не осталось.
- Тёмная тема (DayNight) проверена: имя списка в AppBar через
  `?attr/colorOnPrimarySurface`, «+» на Lists — тулбар-меню с белой иконкой
  (детали — PLAN.md, 4.13).
- **Локализация**: `values-ru`, `values-es`, `values-de`, `values-fr`,
  `values-it`, `values-zh` (упрощённый китайский; zh-TW/zh-HK откатываются на него) —
  полный перевод UI + plurals `items_count_plural` (в коде — `getQuantityString`).
  ВАЖНО про категории: они сеются в БД **при первой установке** с ресурсами той
  локали, что была на устройстве; смена локали потом категории в БД не переводит
  (это данные). Названия списков/предметов — тоже данные. oz/lb в ru-локали —
  международные обозначения.
- Фаза 2 добавила: единицы веса (WeightUnit + SettingsRepository (SharedPreferences;
  если не задано — дефолт из локали устройства: US/LR/MM → имперская, остальные —
  метрическая; явный выбор приоритетен) + WeightFormatter; имперская — oz/lb с
  десятыми, ввод веса всегда целые граммы),
  редактор категорий (EditCategoriesFragment, удаление = отвязка предметов, Q4),
  Backup/Restore ZIP/CSV (data/backup/BackupRepository, SAF, restore = полная замена
  в транзакции, Q3), Import equipment (CSV `name,description,weightGr` → ДОБАВЛЕНИЕ
  в item, новые id без категории), экран Settings (радио единиц + переходы).
  Настройки Data: Backup data (ZIP) / Restore data (ZIP) / Import equipment (CSV).
- **Не закоммичено**: рабочее дерево содержит все изменения сессий поверх коммита
  419afe8. Remote: github.com/tledkov/hike-lists. Коммит не делался.
- Открытых вопросов в PLAN.md больше нет (Q1–Q7 закрыты).
- Отложенные мелочи (в PLAN.md): кружок цвета категории в ExposedDropdownMenu,
  suffixText единицы веса в редакторе предмета (ввод всегда в граммах),
  динамическая иконка toggle-checked, настройки веса не реактивны (синхронный
  SettingsRepository — экраны перечитывают при пересоздании вьюхи; если когда-нибудь
  понадобится live-обновление открытых экранов — перейти на Flow),
  `editingItem`/tabs-by-position в инвентаре (хрупко — переделать при ревизии
  inventory).

## Демо-данные (кратко)

Полный состав — в PLAN.md (фаза 6). Категории: Backpack, To Sleep, Primary
(снаряжение первой необходимости), Secondary (лагерь/кухня), Clothing — по 5–7
предметов, итого 31. Списки: Weekend hike (12 позиций, Headlamp и Socks отмечены,
Socks ×2, цвет teal #4DB6AC), Day hike (10 позиций, цвет indigo #7986CB).
