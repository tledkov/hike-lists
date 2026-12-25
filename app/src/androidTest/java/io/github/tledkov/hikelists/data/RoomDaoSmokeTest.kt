package io.github.tledkov.hikelists.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.tledkov.hikelists.data.entity.CategoryEntity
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

/**
 * Smoke-тест DAO на устройстве/эмуляторе (C2.6): in-memory Room,
 * вставка/чтение всех таблиц, отвязка категории, удаление связей списка.
 */
@RunWith(AndroidJUnit4::class)
class RoomDaoSmokeTest {

    private lateinit var db: HikeListsDatabase

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, HikeListsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun crudRoundTripOnDevice() = runBlocking {
        db.categoryDao().upsert(CategoryEntity(1, "Cat", "", 0xFF112233.toInt()))
        db.itemDao().upsert(ItemEntity(1, 1, 500, "Item", "", ""))
        db.itemListsDao().upsert(ItemsListEntity(1, "List", "", 0xFF445566.toInt()))
        db.relationItemToItemListsDao().upsert(
            RelationItemToItemsListEntity(0, 1, 1, 2, true)
        )

        assertEquals(1, db.categoryDao().getAllSnapshot().size)
        assertEquals(1, db.itemDao().getAllSnapshot().size)
        assertEquals(1, db.itemListsDao().getAllSnapshot().size)
        assertEquals(1, db.relationItemToItemListsDao().getAllSnapshot().size)

        // Отвязка категории (Q4)
        db.itemDao().detachCategory(1)
        assertNull(db.itemDao().getAllSnapshot()[0].categoryId)

        // Удаление списка чистит его связи
        db.relationItemToItemListsDao().deleteByListId(1)
        assertEquals(0, db.relationItemToItemListsDao().getAllSnapshot().size)
    }

    @Test
    fun countsWorkOnDevice() = runBlocking {
        assertEquals(0, db.categoryDao().count())
        db.categoryDao().upsert(CategoryEntity(1, "Cat", "", 0xFF112233.toInt()))
        assertEquals(1, db.categoryDao().count())
    }
}
