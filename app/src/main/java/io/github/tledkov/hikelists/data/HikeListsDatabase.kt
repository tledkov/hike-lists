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
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import kotlinx.coroutines.runBlocking

@Database(
    entities = [
        ItemEntity::class,
        CategoryEntity::class,
        ItemsListEntity::class,
        RelationItemToItemsListEntity::class
    ],
    version = 7
)
abstract class HikeListsDatabase : RoomDatabase() {

    abstract fun itemDao(): ItemDao

    abstract fun categoryDao(): CategoryDao

    abstract fun itemListsDao(): ItemListsDao

    abstract fun relationItemToItemListsDao(): RelationItemToItemListsDao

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

        @Volatile
        private var INSTANCE: HikeListsDatabase? = null

        fun getInstance(context: Context): HikeListsDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }

        fun buildDatabase(context: Context): HikeListsDatabase {
            return Room
                .databaseBuilder(context, HikeListsDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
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
            insertCategory(db, context, 1, R.string.category_backpack, R.color.category_backpack, isBigThree = true)
            insertCategory(db, context, 2, R.string.category_to_sleep, R.color.category_to_sleep, isBigThree = true)
            insertCategory(db, context, 3, R.string.category_primary, R.color.category_primary)
            insertCategory(db, context, 4, R.string.category_secondary, R.color.category_secondary)
            insertCategory(db, context, 5, R.string.category_clothing, R.color.category_clothing)
            insertCategory(db, context, 6, R.string.category_food_fuel, R.color.category_food_fuel, isVariable = true)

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
        }

        private suspend fun insertCategory(
            db: HikeListsDatabase,
            context: Context,
            id: Int,
            nameRes: Int,
            colorRes: Int,
            isBigThree: Boolean = false,
            isVariable: Boolean = false,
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
    }
}
