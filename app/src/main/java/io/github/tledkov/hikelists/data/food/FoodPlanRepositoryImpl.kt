package io.github.tledkov.hikelists.data.food

import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.FoodPlanDao
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import io.github.tledkov.hikelists.domain.food.FoodPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class FoodPlanRepositoryImpl(
    private val db: HikeListsDatabase,
    private val foodPlanDao: FoodPlanDao,
) : FoodPlanRepository {

    override fun getAllPlans(): Flow<List<FoodPlan>> =
        combine(foodPlanDao.getAllPlans(), foodPlanDao.getAllSlots(), foodPlanDao.getAllExtras()) { plans, slots, extras ->
            val slotsByPlan = slots.groupBy { it.foodPlanId }
            val extrasByPlan = extras.groupBy { it.foodPlanId }
            plans.map { plan ->
                plan.toDomain(
                    slots = slotsByPlan[plan.id].orEmpty().map { it.toDomain() },
                    extras = extrasByPlan[plan.id].orEmpty().map { it.toDomain() },
                )
            }
        }

    override suspend fun getById(planId: Int): FoodPlan? {
        val entity = foodPlanDao.getById(planId) ?: return null
        return entity.toDomain(
            slots = foodPlanDao.getSlotsOf(planId).map { it.toDomain() },
            extras = foodPlanDao.getExtrasOf(planId).map { it.toDomain() },
        )
    }

    override suspend fun savePlan(plan: FoodPlan): Long {
        val stamped = plan.copy(savedAt = System.currentTimeMillis())
        return db.withTransaction {
            val entity = stamped.toEntity()
            val rowId = foodPlanDao.upsert(entity)
            // @Upsert на существующей строке делает UPDATE и возвращает -1 —
            // реальный id берём из entity.
            val id = if (entity.id != 0) entity.id else rowId.toInt()
            foodPlanDao.deleteSlotsOf(id)
            foodPlanDao.deleteExtrasOf(id)
            foodPlanDao.upsertSlots(stamped.slots.map { it.copy(id = 0).toEntity(planId = id) })
            foodPlanDao.upsertExtras(stamped.extras.map { it.copy(id = 0).toEntity(planId = id) })
            id.toLong()
        }
    }

    override suspend fun deletePlan(planId: Int) {
        db.withTransaction {
            foodPlanDao.deleteSlotsOf(planId)
            foodPlanDao.deleteExtrasOf(planId)
            foodPlanDao.deleteById(planId)
        }
    }

    override suspend fun duplicatePlan(planId: Int): Long {
        val source = getById(planId) ?: return 0
        val copy = source.copy(
            id = 0,
            name = source.name + " (копия)",
            savedAt = System.currentTimeMillis(),
            slots = source.slots.map { it.copy(id = 0) },
            extras = source.extras.map { it.copy(id = 0) },
        )
        return savePlan(copy)
    }

    override suspend fun addToInventoryList(
        planId: Int,
        listId: Int,
        itemName: String,
        foodCategoryId: Int?,
    ): Boolean {
        val plan = getById(planId) ?: return false

        // Вес раскладки на группу: нужны справочники продуктов и вариантов.
        val productsById = db.foodProductDao().getAllSnapshot()
            .map { it.toDomain() }.associateBy { it.id }
        val optionsById = db.mealOptionDao().getAllSnapshot().associateBy { it.id }
            .let { map ->
                val ingredients = db.mealOptionDao().getAllIngredientsSnapshot()
                map.mapValues { (id, entity) ->
                    entity.toDomain(ingredients.filter { it.mealOptionId == id }.map { it.toDomain() })
                }
            }
        val weightGr = io.github.tledkov.hikelists.domain.food.FoodMath
            .stats(plan, optionsById, productsById).groupGr

        return db.withTransaction {
            val existing = db.itemDao().findItemInListByName(listId, itemName)
            if (existing != null) {
                db.itemDao().upsert(existing.copy(weightGr = weightGr))
                true
            } else {
                val itemId = db.itemDao().upsert(
                    ItemEntity(id = 0, categoryId = foodCategoryId, weightGr = weightGr, name = itemName)
                ).toInt()
                db.relationItemToItemListsDao().upsert(
                    RelationItemToItemsListEntity(id = 0, itemId = itemId, listId = listId, count = 1, checked = false)
                )
                false
            }
        }
    }
}
