# Известные грабли (уже обожглись, не повторять)

> Маршрутизация: читать перед любой правкой кода и проверками на эмуляторе
> (правило в [AGENTS.md](../../../AGENTS.md)). Сводка и «Состояние» — в [PROJECT.md](../../PROJECT.md).
> Новые грабли дописывать СЛЕДУЮЩИМ НОМЕРОМ (сквозная нумерация 1–44; на номера
> ссылаются PROJECT.md, architecture.md и комментарии в коде — номера не переиспользовать).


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

45. **Круглый фон (oval drawable) без `<size>` требует квадратной вью с
    явным размером.** В XML-степперах кнопки −/+ — `ImageButton` 32×32dp;
    та же кнопка, созданная программно и добавленная `addView()` без
    LayoutParams, получает wrap-content (плюс min-width от стиля
    ImageButton) — овал `bg_count_minus`/`bg_count_plus` вытягивается в
    «пилюлю» (диалог участников раскладки, 2027-01-02). Правило: у
    программных кнопок с oval-фоном всегда задавай
    `LinearLayout.LayoutParams(dp, dp)` и tint иконки, как в XML.
