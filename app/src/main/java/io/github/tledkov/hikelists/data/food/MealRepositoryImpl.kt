package io.github.tledkov.hikelists.data.food

import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.FoodPlanDao
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.MealOptionDao
import io.github.tledkov.hikelists.domain.food.MealOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class MealRepositoryImpl(
    private val db: HikeListsDatabase,
    private val mealOptionDao: MealOptionDao,
    private val foodPlanDao: FoodPlanDao,
) : MealRepository {

    override fun getAllOptions(): Flow<List<MealOption>> =
        combine(mealOptionDao.getAllOptions(), mealOptionDao.getAllIngredients()) { options, ingredients ->
            val byOption = ingredients.groupBy { it.mealOptionId }
            options.map { option ->
                option.toDomain(
                    byOption[option.id].orEmpty().map { it.toDomain() }
                )
            }
        }

    override suspend fun getById(optionId: Int): MealOption? {
        val entity = mealOptionDao.getById(optionId) ?: return null
        val ingredients = mealOptionDao.getIngredientsOf(optionId).map { it.toDomain() }
        return entity.toDomain(ingredients)
    }

    override suspend fun saveOption(option: MealOption): Long {
        val stamped = option.copy(savedAt = System.currentTimeMillis())
        return db.withTransaction {
            val entity = stamped.toEntity()
            val rowId = mealOptionDao.upsert(entity)
            // @Upsert на существующей строке делает UPDATE и возвращает -1 —
            // реальный id берём из entity.
            val id = if (entity.id != 0) entity.id else rowId.toInt()
            mealOptionDao.deleteIngredientsOf(id)
            mealOptionDao.upsertIngredients(
                stamped.ingredients.map { it.copy(id = 0).toEntity(optionId = id) }
            )
            id.toLong()
        }
    }

    override suspend fun deleteOption(optionId: Int) {
        db.withTransaction {
            foodPlanDao.deleteSlotsByOptionId(optionId)
            mealOptionDao.deleteIngredientsOf(optionId)
            mealOptionDao.deleteById(optionId)
        }
    }

    override suspend fun duplicateOption(optionId: Int): Long {
        val source = getById(optionId) ?: return 0
        val copy = source.copy(
            id = 0,
            name = source.name + " (копия)",
            savedAt = System.currentTimeMillis(),
            ingredients = source.ingredients.map { it.copy(id = 0) },
        )
        return saveOption(copy)
    }

    override suspend fun slotUsage(optionId: Int): Int =
        mealOptionDao.countSlotUsage(optionId)
}
