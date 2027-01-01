package io.github.tledkov.hikelists.data.food

import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.FoodGroupDao
import io.github.tledkov.hikelists.data.FoodPlanDao
import io.github.tledkov.hikelists.data.FoodProductDao
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.MealOptionDao
import io.github.tledkov.hikelists.domain.food.FoodGroup
import io.github.tledkov.hikelists.domain.food.FoodProduct
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FoodCatalogRepositoryImpl(
    private val db: HikeListsDatabase,
    private val foodGroupDao: FoodGroupDao,
    private val foodProductDao: FoodProductDao,
    private val mealOptionDao: MealOptionDao,
    private val foodPlanDao: FoodPlanDao,
) : FoodCatalogRepository {

    override fun getAllGroups(): Flow<List<FoodGroup>> =
        foodGroupDao.getAllGroups().map { list -> list.map { it.toDomain() } }

    override fun getAllProducts(): Flow<List<FoodProduct>> =
        foodProductDao.getAllProducts().map { list -> list.map { it.toDomain() } }

    override suspend fun upsertGroup(group: FoodGroup): Long =
        foodGroupDao.upsert(group.toEntity())

    override suspend fun deleteGroup(groupId: Int) {
        db.withTransaction {
            foodProductDao.detachGroup(groupId)
            foodGroupDao.deleteById(groupId)
        }
    }

    override suspend fun upsertProduct(product: FoodProduct): Long =
        foodProductDao.upsert(product.toEntity())

    override suspend fun deleteProduct(productId: Int) {
        db.withTransaction {
            mealOptionDao.deleteIngredientsOfProduct(productId)
            foodPlanDao.deleteExtrasByProductId(productId)
            foodProductDao.deleteByIds(listOf(productId))
        }
    }

    override suspend fun productUsage(productId: Int): ProductUsage = ProductUsage(
        ingredientCount = foodProductDao.countIngredientUsage(productId),
        plansWithExtra = foodProductDao.countExtraUsage(productId),
    )
}
