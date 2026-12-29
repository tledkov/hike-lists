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
    version = 6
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

        @Volatile
        private var INSTANCE: HikeListsDatabase? = null

        fun getInstance(context: Context): HikeListsDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }

        fun buildDatabase(context: Context): HikeListsDatabase {
            return Room
                .databaseBuilder(context, HikeListsDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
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
         * (4-7 на категорию) и два готовых списка — чтобы при старте было понятно,
         * как устроено приложение. Только на полностью пустой БД.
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

            // --- Предметы инвентаря (демо). Description — у ключевых предметов,
            // чтобы вторая строка карточки в редакторе списков была живой.
            // Backpack
            insertItem(db, 1, 1, 1800, "Hiking backpack 60 L", "Frameless, with a hip belt")
            insertItem(db, 2, 1, 180, "Backpack rain cover")
            insertItem(db, 3, 1, 450, "Daypack 20 L", "For summit days and carry-on")
            insertItem(db, 4, 1, 95, "Dry bag 10 L")
            insertItem(db, 5, 1, 180, "Hydration bladder 2 L")
            // To Sleep
            insertItem(db, 6, 2, 2600, "Tent 2 person", "Double wall, two poles")
            insertItem(db, 7, 2, 300, "Tent footprint")
            insertItem(db, 8, 2, 1500, "Sleeping bag comfort 0 °C", "Down fill, mummy shape")
            insertItem(db, 9, 2, 550, "Sleeping mat inflatable")
            insertItem(db, 10, 2, 90, "Inflatable pillow")
            insertItem(db, 11, 2, 60, "Emergency blanket")
            // Primary (essentials)
            insertItem(db, 12, 3, 120, "Headlamp", "With a spare set of batteries")
            insertItem(db, 13, 3, 250, "First aid kit")
            insertItem(db, 14, 3, 120, "Multitool knife")
            insertItem(db, 15, 3, 210, "Power bank 10000 mAh", "Charges a phone twice")
            insertItem(db, 16, 3, 100, "Map and compass")
            insertItem(db, 17, 3, 40, "Fire starter")
            // Secondary (camp / kitchen)
            insertItem(db, 18, 4, 330, "Gas stove", "Screw-on canister stove")
            insertItem(db, 20, 4, 140, "Titanium pot 0.9 L")
            insertItem(db, 21, 4, 20, "Spork")
            insertItem(db, 22, 4, 310, "Water filter")
            insertItem(db, 23, 4, 85, "Mug 450 ml")
            insertItem(db, 24, 4, 30, "Repair tape")
            // Clothing
            insertItem(db, 25, 5, 350, "Rain jacket", "Breathable membrane, 2.5 layers")
            insertItem(db, 26, 5, 220, "Rain pants")
            insertItem(db, 27, 5, 380, "Fleece jacket")
            insertItem(db, 28, 5, 280, "Merino base layer")
            insertItem(db, 29, 5, 70, "Hiking socks pair")
            insertItem(db, 30, 5, 60, "Warm hat", "Fleece, under the hood")
            insertItem(db, 31, 5, 90, "Sun cap")
            // Food & fuel (переменный вес)
            insertItem(db, 19, 6, 380, "Gas canister 230 g", "Butane-propane mix")
            insertItem(db, 32, 6, 600, "Trail food, 1 day", "Lunch, snacks and dinner")

            // --- Демо-списки. Weekend hike сохранён позже Day hike — он и сверху.
            val now = System.currentTimeMillis()
            db.itemListsDao().upsert(
                ItemsListEntity(
                    id = 1,
                    name = "Weekend hike",
                    description = "Two-day hike checklist",
                    color = 0xFF4DB6AC.toInt(),
                    savedAt = now,
                )
            )
            db.itemListsDao().upsert(
                ItemsListEntity(
                    id = 2,
                    name = "Day hike",
                    description = "One-day hike checklist",
                    color = 0xFF7986CB.toInt(),
                    savedAt = now - 24 * 60 * 60 * 1000L,
                )
            )

            // Weekend hike
            insertRelation(db, itemId = 6, listId = 1)
            insertRelation(db, itemId = 8, listId = 1)
            insertRelation(db, itemId = 9, listId = 1)
            insertRelation(db, itemId = 10, listId = 1)
            insertRelation(db, itemId = 1, listId = 1)
            insertRelation(db, itemId = 18, listId = 1)
            insertRelation(db, itemId = 19, listId = 1)
            insertRelation(db, itemId = 32, listId = 1)
            insertRelation(db, itemId = 20, listId = 1)
            insertRelation(db, itemId = 21, listId = 1)
            insertRelation(db, itemId = 22, listId = 1)
            insertRelation(db, itemId = 12, listId = 1, checked = true)
            insertRelation(db, itemId = 29, listId = 1, count = 2, checked = true)
            // Day hike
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
            id: Int,
            categoryId: Int,
            weightGr: Int,
            name: String,
            description: String = "",
        ) {
            db.itemDao().upsert(ItemEntity(id, categoryId, weightGr, name, description, ""))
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
