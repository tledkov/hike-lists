# HikeLists — план развития

> Предыдущий план (фазы 1–6, локализация, тёмная тема, иконка) выполнен и очищен.
> Устройство проекта, конвенции и грабли — в [PROJECT.md](PROJECT.md).
> Выполненные шаги отмечать `[x]`.

## Текущее состояние перед стартом

- Вся работа прошлых сессий (фазы 1–6, локализация ×7, тёмная тема, иконка,
  документация) **не закоммичена** — рабочее дерево поверх коммита `419afe8`.
- CI (GitHub Actions) работает только с кодом на GitHub → **шаг 0 обязателен**.

---

## Фаза C1. CI/CD (GitHub Actions) — `приоритет: высокий`

- [ ] **C1.0** Закоммитить и запушить текущее состояние в `origin`
      (ветка `feature/lists-init`). Без этого шага остальные не имеют смысла.
- [x] C1.1 **`.github/workflows/ci.yml`** — на push в любую ветку и на PR в main:
      - ubuntu-latest, JDK 21 (temurin), `gradle/actions/setup-gradle` (кэш);
      - шаги: `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`
        + `--stacktrace`, `concurrency` (отмена устаревших запусков ветки);
      - публикация APK как артефакта (actions/upload-artifact) + lint-отчёт
        при падении; файл добавлен в git (правило AGENTS.md);
      - проверка зелёного прогона — после первого пуша (см. C1.5).
- [x] C1.2 **Подпись релизов**: `signingConfigs.create("release")` в
      `build.gradle.kts` читает env (`KEYSTORE_BASE64`/`KEYSTORE_PASSWORD`/
      `KEY_ALIAS`/`KEY_PASSWORD`) и декодирует keystore во временный файл;
      `buildTypes.release.signingConfig` — release-конфиг при наличии env,
      иначе фоллбэк на debug-подпись (локальный `assembleRelease` проверен —
      BUILD SUCCESSFUL). Release-keystore сгенерирован локально (keytool,
      alias `hikelists`, validity 10000 дней) в `~/hikelists-release/`
      (jks + base64 + password, вне репо; `*.jks` в .gitignore).
      **Остаток — действие пользователя**: создать 4 GitHub Secrets
      (`KEYSTORE_BASE64` ← содержимое keystore.base64, `KEYSTORE_PASSWORD`
      и `KEY_PASSWORD` ← содержимое keystore.password, `KEY_ALIAS` = `hikelists`).
- [x] C1.3 **`.github/workflows/release.yml`** — на пуш тега `v*`:
      `bundleRelease` + `assembleRelease` (с секретами) → `gh release create`
      с AAB/APK (`app-release.aab`, `app-release.apk`) и `--generate-notes`;
      `permissions: contents: write` для GITHUB_TOKEN. Файл добавлен в git.
      Проверка — пуш тега `v0.1.0` после настройки Secrets (см. C1.2).
- [x] C1.4 (опционально) **`.github/workflows/instrumented.yml`** — ручной запуск
      (workflow_dispatch) на android-emulator-runner (API 34, x86_64):
      `connectedDebugAndroidTest` + отчёт артефактом. Отдельно от ci.yml, чтобы
      не удорожать каждый пуш (эмулятор ~10 мин).
- [ ] C1.5 Проверка: пуш ветки → зелёный CI; изменение VERSION на main →
      автоматический Release (см. C1.6).
- [x] C1.6 **Автоматический релиз из файла VERSION**:
      - корневой файл `VERSION` (`0.1.0`) — единственный источник версии:
        `build.gradle.kts` читает его → `versionName` + производный
        `versionCode = major*10000 + minor*100 + patch`;
      - `release.yml` перезаписан: триггеры — **push в main с изменением
        `VERSION`** или `workflow_dispatch` (кнопка); шаги: прочитать версию →
        проверить, что тега `v<версия>` ещё нет (иначе ::error) → сборка
        подписанных AAB/APK → создать и запушить тег `v<версия>` →
        GitHub Release с артефактами;
      - порядок «сначала сборка, потом тег»: падение сборки не создаёт тег;
      - тег создаёт `github-actions[bot]` — рекурсии workflows нет (не нужна:
        релиз делается в том же job);
      - локально проверено: `assembleRelease` ✓, на устройстве
        `versionName=0.1.0` ✓.
      Первый автоматический прогон — после пуша этих коммитов в main
      (секреты должны быть настроены — см. C1.2).

---

## Фаза C2. Тесты — `приоритет: высокий`

Unit (чистый JVM, без Android):

- [x] C2.1 `WeightTest` — конвертации и округление (1801 g → 64 oz: старое
      усечение давало бы 63 — регрессия покрыта), нормализация `from(-1500)`;
      `InventoryListTest` — weight() с count > 1, пустой список.
      **Бонус-находка**: JVM-тесты упали на заглушке `android.icu.MeasureUnit`
      (framework-класс недоступен в юнит-тестах) → домен очищен: `Weight`
      переведён на доменный `WeightUnit` (конвенция «чистый домен» соблюдена).
- [x] C2.2 Фильтр/сортировка каталога вынесены в `ui/inventory/CatalogFilter`
      (чистый объект без Android); `InventoryViewModel.updateTabs()` теперь
      вызывает его. 8 тестов: пустой/blank запрос, ignoreCase, 4 режима
      сортировки, комбо фильтр+сортировка.
- [x] C2.3 CSV-квотинг вынесен в `data/csv/CsvUtil` (`line`/`rows`);
      BackupRepository переписан. 5 тестов round-trip: запятые, экранирование
      кавычек, многострочные поля, заголовок.

Robolectric (unit с Android-контекстом, добавить `testImplementation robolectric`):

- [x] C2.4 `SettingsRepositoryTest` (Robolectric, 4 теста) — дефолт единиц из
      локали (en_US → OUNCE, ru_RU → GRAM), приоритет сохранённого значения,
      round-trip set/get. Инициализация репозитория в @Before на свежем
      Robolectric-контексте.
- [x] C2.5 `BackupRepositoryTest` (Robolectric, 3 теста) — экспорт создаёт ZIP
      с 4 CSV + manifest; restore после полной очистки возвращает те же данные
      (включая поля с запятой/кавычками); битый файл → BackupFormatException.
      In-memory Room + временный файл (file:// URI через ContentResolver).

Instrumented (androidTest, на устройстве/эмуляторе):

- [x] C2.6 `RoomDaoSmokeTest` (androidTest, in-memory Room на эмуляторе) —
      вставка/чтение 4 таблиц, `detachCategory` (предмет остаётся без категории),
      `deleteByListId` (связи удалены), count(). Прошло ✓.
- [x] C2.7 `MainActivitySmokeTest` (Espresso, androidTest) — вкладки
      переключаются (клики по id пунктов навигации — НЕ по тексту: у пункта
      BottomNavigationView два TextView подписи, withText находит оба),
      ключевые элементы экранов видимы. Прошло ✓.
- [x] C2.8 Включение в CI: unit-тесты (включая Robolectric) — в ci.yml
      всегда ✓; instrumented — отдельный `.github/workflows/instrumented.yml`
      (workflow_dispatch, android-emulator-runner API 34, отчёт артефактом;
      первый запуск — вручную из UI Actions после пуша).

---

## Фаза C3. Магазины: RuStore + GitHub Releases — `решение принято пользователем`

Google Play и F-Droid исключены из плана (по решению пользователя: только
RuStore + GitHub Releases). При необходимости вернуться к Play — запись в
«Анализ» ниже.

### Анализ (справочно)

| Канал | Стоимость | Ревью | Особенности |
|---|---|---|---|
| **GitHub Releases** | бесплатно | нет | APK из release-workflow (C1.3); пользователь ставит APK сам («неизвестные источники»); нулевой порог входа |
| **RuStore** | бесплатно | быстрое, лояльное | удобен для RU-аудитории; аккаунт разработчика; APK |

- [ ] C3.1 Выбрать первичный канал (рекомендация: GitHub Releases — уже получится
      из C1.3; RuStore — следующим шагом для RU-аудитории).
- [ ] C3.2 **RuStore**: завести аккаунт разработчика, подготовить карточку
      (иконка 512, скриншоты, описание), загрузить release-APK.
      Privacy policy при запросе модерации — GitHub Pages со страницы репо.

---

## Фаза C4. Settings → «О приложении» — `приоритет: средний`

- [x] C4.1 Секция «About» в `fragment_settings.xml` (после Data):
      строка версии «Version 0.1.0» (PackageManager; версия — из файла VERSION)
      + строка-ссылка «Source code on GitHub» → ACTION_VIEW на репозиторий.
      Проверено на эмуляторе (скриншот Settings).
- [x] C4.2 Строки `settings_about`/`about_version`/`about_github` в `values/`
      + переводы во все 6 локалей (ru/es/de/fr/it/zh).

---

## Фаза C5. Дублирование списка (Duplicate) — `приоритет: средний`

Цель: на основе существующего списка быстро создать копию (все items с count/checked)
и сразу продолжить редактирование **нового** списка. Точка входа — меню вкладки
Lists (`menu_lists.xml`), не редактора (чтобы не раздувать его меню).

- [x] C5.1 Пункт меню `action_duplicate_list` в `menu_lists.xml`; иконка —
      **`content_copy`** (`baseline_content_copy_24`, два пересекающихся
      прямоугольника — общепринятый символ копирования); название
      «Duplicate list» / RU «Дублировать список» — во все 7 локалей.
      Пункт скрыт, когда списков нет (`updateIdleMessage`).
- [x] C5.2 Диалог выбора исходного списка: `AlertDialog.setItems(names)`
      из снапшота `ListsViewModel.listLd`; при пустом наборе — тихий выход
      (плюс скрытый пункт меню).
- [x] C5.3 `ListsViewModel.duplicateList(source: InventoryList)`:
      `upsert(source.copy(id = 0, name = getString(list_copy_name, source.name)))`
      → все `UsedItem` (count/checked) копируются как есть; предметы — общие
      ссылки на инвентарь (копируются только связи). Одноразовое событие
      `duplicateCreatedLd: LiveData<Event<Int>>` с новым id
      (`ui/common/Event.kt` — не переигрывается при повороте/возврате на Lists).
- [x] C5.4 Навигация: `editListFragment` с `listId = новый id` — пользователь
      продолжает редактировать копию (имя правится в тулбаре).
- [x] C5.5 Проверено на эмуляторе: диалог → Weekend hike → открыт
      «Weekend hike (copy)» со всеми 12 предметами (×2, отметки) → Lists
      показывает 3 списка; исходный не изменился.

Примечание по данным: дубликат — это новый список + новые связи relation на ТЕ ЖЕ
предметы инвентаря (предметы не клонируются) — соответствует модели данных.

---

## Порядок работ

C1.0 (коммит + пуш) → C1.1 → C5 (новая фича, пока «горячая») → C2.1–C2.3 →
C1.2–C1.3 → C2.4–C2.8 → C4.
Фаза C3 — документ/решение, в любой момент; зависит от C1.3 только технически
(GitHub Releases получится сам собой).
