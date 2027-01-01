package io.github.tledkov.hikelists.data

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.data.entity.FoodGroupEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity
import io.github.tledkov.hikelists.data.entity.FoodProductEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.MealOptionEntity
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import io.github.tledkov.hikelists.domain.food.MealType
import kotlinx.coroutines.runBlocking

@Database(
    entities = [
        ItemEntity::class,
        CategoryEntity::class,
        ItemsListEntity::class,
        RelationItemToItemsListEntity::class,
        FoodGroupEntity::class,
        FoodProductEntity::class,
        MealOptionEntity::class,
        MealOptionIngredientEntity::class,
        FoodPlanEntity::class,
        FoodPlanExtraEntity::class,
        FoodPlanSlotEntity::class
    ],
    version = 8
)
abstract class HikeListsDatabase : RoomDatabase() {

    abstract fun itemDao(): ItemDao

    abstract fun categoryDao(): CategoryDao

    abstract fun itemListsDao(): ItemListsDao

    abstract fun relationItemToItemListsDao(): RelationItemToItemListsDao

    abstract fun foodGroupDao(): FoodGroupDao

    abstract fun foodProductDao(): FoodProductDao

    abstract fun mealOptionDao(): MealOptionDao

    abstract fun foodPlanDao(): FoodPlanDao

    companion object {
        private const val DATABASE_NAME = "hiking-list.db"

        /**
         * 2 → 3: флаги категорий («большая тройка», «переменный вес») и время
         * сохранения списка. Настоящая миграция, а не пересоздание: приложение
         * опубликовано, destructive-пересоздание стёрло бы данные пользователей.
         * DEFAULT повторяют @ColumnInfo(defaultValue) entity — свежая установка
         * и мигрированная БД имеют одинаковую схему (проверяет MigrationTest).
         * История переписана до релиза: ранние debug-сборки фаз 1–2 с колонкой
         * isBase несовместимы (debug-версии сбрасываются).
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE ${CategoryEntity.TABLE_NAME} " +
                        "ADD COLUMN isBigThree INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE ${CategoryEntity.TABLE_NAME} " +
                        "ADD COLUMN isVariable INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE ${ItemsListEntity.TABLE_NAME} " +
                        "ADD COLUMN savedAt INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        /**
         * 3 → 4: целевой вес списка (лимит багажа), граммы, NULL = не задан.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE ${ItemsListEntity.TABLE_NAME} ADD COLUMN targetGr INTEGER"
                )
            }
        }

        /**
         * 4 → 5: иерархия списков — materialized path (путь предков,
         * '' — корень). Миграция ничего не меняет у существующих списков:
         * все остаются корнями.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE ${ItemsListEntity.TABLE_NAME} ADD COLUMN path TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /**
         * 5 → 6: ручная сортировка списков. Существующим спискам назначается
         * плоский индекс текущего порядка отображения (savedAt DESC, id ASC):
         * включение ручной сортировки не переставляет списки местами.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE ${ItemsListEntity.TABLE_NAME} " +
                        "ADD COLUMN manualOrder INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE ${ItemsListEntity.TABLE_NAME} SET manualOrder = (" +
                        "SELECT COUNT(*) FROM ${ItemsListEntity.TABLE_NAME} t2 " +
                        "WHERE t2.savedAt > ${ItemsListEntity.TABLE_NAME}.savedAt " +
                        "OR (t2.savedAt = ${ItemsListEntity.TABLE_NAME}.savedAt " +
                        "AND t2.${ItemsListEntity.ID} < ${ItemsListEntity.TABLE_NAME}.${ItemsListEntity.ID}))"
                )
            }
        }

        /**
         * 6 → 7: удаление спящего поля img (ни пикера, ни отображения —
         * декоративное, решение 2026-12-31). ALTER TABLE DROP COLUMN появился
         * только в SQLite 3.35, а на minSdk 26 встроенный SQLite старее —
         * переносим таблицу копией (create/copy/drop/rename).
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE ${ItemEntity.TABLE_NAME}_new (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER, " +
                        "weightGr INTEGER NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO ${ItemEntity.TABLE_NAME}_new (id, categoryId, weightGr, name, description) " +
                        "SELECT id, categoryId, weightGr, name, description FROM ${ItemEntity.TABLE_NAME}"
                )
                db.execSQL("DROP TABLE ${ItemEntity.TABLE_NAME}")
                db.execSQL("ALTER TABLE ${ItemEntity.TABLE_NAME}_new RENAME TO ${ItemEntity.TABLE_NAME}")
            }
        }

        /**
         * 7 → 8: модуль «Раскладка питания» — 7 новых таблиц (справочники продуктов
         * и типов, варианты меню с ингредиентами, раскладки со слотами и «Общим на
         * поход») и флаг категории «Еда». Плюс (Ф19) ручной порядок справочников:
         * category.manualOrder с инициализацией плоским индексом текущего
         * id-порядка (перетаскивание ничего не переставляет сразу) и колонка
         * manualOrder у food_group. Существующие таблицы не трогаются
         * (кроме добавления колонок) — меньше риска на живых БД; связей (FK) нет,
         * целостность держит код репозиториев.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE food_group (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL, color INTEGER NOT NULL, manualOrder INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE food_product (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, foodGroupId INTEGER, " +
                        "name TEXT NOT NULL, measureType TEXT NOT NULL, unitWeightGr INTEGER NOT NULL, " +
                        "pieceUnitLabel TEXT NOT NULL, notNormalizedPerPerson INTEGER NOT NULL, " +
                        "description TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE meal_option (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                        "mealType TEXT NOT NULL, description TEXT NOT NULL, savedAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE meal_option_ingredient (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mealOptionId INTEGER NOT NULL, " +
                        "foodProductId INTEGER NOT NULL, quantity INTEGER NOT NULL, sortOrder INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE food_plan (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                        "description TEXT NOT NULL, color INTEGER NOT NULL, daysCount INTEGER NOT NULL, " +
                        "participantsCount INTEGER NOT NULL, startDate INTEGER, savedAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE food_plan_extra (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, foodPlanId INTEGER NOT NULL, " +
                        "foodProductId INTEGER NOT NULL, quantity INTEGER NOT NULL, sortOrder INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE food_plan_slot (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, foodPlanId INTEGER NOT NULL, " +
                        "dayNumber INTEGER NOT NULL, mealType TEXT NOT NULL, mealOptionId INTEGER, " +
                        "sortOrder INTEGER NOT NULL)"
                )
                db.execSQL(
                    "ALTER TABLE ${CategoryEntity.TABLE_NAME} " +
                        "ADD COLUMN isFood INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE ${CategoryEntity.TABLE_NAME} " +
                        "ADD COLUMN manualOrder INTEGER NOT NULL DEFAULT 0"
                )
                // Плоский индекс текущего (id) порядка: включение drag-сортировки
                // справочника ничего не переставляет.
                db.execSQL(
                    "UPDATE ${CategoryEntity.TABLE_NAME} SET manualOrder = (" +
                        "SELECT COUNT(*) FROM ${CategoryEntity.TABLE_NAME} t2 " +
                        "WHERE t2.${CategoryEntity.ID} < ${CategoryEntity.TABLE_NAME}.${CategoryEntity.ID})"
                )
            }
        }

        @Volatile
        private var INSTANCE: HikeListsDatabase? = null

        fun getInstance(context: Context): HikeListsDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }

        fun buildDatabase(context: Context): HikeListsDatabase {
            return Room
                .databaseBuilder(context, HikeListsDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                // Деструктивный фоллбэк — только при даунгрейде (БД более новой
                // версии открыли старой сборкой). При апгрейде без миграции Room
                // падает: забыть миграцию больше нельзя «молча», ценой данных.
                // dropAllTables = true — эквивалент безаргументного варианта
                // (deprecated с Room 2.7).
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .addCallback(object : Callback() {
                    // Сидим данные в onOpen, а не в onCreate: onCreate вызывается
                    // только при самом первом создании файла БД и не вызывается
                    // после destructive-миграции (таблицы пересозданы, файл старый).
                    // Проверки "таблица пустая" делают сид идемпотентным.
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        ioThread {
                            runBlocking {
                                seedInitialDataIfEmpty(getInstance(context), context)
                            }
                        }
                    }
                })
                .build()
        }

        /**
         * Начальный демо-пресет для всех сборок: категории, предметы инвентаря
         * (4-8 на категорию) и иерархический список-пример («Поход на Енисей» →
         * Багаж + Ручная кладь) с корневым «Однодневным походом» — чтобы при
         * старте было понятно, как устроено приложение. Только на пустой БД.
         */
        suspend fun seedInitialDataIfEmpty(db: HikeListsDatabase, context: Context) {
            if (db.categoryDao().count() > 0 ||
                db.itemDao().count() > 0 ||
                db.itemListsDao().count() > 0
            ) {
                return
            }

            // --- Категории. Backpack и To Sleep — «большая тройка»; «Еда и топливо» —
            // переменный вес (расходуемое): так демо-статистика показывает все три веса.
            insertCategory(db, context, 1, R.string.category_backpack, R.color.category_backpack, isBigThree = true, manualOrder = 0)
            insertCategory(db, context, 2, R.string.category_to_sleep, R.color.category_to_sleep, isBigThree = true, manualOrder = 1)
            insertCategory(db, context, 3, R.string.category_primary, R.color.category_primary, manualOrder = 2)
            insertCategory(db, context, 4, R.string.category_secondary, R.color.category_secondary, manualOrder = 3)
            insertCategory(db, context, 5, R.string.category_clothing, R.color.category_clothing, manualOrder = 4)
            insertCategory(db, context, 6, R.string.category_food_fuel, R.color.category_food_fuel, isVariable = true, manualOrder = 5)

            // --- Предметы инвентаря (демо). Имя и описание — ресурсы локали
            // устройства на момент сида (английский дефолт + русский перевод,
            // остальные локали — английский фолбэк). Description — у ключевых
            // предметов, чтобы вторая строка карточки в редакторе списков была живой.
            // Backpack
            insertItem(db, context, 1, 1, 1800, R.string.demo_item_backpack_60l, R.string.demo_item_backpack_60l_desc)
            insertItem(db, context, 2, 1, 180, R.string.demo_item_rain_cover)
            insertItem(db, context, 3, 1, 450, R.string.demo_item_daypack, R.string.demo_item_daypack_desc)
            insertItem(db, context, 4, 1, 95, R.string.demo_item_dry_bag)
            insertItem(db, context, 5, 1, 180, R.string.demo_item_bladder)
            // To Sleep
            insertItem(db, context, 6, 2, 2600, R.string.demo_item_tent, R.string.demo_item_tent_desc)
            insertItem(db, context, 7, 2, 300, R.string.demo_item_footprint)
            insertItem(db, context, 8, 2, 1500, R.string.demo_item_sleeping_bag, R.string.demo_item_sleeping_bag_desc)
            insertItem(db, context, 9, 2, 550, R.string.demo_item_sleeping_mat)
            insertItem(db, context, 10, 2, 90, R.string.demo_item_pillow)
            insertItem(db, context, 11, 2, 60, R.string.demo_item_emergency_blanket)
            // Primary (essentials)
            insertItem(db, context, 12, 3, 120, R.string.demo_item_headlamp, R.string.demo_item_headlamp_desc)
            insertItem(db, context, 13, 3, 250, R.string.demo_item_first_aid)
            insertItem(db, context, 14, 3, 120, R.string.demo_item_multitool)
            insertItem(db, context, 15, 3, 210, R.string.demo_item_power_bank, R.string.demo_item_power_bank_desc)
            insertItem(db, context, 16, 3, 100, R.string.demo_item_map_compass)
            insertItem(db, context, 17, 3, 40, R.string.demo_item_fire_starter)
            insertItem(db, context, 33, 3, 150, R.string.demo_item_documents, R.string.demo_item_documents_desc)
            insertItem(db, context, 34, 3, 90, R.string.demo_item_repellent)
            // Secondary (camp / kitchen)
            insertItem(db, context, 18, 4, 330, R.string.demo_item_stove, R.string.demo_item_stove_desc)
            insertItem(db, context, 20, 4, 140, R.string.demo_item_pot)
            insertItem(db, context, 21, 4, 20, R.string.demo_item_spork)
            insertItem(db, context, 22, 4, 310, R.string.demo_item_water_filter)
            insertItem(db, context, 23, 4, 85, R.string.demo_item_mug)
            insertItem(db, context, 24, 4, 30, R.string.demo_item_repair_tape)
            // Clothing
            insertItem(db, context, 25, 5, 350, R.string.demo_item_rain_jacket, R.string.demo_item_rain_jacket_desc)
            insertItem(db, context, 26, 5, 220, R.string.demo_item_rain_pants)
            insertItem(db, context, 27, 5, 380, R.string.demo_item_fleece)
            insertItem(db, context, 28, 5, 280, R.string.demo_item_base_layer)
            insertItem(db, context, 29, 5, 70, R.string.demo_item_socks)
            insertItem(db, context, 30, 5, 60, R.string.demo_item_warm_hat, R.string.demo_item_warm_hat_desc)
            insertItem(db, context, 31, 5, 90, R.string.demo_item_sun_cap)
            // Food & fuel (переменный вес)
            insertItem(db, context, 19, 6, 380, R.string.demo_item_gas_canister, R.string.demo_item_gas_canister_desc)
            insertItem(db, context, 32, 6, 600, R.string.demo_item_trail_food, R.string.demo_item_trail_food_desc)

            // --- Демо-списки: иерархия «Поход на Енисей» → Багаж + Ручная кладь
            // (корень без своих предметов — вес и счёт складываются из подсписков),
            // рядом корневой «Однодневный поход». Енисей сохранён свежее — сверху
            // в сортировке по дате; manualOrder — порядок в ручной сортировке.
            val now = System.currentTimeMillis()
            insertList(
                db, context, id = 1, nameRes = R.string.demo_list_yenisei,
                descRes = R.string.demo_list_yenisei_desc,
                color = 0xFF4DB6AC.toInt(), savedAt = now, manualOrder = 0,
            )
            insertList(
                db, context, id = 2, nameRes = R.string.demo_list_day_hike,
                descRes = R.string.demo_list_day_hike_desc,
                color = 0xFF7986CB.toInt(), savedAt = now - 24 * 60 * 60 * 1000L, manualOrder = 1,
            )
            // Багаж: целевой вес — авиа-лимит 23 кг (виден в статистике «вес / лимит»).
            insertList(
                db, context, id = 3, nameRes = R.string.demo_list_luggage,
                color = 0xFFFFB74D.toInt(), savedAt = now, path = "1", manualOrder = 0,
                targetGr = 23000,
            )
            insertList(
                db, context, id = 4, nameRes = R.string.demo_list_carryon,
                color = 0xFFAED581.toInt(), savedAt = now, path = "1", manualOrder = 1,
            )

            // Багаж (id 3) — тяжёлое и объёмное; еда ×7 — переменный вес похода
            insertRelation(db, itemId = 1, listId = 3)
            insertRelation(db, itemId = 2, listId = 3)
            insertRelation(db, itemId = 6, listId = 3)
            insertRelation(db, itemId = 7, listId = 3)
            insertRelation(db, itemId = 8, listId = 3)
            insertRelation(db, itemId = 9, listId = 3)
            insertRelation(db, itemId = 10, listId = 3)
            insertRelation(db, itemId = 18, listId = 3)
            insertRelation(db, itemId = 19, listId = 3)
            insertRelation(db, itemId = 20, listId = 3)
            insertRelation(db, itemId = 21, listId = 3)
            insertRelation(db, itemId = 22, listId = 3)
            insertRelation(db, itemId = 24, listId = 3)
            insertRelation(db, itemId = 25, listId = 3)
            insertRelation(db, itemId = 27, listId = 3)
            insertRelation(db, itemId = 32, listId = 3, count = 7)
            // Ручная кладь (id 4) — то, что всегда при себе; документы и фонарик собраны
            insertRelation(db, itemId = 3, listId = 4)
            insertRelation(db, itemId = 4, listId = 4)
            insertRelation(db, itemId = 33, listId = 4, checked = true)
            insertRelation(db, itemId = 13, listId = 4)
            insertRelation(db, itemId = 12, listId = 4, checked = true)
            insertRelation(db, itemId = 15, listId = 4)
            insertRelation(db, itemId = 16, listId = 4)
            insertRelation(db, itemId = 17, listId = 4)
            insertRelation(db, itemId = 23, listId = 4)
            insertRelation(db, itemId = 34, listId = 4)
            insertRelation(db, itemId = 11, listId = 4)
            // Однодневный поход (id 2)
            insertRelation(db, itemId = 3, listId = 2)
            insertRelation(db, itemId = 25, listId = 2)
            insertRelation(db, itemId = 27, listId = 2)
            insertRelation(db, itemId = 30, listId = 2)
            insertRelation(db, itemId = 13, listId = 2)
            insertRelation(db, itemId = 12, listId = 2)
            insertRelation(db, itemId = 16, listId = 2)
            insertRelation(db, itemId = 15, listId = 2)
            insertRelation(db, itemId = 5, listId = 2)
            insertRelation(db, itemId = 24, listId = 2)

            // --- Демо «Раскладка питания» (фаза 17): справочники + раскладка
            // Енисея — как в прототипе food-template.html (3 035 г/1 чел.).
            // Сеется в общий fresh-install сид: у обновившихся пользователей
            // демо-еды нет, чтобы не засорять реальный справочник.
            insertFoodGroup(db, context, id = 1, nameRes = R.string.demo_food_group_cereals, color = 0xFFFFB74D.toInt(), manualOrder = 0)
            insertFoodGroup(db, context, id = 2, nameRes = R.string.demo_food_group_protein, color = 0xFFE57373.toInt(), manualOrder = 1)
            insertFoodGroup(db, context, id = 3, nameRes = R.string.demo_food_group_veggies, color = 0xFFAED581.toInt(), manualOrder = 2)
            insertFoodGroup(db, context, id = 4, nameRes = R.string.demo_food_group_sweets, color = 0xFFBA68C8.toInt(), manualOrder = 3)
            insertFoodGroup(db, context, id = 5, nameRes = R.string.demo_food_group_drinks, color = 0xFF64B5F6.toInt(), manualOrder = 4)
            insertFoodGroup(db, context, id = 6, nameRes = R.string.demo_food_group_fats, color = 0xFFFFD54F.toInt(), manualOrder = 5)

            insertFoodProduct(db, context, id = 1, groupId = 1, nameRes = R.string.demo_food_p_buckwheat)
            insertFoodProduct(db, context, id = 2, groupId = 1, nameRes = R.string.demo_food_p_oats)
            insertFoodProduct(db, context, id = 3, groupId = 1, nameRes = R.string.demo_food_p_couscous)
            insertFoodProduct(db, context, id = 4, groupId = 2, nameRes = R.string.demo_food_p_dried_meat)
            insertFoodProduct(db, context, id = 5, groupId = 2, nameRes = R.string.demo_food_p_chicken)
            insertFoodProduct(db, context, id = 6, groupId = 2, nameRes = R.string.demo_food_p_cheese)
            insertFoodProduct(db, context, id = 7, groupId = 3, nameRes = R.string.demo_food_p_veggies)
            insertFoodProduct(db, context, id = 8, groupId = 3, nameRes = R.string.demo_food_p_raisins)
            insertFoodProduct(db, context, id = 9, groupId = 4, nameRes = R.string.demo_food_p_candy,
                measureType = "PIECE", unitWeightGr = 15, pieceUnitLabelRes = R.string.demo_food_unit_pc)
            insertFoodProduct(db, context, id = 10, groupId = 4, nameRes = R.string.demo_food_p_nuts)
            insertFoodProduct(db, context, id = 11, groupId = 4, nameRes = R.string.demo_food_p_bar,
                measureType = "PIECE", unitWeightGr = 40, pieceUnitLabelRes = R.string.demo_food_unit_pc)
            insertFoodProduct(db, context, id = 12, groupId = 5, nameRes = R.string.demo_food_p_tea,
                measureType = "PIECE", unitWeightGr = 2, pieceUnitLabelRes = R.string.demo_food_unit_pack)
            insertFoodProduct(db, context, id = 13, groupId = 5, nameRes = R.string.demo_food_p_coffee,
                measureType = "PIECE", unitWeightGr = 15, pieceUnitLabelRes = R.string.demo_food_unit_pack)
            insertFoodProduct(db, context, id = 14, groupId = 5, nameRes = R.string.demo_food_p_milk)
            insertFoodProduct(db, context, id = 15, groupId = 6, nameRes = R.string.demo_food_p_ghee)
            insertFoodProduct(db, context, id = 16, groupId = 6, nameRes = R.string.demo_food_p_salt)

            insertMealOption(db, context, id = 1, nameRes = R.string.demo_food_m_dinner1, descRes = R.string.demo_food_m_dinner1_desc,
                mealType = MealType.DINNER,
                ingredients = listOf(1 to 90, 4 to 35, 7 to 5, 12 to 2, 9 to 2))
            insertMealOption(db, context, id = 2, nameRes = R.string.demo_food_m_dinner2, descRes = R.string.demo_food_m_dinner2_desc,
                mealType = MealType.DINNER,
                ingredients = listOf(3 to 95, 5 to 40, 7 to 8, 12 to 2, 9 to 2))
            insertMealOption(db, context, id = 3, nameRes = R.string.demo_food_m_breakfast1, descRes = R.string.demo_food_m_breakfast1_desc,
                mealType = MealType.BREAKFAST,
                ingredients = listOf(2 to 80, 14 to 20, 8 to 25, 13 to 1))
            insertMealOption(db, context, id = 4, nameRes = R.string.demo_food_m_snack1, descRes = R.string.demo_food_m_snack1_desc,
                mealType = MealType.SNACK,
                ingredients = listOf(10 to 50, 11 to 1, 8 to 20))
            insertMealOption(db, context, id = 5, nameRes = R.string.demo_food_m_lunch1, descRes = R.string.demo_food_m_lunch1_desc,
                mealType = MealType.LUNCH,
                ingredients = listOf(6 to 40, 4 to 20, 12 to 1))

            // Раскладка: день 1 — перекус + ужин; дни 2–6 — полный набор
            // (ужин 1/2 чередуются); день 7 — завтрак + перекус. «Общее на
            // поход»: масло 70 г + соль 35 г. Сохранена сейчас — сверху списка.
            val slots = mutableListOf<FoodPlanSlotEntity>()
            fun slot(day: Int, mealType: MealType, optionId: Int, order: Int) {
                slots.add(FoodPlanSlotEntity(id = 0, foodPlanId = 1, dayNumber = day, mealType = mealType.name, mealOptionId = optionId, sortOrder = order))
            }
            slot(1, MealType.SNACK, 4, 0)
            slot(1, MealType.DINNER, 1, 1)
            for (day in 2..6) {
                slot(day, MealType.BREAKFAST, 3, 0)
                slot(day, MealType.SNACK, 4, 1)
                slot(day, MealType.LUNCH, 5, 2)
                slot(day, MealType.DINNER, if (day % 2 == 0) 1 else 2, 3)
            }
            slot(7, MealType.BREAKFAST, 3, 0)
            slot(7, MealType.SNACK, 4, 1)
            db.foodPlanDao().upsertSlots(slots)
            db.foodPlanDao().upsertExtras(
                listOf(
                    FoodPlanExtraEntity(id = 0, foodPlanId = 1, foodProductId = 15, quantity = 70, sortOrder = 0),
                    FoodPlanExtraEntity(id = 0, foodPlanId = 1, foodProductId = 16, quantity = 35, sortOrder = 1),
                )
            )
            db.foodPlanDao().upsert(
                FoodPlanEntity(
                    id = 1,
                    name = context.getString(R.string.demo_food_plan_yenisei),
                    description = context.getString(R.string.demo_food_plan_yenisei_desc),
                    color = 0xFF4DB6AC.toInt(),
                    daysCount = 7,
                    participantsCount = 1,
                    startDate = null,
                    savedAt = now,
                )
            )
        }

        private suspend fun insertCategory(
            db: HikeListsDatabase,
            context: Context,
            id: Int,
            nameRes: Int,
            colorRes: Int,
            isBigThree: Boolean = false,
            isVariable: Boolean = false,
            manualOrder: Int = 0,
        ) {
            db.categoryDao().upsert(
                CategoryEntity(
                    id = id,
                    // Название категории — ресурс локали устройства на момент сида.
                    name = context.getString(nameRes),
                    description = "",
                    color = ContextCompat.getColor(context, colorRes),
                    isBigThree = isBigThree,
                    isVariable = isVariable,
                    manualOrder = manualOrder,
                )
            )
        }

        private suspend fun insertItem(
            db: HikeListsDatabase,
            context: Context,
            id: Int,
            categoryId: Int,
            weightGr: Int,
            nameRes: Int,
            descRes: Int = 0,
        ) {
            db.itemDao().upsert(
                ItemEntity(
                    id,
                    categoryId,
                    weightGr,
                    // Имя предмета — ресурс локали устройства на момент сида.
                    context.getString(nameRes),
                    if (descRes == 0) "" else context.getString(descRes)
                )
            )
        }

        private suspend fun insertList(
            db: HikeListsDatabase,
            context: Context,
            id: Int,
            nameRes: Int,
            color: Int,
            savedAt: Long,
            descRes: Int = 0,
            targetGr: Int? = null,
            path: String = "",
            manualOrder: Int = 0,
        ) {
            db.itemListsDao().upsert(
                ItemsListEntity(
                    id = id,
                    // Название списка — ресурс локали устройства на момент сида.
                    name = context.getString(nameRes),
                    description = if (descRes == 0) "" else context.getString(descRes),
                    color = color,
                    savedAt = savedAt,
                    targetGr = targetGr,
                    path = path,
                    manualOrder = manualOrder,
                )
            )
        }

        private suspend fun insertRelation(
            db: HikeListsDatabase,
            itemId: Int,
            listId: Int,
            count: Int = 1,
            checked: Boolean = false
        ) {
            db.relationItemToItemListsDao().upsert(
                RelationItemToItemsListEntity(id = 0, itemId = itemId, listId = listId, count = count, checked = checked)
            )
        }

        private suspend fun insertFoodGroup(
            db: HikeListsDatabase,
            context: Context,
            id: Int,
            nameRes: Int,
            color: Int,
            manualOrder: Int,
        ) {
            db.foodGroupDao().upsert(
                FoodGroupEntity(
                    id = id,
                    name = context.getString(nameRes),
                    color = color,
                    manualOrder = manualOrder,
                )
            )
        }

        private suspend fun insertFoodProduct(
            db: HikeListsDatabase,
            context: Context,
            id: Int,
            groupId: Int,
            nameRes: Int,
            measureType: String = "WEIGHT",
            unitWeightGr: Int = 0,
            pieceUnitLabelRes: Int = 0,
        ) {
            db.foodProductDao().upsert(
                FoodProductEntity(
                    id = id,
                    foodGroupId = groupId,
                    // Имя продукта — ресурс локали устройства на момент сида.
                    name = context.getString(nameRes),
                    measureType = measureType,
                    unitWeightGr = unitWeightGr,
                    pieceUnitLabel = if (pieceUnitLabelRes == 0) "" else context.getString(pieceUnitLabelRes),
                )
            )
        }

        private suspend fun insertMealOption(
            db: HikeListsDatabase,
            context: Context,
            id: Int,
            nameRes: Int,
            descRes: Int,
            mealType: MealType,
            ingredients: List<Pair<Int, Int>>,
        ) {
            db.mealOptionDao().upsert(
                MealOptionEntity(
                    id = id,
                    name = context.getString(nameRes),
                    mealType = mealType.name,
                    description = context.getString(descRes),
                    savedAt = 0,
                )
            )
            db.mealOptionDao().upsertIngredients(
                ingredients.mapIndexed { order, (productId, quantity) ->
                    MealOptionIngredientEntity(id = 0, mealOptionId = id, foodProductId = productId, quantity = quantity, sortOrder = order)
                }
            )
        }
    }
}
