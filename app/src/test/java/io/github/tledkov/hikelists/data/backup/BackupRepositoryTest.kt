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
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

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
            db.categoryDao().upsert(CategoryEntity(1, "Cat", "", 0xFF112233.toInt()))
            db.itemDao().upsert(ItemEntity(1, 1, 500, "Item, with comma", "", ""))
            db.itemDao().upsert(ItemEntity(2, null, 40, "Second \"item\"", "", ""))
            db.itemListsDao().upsert(ItemsListEntity(1, "List", "desc", 0xFF445566.toInt()))
            db.relationItemToItemListsDao()
                .upsert(RelationItemToItemsListEntity(0, 1, 1, 2, true))
            db.relationItemToItemListsDao()
                .upsert(RelationItemToItemsListEntity(0, 2, 1, 1, false))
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
        val items = db.itemDao().getAllSnapshot()
        assertEquals(2, items.size)
        assertEquals("Item, with comma", items[0].name) // CSV-квотинг запятых ✓
        assertEquals(1, items[0].categoryId)
        val lists = db.itemListsDao().getAllSnapshot()
        assertEquals(1, lists.size)
        assertEquals("List", lists[0].name)
        val relations = db.relationItemToItemListsDao().getAllSnapshot()
        assertEquals(2, relations.size)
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
            db.itemDao(),
            CategoryRepositoryImpl(db.categoryDao()),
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
}
