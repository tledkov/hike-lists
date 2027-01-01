package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.MealOptionEntity
import io.github.tledkov.hikelists.data.entity.MealOptionEntity.Companion.TABLE_NAME
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity.Companion.TABLE_NAME as INGREDIENTS_TABLE
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity.Companion.TABLE_NAME as SLOTS_TABLE
import kotlinx.coroutines.flow.Flow

/** Варианты меню + их ингредиенты; связи со слотами чистит репозиторий транзакцией (грабля 14). */
@Dao
interface MealOptionDao {

    @Upsert
    suspend fun upsert(optionEntity: MealOptionEntity): Long

    @Query("SELECT * FROM $TABLE_NAME ORDER BY ${MealOptionEntity.ID} ASC")
    fun getAllOptions(): Flow<List<MealOptionEntity>>

    @Query("SELECT * FROM $TABLE_NAME")
    suspend fun getAllSnapshot(): List<MealOptionEntity>

    @Query("SELECT * FROM $TABLE_NAME WHERE ${MealOptionEntity.ID} = :id")
    suspend fun getById(id: Int): MealOptionEntity?

    @Upsert
    suspend fun upsertIngredient(ingredientEntity: MealOptionIngredientEntity): Long

    @Upsert
    suspend fun upsertIngredients(ingredientEntities: List<MealOptionIngredientEntity>)

    @Query("SELECT * FROM $INGREDIENTS_TABLE ORDER BY sortOrder ASC, ${MealOptionIngredientEntity.ID} ASC")
    suspend fun getAllIngredientsSnapshot(): List<MealOptionIngredientEntity>

    @Query("SELECT * FROM $INGREDIENTS_TABLE ORDER BY sortOrder ASC, ${MealOptionIngredientEntity.ID} ASC")
    fun getAllIngredients(): Flow<List<MealOptionIngredientEntity>>

    @Query("SELECT * FROM $INGREDIENTS_TABLE WHERE mealOptionId = :optionId ORDER BY sortOrder ASC, ${MealOptionIngredientEntity.ID} ASC")
    suspend fun getIngredientsOf(optionId: Int): List<MealOptionIngredientEntity>

    @Query("DELETE FROM $INGREDIENTS_TABLE WHERE ${MealOptionIngredientEntity.ID} = :ingredientId")
    suspend fun deleteIngredientById(ingredientId: Int)

    @Query("DELETE FROM $INGREDIENTS_TABLE WHERE mealOptionId = :optionId")
    suspend fun deleteIngredientsOf(optionId: Int)

    /** Каскадное удаление продукта: его ингредиенты во всех вариантах меню. */
    @Query("DELETE FROM $INGREDIENTS_TABLE WHERE foodProductId = :productId")
    suspend fun deleteIngredientsOfProduct(productId: Int)

    @Query("DELETE FROM $TABLE_NAME WHERE ${MealOptionEntity.ID} = :optionId")
    suspend fun deleteById(optionId: Int)

    /** Сколько слотов раскладок ссылаются на вариант (диалог каскадного удаления). */
    @Query("SELECT COUNT(*) FROM $SLOTS_TABLE WHERE mealOptionId = :optionId")
    suspend fun countSlotUsage(optionId: Int): Int

    @Query("DELETE FROM $TABLE_NAME")
    suspend fun deleteAll()

    @Query("DELETE FROM $INGREDIENTS_TABLE")
    suspend fun deleteAllIngredients()
}
