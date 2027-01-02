package io.github.tledkov.hikelists.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.data.entity.FoodGroupEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity
import io.github.tledkov.hikelists.data.entity.FoodProductEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.MealOptionEntity
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Миграция 2 → 3 на настоящем файле БД: открываем «базу версии 2» (созданную
 * руками — JSON схемы 2 никогда не экспортировался) Room-ом с MIGRATION_2_3.
 * Само открытие уже проверка: Room валидирует схему после миграции и бросает
 * IllegalStateException при любом несовпадении колонок/типов/NOT NULL/DEFAULT.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    private lateinit var context: Context
    private val dbName = "migration-test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration 2 to 3 keeps data and adds columns with defaults`() = runBlocking {
        createV2Database()

        val db = Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4, HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6, HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8)
            .allowMainThreadQueries()
            .build()
        try {
            val category = db.categoryDao().getById(1)!!
            assertEquals("Cat", category.name)
            assertEquals(0xFF112233.toInt(), category.color)
            assertFalse(category.isBigThree)
            assertFalse(category.isVariable)

            val list = db.itemListsDao().getAllSnapshot().single()
            assertEquals("List", list.name)
            assertEquals(0L, list.savedAt)

            val item = db.itemDao().getAllSnapshot().single()
            assertEquals("Item", item.name)
            val relation = db.relationItemToItemListsDao().getAllSnapshot().single()
            assertTrue(relation.checked)
            assertEquals(2, relation.count)

            assertEquals(8, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    @Test
    fun `second open of a migrated database does not run the migration again`() = runBlocking {
        createV2Database()
        Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4, HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6, HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8)
            .allowMainThreadQueries()
            .build()
            .close()

        val db = Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4, HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6, HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(1, db.categoryDao().count())
            assertEquals(8, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 3 to 4 keeps data and target weight is null`() = runBlocking {
        createV3Database()

        val db = Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4, HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6, HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8)
            .allowMainThreadQueries()
            .build()
        try {
            val list = db.itemListsDao().getAllSnapshot().single()
            assertEquals("List", list.name)
            assertEquals(1_700_000_000_000L, list.savedAt)
            assertNull(list.targetGr)
            assertEquals(8, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 4 to 5 keeps data and all lists stay roots`() = runBlocking {
        createV4Database()

        val db = Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4, HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6, HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8)
            .allowMainThreadQueries()
            .build()
        try {
            val list = db.itemListsDao().getAllSnapshot().single()
            assertEquals("List", list.name)
            assertEquals(20_000, list.targetGr) // лимит из версии 4 — на месте
            assertEquals("", list.path)          // иерархии не было — все корни
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 5 to 6 keeps data and initializes manual order`() = runBlocking {
        createV5Database()

        val db = Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4, HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6, HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8)
            .allowMainThreadQueries()
            .build()
        try {
            val byName = db.itemListsDao().getAllSnapshot().associateBy { it.name }
            // Ручной порядок = плоский индекс прежнего отображения (savedAt DESC,
            // id ASC): включение ручной сортировки ничего не переставляет.
            assertEquals(0, byName.getValue("New").manualOrder)
            assertEquals(1, byName.getValue("Mid").manualOrder)
            assertEquals(2, byName.getValue("Old").manualOrder)
            // Данные иерархии не тронуты.
            assertEquals("1", byName.getValue("Mid").path)
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 6 to 7 drops img and keeps data`() = runBlocking {
        createV6Database()

        val db = Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4, HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6, HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8)
            .allowMainThreadQueries()
            .build()
        try {
            val item = db.itemDao().getAllSnapshot().single()
            assertEquals("Item", item.name)
            assertEquals("desc", item.description)
            assertEquals(500, item.weightGr)

            // Колонки img больше нет — Room уже провалидировал схему v7 при
            // открытии (несовпадение бросило бы IllegalStateException), проверяем
            // и напрямую по PRAGMA.
            val columns = db.openHelper.readableDatabase.query("PRAGMA table_info(item)").use { cursor ->
                val names = mutableListOf<String>()
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) names.add(cursor.getString(nameIndex))
                names
            }
            assertFalse(columns.contains("img"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 7 to 8 creates food tables and isFood flag`() = runBlocking {
        createV7Database()

        val db = Room.databaseBuilder(context, HikeListsDatabase::class.java, dbName)
            .addMigrations(
                HikeListsDatabase.MIGRATION_2_3, HikeListsDatabase.MIGRATION_3_4,
                HikeListsDatabase.MIGRATION_4_5, HikeListsDatabase.MIGRATION_5_6,
                HikeListsDatabase.MIGRATION_6_7, HikeListsDatabase.MIGRATION_7_8,
            )
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(8, db.openHelper.readableDatabase.version)

            // Существующие данные целы; новые флаг/порядок категории — дефолт и
            // плоский индекс прежнего id-порядка (drag ничего не переставляет сразу).
            val category = db.categoryDao().getById(1)!!
            assertEquals("Cat", category.name)
            assertFalse(category.isFood)
            assertEquals(0, category.manualOrder)
            val second = db.categoryDao().getById(5)!!
            assertEquals("Cat2", second.name)
            assertEquals(1, second.manualOrder)

            // Новые таблицы пусты, но пригодны для записи (схему Room уже
            // провалидировал при открытии — несовпадение бросило бы исключение).
            assertTrue(db.foodGroupDao().getAllSnapshot().isEmpty())
            db.foodGroupDao().upsert(FoodGroupEntity(id = 1, name = "Крупы", color = 1, manualOrder = 0))
            db.foodProductDao().upsert(
                FoodProductEntity(id = 1, foodGroupId = 1, name = "Греча", measureType = "WEIGHT")
            )
            db.mealOptionDao().upsert(MealOptionEntity(id = 1, name = "Ужин 1", mealType = "DINNER"))
            db.mealOptionDao().upsertIngredient(
                MealOptionIngredientEntity(id = 0, mealOptionId = 1, foodProductId = 1, quantity = 90)
            )
            db.foodPlanDao().upsert(
                FoodPlanEntity(id = 1, name = "Питание", color = 2, daysCount = 7, participantsCount = 4)
            )
            db.foodPlanDao().upsertSlots(
                listOf(FoodPlanSlotEntity(id = 0, foodPlanId = 1, dayNumber = 1, mealType = "DINNER", mealOptionId = 1))
            )
            db.foodPlanDao().upsertExtras(
                listOf(FoodPlanExtraEntity(id = 0, foodPlanId = 1, foodProductId = 1, quantity = 70))
            )
            assertEquals(1, db.mealOptionDao().getAllSnapshot().size)
            assertEquals(1, db.foodPlanDao().getSlotsOf(1).size)
            assertEquals(1, db.foodPlanDao().getExtrasOf(1).size)
            // Существующее снаряжение не тронуто.
            assertEquals("Item", db.itemDao().getAllSnapshot().single().name)
        } finally {
            db.close()
        }
    }

    /** База версии 7 — как её оставила MIGRATION_6_7 (item без img). */
    private fun createV7Database() {
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null).use { sq ->
            sq.execSQL(
                "CREATE TABLE category (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "isBigThree INTEGER NOT NULL DEFAULT 0, isVariable INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE item (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER, " +
                    "weightGr INTEGER NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "savedAt INTEGER NOT NULL DEFAULT 0, targetGr INTEGER, " +
                    "path TEXT NOT NULL DEFAULT '', manualOrder INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE relation_item_to_items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "itemId INTEGER NOT NULL, listId INTEGER NOT NULL, count INTEGER NOT NULL, checked INTEGER NOT NULL)"
            )
            sq.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            sq.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'v7-test-hash')")
            sq.execSQL(
                "INSERT INTO category (id, name, description, color, isBigThree, isVariable) " +
                    "VALUES (1, 'Cat', '', ${0xFF112233.toInt()}, 1, 0)"
            )
            // Вторая категория с «дыркой» в id — для проверки инициализации manualOrder.
            sq.execSQL(
                "INSERT INTO category (id, name, description, color, isBigThree, isVariable) " +
                    "VALUES (5, 'Cat2', '', ${0xFF445566.toInt()}, 0, 0)"
            )
            sq.execSQL("INSERT INTO item (id, categoryId, weightGr, name, description) VALUES (1, 1, 500, 'Item', 'desc')")
            sq.execSQL(
                "INSERT INTO items_list (id, name, description, color, savedAt, targetGr, path, manualOrder) " +
                    "VALUES (1, 'List', 'desc', ${0xFF445566.toInt()}, 100, 20000, '', 0)"
            )
            sq.execSQL("INSERT INTO relation_item_to_items_list (id, itemId, listId, count, checked) VALUES (1, 1, 1, 2, 1)")
            sq.version = 7
        }
    }

    /** База версии 4 — с целевым весом, но без иерархии (результат MIGRATION_3_4). */
    private fun createV4Database() {
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null).use { sq ->
            sq.execSQL(
                "CREATE TABLE category (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "isBigThree INTEGER NOT NULL DEFAULT 0, isVariable INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE item (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER, " +
                    "weightGr INTEGER NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, img TEXT NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "savedAt INTEGER NOT NULL DEFAULT 0, targetGr INTEGER)"
            )
            sq.execSQL(
                "CREATE TABLE relation_item_to_items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "itemId INTEGER NOT NULL, listId INTEGER NOT NULL, count INTEGER NOT NULL, checked INTEGER NOT NULL)"
            )
            sq.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            sq.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'v4-test-hash')")
            sq.execSQL(
                "INSERT INTO items_list (id, name, description, color, savedAt, targetGr) " +
                    "VALUES (1, 'List', 'desc', ${0xFF445566.toInt()}, 1700000000000, 20000)"
            )
            sq.version = 4
        }
    }

    /**
     * База версии 3 — как её оставила схема с флагами категорий и временем
     * сохранения (результат MIGRATION_2_3). room_master_table с чужим хешем:
     * без этой таблицы Room счёл бы файл «предзаполненным» и миграцию не запустил.
     */
    private fun createV3Database() {
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null).use { sq ->
            sq.execSQL(
                "CREATE TABLE category (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "isBigThree INTEGER NOT NULL DEFAULT 0, isVariable INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE item (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER, " +
                    "weightGr INTEGER NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, img TEXT NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "savedAt INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE relation_item_to_items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "itemId INTEGER NOT NULL, listId INTEGER NOT NULL, count INTEGER NOT NULL, checked INTEGER NOT NULL)"
            )
            sq.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            sq.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'v3-test-hash')")
            sq.execSQL(
                "INSERT INTO category (id, name, description, color, isBigThree, isVariable) " +
                    "VALUES (1, 'Cat', '', ${0xFF112233.toInt()}, 1, 0)"
            )
            sq.execSQL("INSERT INTO item (id, categoryId, weightGr, name, description, img) VALUES (1, 1, 500, 'Item', '', '')")
            sq.execSQL(
                "INSERT INTO items_list (id, name, description, color, savedAt) " +
                    "VALUES (1, 'List', 'desc', ${0xFF445566.toInt()}, 1700000000000)"
            )
            sq.execSQL("INSERT INTO relation_item_to_items_list (id, itemId, listId, count, checked) VALUES (1, 1, 1, 2, 1)")
            sq.version = 3
        }
    }

    /** База версии 5 — с иерархией списков (результат MIGRATION_4_5). */
    private fun createV5Database() {
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null).use { sq ->
            sq.execSQL(
                "CREATE TABLE category (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "isBigThree INTEGER NOT NULL DEFAULT 0, isVariable INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE item (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER, " +
                    "weightGr INTEGER NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, img TEXT NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "savedAt INTEGER NOT NULL DEFAULT 0, targetGr INTEGER, path TEXT NOT NULL DEFAULT '')"
            )
            sq.execSQL(
                "CREATE TABLE relation_item_to_items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "itemId INTEGER NOT NULL, listId INTEGER NOT NULL, count INTEGER NOT NULL, checked INTEGER NOT NULL)"
            )
            sq.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            sq.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'v5-test-hash')")
            sq.execSQL(
                "INSERT INTO items_list (id, name, description, color, savedAt, targetGr, path) " +
                    "VALUES (1, 'Old', 'desc', ${0xFF445566.toInt()}, 100, NULL, '')"
            )
            sq.execSQL(
                "INSERT INTO items_list (id, name, description, color, savedAt, targetGr, path) " +
                    "VALUES (2, 'New', 'desc', ${0xFF445566.toInt()}, 300, NULL, '')"
            )
            sq.execSQL(
                "INSERT INTO items_list (id, name, description, color, savedAt, targetGr, path) " +
                    "VALUES (3, 'Mid', 'desc', ${0xFF445566.toInt()}, 200, NULL, '1')"
            )
            sq.version = 5
        }
    }

    /** База версии 6 — текущая опубликованная (результат MIGRATION_5_6, с img). */
    private fun createV6Database() {
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null).use { sq ->
            sq.execSQL(
                "CREATE TABLE category (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "isBigThree INTEGER NOT NULL DEFAULT 0, isVariable INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE item (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER, " +
                    "weightGr INTEGER NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, img TEXT NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL, " +
                    "savedAt INTEGER NOT NULL DEFAULT 0, targetGr INTEGER, " +
                    "path TEXT NOT NULL DEFAULT '', manualOrder INTEGER NOT NULL DEFAULT 0)"
            )
            sq.execSQL(
                "CREATE TABLE relation_item_to_items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "itemId INTEGER NOT NULL, listId INTEGER NOT NULL, count INTEGER NOT NULL, checked INTEGER NOT NULL)"
            )
            sq.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            sq.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'v6-test-hash')")
            sq.execSQL(
                "INSERT INTO category (id, name, description, color, isBigThree, isVariable) " +
                    "VALUES (1, 'Cat', '', ${0xFF112233.toInt()}, 1, 0)"
            )
            sq.execSQL(
                "INSERT INTO item (id, categoryId, weightGr, name, description, img) " +
                    "VALUES (1, 1, 500, 'Item', 'desc', 'legacy')"
            )
            sq.execSQL(
                "INSERT INTO items_list (id, name, description, color, savedAt, targetGr, path, manualOrder) " +
                    "VALUES (1, 'List', 'desc', ${0xFF445566.toInt()}, 100, 20000, '', 0)"
            )
            sq.execSQL("INSERT INTO relation_item_to_items_list (id, itemId, listId, count, checked) VALUES (1, 1, 1, 2, 1)")
            sq.version = 6
        }
    }

    /**
     * База версии 2 — как её создала Room по схеме до флагов и времени
     * (SQL совпадает с тем, что Room генерирует для entity тех лет).
     * room_master_table с чужим хешем: Room видит несовпадение и после
     * миграции валидирует схему — иначе (без таблицы) он счёл бы базу
     * «предзаполненной» и миграцию бы не запускал.
     */
    private fun createV2Database() {
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null).use { sq ->
            sq.execSQL(
                "CREATE TABLE category (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE item (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryId INTEGER, " +
                    "weightGr INTEGER NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, img TEXT NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, description TEXT NOT NULL, color INTEGER NOT NULL)"
            )
            sq.execSQL(
                "CREATE TABLE relation_item_to_items_list (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "itemId INTEGER NOT NULL, listId INTEGER NOT NULL, count INTEGER NOT NULL, checked INTEGER NOT NULL)"
            )
            sq.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            sq.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'v2-test-hash')")
            sq.execSQL("INSERT INTO category (id, name, description, color) VALUES (1, 'Cat', '', ${0xFF112233.toInt()})")
            sq.execSQL("INSERT INTO item (id, categoryId, weightGr, name, description, img) VALUES (1, 1, 500, 'Item', '', '')")
            sq.execSQL("INSERT INTO items_list (id, name, description, color) VALUES (1, 'List', 'desc', ${0xFF445566.toInt()})")
            sq.execSQL("INSERT INTO relation_item_to_items_list (id, itemId, listId, count, checked) VALUES (1, 1, 1, 2, 1)")
            sq.version = 2
        }
    }
}
