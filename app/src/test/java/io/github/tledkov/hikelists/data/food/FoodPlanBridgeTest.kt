package io.github.tledkov.hikelists.data.food

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.entity.FoodGroupEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity
import io.github.tledkov.hikelists.data.entity.FoodProductEntity
import io.github.tledkov.hikelists.data.entity.MealOptionEntity
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Мост «Раскладка → список снаряжения»: добавление/обновление позиции. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FoodPlanBridgeTest {

    private lateinit var context: Context
    private lateinit var db: HikeListsDatabase
    private lateinit var repo: FoodPlanRepositoryImpl

    @Before
    fun setUp() {
        runBlocking {
            context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HikeListsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = FoodPlanRepositoryImpl(db, db.foodPlanDao())

        db.foodGroupDao().upsert(FoodGroupEntity(1, "Крупы", 1, 0))
        db.foodProductDao().upsert(FoodProductEntity(1, 1, "Греча", "WEIGHT"))
        db.mealOptionDao().upsert(MealOptionEntity(1, "Ужин 1", "DINNER"))
        db.mealOptionDao().upsertIngredient(MealOptionIngredientEntity(0, 1, 1, 90, 0))
        db.foodPlanDao().upsert(FoodPlanEntity(1, "Питание", "", 2, daysCount = 2, participantsCount = 3))
        db.foodPlanDao().upsertSlots(
            listOf(
                FoodPlanSlotEntity(0, 1, 1, "DINNER", 1, 0),
                FoodPlanSlotEntity(0, 1, 2, "DINNER", 1, 0),
            )
        )
        db.foodPlanDao().upsertExtras(listOf(FoodPlanExtraEntity(0, 1, 1, 50, 0)))
        // Список-цель моста (id 3)
        db.itemListsDao().upsert(
            io.github.tledkov.hikelists.data.entity.ItemsListEntity(3, "Luggage", "", 4)
        )
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `addToInventoryList creates item with plan weight and links it`() = runBlocking {
        val added = repo.addToInventoryList(1, 3, "Food plan: Питание", foodCategoryId = null)
        assertFalse(added) // новая позиция

        val items = db.itemDao().getAllSnapshot()
        assertEquals(1, items.size)
        assertEquals("Food plan: Питание", items[0].name)
        // Вес на группу: (2 ужина × греча 90 + общее 50) × 3 участника = 690
        assertEquals(690, items[0].weightGr)
        val relations = db.relationItemToItemListsDao().getAllSnapshot()
        assertEquals(1, relations.size)
        assertEquals(3, relations[0].listId)
        assertEquals(items[0].id, relations[0].itemId)
    }

    @Test
    fun `second add updates the same item instead of duplicating`() = runBlocking {
        repo.addToInventoryList(1, 3, "Food plan: Питание", null)
        val created = db.itemDao().getAllSnapshot().single()
        // Меняем вес плана (больше участников) и добавляем повторно
        db.foodPlanDao().upsert(db.foodPlanDao().getById(1)!!.copy(participantsCount = 1))
        val updated = repo.addToInventoryList(1, 3, "Food plan: Питание", null)
        assertTrue(updated)

        val items = db.itemDao().getAllSnapshot()
        assertEquals(1, items.size) // дубликата нет
        assertEquals(created.id, items[0].id)
        // Вес на 1 участника: 2 ужина × 90 + общее 50 = 230
        assertEquals(230, items[0].weightGr)
        // Связь одна
        assertEquals(1, db.relationItemToItemListsDao().getAllSnapshot().size)
    }
}
