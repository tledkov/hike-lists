package io.github.tledkov.hikelists.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import io.github.tledkov.hikelists.data.entity.FoodProductEntity
import io.github.tledkov.hikelists.data.entity.FoodProductEntity.Companion.TABLE_NAME
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity.Companion.TABLE_NAME as INGREDIENTS_TABLE
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity.Companion.TABLE_NAME as EXTRAS_TABLE
import kotlinx.coroutines.flow.Flow

@Dao
interface FoodProductDao {

    @Upsert
    suspend fun upsert(productEntity: FoodProductEntity): Long

    @Query("SELECT * FROM $TABLE_NAME ORDER BY ${FoodProductEntity.ID} ASC")
    fun getAllProducts(): Flow<List<FoodProductEntity>>

    @Query("SELECT * FROM $TABLE_NAME")
    suspend fun getAllSnapshot(): List<FoodProductEntity>

    @Query("SELECT * FROM $TABLE_NAME WHERE ${FoodProductEntity.ID} = :id")
    suspend fun getById(id: Int): FoodProductEntity?

    /** Сколько ингредиентов вариантов меню ссылаются на продукт (диалог каскадного удаления). */
    @Query("SELECT COUNT(*) FROM $INGREDIENTS_TABLE WHERE foodProductId = :productId")
    suspend fun countIngredientUsage(productId: Int): Int

    /** Сколько раскладок используют продукт в «Общем на поход» (тот же диалог). */
    @Query("SELECT COUNT(DISTINCT foodPlanId) FROM $EXTRAS_TABLE WHERE foodProductId = :productId")
    suspend fun countExtraUsage(productId: Int): Int

    @Query("DELETE FROM $TABLE_NAME WHERE ${FoodProductEntity.ID} IN (:ids)")
    suspend fun deleteByIds(ids: List<Int>)

    /** Удаление типа: продукты остаются, отвязываются («без типа») — как detachCategory. */
    @Query("UPDATE $TABLE_NAME SET foodGroupId = NULL WHERE foodGroupId = :groupId")
    suspend fun detachGroup(groupId: Int)

    @Query("DELETE FROM $TABLE_NAME")
    suspend fun deleteAll()
}
