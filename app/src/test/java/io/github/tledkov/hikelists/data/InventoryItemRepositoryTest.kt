package io.github.tledkov.hikelists.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Массовые операции мультиселекта инвентаря — удаление и перекатегоризация
 * на in-memory Room. Удаление обязано чистить и связи со списками
 * («сироты» ломают restore бэкапа).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InventoryItemRepositoryTest {

    private lateinit var db: HikeListsDatabase
    private lateinit var repo: InventoryItemRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, HikeListsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = InventoryItemRepositoryImpl(
            db,
            db.itemDao(),
            CategoryRepositoryImpl(db.categoryDao()),
            db.relationItemToItemListsDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `deleteItems removes items and their list relations, keeping the rest`() = runBlocking {
        db.itemDao().upsert(ItemEntity(1, null, 100, "a"))
        db.itemDao().upsert(ItemEntity(2, null, 200, "b"))
        db.itemListsDao().upsert(ItemsListEntity(1, "L", "", 0, savedAt = 1))
        val relations = db.relationItemToItemListsDao()
        relations.upsert(RelationItemToItemsListEntity(0, 1, 1, 1, false))
        relations.upsert(RelationItemToItemsListEntity(0, 2, 1, 2, true))

        // Пустой выбор — no-op, не падает и ничего не трогает.
        repo.deleteItems(emptyList())

        repo.deleteItems(listOf(1))

        assertNull(db.itemDao().getById(1))
        assertEquals("b", db.itemDao().getById(2)!!.name)
        val remaining = relations.getAllSnapshot()
        assertEquals(1, remaining.size)
        assertEquals(2, remaining[0].itemId)
    }

    @Test
    fun `recategorizeItems moves items to another category and to none`() = runBlocking {
        db.itemDao().upsert(ItemEntity(1, 10, 100, "a"))
        db.itemDao().upsert(ItemEntity(2, 10, 200, "b"))
        db.itemDao().upsert(ItemEntity(3, 10, 300, "c"))

        repo.recategorizeItems(listOf(1, 2), 20)

        assertEquals(20, db.itemDao().getById(1)!!.categoryId)
        assertEquals(20, db.itemDao().getById(2)!!.categoryId)
        assertEquals(10, db.itemDao().getById(3)!!.categoryId)

        // null — «без категории»: как диалог перекатегоризации.
        repo.recategorizeItems(listOf(1), null)

        assertNull(db.itemDao().getById(1)!!.categoryId)
        assertEquals(20, db.itemDao().getById(2)!!.categoryId)
    }
}
