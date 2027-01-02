package io.github.tledkov.hikelists.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import io.github.tledkov.hikelists.data.CategoryRepositoryImpl
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.InventoryItemRepositoryImpl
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
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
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
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Round-trip экспорт → импорт бэкапа на in-memory Room (C2.5).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: HikeListsDatabase
    private lateinit var repo: BackupRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HikeListsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = BackupRepository(context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedDemo() {
        db.withTransaction {
            db.categoryDao().upsert(
                CategoryEntity(1, "Cat", "", 0xFF112233.toInt(), isBigThree = true, isVariable = true, isFood = true)
            )
            db.itemDao().upsert(ItemEntity(1, 1, 500, "Item, with comma", ""))
            db.itemDao().upsert(ItemEntity(2, null, 40, "Second \"item\"", ""))
            db.itemListsDao().upsert(
                ItemsListEntity(1, "List", "desc", 0xFF445566.toInt(), savedAt = 1_700_000_000_000L, targetGr = 20_000)
            )
            // Подсписок для проверки иерархии в round-trip.
            db.itemListsDao().upsert(
                ItemsListEntity(2, "Sub", "", 0xFF4DB6AC.toInt(), path = "1", manualOrder = 7)
            )
            db.relationItemToItemListsDao()
                .upsert(RelationItemToItemsListEntity(0, 1, 1, 2, true))
            db.relationItemToItemListsDao()
                .upsert(RelationItemToItemsListEntity(0, 2, 1, 1, false))
            db.relationItemToItemListsDao()
                .upsert(RelationItemToItemsListEntity(0, 1, 2, 1, false))
        }
    }

    /** Демо-данные «Раскладки»: тип, продукт, вариант меню с ингредиентом, план со слотом и extras. */
    private suspend fun seedFood() {
        db.withTransaction {
            db.foodGroupDao().upsert(FoodGroupEntity(1, "Крупы", 0xFFFFB74D.toInt(), 0))
            db.foodProductDao().upsert(
                FoodProductEntity(1, 1, "Греча", "WEIGHT", notNormalizedPerPerson = true, description = "ядро")
            )
            db.foodProductDao().upsert(
                FoodProductEntity(2, null, "Чай", "PIECE", unitWeightGr = 2, pieceUnitLabel = "пак.")
            )
            db.mealOptionDao().upsert(MealOptionEntity(1, "Ужин 1", "DINNER", "варить 15 мин", savedAt = 123L))
            db.mealOptionDao().upsertIngredient(MealOptionIngredientEntity(0, 1, 1, 90, 0))
            db.foodPlanDao().upsert(
                FoodPlanEntity(1, "Питание Енисея", "", 0xFF4DB6AC.toInt(), 7, 4, startDate = 20_000L, savedAt = 456L)
            )
            db.foodPlanDao().upsertSlots(
                listOf(FoodPlanSlotEntity(1, 1, 1, "DINNER", 1, 0))
            )
            db.foodPlanDao().upsertExtras(
                listOf(FoodPlanExtraEntity(1, 1, 2, 70, 0))
            )
        }
    }

    /** Полная очистка food-таблиц (то же делает restore перед вставкой). */
    private suspend fun wipeFood() {
        db.withTransaction {
            db.foodPlanDao().deleteAllSlots()
            db.foodPlanDao().deleteAllExtras()
            db.foodPlanDao().deleteAll()
            db.mealOptionDao().deleteAllIngredients()
            db.mealOptionDao().deleteAll()
            db.foodProductDao().deleteAll()
            db.foodGroupDao().deleteAll()
        }
    }

    private fun newBackupFile(): File =
        File(context.cacheDir, "backup-${System.nanoTime()}.zip").apply { deleteOnExit() }

    @Test
    fun `export creates zip with csv files and manifest`() = runBlocking {
        seedDemo()
        val file = newBackupFile()
        repo.backup(Uri.fromFile(file))

        assertTrue(file.exists() && file.length() > 0)
        ZipFile(file).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertTrue(
                names.containsAll(
                    listOf("manifest.txt", "category.csv", "item.csv", "items_list.csv", "relation_item_to_items_list.csv")
                )
            )
        }
    }

    @Test
    fun `restore brings back the same data after wipe`() = runBlocking {
        seedDemo()
        val file = newBackupFile()
        repo.backup(Uri.fromFile(file))

        // Полная очистка (Q3: полная замена)
        db.withTransaction {
            db.relationItemToItemListsDao().deleteAll()
            db.itemListsDao().deleteAll()
            db.itemDao().deleteAll()
            db.categoryDao().deleteAll()
        }
        assertEquals(0, db.itemDao().getAllSnapshot().size)

        repo.restore(Uri.fromFile(file))

        val cats = db.categoryDao().getAllSnapshot()
        assertEquals(1, cats.size)
        assertEquals("Cat", cats[0].name)
        // Флаги категории — туда и обратно
        assertTrue(cats[0].isBigThree)
        assertTrue(cats[0].isVariable)
        val items = db.itemDao().getAllSnapshot()
        assertEquals(2, items.size)
        assertEquals("Item, with comma", items[0].name) // CSV-квотинг запятых ✓
        assertEquals(1, items[0].categoryId)
        val lists = db.itemListsDao().getAllSnapshot()
        assertEquals(2, lists.size)
        assertEquals("List", lists.first { it.id == 1 }.name)
        assertEquals(1_700_000_000_000L, lists.first { it.id == 1 }.savedAt) // время — туда и обратно
        assertEquals(20_000, lists.first { it.id == 1 }.targetGr)            // лимит — туда и обратно
        assertEquals("1", lists.first { it.id == 2 }.path)                  // иерархия — туда и обратно
        assertEquals(7, lists.first { it.id == 2 }.manualOrder)          // ручной порядок — туда и обратно
        val relations = db.relationItemToItemListsDao().getAllSnapshot()
        assertEquals(3, relations.size) // 2 в списке + 1 в подсписке
        assertTrue(relations.any { it.itemId == 1 && it.count == 2 && it.checked })
    }

    /** Полная очистка всех таблиц (то же делает restore перед вставкой). */
    private suspend fun wipe() {
        db.withTransaction {
            db.relationItemToItemListsDao().deleteAll()
            db.itemListsDao().deleteAll()
            db.itemDao().deleteAll()
            db.categoryDao().deleteAll()
        }
    }

    @Test
    fun `backup stays restorable after an item was deleted from inventory`() = runBlocking {
        seedDemo()
        // В БД пользователя могла остаться связь с уже удалённым предметом.
        db.itemDao().deleteById(1)

        val file = newBackupFile()
        repo.backup(Uri.fromFile(file))
        wipe()
        repo.restore(Uri.fromFile(file)) // не должен упасть с BackupFormatException

        val relations = db.relationItemToItemListsDao().getAllSnapshot()
        assertEquals(1, relations.size)
        assertEquals(2, relations[0].itemId)
    }

    @Test
    fun `deleting an item through the repository removes its list relations`() = runBlocking {
        seedDemo()
        val itemRepo = InventoryItemRepositoryImpl(
            db,
            db.itemDao(),
            CategoryRepositoryImpl(db),
            db.relationItemToItemListsDao(),
        )

        itemRepo.delete(1)

        assertEquals(0, db.itemDao().getAllSnapshot().count { it.id == 1 })
        val relations = db.relationItemToItemListsDao().getAllSnapshot()
        assertEquals(1, relations.size) // осталась только связь предмета 2
        assertEquals(2, relations[0].itemId)
    }

    @Test
    fun `restore of broken file throws`() = runBlocking {
        val broken = File(context.cacheDir, "broken.zip").apply {
            writeBytes(byteArrayOf(1, 2, 3))
            deleteOnExit()
        }
        try {
            repo.restore(Uri.fromFile(broken))
            throw AssertionError("BackupFormatException expected")
        } catch (expected: BackupFormatException) {
            // ок
        }
    }

    /**
     * Копия, сделанная версией приложения со схемой 2 (без флагов категорий
     * и времени сохранения), должна восстанавливаться: недостающие колонки
     * получают значения по умолчанию.
     */
    @Test
    fun `restore of a schema 2 backup fills flags and time with defaults`() = runBlocking {
        val file = newBackupFile()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("category.csv", "id,name,description,color\n1,Cat,,${0xFF112233.toInt()}\n")
            put("item.csv", "id,categoryId,weightGr,name,description,img\n1,1,500,Item,,\n")
            put("items_list.csv", "id,name,description,color\n1,List,,${0xFF445566.toInt()}\n")
            put("relation_item_to_items_list.csv", "id,itemId,listId,count,checked\n1,1,1,1,false\n")
            put("manifest.txt", "HikeLists backup\nschemaVersion=2\n")
        }

        repo.restore(Uri.fromFile(file))

        val category = db.categoryDao().getAllSnapshot().single()
        assertEquals("Cat", category.name)
        assertFalse(category.isBigThree)
        assertFalse(category.isVariable)
        assertEquals(0L, db.itemListsDao().getAllSnapshot().single().savedAt)
        assertNull(db.itemListsDao().getAllSnapshot().single().targetGr) // лимита в старой копии нет
        assertEquals(1, db.relationItemToItemListsDao().getAllSnapshot().size)
    }

    @Test
    fun `export writes schema version and new columns`() = runBlocking {
        seedDemo()
        seedFood()
        val file = newBackupFile()
        repo.backup(Uri.fromFile(file))
        ZipFile(file).use { zip ->
            fun text(name: String) = zip.getInputStream(zip.getEntry(name)).readBytes().toString(Charsets.UTF_8)
            assertTrue(text("manifest.txt").contains("schemaVersion=8"))
            assertTrue(
                text("category.csv").lineSequence().first() ==
                    "id,name,description,color,isBigThree,isVariable,isFood,manualOrder"
            )
            assertTrue(text("item.csv").lineSequence().first() == "id,categoryId,weightGr,name,description")
            assertTrue(
                text("items_list.csv").lineSequence().first() ==
                    "id,name,description,color,savedAt,targetGr,path,manualOrder"
            )
            assertTrue(text("food_group.csv").lineSequence().first() == "id,name,color,manualOrder")
            assertTrue(
                text("food_product.csv").lineSequence().first() ==
                    "id,foodGroupId,name,measureType,unitWeightGr,pieceUnitLabel,notNormalizedPerPerson,description"
            )
            assertTrue(text("meal_option.csv").lineSequence().first() == "id,name,mealType,description,savedAt")
            assertTrue(
                text("meal_option_ingredient.csv").lineSequence().first() ==
                    "id,mealOptionId,foodProductId,quantity,sortOrder"
            )
            assertTrue(
                text("food_plan.csv").lineSequence().first() ==
                    "id,name,description,color,daysCount,participantsCount,startDate,savedAt"
            )
            assertTrue(
                text("food_plan_slot.csv").lineSequence().first() == "id,foodPlanId,dayNumber,mealType,mealOptionId,sortOrder"
            )
            assertTrue(
                text("food_plan_extra.csv").lineSequence().first() == "id,foodPlanId,foodProductId,quantity,sortOrder"
            )
        }
    }

    @Test
    fun `food data roundtrips through backup`() = runBlocking {
        seedDemo()
        seedFood()
        val file = newBackupFile()
        repo.backup(Uri.fromFile(file))
        wipe()
        wipeFood()
        assertEquals(0, db.foodGroupDao().getAllSnapshot().size)

        repo.restore(Uri.fromFile(file))

        val groups = db.foodGroupDao().getAllSnapshot()
        assertEquals(1, groups.size)
        assertEquals("Крупы", groups[0].name)
        val products = db.foodProductDao().getAllSnapshot()
        assertEquals(2, products.size)
        assertEquals("WEIGHT", products.first { it.id == 1 }.measureType)
        assertTrue(products.first { it.id == 1 }.notNormalizedPerPerson)
        assertEquals("пак.", products.first { it.id == 2 }.pieceUnitLabel)
        assertNull(products.first { it.id == 2 }.foodGroupId)
        val options = db.mealOptionDao().getAllSnapshot()
        assertEquals(1, options.size)
        assertEquals("DINNER", options[0].mealType)
        assertEquals(123L, options[0].savedAt)
        val ingredients = db.mealOptionDao().getAllIngredientsSnapshot()
        assertEquals(1, ingredients.size)
        assertEquals(90, ingredients[0].quantity)
        val plans = db.foodPlanDao().getAllSnapshot()
        assertEquals(1, plans.size)
        assertEquals(4, plans[0].participantsCount)
        assertEquals(20_000L, plans[0].startDate)
        assertEquals(1, db.foodPlanDao().getSlotsOf(1).size)
        assertEquals(1, db.foodPlanDao().getExtrasOf(1).size)
    }

    /** Удалённый продукт → сироты-ингредиент/extras не попадают в бэкап (restore не падает). */
    @Test
    fun `backup stays restorable after a food product was deleted`() = runBlocking {
        seedFood()
        db.foodProductDao().deleteByIds(listOf(2)) // чай использован в extras плана 1

        val file = newBackupFile()
        repo.backup(Uri.fromFile(file))
        wipeFood()
        repo.restore(Uri.fromFile(file)) // не должен упасть с BackupFormatException

        assertEquals(1, db.foodProductDao().getAllSnapshot().size)
        assertEquals(0, db.foodPlanDao().getExtrasOf(1).size) // сирота отфильтрована
        assertEquals(1, db.foodPlanDao().getSlotsOf(1).size)  // слот не про продукт — цел
    }

    /** Копия до v8 (без food-файлов и isFood): food-таблицы пусты, флаг — false. */
    @Test
    fun `restore of a schema 7 backup leaves food tables empty`() = runBlocking {
        seedFood()
        val file = newBackupFile()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("category.csv", "id,name,description,color,isBigThree,isVariable\n1,Cat,,${0xFF112233.toInt()},false,false\n")
            put("item.csv", "id,categoryId,weightGr,name,description\n1,1,500,Item,\n")
            put("items_list.csv", "id,name,description,color,savedAt,targetGr,path,manualOrder\n1,List,,${0xFF445566.toInt()},5,20000,,0\n")
            put("relation_item_to_items_list.csv", "id,itemId,listId,count,checked\n")
            put("manifest.txt", "HikeLists backup\nschemaVersion=7\n")
        }

        repo.restore(Uri.fromFile(file))

        assertFalse(db.categoryDao().getAllSnapshot().single().isFood)
        assertTrue(db.foodGroupDao().getAllSnapshot().isEmpty())
        assertTrue(db.foodProductDao().getAllSnapshot().isEmpty())
        assertTrue(db.mealOptionDao().getAllSnapshot().isEmpty())
        assertTrue(db.foodPlanDao().getAllSnapshot().isEmpty())
        assertEquals("List", db.itemListsDao().getAllSnapshot().single().name)
    }

    /** Ручной порядок справочника переживает бэкап; экспорт — в порядке отображения. */
    @Test
    fun `category manual order roundtrips through backup`() = runBlocking {
        db.withTransaction {
            db.categoryDao().upsert(CategoryEntity(1, "A", "", 0xFF112233.toInt(), manualOrder = 1))
            db.categoryDao().upsert(CategoryEntity(2, "B", "", 0xFF445566.toInt(), manualOrder = 0))
        }
        val file = newBackupFile()
        repo.backup(Uri.fromFile(file))
        wipe()
        repo.restore(Uri.fromFile(file))

        // getAllSnapshot отсортирован по manualOrder: B (0) раньше A (1).
        val restored = db.categoryDao().getAllSnapshot()
        assertEquals(listOf(2, 1), restored.map { it.id })
        assertEquals(0, restored[0].manualOrder)
        assertEquals(1, restored[1].manualOrder)
    }

    /** Копия v8 до Ф19: category без manualOrder, food_group с заголовком sortOrder — принимаются. */
    @Test
    fun `restore of a pre-reorder schema 8 backup accepts old headers`() = runBlocking {
        seedFood()
        val file = newBackupFile()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put(
                "category.csv",
                "id,name,description,color,isBigThree,isVariable,isFood\n1,Cat,,${0xFF112233.toInt()},false,false,true\n"
            )
            put("item.csv", "id,categoryId,weightGr,name,description\n1,1,500,Item,\n")
            put(
                "items_list.csv",
                "id,name,description,color,savedAt,targetGr,path,manualOrder\n1,List,,${0xFF445566.toInt()},5,20000,,0\n"
            )
            put("relation_item_to_items_list.csv", "id,itemId,listId,count,checked\n")
            put("food_group.csv", "id,name,color,sortOrder\n1,Крупы,${0xFFFFB74D.toInt()},3\n")
            put("manifest.txt", "HikeLists backup\nschemaVersion=8\n")
        }

        repo.restore(Uri.fromFile(file))

        val category = db.categoryDao().getAllSnapshot().single()
        assertTrue(category.isFood)
        assertEquals(0, category.manualOrder)
        val group = db.foodGroupDao().getAllSnapshot().single()
        assertEquals("Крупы", group.name)
        assertEquals(3, group.manualOrder)
    }

    /** Копия версии 4 (без иерархии): заголовок принимается, списки — корни. */
    @Test
    fun `restore of a schema 4 backup keeps lists as roots`() = runBlocking {
        val file = newBackupFile()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("category.csv", "id,name,description,color\n1,Cat,,${0xFF112233.toInt()}\n")
            put("item.csv", "id,categoryId,weightGr,name,description,img\n1,1,500,Item,,\n")
            put("items_list.csv", "id,name,description,color,savedAt,targetGr\n1,List,,${0xFF445566.toInt()},5,20000\n")
            put("relation_item_to_items_list.csv", "id,itemId,listId,count,checked\n1,1,1,1,false\n")
            put("manifest.txt", "HikeLists backup\nschemaVersion=4\n")
        }

        repo.restore(Uri.fromFile(file))

        val list = db.itemListsDao().getAllSnapshot().single()
        assertEquals(20_000, list.targetGr)
        assertEquals("", list.path)
    }

    /** Битая иерархия в копии (несуществующий предок, сам-себе-предок) → корни. */
    @Test
    fun `restore heals broken paths into roots`() = runBlocking {
        val file = newBackupFile()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("category.csv", "id,name,description,color\n")
            put("item.csv", "id,categoryId,weightGr,name,description,img\n")
            put(
                "items_list.csv",
                "id,name,description,color,savedAt,targetGr,path\n" +
                    "1,List,,0,0,,\n" +
                    "2,Orphan,,0,0,,999\n" +
                    "3,SelfParent,,0,0,,3\n" +
                    "4,OkChild,,0,0,,1\n"
            )
            put("relation_item_to_items_list.csv", "id,itemId,listId,count,checked\n")
            put("manifest.txt", "HikeLists backup\nschemaVersion=5\n")
        }

        repo.restore(Uri.fromFile(file))

        val lists = db.itemListsDao().getAllSnapshot()
        assertEquals("", lists.first { it.id == 1 }.path)
        assertEquals("", lists.first { it.id == 2 }.path) // предка нет — корень
        assertEquals("", lists.first { it.id == 3 }.path) // сам себе предок — корень
        assertEquals("1", lists.first { it.id == 4 }.path) // корректная цепочка сохранена
    }

    /**
     * Копия версии 6 (последняя с img у предметов): заголовок принимается,
     * img отбрасывается, остальное — как было.
     */
    @Test
    fun `restore of a schema 6 backup drops item img`() = runBlocking {
        val file = newBackupFile()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("category.csv", "id,name,description,color,isBigThree,isVariable\n1,Cat,,${0xFF112233.toInt()},true,false\n")
            put("item.csv", "id,categoryId,weightGr,name,description,img\n1,1,500,Item,,legacy\n")
            put(
                "items_list.csv",
                "id,name,description,color,savedAt,targetGr,path,manualOrder\n" +
                    "1,List,,${0xFF445566.toInt()},5,20000,,3\n"
            )
            put("relation_item_to_items_list.csv", "id,itemId,listId,count,checked\n1,1,1,1,false\n")
            put("manifest.txt", "HikeLists backup\nschemaVersion=6\n")
        }

        repo.restore(Uri.fromFile(file))

        val item = db.itemDao().getAllSnapshot().single()
        assertEquals("Item", item.name)
        assertEquals(500, item.weightGr)
        assertEquals(1, item.categoryId)
        val list = db.itemListsDao().getAllSnapshot().single()
        assertEquals(3, list.manualOrder)
    }

    /** Копия версии 5 (без ручного порядка): заголовок принимается, порядок — 0. */
    @Test
    fun `restore of a schema 5 backup fills manual order with default`() = runBlocking {
        val file = newBackupFile()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("category.csv", "id,name,description,color\n1,Cat,,${0xFF112233.toInt()}\n")
            put("item.csv", "id,categoryId,weightGr,name,description,img\n1,1,500,Item,,\n")
            put("items_list.csv", "id,name,description,color,savedAt,targetGr,path\n1,List,,${0xFF445566.toInt()},5,20000,\n")
            put("relation_item_to_items_list.csv", "id,itemId,listId,count,checked\n1,1,1,1,false\n")
            put("manifest.txt", "HikeLists backup\nschemaVersion=5\n")
        }

        repo.restore(Uri.fromFile(file))

        val list = db.itemListsDao().getAllSnapshot().single()
        assertEquals(20_000, list.targetGr)
        assertEquals("", list.path)
        assertEquals(0, list.manualOrder)
    }
}
