package io.github.tledkov.hikelists.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.tledkov.hikelists.R
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import kotlinx.coroutines.runBlocking

@Database(
    entities = [
        ItemEntity::class,
        CategoryEntity::class,
        ItemsListEntity::class,
        RelationItemToItemsListEntity::class
    ],
    version = 2
)
abstract class HikeListsDatabase : RoomDatabase() {

    abstract fun itemDao(): ItemDao

    abstract fun categoryDao(): CategoryDao

    abstract fun itemListsDao(): ItemListsDao

    abstract fun relationItemToItemListsDao(): RelationItemToItemListsDao

    companion object {
        private const val DATABASE_NAME = "hiking-list.db"

        @Volatile
        private var INSTANCE: HikeListsDatabase? = null

        fun getInstance(context: Context): HikeListsDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }

        fun buildDatabase(context: Context): HikeListsDatabase {
            return Room
                .databaseBuilder(context, HikeListsDatabase::class.java, DATABASE_NAME)
                // Схема ещё нестабильна: при смене версии просто пересоздаём БД.
                // TODO: заменить на миграции, когда схема устаканится.
                // dropAllTables = true — эквивалент прежнего безаргументного
                // fallbackToDestructiveMigration() (deprecated с Room 2.7).
                .fallbackToDestructiveMigration(dropAllTables = true)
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

            // --- Категории
            db.categoryDao().upsert(
                CategoryEntity(
                    1,
                    context.resources.getString(R.string.category_backpack),
                    "",
                    context.resources.getColor(R.color.category_backpack)
                )
            )
            db.categoryDao().upsert(
                CategoryEntity(
                    2,
                    context.resources.getString(R.string.category_to_sleep),
                    "",
                    context.resources.getColor(R.color.category_to_sleep)
                )
            )
            db.categoryDao().upsert(
                CategoryEntity(
                    3,
                    context.resources.getString(R.string.category_primary),
                    "",
                    context.resources.getColor(R.color.category_primary)
                )
            )
            db.categoryDao().upsert(
                CategoryEntity(
                    4,
                    context.resources.getString(R.string.category_secondary),
                    "",
                    context.resources.getColor(R.color.category_secondary)
                )
            )
            db.categoryDao().upsert(
                CategoryEntity(
                    5,
                    context.resources.getString(R.string.category_clothing),
                    "",
                    context.resources.getColor(R.color.category_clothing)
                )
            )

            // --- Предметы инвентаря (демо)
            // Backpack
            insertItem(db, 1, 1, 1800, "Hiking backpack 60 L")
            insertItem(db, 2, 1, 180, "Backpack rain cover")
            insertItem(db, 3, 1, 450, "Daypack 20 L")
            insertItem(db, 4, 1, 95, "Dry bag 10 L")
            insertItem(db, 5, 1, 180, "Hydration bladder 2 L")
            // To Sleep
            insertItem(db, 6, 2, 2600, "Tent 2 person")
            insertItem(db, 7, 2, 300, "Tent footprint")
            insertItem(db, 8, 2, 1500, "Sleeping bag comfort 0 °C")
            insertItem(db, 9, 2, 550, "Sleeping mat inflatable")
            insertItem(db, 10, 2, 90, "Inflatable pillow")
            insertItem(db, 11, 2, 60, "Emergency blanket")
            // Primary (essentials)
            insertItem(db, 12, 3, 120, "Headlamp")
            insertItem(db, 13, 3, 250, "First aid kit")
            insertItem(db, 14, 3, 120, "Multitool knife")
            insertItem(db, 15, 3, 210, "Power bank 10000 mAh")
            insertItem(db, 16, 3, 100, "Map and compass")
            insertItem(db, 17, 3, 40, "Fire starter")
            // Secondary (camp / kitchen)
            insertItem(db, 18, 4, 330, "Gas stove")
            insertItem(db, 19, 4, 380, "Gas canister 230 g")
            insertItem(db, 20, 4, 140, "Titanium pot 0.9 L")
            insertItem(db, 21, 4, 20, "Spork")
            insertItem(db, 22, 4, 310, "Water filter")
            insertItem(db, 23, 4, 85, "Mug 450 ml")
            insertItem(db, 24, 4, 30, "Repair tape")
            // Clothing
            insertItem(db, 25, 5, 350, "Rain jacket")
            insertItem(db, 26, 5, 220, "Rain pants")
            insertItem(db, 27, 5, 380, "Fleece jacket")
            insertItem(db, 28, 5, 280, "Merino base layer")
            insertItem(db, 29, 5, 70, "Hiking socks pair")
            insertItem(db, 30, 5, 60, "Warm hat")
            insertItem(db, 31, 5, 90, "Sun cap")

            // --- Демо-списки
            db.itemListsDao().upsert(
                ItemsListEntity(1, "Weekend hike", "Two-day hike checklist", 0xFF4DB6AC.toInt())
            )
            db.itemListsDao().upsert(
                ItemsListEntity(2, "Day hike", "One-day hike checklist", 0xFF7986CB.toInt())
            )

            // Weekend hike
            insertRelation(db, itemId = 6, listId = 1)
            insertRelation(db, itemId = 8, listId = 1)
            insertRelation(db, itemId = 9, listId = 1)
            insertRelation(db, itemId = 10, listId = 1)
            insertRelation(db, itemId = 1, listId = 1)
            insertRelation(db, itemId = 18, listId = 1)
            insertRelation(db, itemId = 19, listId = 1)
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

        private suspend fun insertItem(
            db: HikeListsDatabase,
            id: Int,
            categoryId: Int,
            weightGr: Int,
            name: String
        ) {
            db.itemDao().upsert(ItemEntity(id, categoryId, weightGr, name, "", ""))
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
